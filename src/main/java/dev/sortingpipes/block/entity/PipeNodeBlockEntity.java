// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block.entity;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import dev.sortingpipes.block.ExtractorBlock;
import dev.sortingpipes.block.Flow;
import dev.sortingpipes.block.PipeBlock;
import dev.sortingpipes.block.PipeStatus;
import dev.sortingpipes.block.TPieceBlock;
import dev.sortingpipes.block.TShape;
import dev.sortingpipes.registry.ModBlockEntities;
import java.util.ArrayList;
import java.util.List;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.Storage;
import net.fabricmc.fabric.api.transfer.v1.storage.StorageView;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Containers;
import net.minecraft.world.WorldlyContainer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * Items inside one pipe section or T piece. Up to {@link #CAPACITY} single items, first in first out.
 * Every {@link #STEP_TICKS} ticks, up to {@link #THROUGHPUT} items that have spent a full step here move on.
 * Acts as a sided container so hoppers/droppers can feed a pipe through its IN end (or a T through an IN arm).
 */
public class PipeNodeBlockEntity extends BlockEntity implements WorldlyContainer {
	public static final int CAPACITY = 4;
	public static final int STEP_TICKS = 8;
	/** Items passed on per step. Fresh copper = 4; oxidation will lower this (stage 4). */
	public static final int THROUGHPUT = 4;

	private record Entry(ItemStack stack, int age, long seq) {
		static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
				ItemStack.CODEC.fieldOf("item").forGetter(Entry::stack),
				Codec.INT.fieldOf("age").forGetter(Entry::age),
				Codec.LONG.fieldOf("seq").forGetter(Entry::seq)
		).apply(i, Entry::new));
	}

	/** Filter rows: T piece = one row per arm slot (a, b, c); extractor = row 0. Ghost copies (1 item each). */
	public static final int FILTER_ROWS = 3;
	private final ItemStack[] filters = new ItemStack[FILTER_ROWS * 9];
	{
		java.util.Arrays.fill(filters, ItemStack.EMPTY);
	}

	private record FilterEntry(int slot, ItemStack stack) {
		static final Codec<FilterEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("slot").forGetter(FilterEntry::slot),
				ItemStack.CODEC.fieldOf("item").forGetter(FilterEntry::stack)
		).apply(i, FilterEntry::new));
	}

	public boolean hasFilter(int row) {
		for (int i = 0; i < 9; i++) {
			if (!filters[row * 9 + i].isEmpty()) {
				return true;
			}
		}
		return false;
	}

	/** Does {@code stack} match this row's filter? (Matching is by item type.) An empty row matches nothing. */
	public boolean matches(int row, ItemStack stack) {
		for (int i = 0; i < 9; i++) {
			ItemStack f = filters[row * 9 + i];
			if (!f.isEmpty() && ItemStack.isSameItem(f, stack)) {
				return true;
			}
		}
		return false;
	}

	/** Container view of {@code rows} filter rows for the filter menu; writes go straight to this block entity. */
	public net.minecraft.world.Container filterContainer(int rows, java.util.Set<Integer> lockedRows) {
		PipeNodeBlockEntity be = this;
		return new net.minecraft.world.SimpleContainer(rows * 9) {
			{
				for (int i = 0; i < rows * 9; i++) {
					super.setItem(i, lockedRows.contains(i / 9) ? lockedMarker() : be.filters[i].copy());
				}
			}

			@Override
			public void setItem(int slot, ItemStack stack) {
				if (lockedRows.contains(slot / 9)) {
					return;
				}
				super.setItem(slot, stack);
				be.filters[slot] = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
				be.filtersChanged();
			}
		};
	}

	private static ItemStack lockedMarker() {
		ItemStack s = new ItemStack(net.minecraft.world.item.Items.BARRIER);
		s.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
				net.minecraft.network.chat.Component.translatable("sorting_pipes.menu.locked_row"));
		return s;
	}

	/** Save, and update the block's blue "filtered" flags. */
	private void filtersChanged() {
		setChanged();
		if (level == null || level.isClientSide()) {
			return;
		}
		BlockState s = getBlockState();
		BlockState updated = s;
		if (s.getBlock() instanceof TPieceBlock) {
			for (int i = 0; i < 3; i++) {
				updated = updated.setValue(TPieceBlock.FILTERED.get(i), hasFilter(i));
			}
		} else if (s.getBlock() instanceof ExtractorBlock) {
			updated = updated.setValue(ExtractorBlock.FILTERED, hasFilter(0));
		}
		if (updated != s) {
			level.setBlock(worldPosition, updated, Block.UPDATE_CLIENTS);
		}
	}

	/** Oldest first. */
	private final List<Entry> entries = new ArrayList<>();
	private long nextSeq;
	private int stepTimer;
	/** Round-robin position over a T's OUT arms. */
	private int roundRobin;

	public PipeNodeBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.PIPE_NODE, pos, state);
	}

	public int itemCount() {
		return entries.size();
	}

	public boolean isFull() {
		return entries.size() >= CAPACITY;
	}

	/** Take one item from upstream. Returns false if this section is full. */
	public boolean accept(ItemStack one) {
		if (isFull()) {
			return false;
		}
		entries.add(new Entry(one.copyWithCount(1), 0, nextSeq++));
		setChanged();
		return true;
	}

	// ---- ticking -------------------------------------------------------------------------------

	public static void serverTick(Level level, BlockPos pos, BlockState state, PipeNodeBlockEntity be) {
		be.tick((ServerLevel) level, pos, state);
	}

	private void tick(ServerLevel level, BlockPos pos, BlockState state) {
		if (!entries.isEmpty()) {
			for (int i = 0; i < entries.size(); i++) {
				Entry e = entries.get(i);
				if (e.age() < STEP_TICKS) {
					entries.set(i, new Entry(e.stack(), e.age() + 1, e.seq()));
				}
			}
		}
		if (++stepTimer < STEP_TICKS) {
			return;
		}
		stepTimer = 0;

		boolean blocked = false;
		int moved = 0;
		while (!entries.isEmpty() && moved < THROUGHPUT) {
			Entry head = entries.get(0);
			if (head.age() < STEP_TICKS) {
				break; // hasn't spent a full step in this section yet
			}
			if (!pushOut(level, pos, state, head.stack())) {
				blocked = true; // FIFO: the head can't move, so nothing behind it can
				break;
			}
			entries.remove(0);
			moved++;
		}
		if (moved > 0) {
			setChanged();
		}
		if (state.getBlock() instanceof ExtractorBlock) {
			pullFromSource(level, pos, state); // pulled items wait one step before moving on
		}
		updateJam(level, pos, state, blocked && isFull());
	}

	/** Extractor: take up to THROUGHPUT items (as space allows) from the container its funnel (IN end) faces. */
	private void pullFromSource(ServerLevel level, BlockPos pos, BlockState state) {
		if (state.getValue(PipeBlock.STATUS) == PipeStatus.CONFLICT) {
			return;
		}
		Direction in = state.getValue(PipeBlock.IN);
		Storage<ItemVariant> source = ItemStorage.SIDED.find(level, pos.relative(in), in.getOpposite());
		if (source == null) {
			return;
		}
		boolean filtered = hasFilter(0);
		int want = Math.min(THROUGHPUT, CAPACITY - entries.size());
		for (int i = 0; i < want; i++) {
			ItemStack taken = ItemStack.EMPTY;
			try (Transaction tx = Transaction.openOuter()) {
				for (StorageView<ItemVariant> view : source.nonEmptyViews()) {
					ItemVariant variant = view.getResource();
					if (filtered && !matches(0, variant.toStack(1))) {
						continue; // filter set: only pull matching items
					}
					if (source.extract(variant, 1, tx) == 1) {
						taken = variant.toStack(1);
						tx.commit();
						break;
					}
				}
			}
			if (taken.isEmpty() || !accept(taken)) {
				break;
			}
		}
	}

	/** Show amber when full and stuck; smoke at the front of a jam (the next piece isn't jammed). */
	private void updateJam(ServerLevel level, BlockPos pos, BlockState state, boolean jammed) {
		var statusProp = state.getBlock() instanceof PipeBlock ? PipeBlock.STATUS : TPieceBlock.STATUS;
		PipeStatus current = state.getValue(statusProp);
		if (current != PipeStatus.CONFLICT) {
			PipeStatus wanted = jammed ? PipeStatus.JAMMED : PipeStatus.OK;
			if (wanted != current) {
				level.setBlock(pos, state.setValue(statusProp, wanted), Block.UPDATE_CLIENTS);
			}
		}
		if (jammed && state.getBlock() instanceof PipeBlock) {
			Direction out = state.getValue(PipeBlock.OUT);
			BlockState next = level.getBlockState(pos.relative(out));
			boolean nextJammed = (next.getBlock() instanceof PipeBlock && next.getValue(PipeBlock.STATUS) == PipeStatus.JAMMED)
					|| (next.getBlock() instanceof TPieceBlock && next.getValue(TPieceBlock.STATUS) == PipeStatus.JAMMED);
			if (!nextJammed) {
				double x = pos.getX() + 0.5 + out.getStepX() * 0.45;
				double y = pos.getY() + 0.5 + out.getStepY() * 0.45;
				double z = pos.getZ() + 0.5 + out.getStepZ() * 0.45;
				level.sendParticles(ParticleTypes.SMOKE, x, y, z, 2, 0.05, 0.05, 0.05, 0.01);
			}
		}
	}

	// ---- routing -------------------------------------------------------------------------------

	/** Try to send one item out of this piece: a pipe through its OUT end, a T through its OUT arms in turn. */
	private boolean pushOut(ServerLevel level, BlockPos pos, BlockState state, ItemStack stack) {
		if (state.getBlock() instanceof PipeBlock) {
			if (state.getValue(PipeBlock.STATUS) == PipeStatus.CONFLICT) {
				return false; // items stop at a conflict
			}
			return deliver(level, pos, state.getValue(PipeBlock.OUT), stack);
		}
		if (state.getBlock() instanceof TPieceBlock) {
			TShape shape = state.getValue(TPieceBlock.SHAPE);
			// 1) OUT arms whose filter matches this item; 2) unfiltered OUT arms (overflow). A filtered arm that doesn't
			// match never gets it. Within each group: round-robin in arm order (the 1/2 pips), skipping arms that are full.
			for (boolean filteredPass : new boolean[]{true, false}) {
				for (int k = 0; k < 3; k++) {
					int slot = (roundRobin + k) % 3;
					if (state.getValue(TPieceBlock.FLOWS.get(slot)) != Flow.OUT) {
						continue;
					}
					boolean eligible = filteredPass ? hasFilter(slot) && matches(slot, stack) : !hasFilter(slot);
					if (eligible && deliver(level, pos, shape.slot(slot), stack)) {
						roundRobin = slot + 1;
						return true;
					}
				}
			}
		}
		return false;
	}

	/** Hand one item to whatever is on side {@code dir}: a pipe/T flowing in, a container, or spill if open. */
	private static boolean deliver(ServerLevel level, BlockPos pos, Direction dir, ItemStack stack) {
		BlockPos npos = pos.relative(dir);
		BlockState n = level.getBlockState(npos);
		Direction back = dir.getOpposite();
		if (n.getBlock() instanceof PipeBlock) {
			return n.getValue(PipeBlock.IN) == back && level.getBlockEntity(npos) instanceof PipeNodeBlockEntity be && be.accept(stack);
		}
		if (n.getBlock() instanceof TPieceBlock) {
			return TPieceBlock.armFlow(n, back) == Flow.IN && level.getBlockEntity(npos) instanceof PipeNodeBlockEntity be && be.accept(stack);
		}
		Storage<ItemVariant> storage = ItemStorage.SIDED.find(level, npos, back);
		if (storage != null) {
			try (Transaction tx = Transaction.openOuter()) {
				if (storage.insert(ItemVariant.of(stack), 1, tx) == 1) {
					tx.commit();
					return true;
				}
			}
			return false; // container full (or refuses): wait
		}
		if (n.isAir() || n.canBeReplaced()) {
			// Open end: spill the item out.
			Containers.dropItemStack(level, pos.getX() + 0.5 + dir.getStepX() * 0.7, pos.getY() + 0.5 + dir.getStepY() * 0.7,
					pos.getZ() + 0.5 + dir.getStepZ() * 0.7, stack.copyWithCount(1));
			return true;
		}
		return false; // a solid block in the way
	}

	// ---- saving --------------------------------------------------------------------------------

	@Override
	protected void saveAdditional(ValueOutput out) {
		super.saveAdditional(out);
		var list = out.list("items", Entry.CODEC);
		entries.forEach(list::add);
		out.putLong("next_seq", nextSeq);
		out.putInt("round_robin", roundRobin);
		var fl = out.list("filters", FilterEntry.CODEC);
		for (int i = 0; i < filters.length; i++) {
			if (!filters[i].isEmpty()) {
				fl.add(new FilterEntry(i, filters[i]));
			}
		}
	}

	@Override
	protected void loadAdditional(ValueInput in) {
		super.loadAdditional(in);
		entries.clear();
		in.listOrEmpty("items", Entry.CODEC).forEach(entries::add);
		nextSeq = in.getLongOr("next_seq", 0L);
		roundRobin = in.getIntOr("round_robin", 0);
		java.util.Arrays.fill(filters, ItemStack.EMPTY);
		for (FilterEntry e : in.listOrEmpty("filters", FilterEntry.CODEC)) {
			if (e.slot() >= 0 && e.slot() < filters.length) {
				filters[e.slot()] = e.stack();
			}
		}
	}

	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		if (level != null) {
			Containers.dropContents(level, pos, this); // breaking a pipe drops what was inside
		}
		super.preRemoveSideEffects(pos, state);
	}

	// ---- container view (lets hoppers/droppers feed us through an IN side) ----------------------

	private boolean isInSide(Direction side) {
		BlockState s = getBlockState();
		if (s.getBlock() instanceof PipeBlock) {
			return s.getValue(PipeBlock.IN) == side;
		}
		return s.getBlock() instanceof TPieceBlock && TPieceBlock.armFlow(s, side) == Flow.IN;
	}

	@Override
	public int[] getSlotsForFace(Direction side) {
		if (!isInSide(side) || isFull()) {
			return new int[0];
		}
		return new int[]{entries.size()}; // the next free slot
	}

	@Override
	public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
		return side != null && isInSide(side) && !isFull();
	}

	@Override
	public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
		return false; // nothing pulls items back out of a pipe
	}

	@Override
	public int getContainerSize() {
		return CAPACITY;
	}

	@Override
	public int getMaxStackSize() {
		return 1;
	}

	@Override
	public boolean isEmpty() {
		return entries.isEmpty();
	}

	@Override
	public ItemStack getItem(int slot) {
		return slot >= 0 && slot < entries.size() ? entries.get(slot).stack() : ItemStack.EMPTY;
	}

	@Override
	public ItemStack removeItem(int slot, int amount) {
		return removeItemNoUpdate(slot);
	}

	@Override
	public ItemStack removeItemNoUpdate(int slot) {
		if (slot < 0 || slot >= entries.size()) {
			return ItemStack.EMPTY;
		}
		setChanged();
		return entries.remove(slot).stack();
	}

	@Override
	public void setItem(int slot, ItemStack stack) {
		if (stack.isEmpty()) {
			removeItemNoUpdate(slot);
			return;
		}
		if (slot >= 0 && slot < entries.size()) {
			Entry e = entries.get(slot);
			entries.set(slot, new Entry(stack.copyWithCount(1), e.age(), e.seq()));
			setChanged();
		} else {
			accept(stack);
		}
	}

	@Override
	public boolean stillValid(Player player) {
		return false;
	}

	@Override
	public void clearContent() {
		entries.clear();
		setChanged();
	}
}
