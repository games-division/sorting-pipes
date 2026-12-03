// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import dev.sortingpipes.registry.ModComponents;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.block.CrafterBlock;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;

/**
 * Crafters remember their pattern, so pipes can feed recipes with more than one ingredient (an axe: planks + sticks).
 * Vanilla puts any incoming item into any empty open slot, which scrambles mixed recipes. Here: once every open slot
 * of a crafter is filled (the player fills the grid by hand once), pipes record that layout on the crafter, and from
 * then on only put each item into a slot whose recorded item matches it (evenly, like vanilla). Re-arrange the grid by
 * hand to change the recipe. Only pipe deliveries use this; hoppers behave as in vanilla.
 */
public final class CrafterPatterns {
	private CrafterPatterns() {}

	/**
	 * A pipe delivering one item into {@code crafter}: true = taken, false = no slot for it in the pattern (it waits),
	 * null = the crafter has no pattern yet (fall back to vanilla insertion).
	 */
	public static Boolean insert(CrafterBlockEntity crafter, ItemStack stack) {
		record(crafter);
		List<Item> pattern = crafter.components().get(ModComponents.CRAFTER_PATTERN);
		if (pattern == null || pattern.size() != 9) {
			return null;
		}
		int best = -1;
		for (int i = 0; i < 9; i++) {
			if (crafter.isSlotDisabled(i) || pattern.get(i) == Items.AIR || !stack.is(pattern.get(i))) {
				continue;
			}
			ItemStack cur = crafter.getItem(i);
			boolean room = cur.isEmpty() || (ItemStack.isSameItemSameComponents(cur, stack) && cur.getCount() < cur.getMaxStackSize());
			if (room && (best < 0 || cur.getCount() < crafter.getItem(best).getCount())) {
				best = i; // the emptiest matching slot, so the grid fills evenly
			}
		}
		if (best < 0) {
			return false;
		}
		ItemStack cur = crafter.getItem(best);
		if (cur.isEmpty()) {
			crafter.setItem(best, stack.copyWithCount(1));
		} else {
			cur.grow(1);
			crafter.setChanged();
		}
		return true;
	}

	/** The crafter's remembered pattern (9 items, air = locked / unused), or null if it has none yet. */
	public static List<Item> pattern(CrafterBlockEntity crafter) {
		List<Item> pattern = crafter.components().get(ModComponents.CRAFTER_PATTERN);
		return pattern != null && pattern.size() == 9 ? pattern : null;
	}

	/** What a crafter laid out as {@code pattern} makes per craft (as the crafter works it out), or empty if nothing. */
	public static ItemStack result(ServerLevel level, List<Item> pattern) {
		List<ItemStack> stacks = new ArrayList<>(9);
		for (Item item : pattern) {
			stacks.add(new ItemStack(item));
		}
		CraftingInput input = CraftingInput.of(3, 3, stacks);
		return CrafterBlock.getPotentialResults(level, input).map(r -> r.value().assemble(input)).orElse(ItemStack.EMPTY);
	}

	/** If every open slot holds something, remember that layout (open slot -> item; locked / empty -> air). */
	public static void record(CrafterBlockEntity crafter) {
		List<Item> layout = new ArrayList<>(9);
		boolean anyOpen = false;
		for (int i = 0; i < 9; i++) {
			if (crafter.isSlotDisabled(i)) {
				layout.add(Items.AIR);
				continue;
			}
			anyOpen = true;
			ItemStack cur = crafter.getItem(i);
			if (cur.isEmpty()) {
				return; // not a complete grid: keep the pattern we have
			}
			layout.add(cur.getItem());
		}
		if (anyOpen && !layout.equals(crafter.components().get(ModComponents.CRAFTER_PATTERN))) {
			crafter.setComponents(DataComponentMap.builder().addAll(crafter.components())
					.set(ModComponents.CRAFTER_PATTERN, List.copyOf(layout)).build());
			crafter.setChanged();
		}
	}
}
