// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.sortingpipes.TestGame;
import dev.sortingpipes.registry.ModBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** README "Copper ageing and waxing", DESIGN.md §4 (capacity) and §7 (throughput). */
class CopperStageTest {
	@BeforeAll
	static void start() {
		TestGame.start();
	}

	private static PipeNodeBlockEntity pipe() {
		return new PipeNodeBlockEntity(BlockPos.ZERO, ModBlocks.COPPER_PIPE.defaultBlockState());
	}

	@Test
	void olderCopperMovesAndHoldsFewerItems() {
		int[] perStep = {4, 3, 2, 1};
		double[] perSecond = {10, 7.5, 5, 2.5};
		assertEquals(8, PipeNodeBlockEntity.STEP_TICKS, "one step every 8 ticks, hopper pace");
		PipeNodeBlockEntity be = pipe();
		for (int stage = 0; stage < 4; stage++) {
			be.setStage(stage);
			assertEquals(perStep[stage], be.throughput(), "items per step at stage " + stage);
			assertEquals(perStep[stage], be.capacity(), "items held at stage " + stage);
			assertEquals(perSecond[stage], be.throughput() * 20.0 / PipeNodeBlockEntity.STEP_TICKS, 1e-9);
		}
	}

	@Test
	void stageStaysWithinTheFourCopperStages() {
		PipeNodeBlockEntity be = pipe();
		be.setStage(7);
		assertEquals(3, be.stage());
		be.setStage(-1);
		assertEquals(0, be.stage());
	}

	@Test
	void aSectionRefusesItemsOnceFull() {
		PipeNodeBlockEntity fresh = pipe();
		for (int i = 0; i < 4; i++) {
			assertTrue(fresh.accept(new ItemStack(Items.COBBLESTONE)));
		}
		assertTrue(fresh.isFull());
		assertFalse(fresh.accept(new ItemStack(Items.COBBLESTONE)));
		assertEquals(4, fresh.itemCount());

		PipeNodeBlockEntity oxidised = pipe();
		oxidised.setStage(3);
		assertTrue(oxidised.accept(new ItemStack(Items.COBBLESTONE)));
		assertFalse(oxidised.accept(new ItemStack(Items.COBBLESTONE)), "oxidised copper holds one item");
	}

	@Test
	void eachItemTakesOneSlot() {
		PipeNodeBlockEntity be = pipe();
		be.accept(new ItemStack(Items.COBBLESTONE, 64));
		assertEquals(1, be.itemCount());
		assertEquals(1, be.getItem(0).getCount());
	}

	@Test
	void unwaxedCopperAgesToOxidisedAndStops() {
		PipeNodeBlockEntity be = pipe();
		RandomSource random = RandomSource.create(1);
		int last = 0;
		for (int i = 0; i < 20_000; i++) {
			be.weather(random);
			assertTrue(be.stage() == last || be.stage() == last + 1, "one stage at a time");
			last = be.stage();
		}
		assertEquals(3, be.stage());
	}

	@Test
	void waxedCopperStopsAgeing() {
		PipeNodeBlockEntity be = pipe();
		be.setStage(1);
		be.setWaxed(true);
		RandomSource random = RandomSource.create(1);
		for (int i = 0; i < 20_000; i++) {
			be.weather(random);
		}
		assertEquals(1, be.stage());
		assertTrue(be.isWaxed());
	}

	@Test
	void contentsCanBeTakenOutButNotPutIn() {
		PipeNodeBlockEntity be = pipe();
		be.accept(new ItemStack(Items.IRON_INGOT));
		be.accept(new ItemStack(Items.GOLD_INGOT));
		Container contents = be.contentsView();
		assertSame(Items.IRON_INGOT, contents.getItem(0).getItem(), "oldest first");
		contents.setItem(2, new ItemStack(Items.DIAMOND));
		assertEquals(2, be.itemCount(), "putting an item in does nothing");
		ItemStack taken = contents.removeItem(0, 1);
		assertSame(Items.IRON_INGOT, taken.getItem());
		assertEquals(1, be.itemCount());
		assertSame(Items.GOLD_INGOT, contents.getItem(0).getItem());
	}

	@Test
	void redstoneControlNeedsRealDustInTheSlot() {
		PipeNodeBlockEntity be = pipe();
		assertFalse(be.hasRedstoneControl(), "without dust a section ignores redstone");
		Container upgrade = be.upgradeView();
		upgrade.setItem(0, new ItemStack(Items.REDSTONE));
		assertTrue(be.hasRedstoneControl());
		assertSame(Items.REDSTONE, upgrade.removeItem(0, 1).getItem(), "taking the dust out gives it back");
		assertFalse(be.hasRedstoneControl());
	}
}
