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
 * Filter panel menu: one 3x2 ghost grid per arm (T piece: 3, extractor: 1), each with 10 pages.
 * Ghost slots never hold real items: clicking with an item stores a 1-item copy, clicking empty-handed clears it,
 * shift-clicking an inventory item copies it into the first free slot. IN arms are greyed out and locked.
 * Page buttons use the vanilla menu-button packet: id = arm * 2 + (0 = previous, 1 = next).
 */
public class FilterMenu extends AbstractContainerMenu {
	private final FilterLayout layout;
	private final Container grid;       // arms * 16 visible ghost slots
	private final ContainerData pages;  // current page per arm (synced to the client)
	private final PipeNodeBlockEntity be; // null on the client
	private final Container upgrade;    // the real redstone slot
	private final Container contents;   // what's in the section right now (take-only)

	/** Synced values: [0..2] = current page per arm, [3] = bit mask of arms that have any filter set. */
	private static final int DATA = 4;

	/** Client side: created from the opening data; contents arrive through normal slot syncing. */
	public static FilterMenu client(int id, Inventory inv, FilterLayout layout) {
		return new FilterMenu(id, inv, layout, null, new SimpleContainerData(DATA));
	}

	/** Server side: the "has a filter" mask is read live from the block entity. */
	public static FilterMenu server(int id, Inventory inv, FilterLayout layout, PipeNodeBlockEntity be) {
		SimpleContainerData pages = new SimpleContainerData(DATA);
		ContainerData data = new ContainerData() {
			@Override
			public int get(int i) {
				if (i < 3) {
					return pages.get(i);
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
				if (i < 3) {
					pages.set(i, v);
				}
			}

			@Override
			public int getCount() {
				return DATA;
			}
		};
		return new FilterMenu(id, inv, layout, be, data);
	}

	/** Does this arm have any filter set (on any page)? */
	public boolean hasFilter(int arm) {
		return ((pages.get(3) >> arm) & 1) == 1;
	}

	private FilterMenu(int id, Inventory inv, FilterLayout layout, PipeNodeBlockEntity be, ContainerData pages) {
		super(ModMenus.FILTER, id);
		this.layout = layout;
		this.be = be;
		this.pages = pages;
		int arms = layout.arms();
		this.grid = be == null ? new SimpleContainer(Math.max(1, arms * FilterLayout.PER_PAGE)) : be.filterView(arms, pages);
		this.upgrade = be == null ? new SimpleContainer(1) : be.upgradeView();
		this.contents = be == null ? new SimpleContainer(PipeNodeBlockEntity.CAPACITY) : be.contentsView();

		for (int arm = 0; arm < arms; arm++) {
			boolean locked = !layout.isOut(arm);
			for (int i = 0; i < FilterLayout.PER_PAGE; i++) {
				int x = layout.gridX(arm) + (i % FilterLayout.COLS) * FilterLayout.SLOT + 1;
				int y = layout.gridY(arm) + (i / FilterLayout.COLS) * FilterLayout.SLOT + 1;
				addSlot(new GhostSlot(grid, arm * FilterLayout.PER_PAGE + i, x, y, locked));
			}
		}
		addSlot(new UpgradeSlot(upgrade, layout.upgradeX() + 1, layout.upgradeY() + 1));
		for (int row = 0; row < 3; row++) {
			for (int col = 0; col < 9; col++) {
				addSlot(new Slot(inv, col + row * 9 + 9, layout.invX() + col * 18 + 1, layout.invY() + row * 18 + 1));
			}
		}
		for (int col = 0; col < 9; col++) {
			addSlot(new Slot(inv, col, layout.invX() + col * 18 + 1, layout.invY() + 58 + 1));
		}
		for (int i = 0; i < PipeNodeBlockEntity.CAPACITY; i++) { // after the inventory, so its slot ids stay put
			addSlot(new ContentSlot(contents, i, layout.contentsX() + i * 18 + 1, layout.contentsY() + 1));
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

	@Override
	public void clicked(int slotId, int button, ContainerInput input, Player player) {
		if (slotId >= 0 && slotId < ghostCount()) {
			GhostSlot slot = (GhostSlot) slots.get(slotId);
			if (!slot.locked && (input == ContainerInput.PICKUP || input == ContainerInput.QUICK_MOVE)) {
				ItemStack carried = getCarried();
				grid.setItem(slotId, carried.isEmpty() ? ItemStack.EMPTY : carried.copyWithCount(1));
			}
			broadcastChanges();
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
				moveItemStackTo(dust, upgradeIndex + 1, slots.size(), true); // back to the player's inventory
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
					if (!((GhostSlot) slots.get(i)).locked && grid.getItem(i).isEmpty()) {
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
			super(c, 0, x, y);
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
	public static class ContentSlot extends Slot {
		ContentSlot(Container c, int index, int x, int y) {
			super(c, index, x, y);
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

	/** A filter tile: shows a ghost copy; can't be picked up or placed into directly (the menu handles clicks). */
	public static class GhostSlot extends Slot {
		public final boolean locked;

		GhostSlot(Container c, int index, int x, int y, boolean locked) {
			super(c, index, x, y);
			this.locked = locked;
		}

		@Override
		public boolean mayPickup(Player player) {
			return false;
		}

		@Override
		public boolean mayPlace(ItemStack stack) {
			return false;
		}

		/** An IN arm has no filter: its tiles aren't shown or clickable (the screen draws an input arrow there). */
		@Override
		public boolean isActive() {
			return !locked;
		}
	}
}
