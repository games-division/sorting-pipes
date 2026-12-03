// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.menu;

import dev.sortingpipes.block.CrafterPatterns;
import dev.sortingpipes.block.Flow;
import dev.sortingpipes.block.PipeBlock;
import dev.sortingpipes.block.TPieceBlock;
import dev.sortingpipes.block.entity.PipeNodeBlockEntity;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Server side of the menu's crafter-pattern slots: for each exit that feeds a crafter, the result of the crafter's
 * remembered pattern (worked out with the recipe manager, which the client doesn't have) and the 9 pattern items, laid
 * out as {@link #STRIDE} container slots per exit (result, then ingredients). Read-only; refreshed by the menu before
 * each sync, so it follows pattern changes while the menu is open.
 */
public final class PatternView implements Container {
	/** Per exit: [0] = result, [1..9] = the pattern's 9 items (empty = locked / unused). */
	public static final int STRIDE = 10;
	/** Status per exit, synced as menu data. */
	public static final int NONE = 0, NO_PATTERN = 1, OK = 2, INVALID = 3;

	private final FilterLayout layout;
	private final PipeNodeBlockEntity be;
	private final ItemStack[] items;
	private final int[] status;
	private final Object[] lastPattern;

	public PatternView(FilterLayout layout, PipeNodeBlockEntity be) {
		this.layout = layout;
		this.be = be;
		this.items = new ItemStack[layout.patterns() * STRIDE];
		java.util.Arrays.fill(items, ItemStack.EMPTY);
		this.status = new int[layout.patterns()];
		this.lastPattern = new Object[layout.patterns()];
	}

	public int status(int p) {
		return p < status.length ? status[p] : NONE;
	}

	/** Re-read every exit's crafter (cheap: the recipe is only looked up again when the pattern changed). */
	public void refresh() {
		if (!(be.getLevel() instanceof ServerLevel level) || be.isRemoved()) {
			return;
		}
		BlockState state = level.getBlockState(be.getBlockPos());
		for (int p = 0; p < status.length; p++) {
			Direction exit = exit(p, state);
			CrafterBlockEntity crafter = exit != null
					&& level.getBlockEntity(be.getBlockPos().relative(exit)) instanceof CrafterBlockEntity c ? c : null;
			List<Item> pattern = crafter == null ? null : CrafterPatterns.pattern(crafter);
			Object key = crafter == null ? null : pattern == null ? Boolean.FALSE : pattern;
			if (java.util.Objects.equals(key, lastPattern[p])) { // the status follows from the key
				continue;
			}
			lastPattern[p] = key;
			for (int i = 0; i < STRIDE; i++) {
				items[p * STRIDE + i] = ItemStack.EMPTY;
			}
			if (crafter == null) {
				status[p] = NONE;
			} else if (pattern == null) {
				status[p] = NO_PATTERN;
			} else {
				ItemStack result = CrafterPatterns.result(level, pattern);
				items[p * STRIDE] = result;
				for (int i = 0; i < 9; i++) {
					items[p * STRIDE + 1 + i] = new ItemStack(pattern.get(i));
				}
				status[p] = result.isEmpty() ? INVALID : OK;
			}
		}
	}

	/** The exit that pattern slot p stands for, or null if it isn't an exit right now. */
	private Direction exit(int p, BlockState state) {
		if (layout.mode() == FilterLayout.T) {
			Direction d = Direction.values()[layout.dir(p)];
			return state.getBlock() instanceof TPieceBlock && TPieceBlock.armFlow(state, d) == Flow.OUT ? d : null;
		}
		return state.getBlock() instanceof PipeBlock ? state.getValue(PipeBlock.OUT) : null;
	}

	@Override public int getContainerSize() { return items.length; }
	@Override public boolean isEmpty() { return false; }
	@Override public ItemStack getItem(int slot) { return items[slot]; }
	@Override public ItemStack removeItem(int slot, int amount) { return ItemStack.EMPTY; }
	@Override public ItemStack removeItemNoUpdate(int slot) { return ItemStack.EMPTY; }
	@Override public void setItem(int slot, ItemStack stack) {}
	@Override public void setChanged() {}
	@Override public boolean stillValid(Player player) { return true; }
	@Override public void clearContent() {}
}
