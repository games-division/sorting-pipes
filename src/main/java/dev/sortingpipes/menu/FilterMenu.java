// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.menu;

import dev.sortingpipes.block.entity.PipeNodeBlockEntity;
import dev.sortingpipes.registry.ModMenus;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerData;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Filter panel menu: one row of 6 ghost tiles per arm (T piece: 3, 4-way: 4, star: 6, extractor: 1), each with 10 pages.
 * Every arm is shown at once, each in its own panel beside the hub (see FilterLayout).
 * Ghost slots never hold real items: clicking with an item stores a 1-item copy, clicking empty-handed clears it,
 * shift-clicking an inventory item copies it into the first free slot. IN arms are greyed out and locked.
 * Page buttons use the vanilla menu-button packet: id = arm * 2 + (0 = previous, 1 = next).
 * Slot order (unchanged for the T piece and the others): ghosts (arms x 6), upgrade, 36 inventory, 4 contents, one
 * shown pattern tile per exit, then the hidden pattern items.
 */
public class FilterMenu extends AbstractContainerMenu {
	private final FilterLayout layout;
	private final Container grid;       // arms * 16 visible ghost slots
	private final ContainerData pages;  // current page per arm (synced to the client)
	private final PipeNodeBlockEntity be; // null on the client
	private final Container upgrade;    // the real redstone slot
	private final Container contents;   // what's in the section right now (take-only)
	private final Container patterns;   // crafter pattern per exit: result + 9 items (display only)
	private final PatternView patternView; // null on the client

	/**
	 * Synced values: [0..5] = current page per arm, [6] = bit mask of arms that have any filter set,
	 * [7..12] = crafter-pattern status per exit ({@link PatternView#NONE} etc.), [13] = bit mask of arms whose filter is
	 * in Block mode.
	 */
	private static final int MASK = FilterLayout.MAX_ARMS;
	private static final int STATUS = MASK + 1;
	private static final int MODE = STATUS + FilterLayout.MAX_ARMS;
	/** [14] = how many items the section holds at its copper stage (the contents slots shown). */
	private static final int CAP = MODE + 1;
	private static final int DATA = CAP + 1;
	/** Menu button id for "switch arm i's filter between Allow and Block": TOGGLE + i (page buttons use 0..11). */
	public static final int TOGGLE = 50;

	/** Client side: created from the opening data; contents arrive through normal slot syncing. */
	public static FilterMenu client(int id, Inventory inv, FilterLayout layout) {
		return new FilterMenu(id, inv, layout, null, null, new SimpleContainerData(DATA));
	}

	/** Server side: the "has a filter" mask is read live from the block entity. */
	public static FilterMenu server(int id, Inventory inv, FilterLayout layout, PipeNodeBlockEntity be) {
		SimpleContainerData pages = new SimpleContainerData(DATA);
		PatternView view = new PatternView(layout, be);
		ContainerData data = new ContainerData() {
			@Override
			public int get(int i) {
				if (i < MASK) {
					return pages.get(i);
				}
				if (i == CAP) {
					return be.capacity();
				}
				if (i == MODE) {
					int mask = 0;
					for (int arm = 0; arm < layout.arms(); arm++) {
						mask |= be.isBlock(arm) ? 1 << arm : 0;
					}
					return mask;
				}
				if (i >= STATUS) {
					return view.status(i - STATUS);
				}
				int mask = 0;
				for (int arm = 0; arm < layout.arms(); arm++) {
					if (be.hasFilter(arm)) {
						mask |= 1 << arm;
					}
				}
				return mask;
			}

			@Override
			public void set(int i, int v) {
				if (i < MASK) {
					pages.set(i, v);
				}
			}

			@Override
			public int getCount() {
				return DATA;
			}
		};
		return new FilterMenu(id, inv, layout, be, view, data);
	}

	/** Does this arm have any filter set (on any page)? */
	public boolean hasFilter(int arm) {
		return ((pages.get(MASK) >> arm) & 1) == 1;
	}

	/** Is this arm's filter in Block mode (everything except the listed items)? */
	public boolean isBlock(int arm) {
		return ((pages.get(MODE) >> arm) & 1) == 1;
	}

	/** Crafter-pattern status of exit p: {@link PatternView#NONE} (no crafter), NO_PATTERN, OK or INVALID. */
	public int patternStatus(int p) {
		return p < layout.patterns() ? pages.get(STATUS + p) : PatternView.NONE;
	}

	/** Exit p's pattern: i = 0 the result, 1..9 the pattern's items (empty = locked / unused). */
	public ItemStack patternItem(int p, int i) {
		return patterns.getItem(p * PatternView.STRIDE + i);
	}

