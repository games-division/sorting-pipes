// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block.entity;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.sortingpipes.TestGame;
import dev.sortingpipes.block.ArmShape;
import dev.sortingpipes.block.TShape;
import dev.sortingpipes.menu.FilterLayout;
import dev.sortingpipes.registry.ModBlocks;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.SimpleContainerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** README "Filters" / "Where an item goes" and DESIGN.md §4 (Allow and Block filters). */
class FilterRoutingTest {
	private static final ItemStack IRON = new ItemStack(Items.IRON_INGOT);
	private static final ItemStack GOLD = new ItemStack(Items.GOLD_INGOT);
	private static final boolean FIRST = true, SECOND = false;

	private PipeNodeBlockEntity be;
	private SimpleContainerData pages;
	private Container filters;

	@BeforeAll
	static void start() {
		TestGame.start();
	}

	@BeforeEach
	void piece() {
		be = new PipeNodeBlockEntity(BlockPos.ZERO, ModBlocks.COPPER_STAR_PIECE.defaultBlockState());
		pages = new SimpleContainerData(FilterLayout.MAX_ARMS);
		filters = be.filterView(FilterLayout.MAX_ARMS, pages);
	}

	private void list(int arm, ItemStack... items) {
		for (int i = 0; i < items.length; i++) {
			filters.setItem(arm * FilterLayout.PER_PAGE + i, items[i]);
		}
	}

	@Test
	void unfilteredExitTakesAnythingInTheSecondPass() {
		assertFalse(be.hasFilter(0));
		assertTrue(be.passes(0, IRON));
		assertFalse(be.eligible(0, IRON, false, FIRST), "unfiltered exits are not tried first");
		assertTrue(be.eligible(0, IRON, false, SECOND), "an unfiltered exit is overflow");
	}

	@Test
	void allowExitListingTheItemIsTriedFirst() {
		list(1, IRON);
		assertTrue(be.hasFilter(1));
		assertFalse(be.isBlock(1), "Allow is the default mode");
		assertTrue(be.eligible(1, IRON, false, FIRST));
		assertFalse(be.eligible(1, IRON, false, SECOND), "already tried in the first pass");
	}

	@Test
	void allowExitNeverTakesAnItemItDoesNotList() {
		list(1, IRON);
		assertFalse(be.passes(1, GOLD));
		assertFalse(be.eligible(1, GOLD, false, FIRST));
		assertFalse(be.eligible(1, GOLD, false, SECOND), "an Allow exit is never overflow");
	}

	@Test
	void blockExitRefusesListedItemsAndTakesTheRestLikeAnUnfilteredExit() {
		list(2, IRON);
		be.setBlock(2, true);
		assertTrue(be.isBlock(2));
		assertFalse(be.passes(2, IRON));
		assertFalse(be.eligible(2, IRON, false, FIRST));
		assertFalse(be.eligible(2, IRON, false, SECOND));
		assertTrue(be.passes(2, GOLD));
		assertFalse(be.eligible(2, GOLD, false, FIRST), "Block exits are not tried first");
		assertTrue(be.eligible(2, GOLD, false, SECOND));
	}

	@Test
	void blockFilterWithNothingListedIsNoFilter() {
		be.setBlock(3, true);
		assertFalse(be.hasFilter(3));
		assertTrue(be.passes(3, IRON));
		assertTrue(be.eligible(3, IRON, false, SECOND));
	}

	@Test
	void unfilteredExitIntoAFramedContainerWorksLikeAnAllowExit() {
		// Which items the frames let in is decided on delivery (frameAllows); here: first pass, never overflow.
		assertTrue(be.eligible(4, IRON, true, FIRST));
		assertFalse(be.eligible(4, IRON, true, SECOND));
	}

	@Test
	void switchingModeBackToAllow() {
		list(0, IRON);
		be.setBlock(0, true);
		be.setBlock(0, false);
		assertTrue(be.passes(0, IRON));
		assertFalse(be.passes(0, GOLD));
	}

