// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.menu;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

/** DESIGN.md §5 "Hub and panels": sizes, which column each panel goes in, the contents column. */
class FilterLayoutTest {
	private static int ord(Direction d) {
		return d.ordinal();
	}

	private static FilterLayout layout(int mode, int flows, Direction... dirs) {
		int[] packed = new int[dirs.length];
		for (int i = 0; i < dirs.length; i++) {
			packed[i] = ord(dirs[i]);
		}
		return new FilterLayout(BlockPos.ZERO, mode, FilterLayout.packDirs(packed), flows);
	}

	private static final FilterLayout T = layout(FilterLayout.T, 0b101, Direction.SOUTH, Direction.NORTH, Direction.EAST);
	private static final FilterLayout CROSS = layout(FilterLayout.CROSS, 0b1110,
			Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST);
	private static final FilterLayout STAR = layout(FilterLayout.STAR, 0b111110, Direction.values());
	private static final FilterLayout EXTRACTOR = layout(FilterLayout.EXTRACTOR, 1, Direction.EAST, Direction.DOWN);
	private static final FilterLayout PIPE = layout(FilterLayout.PIPE, 0, Direction.EAST, Direction.WEST);
	private static final FilterLayout[] ALL = {T, CROSS, STAR, EXTRACTOR, PIPE};

	@Test
	void menuSizes() {
		assertEquals(320, T.width());
		assertEquals(184, T.height());
		assertEquals(320, CROSS.width());
		assertEquals(184, CROSS.height());
		assertEquals(320, STAR.width());
		assertEquals(206, STAR.height());
		assertEquals(320, EXTRACTOR.width());
		assertEquals(144, EXTRACTOR.height());
		assertEquals(224, PIPE.width());
		assertEquals(144, PIPE.height());
	}

	@Test
	void armsPanelsAndPatternTiles() {
		int[][] expected = {{3, 3, 3}, {4, 4, 4}, {6, 6, 6}, {1, 2, 1}, {0, 2, 1}}; // arms, panels, pattern tiles
		for (int i = 0; i < ALL.length; i++) {
			assertEquals(expected[i][0], ALL[i].arms(), "arms " + i);
			assertEquals(expected[i][1], ALL[i].panels(), "panels " + i);
			assertEquals(expected[i][2], ALL[i].patterns(), "pattern tiles " + i);
		}
	}

	@Test
	void tPanels() {
		assertEquals(3, T.place(0), "arm a (run +) right, level with the hub");
		assertEquals(0, T.place(1), "arm b (run -) left, level with the hub");
		assertEquals(4, T.place(2), "the branch under the right one");
		assertTrue(T.panelFilter(0) && T.panelIn(1) && T.panelFilter(2));
		assertEquals(T.armTop(0), T.armTop(1));
	}

	@Test
	void crossPanelsWhereTheyPoint() {
		// Arms north, south, west, east: west and south on the left, north and east on the right; north up, south down.
		assertEquals(3, CROSS.place(0), "north: right, top");
		assertEquals(1, CROSS.place(1), "south: left, bottom");
		assertEquals(0, CROSS.place(2), "west: left, top");
		assertEquals(4, CROSS.place(3), "east: right, bottom");
		assertTrue(CROSS.panelIn(0) && CROSS.panelFilter(1));
	}

	@Test
	void starPanelsUpWestSouthLeftNorthEastDownRight() {
		int[] place = new int[6];
		for (int p = 0; p < 6; p++) {
			place[p] = STAR.place(p);
		}
		assertEquals(0, place[ord(Direction.UP)]);
		assertEquals(1, place[ord(Direction.WEST)]);
		assertEquals(2, place[ord(Direction.SOUTH)]);
		assertEquals(3, place[ord(Direction.NORTH)]);
		assertEquals(4, place[ord(Direction.EAST)]);
		assertEquals(5, place[ord(Direction.DOWN)]);
	}

	@Test
	void extractorAndPipePanels() {
		assertEquals(3, EXTRACTOR.place(0), "the exit right");
		assertEquals(0, EXTRACTOR.place(1), "the funnel left");
		assertTrue(EXTRACTOR.isOut(0) && EXTRACTOR.panelFilter(0) && EXTRACTOR.panelIn(1));
		assertEquals(3, PIPE.place(0), "the out end right");
		assertEquals(0, PIPE.place(1), "the in end left");
		assertFalse(PIPE.panelFilter(0), "a pipe has no filter");
		assertTrue(PIPE.panelIn(1));
	}

	@Test
	void everythingFitsInsideTheMenu() {
		for (FilterLayout l : ALL) {
			for (int p = 0; p < l.panels(); p++) {
				assertTrue(l.gridX(p) >= 0 && l.gridX(p) + l.rowW() <= l.width(), "row " + p + " of mode " + l.mode());
				assertTrue(l.toggleX(p) < l.pagerX(p), "the Allow / Block toggle is left of the page buttons");
				assertTrue(l.gridX(p) + l.rowW() < l.hubX() == l.leftSide(p), "left panels left of the hub");
			}
			for (int p = 0; p < l.patterns(); p++) {
				assertTrue(l.patternX(p) >= 0 && l.patternX(p) + FilterLayout.SLOT <= l.width(), "pattern tile " + p);
			}
			assertTrue(l.contentsX() + FilterLayout.SLOT <= l.width());
			assertEquals(l.height() - 84, l.invY());
		}
	}

	@Test
	void contentsColumnHasTheOldestItemAtTheBottom() {
		for (FilterLayout l : ALL) {
			for (int i = 1; i < 4; i++) {
				assertEquals(l.contentsY(i - 1) - FilterLayout.SLOT, l.contentsY(i), "slots touch, newer above");
			}
			assertEquals(l.invY() + 3 * FilterLayout.SLOT, l.contentsY(0), "oldest level with the last inventory row");
			assertEquals(l.invX() + 9 * FilterLayout.SLOT + FilterLayout.CONTENTS_GAP, l.contentsX(), "6 px right of the inventory");
		}
	}

	@Test
	void packedDirections() {
		for (int p = 0; p < 6; p++) {
			assertEquals(p, STAR.dir(p));
		}
		assertEquals(ord(Direction.EAST), T.dir(2));
	}
}