	private FilterMenu(int id, Inventory inv, FilterLayout layout, PipeNodeBlockEntity be, PatternView view,
			ContainerData pages) {
		super(ModMenus.FILTER, id);
		this.layout = layout;
		this.be = be;
		this.pages = pages;
		int arms = layout.arms();
		this.grid = be == null ? new SimpleContainer(Math.max(1, arms * FilterLayout.PER_PAGE)) : be.filterView(arms, pages);
		this.upgrade = be == null ? new SimpleContainer(1) : be.upgradeView();
		this.contents = be == null ? new SimpleContainer(PipeNodeBlockEntity.CAPACITY) : be.contentsView();
		this.patternView = view;
		this.patterns = view == null ? new SimpleContainer(layout.patterns() * PatternView.STRIDE) : view;
		if (view != null) {
			view.refresh();
		}

		for (int arm = 0; arm < arms; arm++) {
			boolean locked = !layout.isOut(arm);
			for (int i = 0; i < FilterLayout.PER_PAGE; i++) {
				int x = layout.gridX(arm) + (i % FilterLayout.COLS) * FilterLayout.SLOT + 1;
				int y = layout.gridY(arm) + (i / FilterLayout.COLS) * FilterLayout.SLOT + 1;
				addSlot(new GhostSlot(grid, arm * FilterLayout.PER_PAGE + i, x, y, locked, () -> !locked));
			}
		}
		addSlot(new UpgradeSlot(upgrade, layout.upgradeX() + 1, layout.upgradeY() + 1));
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 9; col++) {
				addSlot(new Slot(inv, col + row * 9 + 9, layout.invX() + col * 18 + 1, layout.invY() + row * 18 + 1, Slot.Section.INVENTORY));
			}
		}
		for (int col = 0; col < 9; col++) {
			addSlot(new Slot(inv, col, layout.invX() + col * 18 + 1, layout.invY() + 58 + 1, Slot.Section.HOTBAR));
		}
		for (int i = 0; i < PipeNodeBlockEntity.CAPACITY; i++) { // after the inventory, so its slot ids stay put
			int index = i;
			addSlot(new ContentSlot(contents, i, layout.contentsX() + 1, layout.contentsY(i) + 1,
					() -> index < capacity() || !contents.getItem(index).isEmpty()));
		}
		// Crafter pattern (0.9.5), after the contents slots so no earlier slot id moves: one shown result slot per exit,
		// then that exit's 9 pattern items in hidden slots (they only carry the items to the client for the tooltip).
		for (int p = 0; p < layout.patterns(); p++) {
			int exit = p;
			addSlot(new PatternSlot(patterns, p * PatternView.STRIDE, layout.patternX(p) + 1, layout.patternY(p) + 1,
					() -> patternStatus(exit) != PatternView.NONE));
		}
		for (int p = 0; p < layout.patterns(); p++) {
			for (int i = 1; i < PatternView.STRIDE; i++) {
				addSlot(new PatternSlot(patterns, p * PatternView.STRIDE + i, layout.patternX(p) + 1,
						layout.patternY(p) + 1, () -> false));
			}
		}
		addDataSlots(pages);
	}

	public FilterLayout layout() {
		return layout;
	}

	public int page(int arm) {
		return pages.get(arm);
	}

	private int ghostCount() {
		return layout.arms() * FilterLayout.PER_PAGE;
	}

	/** First of the contents slots (after ghosts, the upgrade slot and the 36 inventory slots). */
	public int contentsStart() {
		return ghostCount() + 1 + 36;
	}

	/** First of the crafter-pattern slots (after the contents slots); everything from here on is display only. */
	public int patternStart() {
		return contentsStart() + PipeNodeBlockEntity.CAPACITY;
	}

	/** Server: work out the crafter patterns again before each sync, so the slots follow changes while open. */
	@Override
	public void broadcastChanges() {
		if (patternView != null) {
			patternView.refresh();
		}
		super.broadcastChanges();
	}

	@Override
	public boolean canTakeItemForPickAll(ItemStack carried, Slot slot) {
		return slot.index < patternStart() && super.canTakeItemForPickAll(carried, slot);
	}

	@Override
	public void clicked(int slotId, int button, ContainerInput input, Player player) {
		if (slotId >= 0 && slotId < ghostCount()) {
			GhostSlot slot = (GhostSlot) slots.get(slotId);
			if (slot.isActive() && (input == ContainerInput.PICKUP || input == ContainerInput.QUICK_MOVE)) {
				ItemStack carried = getCarried();
				grid.setItem(slotId, carried.isEmpty() ? ItemStack.EMPTY : carried.copyWithCount(1));
			}
			broadcastChanges();
			return;
		}
		if (slotId >= patternStart()) {
			broadcastChanges(); // pattern slots: display only, nothing to take, place or swap
			return;
		}
		int upgradeIndex = ghostCount();
		if (slotId >= contentsStart() && input == ContainerInput.QUICK_MOVE) {
			Slot slot = slots.get(slotId);
			ItemStack copy = slot.getItem().copy();
			if (!copy.isEmpty() && moveItemStackTo(copy, upgradeIndex + 1, contentsStart(), true) && copy.isEmpty()) {
				slot.remove(1); // shift-click: straight into the player's inventory
			}
			broadcastChanges();
			return;
		}
		if (slotId == upgradeIndex && input == ContainerInput.QUICK_MOVE) {
			ItemStack dust = slots.get(upgradeIndex).getItem();
			if (!dust.isEmpty()) {
				moveItemStackTo(dust, upgradeIndex + 1, contentsStart(), true); // back to the player's inventory
				slots.get(upgradeIndex).setChanged();
			}
			broadcastChanges();
			return;
		}
		if (slotId > upgradeIndex && slotId < contentsStart() && input == ContainerInput.QUICK_MOVE) {
			ItemStack stack = slots.get(slotId).getItem();
			Slot up = slots.get(upgradeIndex);
			if (!stack.isEmpty() && !up.hasItem() && up.mayPlace(stack)) {
				up.set(stack.split(1)); // shift-clicking redstone dust installs it
				slots.get(slotId).setChanged();
				broadcastChanges();
				return;
			}
			if (!stack.isEmpty()) {
				for (int i = 0; i < ghostCount(); i++) {
					if (slots.get(i).isActive() && grid.getItem(i).isEmpty()) {
						grid.setItem(i, stack.copyWithCount(1));
						break;
					}
				}
			}
			broadcastChanges();
			return; // the real item stays put
		}
		super.clicked(slotId, button, input, player);
	}

	@Override
	public boolean clickMenuButton(Player player, int id) {
		if (id >= TOGGLE) {
			int toggled = id - TOGGLE;
			if (be == null || toggled >= layout.arms() || !layout.isOut(toggled)) {
				return false;
			}
			be.setBlock(toggled, !be.isBlock(toggled));
			broadcastChanges();
			return true;
		}
		int arm = id / 2;
		if (arm < 0 || arm >= layout.arms()) {
			return false;
		}
		int delta = id % 2 == 0 ? -1 : 1;
		pages.set(arm, Math.floorMod(pages.get(arm) + delta, FilterLayout.PAGES));
		broadcastChanges(); // the grid view now reads the new page, so changed slots get re-sent
		return true;
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		return ItemStack.EMPTY;
	}

	@Override
	public boolean stillValid(Player player) {
		if (be == null) {
			return true;
		}
		return !be.isRemoved() && player.distanceToSqr(layout.pos().getX() + 0.5, layout.pos().getY() + 0.5,
				layout.pos().getZ() + 0.5) <= 64.0;
	}

	/** The upgrade slot: one real redstone dust turns on redstone control (powered = open, unpowered = closed). */
	public static class UpgradeSlot extends Slot {
		UpgradeSlot(Container c, int x, int y) {
			super(c, 0, x, y, Slot.Section.CONTAINER);
		}

		@Override
		public boolean mayPlace(ItemStack stack) {
			return stack.is(net.minecraft.world.item.Items.REDSTONE);
		}

		@Override
		public int getMaxStackSize() {
			return 1;
		}
	}

	/** One item in the section: can be taken out, never put in (the pipe decides what enters). */
	/** How many items the section holds (its copper stage): the contents slots shown. 4 until the first sync. */
	public int capacity() {
		int c = pages.get(CAP);
		return c <= 0 ? PipeNodeBlockEntity.CAPACITY : c;
	}

	public static class ContentSlot extends Slot {
		private final java.util.function.BooleanSupplier shown;

		ContentSlot(Container c, int index, int x, int y, java.util.function.BooleanSupplier shown) {
			super(c, index, x, y, Slot.Section.CONTAINER);
			this.shown = shown;
		}

		/** Only the section's capacity, plus any slot still holding an item (one that aged while full drains). */
		@Override
		public boolean isActive() {
			return shown.getAsBoolean();
		}

		@Override
		public boolean mayPlace(ItemStack stack) {
			return false;
		}

		@Override
		public int getMaxStackSize() {
			return 1;
		}
	}

	/** A crafter-pattern tile: shows what the crafter on this exit makes. Never taken from or placed into. */
	public static class PatternSlot extends Slot {
		private final java.util.function.BooleanSupplier shown;

		PatternSlot(Container c, int index, int x, int y, java.util.function.BooleanSupplier shown) {
			super(c, index, x, y, Slot.Section.CONTAINER);
			this.shown = shown;
		}

		@Override
		public boolean mayPickup(Player player) {
			return false;
		}

		@Override
		public boolean mayPlace(ItemStack stack) {
			return false;
		}

		/** Only shown while this exit feeds a crafter; the 9 ingredient carriers are never shown. */
		@Override
		public boolean isActive() {
			return shown.getAsBoolean();
		}
	}

	/** A filter tile: shows a ghost copy; can't be picked up or placed into directly (the menu handles clicks). */
	public static class GhostSlot extends Slot {
		public final boolean locked;
		private final java.util.function.BooleanSupplier shown;

		GhostSlot(Container c, int index, int x, int y, boolean locked, java.util.function.BooleanSupplier shown) {
			super(c, index, x, y, Slot.Section.CONTAINER);
			this.locked = locked;
			this.shown = shown;
		}

		@Override
		public boolean mayPickup(Player player) {
			return false;
		}

		@Override
		public boolean mayPlace(ItemStack stack) {
			return false;
		}

		/**
		 * An IN arm has no filter: its tiles aren't shown or clickable (the screen draws an input arrow or note there).
		 */
		@Override
		public boolean isActive() {
			return shown.getAsBoolean();
		}
	}
}