	@Test
	void filtersMatchByItemTypeOnly() {
		list(0, IRON);
		ItemStack named = new ItemStack(Items.IRON_INGOT, 5);
		named.set(DataComponents.CUSTOM_NAME, Component.literal("Shiny"));
		assertTrue(be.matches(0, named));
	}

	@Test
	void eachExitHasItsOwnFilterAndHoldsSixtyItemsOverTenPages() {
		pages.set(0, FilterLayout.PAGES - 1);
		list(0, IRON); // on the last page
		assertTrue(be.hasFilter(0));
		assertTrue(be.matches(0, IRON));
		assertFalse(be.hasFilter(1), "other exits are unaffected");
		assertTrue(FilterLayout.PAGES * FilterLayout.PER_PAGE == 60);
		assertTrue(FilterLayout.PAGES * FilterLayout.PER_PAGE <= FilterLayout.PER_ARM);
	}

	@Test
	void filterSlotsOnlyMarkTheItem() {
		filters.setItem(0, new ItemStack(Items.IRON_INGOT, 64));
		assertTrue(filters.getItem(0).getCount() == 1, "one ghost item, not the stack");
		assertTrue(filters.removeItem(0, 1).isEmpty(), "ghost items can't be taken out");
	}

	@Test
	void extractorFilterAllowsOrBlocks() {
		PipeNodeBlockEntity ex = new PipeNodeBlockEntity(BlockPos.ZERO, ModBlocks.COPPER_EXTRACTOR.defaultBlockState());
		Container f = ex.filterView(1, new SimpleContainerData(1));
		assertTrue(ex.passes(0, IRON) && ex.passes(0, GOLD), "empty: pulls everything");
		f.setItem(0, IRON);
		assertTrue(ex.passes(0, IRON));
		assertFalse(ex.passes(0, GOLD), "Allow pulls only the listed items");
		ex.setBlock(0, true);
		assertFalse(ex.passes(0, IRON));
		assertTrue(ex.passes(0, GOLD), "Block pulls everything except the listed items");
	}

	@Test
	void filtersAndModesMoveWithTheirArms() {
		PipeNodeBlockEntity t = new PipeNodeBlockEntity(BlockPos.ZERO, ModBlocks.COPPER_T_PIECE.defaultBlockState());
		Container f = t.filterView(3, new SimpleContainerData(3));
		f.setItem(0, IRON); // X_UP slot 0: east
		t.setBlock(0, true);
		f.setItem(FilterLayout.PER_PAGE, GOLD); // slot 1: west
		int[] map = ArmShape.armMap(TShape.X_UP, TShape.CORNER_DOWN_NORTH_WEST);
		t.permuteArms(map);
		int east = map[0], west = map[1];
		assertTrue(t.hasFilter(east) && t.isBlock(east) && t.matches(east, IRON), "the moved arm took its filter along");
		assertTrue(t.hasFilter(west) && !t.isBlock(west) && t.matches(west, GOLD), "the staying arm kept its filter");
		int other = 3 - east - west;
		assertFalse(t.hasFilter(other) || t.isBlock(other));
		PipeNodeBlockEntity.RenderData drawn = (PipeNodeBlockEntity.RenderData) t.getRenderData();
		assertEquals(1 << east | 1 << west, drawn.filterMask(), "the filter marks moved too");
		assertEquals(1 << east, drawn.blockMask(), "and the purple one");
	}

	@Test
	void itemFramesOnAContainer() {
		assertTrue(PipeNodeBlockEntity.frameAllows(List.of(), IRON), "no frames: anything");
		assertTrue(PipeNodeBlockEntity.frameAllows(List.of(IRON), IRON));
		assertFalse(PipeNodeBlockEntity.frameAllows(List.of(IRON), GOLD), "frames: only what they show");
		assertTrue(PipeNodeBlockEntity.frameAllows(List.of(IRON, GOLD), GOLD), "several frames allow several items");
	}
}
