// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

class TShapeTest {
	@Test
	void twentyShapesTwelveStraightEightCorners() {
		assertEquals(20, TShape.values().length);
		int straight = 0;
		Set<Set<Direction>> armSets = new HashSet<>();
		for (TShape s : TShape.values()) {
			Direction[] a = s.arms();
			assertEquals(3, s.armCount());
			assertEquals(3, EnumSet.of(a[0], a[1], a[2]).size(), s + " has three different arms");
			assertTrue(armSets.add(EnumSet.of(a[0], a[1], a[2])), s + " is a shape of its own");
			if (s.isStraight()) {
				straight++;
				assertEquals(s.runAxis(), s.slot(1).getAxis(), "a and b make the run");
				assertEquals(Direction.AxisDirection.POSITIVE, s.slot(0).getAxisDirection(), "a is the run's positive end");
				assertNotEquals(s.runAxis(), s.branch().getAxis(), "the branch is across the run");
			} else {
				// A corner: three mutually perpendicular arms, a = east/west, b = north/south, c = up/down.
				assertEquals(Direction.Axis.X, a[0].getAxis());
				assertEquals(Direction.Axis.Z, a[1].getAxis());
				assertEquals(Direction.Axis.Y, a[2].getAxis());
			}
		}
		assertEquals(12, straight);
	}

	@Test
	void ofFindsTheStraightShape() {
		for (Direction.Axis axis : Direction.Axis.values()) {
			for (Direction branch : Direction.values()) {
				if (branch.getAxis() == axis) {
					assertThrows(IllegalArgumentException.class, () -> TShape.of(axis, branch));
					continue;
				}
				TShape s = TShape.of(axis, branch);
				assertTrue(s.isStraight());
				assertEquals(axis, s.runAxis());
				assertSame(branch, s.branch());
			}
		}
	}

	@Test
	void ofArmsIgnoresOrder() {
		for (TShape s : TShape.values()) {
			Direction a = s.slot(0), b = s.slot(1), c = s.slot(2);
			for (Direction[] p : new Direction[][]{{a, b, c}, {a, c, b}, {b, a, c}, {b, c, a}, {c, a, b}, {c, b, a}}) {
				assertSame(s, TShape.ofArms(p[0], p[1], p[2]));
			}
		}
		assertNull(TShape.ofArms(Direction.UP, Direction.UP, Direction.NORTH), "repeated arms are no shape");
	}

	@Test
	void slotLookup() {
		TShape s = TShape.Z_EAST;
		assertEquals(0, s.slotOf(Direction.SOUTH));
		assertEquals(1, s.slotOf(Direction.NORTH));
		assertEquals(2, s.slotOf(Direction.EAST));
		assertEquals(-1, s.slotOf(Direction.WEST));
		assertTrue(s.hasExactly(Direction.EAST, Direction.NORTH, Direction.SOUTH));
		assertFalse(s.hasExactly(Direction.EAST, Direction.NORTH, Direction.WEST));
		assertFalse(s.hasExactly(Direction.EAST, Direction.NORTH));
	}

	/**
	 * DESIGN.md §3: each click steps the T through all 20 shapes for the clicked face's axis. Seen down the axis: the 4
	 * flat Ts across it, then the 6 with an arm on the axis's positive end (4 corners, then 2 straight), then the 4 with
	 * the run along the axis, then the 6 with an arm on the negative end.
	 */
	@Test
	void wrenchCycleVisitsEveryShapeInTheDesignedOrder() {
		for (Direction.Axis axis : Direction.Axis.values()) {
			List<TShape> cycle = TShape.wrenchCycle(axis);
			assertEquals(20, cycle.size());
			assertEquals(EnumSet.allOf(TShape.class), EnumSet.copyOf(cycle), axis + ": every shape once");
			Direction pos = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
			Direction neg = pos.getOpposite();
			Direction start = axis == Direction.Axis.Y ? Direction.NORTH : Direction.UP;
			assertSame(start, cycle.get(0).branch(), "the ring starts north for a top/bottom click, else up");
			for (int i = 0; i < 4; i++) {
				TShape flat = cycle.get(i);
				assertTrue(flat.isStraight() && flat.slotOf(pos) < 0 && flat.slotOf(neg) < 0, axis + " flat " + i);
				TShape run = cycle.get(10 + i);
				assertTrue(run.isStraight() && run.runAxis() == axis, axis + " run " + i);
				assertSame(flat.branch(), run.branch(), "both groups go round the ring in the same order");
			}
			for (int[] group : new int[][]{{4, 1}, {14, -1}}) {
				Direction end = group[1] > 0 ? pos : neg;
				for (int i = 0; i < 6; i++) {
					TShape s = cycle.get(group[0] + i);
					assertTrue(s.slotOf(end) >= 0 && s.slotOf(end.getOpposite()) < 0, axis + " " + end + " group " + i);
					assertEquals(i >= 4, s.isStraight(), "4 corners, then 2 straight");
					if (i >= 4) {
						assertSame(end, s.branch());
					}
				}
			}
		}
	}

	@Test
	void serializedNamesAreLowerCaseAndStable() {
		assertEquals("z_east", TShape.Z_EAST.getSerializedName());
		assertEquals("corner_down_south_west", TShape.CORNER_DOWN_SOUTH_WEST.getSerializedName());
	}

	@Test
	void flowFlips() {
		assertSame(Flow.OUT, Flow.IN.flipped());
		assertSame(Flow.IN, Flow.OUT.flipped());
		assertEquals("in", Flow.IN.getSerializedName());
		assertEquals("out", Flow.OUT.getSerializedName());
	}
}
