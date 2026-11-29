// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.menu;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/**
 * Ghost-slot filter menu on top of the vanilla chest screen (so clients without the mod can use it too).
 * Filter slots never hold real items: clicking with an item stores a 1-item copy, clicking empty-handed clears it.
 * Shift-clicking an item in your inventory copies it into the next free filter slot. Locked rows (a T piece's IN
 * arms) can't be edited. All of this happens on the server; the client just shows what the server sends.
 */
public class FilterMenu extends ChestMenu {
	private final Container filters;
	private final int filterSlots;
	private final Set<Integer> lockedRows;
	private final BlockPos pos;
	private final Block block;

	public FilterMenu(MenuType<?> type, int id, Inventory inv, Container filters, int rows, Set<Integer> lockedRows,
			BlockPos pos, Block block) {
		super(type, id, inv, filters, rows);
		this.filters = filters;
		this.filterSlots = rows * 9;
		this.lockedRows = lockedRows;
		this.pos = pos;
		this.block = block;
	}

	private boolean isLocked(int slot) {
		return lockedRows.contains(slot / 9);
	}

	@Override
	public void clicked(int slotId, int button, ContainerInput input, Player player) {
		if (slotId >= 0 && slotId < filterSlots) {
			if (!isLocked(slotId) && (input == ContainerInput.PICKUP || input == ContainerInput.QUICK_MOVE)) {
				ItemStack carried = getCarried();
				filters.setItem(slotId, carried.isEmpty() ? ItemStack.EMPTY : carried.copyWithCount(1));
			}
			broadcastFullState(); // put the client's view back in line with ours (the vanilla client predicts a pickup)
			return;
		}
		if (slotId >= filterSlots && input == ContainerInput.QUICK_MOVE) {
			ItemStack stack = slots.get(slotId).getItem();
			if (!stack.isEmpty()) {
				for (int i = 0; i < filterSlots; i++) {
					if (!isLocked(i) && filters.getItem(i).isEmpty()) {
						filters.setItem(i, stack.copyWithCount(1));
						break;
					}
				}
			}
			broadcastFullState();
			return; // the real item stays in the player's inventory
		}
		super.clicked(slotId, button, input, player);
	}

	@Override
	public ItemStack quickMoveStack(Player player, int index) {
		return ItemStack.EMPTY;
	}

	@Override
	public boolean stillValid(Player player) {
		return player.level().getBlockState(pos).getBlock() == block
				&& player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= 64.0;
	}
}
