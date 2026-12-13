// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.sortingpipes.TestGame;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.CrafterBlockEntity;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** README "Crafters" and DESIGN.md §5 / §13: fill the grid by hand once, pipes then keep that pattern. */
class CrafterPatternsTest {
	private CrafterBlockEntity crafter;

	@BeforeAll
	static void start() {
		TestGame.start();
	}

	/** A crafter laid out for a wooden axe's top-left 2 x 2: planks in 0, 1 and 3, a stick in 4; the rest locked. */
	@BeforeEach
	void axeCrafter() {
		crafter = new CrafterBlockEntity(BlockPos.ZERO, Blocks.CRAFTER.defaultBlockState());
		for (int i : new int[]{2, 5, 6, 7, 8}) {
			crafter.setSlotState(i, false);
		}
	}

	private void fillByHand(Item... items) {
		int[] open = {0, 1, 3, 4};
		for (int k = 0; k < open.length; k++) {
			crafter.setItem(open[k], new ItemStack(items[k]));
		}
	}

	private static ItemStack one(Item item) {
		return new ItemStack(item);
	}

	@Test
	void lockedSlotsAreLocked() {
		assertTrue(crafter.isSlotDisabled(2));
		assertFalse(crafter.isSlotDisabled(0));
	}

	@Test
	void noPatternUntilEveryOpenSlotIsFilled() {
		assertNull(CrafterPatterns.insert(crafter, one(Items.OAK_PLANKS)), "no pattern: vanilla insertion");
		crafter.setItem(0, one(Items.OAK_PLANKS));
		crafter.setItem(1, one(Items.OAK_PLANKS));
		CrafterPatterns.record(crafter);
		assertNull(CrafterPatterns.pattern(crafter), "a half-filled grid is no pattern");
	}

	@Test
	void aFullGridIsRememberedWithLockedSlotsAsAir() {
		fillByHand(Items.OAK_PLANKS, Items.OAK_PLANKS, Items.OAK_PLANKS, Items.STICK);
		CrafterPatterns.record(crafter);
		List<Item> pattern = CrafterPatterns.pattern(crafter);
		assertEquals(List.of(Items.OAK_PLANKS, Items.OAK_PLANKS, Items.AIR, Items.OAK_PLANKS, Items.STICK,
				Items.AIR, Items.AIR, Items.AIR, Items.AIR), pattern);
	}

	@Test
	void itemsOnlyGoWhereThePatternExpectsThem() {
		fillByHand(Items.OAK_PLANKS, Items.OAK_PLANKS, Items.OAK_PLANKS, Items.STICK);
		assertTrue(CrafterPatterns.insert(crafter, one(Items.STICK)));
		assertEquals(2, crafter.getItem(4).getCount(), "the stick went to the stick slot");
		assertFalse(CrafterPatterns.insert(crafter, one(Items.COBBLESTONE)), "no slot for it: it waits");
		for (int i : new int[]{2, 5, 6, 7, 8}) {
			assertTrue(crafter.getItem(i).isEmpty(), "locked slot " + i + " stays empty");
		}
	}

	@Test
	void theGridFillsEvenly() {
		fillByHand(Items.OAK_PLANKS, Items.OAK_PLANKS, Items.OAK_PLANKS, Items.STICK);
		for (int n = 0; n < 6; n++) {
			assertTrue(CrafterPatterns.insert(crafter, one(Items.OAK_PLANKS)));
		}
		for (int i : new int[]{0, 1, 3}) {
			assertEquals(3, crafter.getItem(i).getCount(), "plank slot " + i);
		}
		assertEquals(1, crafter.getItem(4).getCount());
	}

	@Test
	void thePatternOutlivesAnEmptiedGrid() {
		fillByHand(Items.OAK_PLANKS, Items.OAK_PLANKS, Items.OAK_PLANKS, Items.STICK);
		CrafterPatterns.record(crafter);
		for (int i = 0; i < 9; i++) {
			crafter.setItem(i, ItemStack.EMPTY); // crafted
		}
		assertTrue(CrafterPatterns.insert(crafter, one(Items.STICK)));
		assertSame(Items.STICK, crafter.getItem(4).getItem(), "a stick only goes into the stick slot");
		assertTrue(crafter.getItem(0).isEmpty());
	}

	@Test
	void refillingTheWholeGridChangesTheRecipe() {
		fillByHand(Items.OAK_PLANKS, Items.OAK_PLANKS, Items.OAK_PLANKS, Items.STICK);
		CrafterPatterns.record(crafter);
		fillByHand(Items.GLASS, Items.STICK, Items.GLASS, Items.GLASS);
		CrafterPatterns.record(crafter);
		assertEquals(List.of(Items.GLASS, Items.STICK, Items.AIR, Items.GLASS, Items.GLASS,
				Items.AIR, Items.AIR, Items.AIR, Items.AIR), CrafterPatterns.pattern(crafter));
	}

	@Test
	void aPartlyRefilledGridKeepsTheOldPattern() {
		fillByHand(Items.OAK_PLANKS, Items.OAK_PLANKS, Items.OAK_PLANKS, Items.STICK);
		CrafterPatterns.record(crafter);
		crafter.setItem(0, ItemStack.EMPTY);
		crafter.setItem(1, one(Items.GLASS));
		CrafterPatterns.record(crafter);
		assertSame(Items.OAK_PLANKS, CrafterPatterns.pattern(crafter).get(1));
	}
}
