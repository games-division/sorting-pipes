// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;

/**
 * The 15 ways a 4-way piece can sit: arms on 4 of the 6 faces, named after the two faces without an arm.
 * - 3 flat crosses: the two missing faces are opposite (FLAT_Y = lying flat, arms north/south/west/east; FLAT_X = upright
 *   across west-east, arms down/up/north/south; FLAT_Z = upright across north-south, arms down/up/west/east).
 * - 12 3D shapes: the two missing faces are adjacent (e.g. NO_UP_NORTH: arms down, south, west, east).
 * Slots are the arms in {@link Direction} order (down, up, north, south, west, east), so slot numbers (round-robin
 * order, filters) follow a fixed rule for every shape.
 */
public enum CrossShape implements StringRepresentable, ArmShape {
	FLAT_Y(Direction.DOWN, Direction.UP), FLAT_X(Direction.WEST, Direction.EAST), FLAT_Z(Direction.NORTH, Direction.SOUTH),
	NO_UP_NORTH(Direction.UP, Direction.NORTH), NO_UP_SOUTH(Direction.UP, Direction.SOUTH),
	NO_UP_WEST(Direction.UP, Direction.WEST), NO_UP_EAST(Direction.UP, Direction.EAST),
	NO_DOWN_NORTH(Direction.DOWN, Direction.NORTH), NO_DOWN_SOUTH(Direction.DOWN, Direction.SOUTH),
	NO_DOWN_WEST(Direction.DOWN, Direction.WEST), NO_DOWN_EAST(Direction.DOWN, Direction.EAST),
	NO_NORTH_WEST(Direction.NORTH, Direction.WEST), NO_NORTH_EAST(Direction.NORTH, Direction.EAST),
	NO_SOUTH_WEST(Direction.SOUTH, Direction.WEST), NO_SOUTH_EAST(Direction.SOUTH, Direction.EAST);

	private final Direction[] arms;
	private final Direction missingA;
	private final Direction missingB;

	CrossShape(Direction missingA, Direction missingB) {
		this.missingA = missingA;
		this.missingB = missingB;
		List<Direction> a = new ArrayList<>(4);
		for (Direction d : Direction.values()) {
			if (d != missingA && d != missingB) {
				a.add(d);
			}
		}
		this.arms = a.toArray(new Direction[0]);
	}

	@Override
	public Direction[] arms() {
		return arms;
	}

	/** A flat cross (the two faces without an arm are opposite). */
	public boolean isFlat() {
		return missingA == missingB.getOpposite();
	}

	/** The shape with no arm on these two (different) faces. */
	public static CrossShape without(Direction x, Direction y) {
		for (CrossShape s : values()) {
			if ((s.missingA == x && s.missingB == y) || (s.missingA == y && s.missingB == x)) {
				return s;
			}
		}
		throw new IllegalArgumentException(x + "/" + y);
	}

	/** The flat cross lying across {@code axis} (no arms along it). */
	public static CrossShape flatAcross(Direction.Axis axis) {
		return without(Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE),
				Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE));
	}

	/**
	 * The wrench's cycle of all 15 shapes for a click on a face along {@code axis}. Seen down the axis, with the ring of
	 * 4 sides around it in clockwise order (r0..r3, as for the T piece: north first for a top/bottom click, up first
	 * otherwise): the flat cross in the ring; the 4 with an arm on the axis's positive end and one ring arm missing
	 * (going round); the 2 flat crosses containing the axis; the 4 with both axis arms and two neighbouring ring arms
	 * missing (going round); the 4 with an arm on the axis's negative end and one ring arm missing.
	 */
	public static List<CrossShape> wrenchCycle(Direction.Axis axis) {
		Direction start = axis == Direction.Axis.Y ? Direction.NORTH : Direction.UP;
		Direction[] r = new Direction[4];
		r[0] = start;
		for (int i = 1; i < 4; i++) {
			r[i] = r[i - 1].getClockWise(axis);
		}
		Direction pos = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
		List<CrossShape> cycle = new ArrayList<>(15);
		cycle.add(flatAcross(axis));
		for (int i = 0; i < 4; i++) {
			cycle.add(without(pos.getOpposite(), r[i])); // positive axis arm kept
		}
		cycle.add(without(r[0], r[2]));
		cycle.add(without(r[1], r[3]));
		for (int i = 0; i < 4; i++) {
			cycle.add(without(r[i], r[(i + 1) % 4]));
		}
		for (int i = 0; i < 4; i++) {
			cycle.add(without(pos, r[i])); // negative axis arm kept
		}
		return List.copyOf(cycle);
	}

	@Override
	public String getSerializedName() {
		return name().toLowerCase(Locale.ROOT);
	}
}
