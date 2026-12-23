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
import dev.sortingpipes.block.JunctionBlock;
import dev.sortingpipes.block.ArmShape;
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
import net.minecraft.world.level.ChunkPos;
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
	/** Most items any section holds (fresh copper); see {@link #capacity()}. */
	public static final int CAPACITY = 4;
	public static final int STEP_TICKS = 8;
	/** Items passed on per step by fresh copper; each oxidation stage passes one fewer (4, 3, 2, 1). */
	public static final int THROUGHPUT = 4;

	/** Oxidation stage: 0 fresh, 1 exposed, 2 weathered, 3 oxidised. Waxed sections stop ageing. */
	private int stage;
	private boolean waxed;

	public int stage() {
		return stage;
	}

	public boolean isWaxed() {
		return waxed;
	}

	/** Items this section passes on per step at its oxidation stage. */
	public int throughput() {
		return THROUGHPUT - stage;
	}

	/** Items this section holds at its oxidation stage: as many as it passes on per step (4, 3, 2, 1). */
	public int capacity() {
		return CAPACITY - stage;
	}

	public void setStage(int s) {
		stage = Math.max(0, Math.min(3, s));
		synced();
	}

	public void setWaxed(boolean w) {
		waxed = w;
		synced();
	}

	/** Breaking: the dropped item carries the copper state (loot table copy_components). */
	@Override
	protected void collectImplicitComponents(net.minecraft.core.component.DataComponentMap.Builder components) {
		super.collectImplicitComponents(components);
		if (stage > 0) {
			components.set(dev.sortingpipes.registry.ModComponents.OXIDATION, stage);
		}
		if (waxed) {
			components.set(dev.sortingpipes.registry.ModComponents.WAXED, net.minecraft.util.Unit.INSTANCE);
		}
	}

	/** Placing: the section takes the item's copper state. */
	@Override
	protected void applyImplicitComponents(net.minecraft.core.component.DataComponentGetter components) {
		super.applyImplicitComponents(components);
		Integer s = components.get(dev.sortingpipes.registry.ModComponents.OXIDATION);
		stage = s == null ? 0 : Math.max(0, Math.min(3, s));
		waxed = components.get(dev.sortingpipes.registry.ModComponents.WAXED) != null;
	}

	/** Random tick: age one stage now and then, at vanilla copper's pace (an unwaxed block on its own). */
	public void weather(net.minecraft.util.RandomSource random) {
		if (waxed || stage >= 3) {
			return;
		}
		float chance = 0.05688889f * (stage == 0 ? 0.75f : 1.0f);
		if (random.nextFloat() < chance) {
			setStage(stage + 1);
		}
	}

	/** Save and send to clients (they draw the stage). */
	private void synced() {
		setChanged();
		if (level != null && !level.isClientSide()) {
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	@Override
	public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
		return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
	}

	@Override
	public net.minecraft.nbt.CompoundTag getUpdateTag(net.minecraft.core.HolderLookup.Provider registries) {
		net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag(); // only what clients draw (never empty)
		tag.putInt("stage", stage);
		tag.putInt("waxed", waxed ? 1 : 0);
		tag.putString("status", status.getSerializedName());
		tag.putInt("filter_mask", filterMask);
		if (blockMask != 0) {
			tag.putInt("filter_block", blockMask);
		}
		if (!switchedOn) {
			tag.putInt("switched_off", 1);
		}
		return tag;
	}

	/** Run status (ok / jammed / closed; conflict is derived from neighbours) and which arms have a filter. */
	private PipeStatus status = PipeStatus.OK;
	private int filterMask;
	/**
	 * Has {@link #filterMask} been compared with the filters since loading? A piece pasted by a tool can arrive with
	 * the client's copy of the data: the marks but no filters, which would refuse every item.
	 */
	private boolean maskChecked;
	/**
	 * Filter mode per arm (0.10.5): bit set = Block (refuse the listed items, take anything else, like an unfiltered
	 * arm), clear = Allow (only the listed items; the default, so older saves behave as before).
	 */
	private int blockMask;

	/** Everything the look depends on that isn't in the block state or the neighbours. Immutable: read off-thread. */
	public record RenderData(PipeStatus status, int filterMask, int blockMask, int stage, boolean switchedOn) {
		public static final RenderData DEFAULT = new RenderData(PipeStatus.OK, 0, 0, 0, true);
	}

	@Override
	public Object getRenderData() {
		return new RenderData(status, filterMask, blockMask, stage, switchedOn);
	}

	public PipeStatus runStatus() {
		return status;
	}

	private record Entry(ItemStack stack, int age, long seq) {
		static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
				ItemStack.CODEC.fieldOf("item").forGetter(Entry::stack),
				Codec.INT.fieldOf("age").forGetter(Entry::age),
				Codec.LONG.fieldOf("seq").forGetter(Entry::seq)
		).apply(i, Entry::new));
	}

	/**
	 * Filters per arm slot (T: a, b, c; 4-way: a..d; star: down..east; extractor: 0): up to 60 used (10 pages x 6),
	 * stored with a stride of 64 (saved by index, so a T piece's slots 0..191 are where they always were).
	 */
	public static final int FILTER_ARMS = 6;
	private static final int PER_ARM = dev.sortingpipes.menu.FilterLayout.PER_ARM;
	private static final int PER_PAGE = dev.sortingpipes.menu.FilterLayout.PER_PAGE;
	private final ItemStack[] filters = new ItemStack[FILTER_ARMS * PER_ARM];
	{
		java.util.Arrays.fill(filters, ItemStack.EMPTY);
	}

	private record FilterEntry(int slot, ItemStack stack) {
		static final Codec<FilterEntry> CODEC = RecordCodecBuilder.create(i -> i.group(
				Codec.INT.fieldOf("slot").forGetter(FilterEntry::slot),
				ItemStack.CODEC.fieldOf("item").forGetter(FilterEntry::stack)
		).apply(i, FilterEntry::new));
	}

	/** Does arm {@code arm} have a filter? Read from {@link #filterMask}: this is asked for every item (0.10.14). */
	public boolean hasFilter(int arm) {
		return ((filterMask >> arm) & 1) == 1;
	}

	/** Is arm {@code arm}'s filter in Block mode (everything except the listed items)? */
	public boolean isBlock(int arm) {
		return ((blockMask >> arm) & 1) == 1;
	}

	/** Switch arm {@code arm}'s filter between Allow and Block (saved; the arm's look follows). */
	public void setBlock(int arm, boolean block) {
		int mask = block ? blockMask | (1 << arm) : blockMask & ~(1 << arm);
		if (mask != blockMask) {
			blockMask = mask;
			synced();
		}
	}

	/**
	 * May this arm's filter let {@code stack} through? No filter: yes. Allow: only listed items. Block: anything but the
	 * listed items.
	 */
	public boolean passes(int arm, ItemStack stack) {
		return !hasFilter(arm) || matches(arm, stack) != isBlock(arm);
	}

	/** Does {@code stack} match this arm's filter? (By item type.) An empty filter matches nothing. */
	public boolean matches(int arm, ItemStack stack) {
		for (int i = 0; i < PER_ARM; i++) {
			ItemStack f = filters[arm * PER_ARM + i];
			if (!f.isEmpty() && ItemStack.isSameItem(f, stack)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * The visible page of each arm's filter, as a container for the filter menu: slot (arm * 6 + i) shows filter
	 * entry (arm * 64 + page * 6 + i). Writes go straight to this block entity.
	 */
	public net.minecraft.world.Container filterView(int arms, net.minecraft.world.inventory.ContainerData pages) {
		PipeNodeBlockEntity be = this;
		return new net.minecraft.world.Container() {
			private int index(int slot) {
				int arm = slot / PER_PAGE;
				return arm * PER_ARM + pages.get(arm) * PER_PAGE + slot % PER_PAGE;
			}

			@Override public int getContainerSize() { return arms * PER_PAGE; }
			@Override public boolean isEmpty() { return false; }
			@Override public ItemStack getItem(int slot) { return be.filters[index(slot)]; }
			@Override public ItemStack removeItem(int slot, int amount) { return ItemStack.EMPTY; }
			@Override public ItemStack removeItemNoUpdate(int slot) { return ItemStack.EMPTY; }
			@Override public void setChanged() { be.setChanged(); }
			@Override public boolean stillValid(Player player) { return true; }
			@Override public void clearContent() {}

			@Override
			public void setItem(int slot, ItemStack stack) {
				be.filters[index(slot)] = stack.isEmpty() ? ItemStack.EMPTY : stack.copyWithCount(1);
				be.filtersChanged();
			}
		};
	}

	/** Which arms have a filter (bit per arm), read from the filters themselves. */
	private int filterMaskNow() {
		int mask = 0;
		for (int i = 0; i < FILTER_ARMS; i++) {
			for (int k = 0; k < PER_ARM; k++) {
				if (!filters[i * PER_ARM + k].isEmpty()) {
					mask |= 1 << i;
					break;
				}
			}
		}
		return mask;
	}

	/** Once after loading: make the marks match the filters (see {@link #maskChecked}). */
	void checkMask() {
		maskChecked = true;
		int mask = filterMaskNow();
		if (mask != filterMask) {
			filterMask = mask;
			synced();
		}
	}

	/** Save, and refresh the blue filter marks (part of the render data) if they changed. */
	private void filtersChanged() {
		int mask = filterMaskNow();
		if (mask != filterMask) {
			filterMask = mask;
			synced();
		} else {
			setChanged();
		}
	}

	/** A T piece the player has turned with the wrench: it keeps that orientation (no auto-orienting). */
	private boolean wrenched;

	public boolean isWrenched() {
		return wrenched;
	}

	public void setWrenched(boolean w) {
		wrenched = w;
		setChanged();
	}

	/** After a junction piece is rotated: arm slot i's filters move to slot map[i]. */
	public void permuteArms(int[] map) {
		ItemStack[] old = filters.clone();
		int oldBlock = blockMask;
		blockMask = 0;
		for (int i = 0; i < map.length; i++) {
			System.arraycopy(old, i * PER_ARM, filters, map[i] * PER_ARM, PER_ARM);
			blockMask |= ((oldBlock >> i) & 1) << map[i];
		}
		roundRobin = 0;
		filterMask = filterMaskNow();
		synced(); // the blue / purple marks move with the arms
	}

	/** Upgrade slot: a real item (redstone dust = redstone control). Dropped when the section is broken. */
	private ItemStack upgrade = ItemStack.EMPTY;

	public boolean hasRedstoneControl() {
		return upgrade.is(net.minecraft.world.item.Items.REDSTONE);
	}

	/** Switchable extractor's switch (true for every other piece). Saved; drawn as the lever's position. */
	private boolean switchedOn = true;

	public boolean isSwitchedOn() {
		return switchedOn;
	}

	/** Flip the switch: saved, sent to clients (the lever moves), and the grey closed status shown or cleared now. */
	public void setSwitchedOn(boolean on) {
		switchedOn = on;
		synced();
		if (level != null && !level.isClientSide()) {
			boolean closed = isClosed(level, worldPosition);
			if (closed != (status == PipeStatus.CLOSED)) {
				status = closed ? PipeStatus.CLOSED : PipeStatus.OK; // the next step works out ok / jammed
				synced();
			}
		}
	}

	/** Closed (items wait, an extractor doesn't pull): switched off, or redstone-controlled and not powered. */
	public boolean isClosed(Level level, BlockPos pos) {
		return !switchedOn || (hasRedstoneControl() && !level.hasNeighborSignal(pos));
	}

	/**
	 * What's travelling through this section, as a 4-slot container for the menu (oldest first). Players can take items
	 * out (to clear a jam) but not put them in: the pipe decides what enters, so filters and capacity always hold.
	 */
	public net.minecraft.world.Container contentsView() {
		PipeNodeBlockEntity be = this;
		return new net.minecraft.world.Container() {
			@Override public int getContainerSize() { return CAPACITY; }
			@Override public boolean isEmpty() { return be.entries.isEmpty(); }
			@Override public ItemStack getItem(int slot) { return be.getItem(slot); }
			@Override public int getMaxStackSize() { return 1; }
			@Override public ItemStack removeItem(int slot, int amount) { return be.removeItemNoUpdate(slot); }
			@Override public ItemStack removeItemNoUpdate(int slot) { return be.removeItemNoUpdate(slot); }
			@Override public void setItem(int slot, ItemStack stack) {
				if (stack.isEmpty()) {
					be.removeItemNoUpdate(slot); // only ever emptied from the menu, never filled
				}
			}
			@Override public void setChanged() { be.setChanged(); }
			@Override public boolean stillValid(Player player) { return true; }
			@Override public void clearContent() {}
		};
	}

	/** The upgrade slot as a one-slot container for the menu (real item, max 1). */
	public net.minecraft.world.Container upgradeView() {
		PipeNodeBlockEntity be = this;
		return new net.minecraft.world.Container() {
			@Override public int getContainerSize() { return 1; }
			@Override public boolean isEmpty() { return be.upgrade.isEmpty(); }
			@Override public ItemStack getItem(int slot) { return be.upgrade; }
			@Override public int getMaxStackSize() { return 1; }
			@Override public ItemStack removeItem(int slot, int amount) { return removeItemNoUpdate(slot); }
			@Override public ItemStack removeItemNoUpdate(int slot) {
				ItemStack old = be.upgrade;
				be.upgrade = ItemStack.EMPTY;
				be.setChanged();
				return old;
			}
			@Override public void setItem(int slot, ItemStack stack) { be.upgrade = stack; be.setChanged(); }
			@Override public void setChanged() { be.setChanged(); }
			@Override public boolean stillValid(Player player) { return true; }
			@Override public void clearContent() { be.upgrade = ItemStack.EMPTY; be.setChanged(); }
		};
	}

	/** Oldest first. */
	private final List<Entry> entries = new ArrayList<>();
	private long nextSeq;
	private int stepTimer;
	/** Round-robin position over a junction's OUT arms. */
	private int roundRobin;
	/**
	 * Junctions share their slots between the IN arms that are busy, so one inlet can't keep the piece full and starve
	 * the others (round robin by item): with N active inlets each may have CAPACITY / N items inside at once.
	 * {@code from}: the inlet (direction index) each item came in by, keyed by its seq. {@code active}: inlets that
	 * offered items during the last step ({@code offered}: during this one). Not saved: it settles within a step.
	 */
	private final java.util.Map<Long, Integer> from = new java.util.HashMap<>();
	private int active;
	private int offered;
	/**
	 * Asleep: this piece can't do anything until a neighbour changes, so its steps are skipped (see {@link PipeSleep}).
	 * Not saved: a loaded piece starts awake and goes back to sleep after one step if nothing changed.
	 */
	private boolean asleep;
	private int sleptTicks;
	/** Asleep at the front of a jam: keep puffing smoke, as when awake. */
	private boolean smokeFront;

	public PipeNodeBlockEntity(BlockPos pos, BlockState state) {
		super(ModBlockEntities.PIPE_NODE, pos, state);
	}

	/** Something this piece waits on changed (or it was changed itself): take the next step as normal. */
	public void wake() {
		asleep = false;
	}

	@Override
	public void setChanged() {
		super.setChanged();
		asleep = false; // items in or out, filters, upgrade...: look again
		if (level instanceof ServerLevel) {
			PipeSleep.check(); // that went through BlockEntity.setChanged: did the hook see it?
		}
	}

	@Override
	public void setBlockState(BlockState state) {
		super.setBlockState(state);
		asleep = false; // turned, an arm flipped, reversed: look again
	}

	public int itemCount() {
		return entries.size();
	}

	public boolean isFull() {
		return entries.size() >= capacity();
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

	/** A junction taking one item from the inlet on side {@code side}: refused once that inlet has its share inside. */
	public boolean acceptFrom(ItemStack one, Direction side) {
		int d = side.get3DDataValue();
		offered |= 1 << d;
		if (isFull()) {
			return false;
		}
		int inlets = Math.max(1, Integer.bitCount(active | (1 << d)));
		int share = Math.max(1, capacity() / inlets);
		int mine = 0;
		for (Entry e : entries) {
			Integer f = from.get(e.seq());
			if (f != null && f == d) {
				mine++;
			}
		}
		if (mine >= share) {
			return false;
		}
		from.put(nextSeq, d);
		entries.add(new Entry(one.copyWithCount(1), 0, nextSeq++));
		setChanged();
		return true;
	}

	// ---- ticking -------------------------------------------------------------------------------

	public static void serverTick(Level level, BlockPos pos, BlockState state, PipeNodeBlockEntity be) {
		be.tick((ServerLevel) level, pos, state);
	}

	private void tick(ServerLevel level, BlockPos pos, BlockState state) {
		if (!maskChecked) {
			checkMask();
		}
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
		java.util.Arrays.fill(stepFrames, null);
		if (state.getBlock() instanceof JunctionBlock) {
			active = offered;
			offered = 0;
			if (!from.isEmpty()) {
				java.util.Set<Long> inside = new java.util.HashSet<>();
				for (Entry e : entries) {
					inside.add(e.seq());
				}
				from.keySet().retainAll(inside); // forget items that have left
			}
		}

		if (isClosed(level, pos)) {
			stuckSteps = 0;
			setStatus(PipeStatus.CLOSED); // switched off / redstone says closed: hold everything
			return;
		}
		if (asleep) {
			sleptTicks += STEP_TICKS;
			if (sleptTicks < PipeSleep.maxSleepTicks()) {
				if (smokeFront && level.hasNearbyAlivePlayer(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 32)) {
					smoke(level, pos, state.getValue(PipeBlock.OUT)); // only worth sending to someone close enough to see it
				}
				return;
			}
			asleep = false;
		}
		if (!entries.isEmpty() && waitingForFrames(level, pos, state)) {
			return; // hold everything this step; not asleep, as nothing tells us when they have loaded
		}
		if (state.getBlock() instanceof ExtractorBlock && !PipeBlock.hasConflict(level, pos, state)) {
			fillFromSource(level, pos, state);
		}
		observeCrafters(level, pos, state);
		boolean blocked = false;
		int moved = 0;
		while (!entries.isEmpty() && moved < throughput()) {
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
		boolean pulled = false;
		if (state.getBlock() instanceof ExtractorBlock) {
			int before = entries.size();
			pullFromSource(level, pos, state); // pulled items wait one step before moving on
			pulled = entries.size() > before;
		}
		updateJam(level, pos, state, blocked && isFull());
		// Nothing to do until something changes: stuck behind a full / jammed neighbour, or an extractor with an empty source.
		boolean idle = state.getBlock() instanceof ExtractorBlock ? moved == 0 && !pulled && (blocked || entries.isEmpty()) : blocked;
		if (idle && jamSettled(blocked && isFull())) {
			sleep(level, pos, state);
		}
	}

	/** Go to sleep, watching the block entities whose change could let this piece move again (see {@link PipeSleep}). */
	private void sleep(ServerLevel level, BlockPos pos, BlockState state) {
		List<Direction> sides = new ArrayList<>(6);
		if (state.getBlock() instanceof PipeBlock) {
			sides.add(state.getValue(PipeBlock.OUT));
			if (state.getBlock() instanceof ExtractorBlock) {
				sides.add(state.getValue(PipeBlock.IN));
			}
		} else if (state.getBlock() instanceof JunctionBlock) {
			ArmShape shape = JunctionBlock.shapeOf(state);
			for (int i = 0; i < shape.armCount(); i++) {
				if (JunctionBlock.flow(state, i) == Flow.OUT) {
					sides.add(shape.slot(i));
				}
			}
		}
		for (Direction d : sides) {
			BlockPos t = pos.relative(d);
			if (!PipeSleep.hooked() || level.getBlockEntity(t) == null) {
				continue; // no hook: the timer wakes us. Not a block entity: a block change there wakes us via updateShape
			}
			PipeSleep.watch(level, t, pos);
			BlockState ts = level.getBlockState(t);
			if (ts.getBlock() instanceof net.minecraft.world.level.block.ChestBlock
					&& ts.getValue(net.minecraft.world.level.block.ChestBlock.TYPE) != net.minecraft.world.level.block.state.properties.ChestType.SINGLE) {
				PipeSleep.watch(level, t.relative(net.minecraft.world.level.block.ChestBlock.getConnectedDirection(ts)), pos);
			}
		}
		asleep = true;
		sleptTicks = -level.getRandom().nextInt(PipeSleep.maxSleepTicks() / 2); // spread the backstop looks out over time
	}

	/** A crafter this piece feeds: note its pattern whenever its grid is complete (so hand-filling it once is enough). */
	private static void observeCrafters(ServerLevel level, BlockPos pos, BlockState state) {
		for (Direction d : Direction.values()) {
			boolean feeds = state.getBlock() instanceof PipeBlock ? state.getValue(PipeBlock.OUT) == d
					: state.getBlock() instanceof JunctionBlock && JunctionBlock.armFlow(state, d) == Flow.OUT;
			if (feeds && level.getBlockEntity(pos.relative(d)) instanceof net.minecraft.world.level.block.entity.CrafterBlockEntity c) {
				dev.sortingpipes.block.CrafterPatterns.record(c);
			}
		}
	}

	/** Extractor: take up to THROUGHPUT items (as space allows) from the container its funnel (IN end) faces. */
	private void pullFromSource(ServerLevel level, BlockPos pos, BlockState state) {
		if (PipeBlock.hasConflict(level, pos, state)) {
			return;
		}
		Direction in = state.getValue(PipeBlock.IN);
		if (level.getBlockEntity(pos.relative(in)) instanceof net.minecraft.world.level.block.entity.CrafterBlockEntity) {
			return; // a crafter only takes ingredients; its result comes out of its front face (into a pipe's IN end)
		}
		Storage<ItemVariant> source = ItemStorage.SIDED.find(level, pos.relative(in), in.getOpposite());
		if (source == null) {
			return;
		}
		boolean filtered = hasFilter(0);
		// Inline (fed from upstream): only fill up to half, so items passing through always have room.
		int limit = ExtractorBlock.feedSide(level, pos, state) == null ? capacity() : (capacity() + 1) / 2;
		int want = Math.min(throughput(), limit - entries.size());
		if (want <= 0) {
			return;
		}
		// One pass over the source, first slot first, until there are enough (0.10.14; before, one search per item).
		List<ItemStack> taken = new ArrayList<>(want);
		try (Transaction tx = Transaction.openOuter()) {
			for (StorageView<ItemVariant> view : source.nonEmptyViews()) {
				ItemVariant variant = view.getResource();
				if (filtered && !passes(0, variant.toStack(1))) {
					continue; // filter set: Allow pulls only listed items, Block everything else
				}
				for (long n = view.extract(variant, want - taken.size(), tx); n > 0; n--) {
					taken.add(variant.toStack(1));
				}
				if (taken.size() >= want) {
					break;
				}
			}
			tx.commit();
		}
		if (!taken.isEmpty()) {
			for (ItemStack one : taken) {
				entries.add(new Entry(one, 0, nextSeq++)); // want never exceeds the free places
			}
			setChanged();
		}
	}

	/**
	 * Extractor on a cauldron or hive: the oldest item here that can be filled from it is (once per step, when the
	 * source is ready): empty bucket from a full cauldron, glass bottle from a water cauldron or a full hive, shears on
	 * a full hive (3 honeycomb; the shears pass on). Like a dispenser, harvesting a hive doesn't anger the bees.
	 */
	private void fillFromSource(ServerLevel level, BlockPos pos, BlockState state) {
		BlockPos src = pos.relative(state.getValue(PipeBlock.IN));
		BlockState bs = level.getBlockState(src);
		if (!dev.sortingpipes.block.PipeConnections.isFillSource(level, src)) {
			return;
		}
		for (int i = 0; i < entries.size(); i++) {
			Entry e = entries.get(i);
			List<ItemStack> out = fill(level, src, bs, e.stack());
			if (out != null) {
				entries.remove(i);
				for (int k = 0; k < out.size(); k++) {
					entries.add(i + k, new Entry(out.get(k), e.age(), k == 0 ? e.seq() : nextSeq++));
				}
				setChanged();
				return;
			}
		}
	}

	/**
	 * A pipe or T arm pushing into a cauldron or hive, like a dispenser: if the item can be filled there now, the
	 * result (honey bottle, filled bucket, shears + honeycomb...) goes into the extractor whose funnel is on that
	 * block. Refused (the item waits, or a T tries its next exit) when the block isn't ready or no extractor has room.
	 */
	private static boolean deliverToFillSource(ServerLevel level, BlockPos src, BlockState bs, ItemStack stack) {
		for (Direction d : Direction.values()) {
			BlockPos epos = src.relative(d);
			BlockState es = level.getBlockState(epos);
			if (es.getBlock() instanceof ExtractorBlock && es.getValue(PipeBlock.IN) == d.getOpposite()
					&& level.getBlockEntity(epos) instanceof PipeNodeBlockEntity ex && !ex.isFull()) {
				List<ItemStack> out = fill(level, src, bs, stack);
				if (out == null) {
					return false;
				}
				for (ItemStack o : out) {
					ex.entries.add(new Entry(o.copyWithCount(1), 0, ex.nextSeq++)); // may briefly exceed capacity (shears)
				}
				ex.setChanged();
				return true;
			}
		}
		return false;
	}

	/** What {@code stack} becomes when filled from the block at {@code src} (null: it can't be). Updates the block. */
	private static List<ItemStack> fill(ServerLevel level, BlockPos src, BlockState bs, ItemStack stack) {
		boolean fullLayered = bs.hasProperty(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL)
				&& bs.getValue(net.minecraft.world.level.block.LayeredCauldronBlock.LEVEL) == net.minecraft.world.level.block.LayeredCauldronBlock.MAX_FILL_LEVEL;
		boolean fullHive = bs.getBlock() instanceof net.minecraft.world.level.block.BeehiveBlock
				&& bs.getValue(net.minecraft.world.level.block.BeehiveBlock.HONEY_LEVEL) >= net.minecraft.world.level.block.BeehiveBlock.MAX_HONEY_LEVELS;
		if (stack.is(net.minecraft.world.item.Items.BUCKET)) {
			ItemStack filled = null;
			net.minecraft.sounds.SoundEvent sound = null;
			if (bs.is(net.minecraft.world.level.block.Blocks.WATER_CAULDRON) && fullLayered) {
				filled = new ItemStack(net.minecraft.world.item.Items.WATER_BUCKET);
				sound = net.minecraft.sounds.SoundEvents.BUCKET_FILL;
			} else if (bs.is(net.minecraft.world.level.block.Blocks.LAVA_CAULDRON)) {
				filled = new ItemStack(net.minecraft.world.item.Items.LAVA_BUCKET);
				sound = net.minecraft.sounds.SoundEvents.BUCKET_FILL_LAVA;
			} else if (bs.is(net.minecraft.world.level.block.Blocks.POWDER_SNOW_CAULDRON) && fullLayered) {
				filled = new ItemStack(net.minecraft.world.item.Items.POWDER_SNOW_BUCKET);
				sound = net.minecraft.sounds.SoundEvents.BUCKET_FILL_POWDER_SNOW;
			}
			if (filled != null) {
				level.setBlock(src, net.minecraft.world.level.block.Blocks.CAULDRON.defaultBlockState(), Block.UPDATE_ALL);
				level.playSound(null, src, sound, net.minecraft.sounds.SoundSource.BLOCKS, 0.8f, 1f);
				return List.of(filled);
			}
		} else if (stack.is(net.minecraft.world.item.Items.GLASS_BOTTLE)) {
			if (bs.is(net.minecraft.world.level.block.Blocks.WATER_CAULDRON)) {
				net.minecraft.world.level.block.LayeredCauldronBlock.lowerFillLevel(bs, level, src);
				level.playSound(null, src, net.minecraft.sounds.SoundEvents.BOTTLE_FILL, net.minecraft.sounds.SoundSource.BLOCKS, 0.8f, 1f);
				return List.of(net.minecraft.world.item.alchemy.PotionContents.createItemStack(
						net.minecraft.world.item.Items.POTION, net.minecraft.world.item.alchemy.Potions.WATER));
			}
			if (fullHive) {
				harvest(level, src, bs);
				level.playSound(null, src, net.minecraft.sounds.SoundEvents.BOTTLE_FILL, net.minecraft.sounds.SoundSource.BLOCKS, 0.8f, 1f);
				return List.of(new ItemStack(net.minecraft.world.item.Items.HONEY_BOTTLE));
			}
		} else if (stack.is(net.minecraft.world.item.Items.SHEARS) && fullHive) {
			harvest(level, src, bs);
			level.playSound(null, src, net.minecraft.sounds.SoundEvents.BEEHIVE_SHEAR, net.minecraft.sounds.SoundSource.BLOCKS, 0.8f, 1f);
			ItemStack shears = stack.copy();
			shears.hurtAndBreak(1, level, null, item -> {});
			List<ItemStack> out = new ArrayList<>();
			if (!shears.isEmpty()) {
				out.add(shears);
			}
			for (int k = 0; k < 3; k++) {
				out.add(new ItemStack(net.minecraft.world.item.Items.HONEYCOMB));
			}
			return out;
		}
		return null;
	}

	private static void harvest(ServerLevel level, BlockPos src, BlockState bs) {
		((net.minecraft.world.level.block.BeehiveBlock) bs.getBlock()).releaseBeesAndResetHoneyLevel(level, bs, src, null,
				net.minecraft.world.level.block.entity.BeehiveBlockEntity.BeeReleaseStatus.BEE_RELEASED);
	}

	/** Set ok / jammed / closed; clients are only told when it actually changes. */
	void setStatus(PipeStatus wanted) {
		if (wanted != status) {
			status = wanted;
			synced();
		}
	}

	/** Full and stuck for this many steps in a row counts as jammed. One step is normal: the next piece moves first. */
	static final int JAM_STEPS = 2;
	/** Amber goes once a piece hasn't been jammed for this many steps, so a slow line doesn't flicker. */
	static final int AMBER_HOLD_STEPS = 5;
	/** Steps in a row this piece has been full and stuck; steps of amber left. Not saved. */
	private int stuckSteps;
	private int amberSteps;

	/**
	 * The colour after a step ({@code stuck}: full, and nothing could move). Every change is sent to players and redraws
	 * their view of the area, and full lines used to change on nearly every step (0.10.14).
	 */
	PipeStatus jamStatus(boolean stuck) {
		stuckSteps = stuck ? Math.min(JAM_STEPS, stuckSteps + 1) : 0;
		if (stuckSteps >= JAM_STEPS) {
			amberSteps = AMBER_HOLD_STEPS;
			return PipeStatus.JAMMED;
		}
		return status == PipeStatus.JAMMED && --amberSteps > 0 ? PipeStatus.JAMMED : PipeStatus.OK;
	}

	/** Is the colour final for as long as nothing changes? If not, the piece mustn't sleep yet. */
	boolean jamSettled(boolean stuck) {
		return stuck ? stuckSteps >= JAM_STEPS : status != PipeStatus.JAMMED;
	}

	/** Show amber when jammed; smoke at the front of a jam (the next piece isn't jammed). */
	private void updateJam(ServerLevel level, BlockPos pos, BlockState state, boolean stuck) {
		setStatus(jamStatus(stuck));
		boolean jammed = stuckSteps >= JAM_STEPS;
		smokeFront = false;
		if (jammed && state.getBlock() instanceof PipeBlock) {
			Direction out = state.getValue(PipeBlock.OUT);
			boolean nextJammed = level.getBlockEntity(pos.relative(out)) instanceof PipeNodeBlockEntity nb
					&& nb.runStatus() == PipeStatus.JAMMED;
			if (!nextJammed) {
				smokeFront = true;
				smoke(level, pos, out);
			}
		}
	}

	private static void smoke(ServerLevel level, BlockPos pos, Direction out) {
		double x = pos.getX() + 0.5 + out.getStepX() * 0.45;
		double y = pos.getY() + 0.5 + out.getStepY() * 0.45;
		double z = pos.getZ() + 0.5 + out.getStepZ() * 0.45;
		level.sendParticles(ParticleTypes.SMOKE, x, y, z, 2, 0.05, 0.05, 0.05, 0.01);
	}

	// ---- routing -------------------------------------------------------------------------------

	/** Try to send one item out of this piece: a pipe through its OUT end, a T through its OUT arms in turn. */
	private boolean pushOut(ServerLevel level, BlockPos pos, BlockState state, ItemStack stack) {
		if (state.getBlock() instanceof PipeBlock) {
			if (PipeBlock.hasConflict(level, pos, state)) {
				return false; // items stop at a conflict
			}
			// An extractor with a filter set ignores item frames on the container ahead (they're only a label then).
			boolean useFrames = !(state.getBlock() instanceof ExtractorBlock && hasFilter(0));
			return deliver(level, pos, state.getValue(PipeBlock.OUT), stack, useFrames);
		}
		if (state.getBlock() instanceof JunctionBlock) {
			ArmShape shape = JunctionBlock.shapeOf(state);
			int arms = shape.armCount();
			// An arm's own filter decides when it has one; item frames on the container ahead only count for an arm
			// without a filter (0.10.11; with a filter they're just a label).
			// 1) OUT arms with an Allow filter that lists this item, and unfiltered arms into a container whose item
			// frames show it; 2) unfiltered OUT arms into unframed containers, and Block arms that don't list it
			// (overflow). An Allow arm that doesn't list it, a Block arm that does, or a framed container (unfiltered
			// arm) that doesn't show it, never gets it. Within each group: round-robin in arm order (the 1..N pips),
			// skipping arms that are full.
			for (boolean filteredPass : new boolean[]{true, false}) {
				for (int k = 0; k < arms; k++) {
					int slot = (roundRobin + k) % arms;
					if (JunctionBlock.flow(state, slot) != Flow.OUT) {
						continue;
					}
					boolean filtered = hasFilter(slot);
					boolean framed = !filtered && !framesOn(level, pos, shape.slot(slot)).isEmpty();
					if (eligible(slot, stack, framed, filteredPass) && deliver(level, pos, shape.slot(slot), stack, !filtered)) {
						roundRobin = slot + 1;
						return true;
					}
				}
			}
		}
		return false;
	}

	/**
	 * May {@code stack} try OUT arm {@code slot} in this pass ({@code filteredPass}: the first)? {@code framed}: the
	 * arm has no filter and the container ahead shows items in frames.
	 */
	boolean eligible(int slot, ItemStack stack, boolean framed, boolean filteredPass) {
		boolean allowArm = hasFilter(slot) && !isBlock(slot);
		return filteredPass ? (allowArm && matches(slot, stack)) || framed
				: !allowArm && !framed && passes(slot, stack);
	}

	/**
	 * Hand one item to whatever is on side {@code dir}: a pipe/T flowing in, a container, or spill if open.
	 * {@code useFrames}: a container's item frames limit what it takes (false when this exit has its own filter).
	 */
	private boolean deliver(ServerLevel level, BlockPos pos, Direction dir, ItemStack stack, boolean useFrames) {
		BlockPos npos = pos.relative(dir);
		BlockState n = level.getBlockState(npos);
		Direction back = dir.getOpposite();
		if (n.getBlock() instanceof ExtractorBlock && ExtractorBlock.acceptsFeed(level, npos, n, back)) {
			return level.getBlockEntity(npos) instanceof PipeNodeBlockEntity be && be.accept(stack); // inline feed
		}
		if (n.getBlock() instanceof PipeBlock) {
			return n.getValue(PipeBlock.IN) == back && level.getBlockEntity(npos) instanceof PipeNodeBlockEntity be && be.accept(stack);
		}
		if (n.getBlock() instanceof JunctionBlock) {
			return JunctionBlock.armFlow(n, back) == Flow.IN && level.getBlockEntity(npos) instanceof PipeNodeBlockEntity be && be.acceptFrom(stack, back);
		}
		if (dev.sortingpipes.block.PipeConnections.isFillSource(level, npos)) {
			return deliverToFillSource(level, npos, n, stack);
		}
		if (level.getBlockEntity(npos) instanceof net.minecraft.world.level.block.entity.CrafterBlockEntity crafter) {
			Boolean taken = dev.sortingpipes.block.CrafterPatterns.insert(crafter, stack);
			if (taken != null) {
				return taken; // patterned crafter: only into a slot that expects this item
			}
		}
		Storage<ItemVariant> storage = ItemStorage.SIDED.find(level, npos, back);
		if (storage != null) {
			if (useFrames && !frameAllows(framesOn(level, pos, dir), stack)) {
				return false; // item frames on the container (and no filter on this exit): it only takes what they show
			}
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

	/**
	 * This step's answers from {@link #frameFilter} per side (null: not looked yet). Finding frames searches the world,
	 * and every item of a step gets the same answer, so each side is searched at most once per step (0.10.14).
	 */
	@SuppressWarnings("unchecked")
	private final List<ItemStack>[] stepFrames = new List[6];

	private List<ItemStack> framesOn(ServerLevel level, BlockPos pos, Direction dir) {
		int d = dir.get3DDataValue();
		if (stepFrames[d] == null) {
			stepFrames[d] = frameFilter(level, pos.relative(dir));
		}
		return stepFrames[d];
	}

	/**
	 * Items shown in item frames hung on the container at {@code cpos} (on any face, and on either half of a double
	 * chest). Empty frames don't count; no frames with items means no frame filter. Pipes and pieces never have one.
	 */
	static List<ItemStack> frameFilter(ServerLevel level, BlockPos cpos) {
		BlockEntity be = level.getBlockEntity(cpos);
		if (be == null || be instanceof PipeNodeBlockEntity) {
			return List.of();
		}
		List<ItemStack> shown = new ArrayList<>();
		for (BlockPos b : containerBlocks(level, cpos)) {
			for (net.minecraft.world.entity.decoration.ItemFrame f : level.getEntitiesOfClass(net.minecraft.world.entity.decoration.ItemFrame.class,
					new net.minecraft.world.phys.AABB(b).inflate(0.5),
					f -> f.getPos().relative(f.getDirection().getOpposite()).equals(b))) {
				if (!f.getItem().isEmpty()) {
					shown.add(f.getItem());
				}
			}
		}
		return shown;
	}

	/**
	 * Does an exit that goes by item frames lead to a container whose frames may not have loaded yet? Entities load
	 * after blocks, and the game only waits for those of the chunk a block entity is in, so over a chunk border a framed
	 * container can look unframed for a moment and would take anything (0.10.13).
	 */
	private boolean waitingForFrames(ServerLevel level, BlockPos pos, BlockState state) {
		if (state.getBlock() instanceof PipeBlock) {
			return !(state.getBlock() instanceof ExtractorBlock && hasFilter(0))
					&& framesPending(level, pos, pos.relative(state.getValue(PipeBlock.OUT)));
		}
		if (state.getBlock() instanceof JunctionBlock) {
			ArmShape shape = JunctionBlock.shapeOf(state);
			for (int i = 0; i < shape.armCount(); i++) {
				if (JunctionBlock.flow(state, i) == Flow.OUT && framesPending(level, pos, pos.relative(shape.slot(i))) && !hasFilter(i)) {
					return true;
				}
			}
		}
		return false;
	}

	/** Is there a container at {@code cpos}, any half of it in another chunk whose entities haven't loaded? */
	private static boolean framesPending(ServerLevel level, BlockPos pos, BlockPos cpos) {
		int inX = pos.getX() & 15;
		int inZ = pos.getZ() & 15;
		if (inX > 1 && inX < 14 && inZ > 1 && inZ < 14) {
			return false; // the container, and a double chest's other half, are in our own chunk
		}
		BlockEntity be = level.getBlockEntity(cpos);
		if (be == null || be instanceof PipeNodeBlockEntity) {
			return false;
		}
		for (BlockPos b : containerBlocks(level, cpos)) {
			if (!level.areEntitiesLoaded(ChunkPos.pack(b))) {
				return true;
			}
		}
		return false;
	}

	/** The block at {@code cpos}, and the other half if it's a double chest. */
	private static List<BlockPos> containerBlocks(ServerLevel level, BlockPos cpos) {
		BlockState bs = level.getBlockState(cpos);
		if (bs.getBlock() instanceof net.minecraft.world.level.block.ChestBlock
				&& bs.getValue(net.minecraft.world.level.block.ChestBlock.TYPE) != net.minecraft.world.level.block.state.properties.ChestType.SINGLE) {
			return List.of(cpos, cpos.relative(net.minecraft.world.level.block.ChestBlock.getConnectedDirection(bs)));
		}
		return List.of(cpos);
	}

	/** May {@code stack} go into a container with these frame items? (No frames: anything.) */
	static boolean frameAllows(List<ItemStack> frames, ItemStack stack) {
		if (frames.isEmpty()) {
			return true;
		}
		for (ItemStack f : frames) {
			if (ItemStack.isSameItem(f, stack)) {
				return true;
			}
		}
		return false;
	}

	// ---- saving --------------------------------------------------------------------------------

	@Override
	protected void saveAdditional(ValueOutput out) {
		super.saveAdditional(out);
		var list = out.list("items", Entry.CODEC);
		entries.forEach(list::add);
		out.putLong("next_seq", nextSeq);
		out.putInt("round_robin", roundRobin);
		if (wrenched) {
			out.putInt("wrenched", 1);
		}
		if (!upgrade.isEmpty()) {
			out.store("upgrade", ItemStack.CODEC, upgrade);
		}
		out.putInt("stage", stage);
		out.putString("status", status.getSerializedName());
		if (waxed) {
			out.putInt("waxed", 1);
		}
		if (!switchedOn) {
			out.putInt("switched_off", 1);
		}
		if (blockMask != 0) {
			out.putInt("filter_block", blockMask);
		}
		out.putInt("filter_layout", 2);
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
		wrenched = in.getIntOr("wrenched", 0) == 1;
		upgrade = in.read("upgrade", ItemStack.CODEC).orElse(ItemStack.EMPTY);
		Object before = getRenderData();
		stage = Math.max(0, Math.min(3, in.getIntOr("stage", 0)));
		waxed = in.getIntOr("waxed", 0) == 1;
		switchedOn = in.getIntOr("switched_off", 0) == 0;
		status = PipeStatus.byName(in.getStringOr("status", "ok"));
		java.util.Arrays.fill(filters, ItemStack.EMPTY);
		boolean oldLayout = in.getIntOr("filter_layout", 1) < 2; // 0.6.0 stored 3 rows of 9
		for (FilterEntry e : in.listOrEmpty("filters", FilterEntry.CODEC)) {
			int slot = oldLayout ? (e.slot() / 9) * PER_ARM + e.slot() % 9 : e.slot();
			if (slot >= 0 && slot < filters.length) {
				filters[slot] = e.stack();
			}
		}
		blockMask = in.getIntOr("filter_block", 0);
		filterMask = in.getIntOr("filter_mask", -1);
		if (filterMask < 0) { // full save: work it out from the filters
			filterMask = filterMaskNow();
		}
		maskChecked = false;
		stuckSteps = 0;
		amberSteps = AMBER_HOLD_STEPS; // a piece saved while jammed stays amber until it has had time to look again
		if (level != null && level.isClientSide() && !before.equals(getRenderData())) {
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_IMMEDIATE); // redraw now
		}
	}

	@Override
	public void preRemoveSideEffects(BlockPos pos, BlockState state) {
		if (level != null) {
			Containers.dropContents(level, pos, this); // breaking a pipe drops what was inside
			if (!upgrade.isEmpty()) {
				Containers.dropItemStack(level, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, upgrade);
				upgrade = ItemStack.EMPTY;
			}
		}
		super.preRemoveSideEffects(pos, state);
	}

	// ---- container view (lets hoppers/droppers feed us through an IN side) ----------------------

	private boolean isInSide(Direction side) {
		BlockState s = getBlockState();
		if (s.getBlock() instanceof ExtractorBlock) {
			return s.getValue(PipeBlock.IN) == side || (level != null && ExtractorBlock.acceptsFeed(level, worldPosition, s, side));
		}
		if (s.getBlock() instanceof PipeBlock) {
			return s.getValue(PipeBlock.IN) == side;
		}
		return s.getBlock() instanceof JunctionBlock && JunctionBlock.armFlow(s, side) == Flow.IN;
	}

	/**
	 * The game tick in which a crafter facing one of our IN sides started handing us a craft while we had room
	 * (-1: none). A powered crafter pushes its result into the block in front of it one item at a time, all within one
	 * tick (HopperBlockEntity.addItem), and drops whatever doesn't fit. So that a craft (4 sticks, 3 bottles...) never
	 * splits, once it has started going in we take the rest of it too, even past {@link #CAPACITY} (like shears plus
	 * honeycomb from a hive); the extra drains at the normal pace. A piece that is already full still refuses, as
	 * before. Not saved: it only matters within that tick.
	 */
	private long craftTick = -1;

	/** Is the block on side {@code side} a crafter whose front (where its result comes out) faces us? */
	private boolean isCrafterFront(Direction side) {
		BlockState n = level.getBlockState(worldPosition.relative(side));
		return n.getBlock() instanceof net.minecraft.world.level.block.CrafterBlock
				&& n.getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.ORIENTATION).front() == side.getOpposite();
	}

	/** Room for an item coming in through {@code side}: a free place, or the rest of a craft that is going in now. */
	private boolean hasRoomFrom(Direction side) {
		if (level == null || !isCrafterFront(side)) {
			return !isFull();
		}
		long now = level.getGameTime();
		if (!isFull()) {
			craftTick = now; // a craft (or the next item of one) is coming in while we have room
			return true;
		}
		return craftTick == now;
	}

	@Override
	public int[] getSlotsForFace(Direction side) {
		if (!isInSide(side) || !hasRoomFrom(side)) {
			return new int[0];
		}
		return new int[]{entries.size()}; // the next free slot
	}

	@Override
	public boolean canPlaceItemThroughFace(int slot, ItemStack stack, Direction side) {
		return side != null && isInSide(side) && hasRoomFrom(side);
	}

	@Override
	public boolean canTakeItemThroughFace(int slot, ItemStack stack, Direction side) {
		return false; // nothing pulls items back out of a pipe
	}

	@Override
	public int getContainerSize() {
		return Math.max(CAPACITY, entries.size()); // briefly more after a craft or a hive harvest (all drop if broken)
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
		} else if (!accept(stack) && level != null && craftTick == level.getGameTime()) {
			entries.add(new Entry(stack.copyWithCount(1), 0, nextSeq++)); // the rest of a craft (see craftTick)
			setChanged();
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
