// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.sortingpipes.registry.ModBlocks;
import dev.sortingpipes.registry.ModItems;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** DESIGN.md §5 "Tools act as an empty hand": which held items keep their own use on a pipe piece. */
class SneakUseTest {
	@BeforeAll
	static void start() {
		TestGame.start();
	}

	@Test
	void itemsWithNothingToDoActAsAnEmptyHand() {
		assertTrue(SneakUse.isNeutral(ItemStack.EMPTY));
		for (Item item : new Item[]{Items.IRON_PICKAXE, Items.WOODEN_SHOVEL, Items.DIAMOND_SWORD, Items.STONE_HOE,
				Items.SHEARS, Items.STICK, Items.BREAD}) {
			assertTrue(SneakUse.isNeutral(new ItemStack(item)), item.toString());
		}
	}

	@Test
	void itemsWithTheirOwnUseKeepIt() {
		for (Item item : new Item[]{Items.CHEST, ModBlocks.COPPER_PIPE_ITEM, ModItems.COPPER_WRENCH, Items.HONEYCOMB,
				Items.IRON_AXE, Items.WATER_BUCKET, Items.BUCKET, Items.FLINT_AND_STEEL, Items.FIRE_CHARGE,
				Items.PIG_SPAWN_EGG, Items.ITEM_FRAME, Items.PAINTING, Items.ARMOR_STAND, Items.OAK_BOAT}) {
			assertFalse(SneakUse.isNeutral(new ItemStack(item)), item.toString());
		}
	}
}
