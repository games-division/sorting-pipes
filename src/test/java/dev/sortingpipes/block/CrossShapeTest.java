// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.List;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class CrossShapeTest {
	@Test
	void fifteenShapesThreeFlat() {
		assertEquals(15, CrossShape.values().length);
		int flat = 0;
		for (CrossShape s : CrossShape.values()) {
			assertEquals(4, s.armCount());
			flat += s.isFlat() ? 1 : 0;
			// Slots are the arms in Direction order (down, up, north, south, west, east).
			for (int i = 1; i < 4; i++) {
				assertTrue(s.slot(i - 1).ordinal() < s.slot(i).ordinal(), s + " slots in Direction order");
			}
		}
		assertEquals(3, flat);
	}

	@Test
	void flatCrosses() {
		assertArrayEquals(new Direction[]{Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST},
				CrossShape.FLAT_Y.arms(), "lying flat");
		assertArrayEquals(new Direction[]{Direction.DOWN, Direction.UP, Direction.NORTH, Direction.SOUTH},
				CrossShape.FLAT_X.arms(), "upright across west-east");
		assertArrayEquals(new Direction[]{Direction.DOWN, Direction.UP, Direction.WEST, Direction.EAST},
				CrossShape.FLAT_Z.arms(), "upright across north-south");
		for (Direction.Axis axis : Direction.Axis.values()) {
			CrossShape s = CrossShape.flatAcross(axis);
			assertTrue(s.isFlat());
			for (Direction d : s.arms()) {
				assertTrue(d.getAxis() != axis, "no arm along " + axis);
			}
		}
	}

	@Test
	void withoutIsSymmetricAndNamesTheMissingFaces() {
		assertArrayEquals(new Direction[]{Direction.DOWN, Direction.SOUTH, Direction.WEST, Direction.EAST},
				CrossShape.NO_UP_NORTH.arms());
		for (CrossShape s : CrossShape.values()) {
			EnumSet<Direction> missing = EnumSet.allOf(Direction.class);
			missing.removeAll(List.of(s.arms()));
			Direction[] m = missing.toArray(new Direction[0]);
			assertSame(s, CrossShape.without(m[0], m[1]));
			assertSame(s, CrossShape.without(m[1], m[0]));
		}
		assertThrows(IllegalArgumentException.class, () -> CrossShape.without(Direction.UP, Direction.UP));
	}

	/**
	 * DESIGN.md §3: the flat cross in the ring; the 4 with an arm on the axis's positive end and one ring arm missing;
	 * the 2 flat crosses containing the axis; the 4 with both axis arms and two neighbouring ring arms missing; the 4
	 * with an arm on the negative end and one ring arm missing.
	 */
	@Test
	void wrenchCycleVisitsEveryShapeInTheDesignedOrder() {
		for (Direction.Axis axis : Direction.Axis.values()) {
			List<CrossShape> cycle = CrossShape.wrenchCycle(axis);
			assertEquals(15, cycle.size());
			assertEquals(EnumSet.allOf(CrossShape.class), EnumSet.copyOf(cycle), axis + ": every shape once");
			Direction pos = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
			Direction neg = pos.getOpposite();
			assertSame(CrossShape.flatAcross(axis), cycle.get(0));
			for (int i = 0; i < 4; i++) {
				CrossShape p = cycle.get(1 + i);
				assertTrue(p.slotOf(pos) >= 0 && p.slotOf(neg) < 0 && !p.isFlat(), axis + " positive " + i);
				CrossShape both = cycle.get(7 + i);
				assertTrue(both.slotOf(pos) >= 0 && both.slotOf(neg) >= 0 && !both.isFlat(), axis + " both " + i);
				CrossShape n = cycle.get(11 + i);
				assertTrue(n.slotOf(neg) >= 0 && n.slotOf(pos) < 0 && !n.isFlat(), axis + " negative " + i);
			}
			for (int i = 5; i <= 6; i++) {
				CrossShape s = cycle.get(i);
				assertTrue(s.isFlat() && s.slotOf(pos) >= 0 && s.slotOf(neg) >= 0, axis + " flat with the axis");
			}
		}
	}

	@Test
	void starHasAnArmOnEveryFaceInDirectionOrder() {
		ArmShape star = StarPieceBlock.StarShape.ALL;
		assertEquals(6, star.armCount());
		assertArrayEquals(Direction.values(), star.arms());
		assertFalse(star.hasExactly(Direction.UP, Direction.DOWN));
	}
}
