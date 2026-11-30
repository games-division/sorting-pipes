// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import net.minecraft.core.Direction;
import static net.minecraft.core.Direction.*;
import net.minecraft.util.StringRepresentable;
import java.util.ArrayList;
import java.util.List;

/**
 * The 20 ways a T piece can sit, each as its three arm directions (slots a, b, c).
 * - 12 "T" shapes: a run along one axis plus a perpendicular branch. a = the run's positive end (east/up/south),
 *   b = its negative end, c = the branch. (Names and slots unchanged since 0.5, so existing worlds keep their pieces.)
 * - 8 "corner" shapes: three mutually perpendicular arms, like the corner of a box (a corner with a third arm going
 *   up or down). a = the east/west arm, b = the north/south arm, c = the up/down arm.
 */
public enum TShape implements StringRepresentable {
	X_UP(EAST, WEST, UP), X_DOWN(EAST, WEST, DOWN), X_NORTH(EAST, WEST, NORTH), X_SOUTH(EAST, WEST, SOUTH),
	Y_NORTH(UP, DOWN, NORTH), Y_SOUTH(UP, DOWN, SOUTH), Y_EAST(UP, DOWN, EAST), Y_WEST(UP, DOWN, WEST),
	Z_UP(SOUTH, NORTH, UP), Z_DOWN(SOUTH, NORTH, DOWN), Z_EAST(SOUTH, NORTH, EAST), Z_WEST(SOUTH, NORTH, WEST),
	CORNER_UP_NORTH_EAST(EAST, NORTH, UP), CORNER_UP_NORTH_WEST(WEST, NORTH, UP),
	CORNER_UP_SOUTH_EAST(EAST, SOUTH, UP), CORNER_UP_SOUTH_WEST(WEST, SOUTH, UP),
	CORNER_DOWN_NORTH_EAST(EAST, NORTH, DOWN), CORNER_DOWN_NORTH_WEST(WEST, NORTH, DOWN),
	CORNER_DOWN_SOUTH_EAST(EAST, SOUTH, DOWN), CORNER_DOWN_SOUTH_WEST(WEST, SOUTH, DOWN);

	private final Direction[] arms;

	TShape(Direction a, Direction b, Direction c) {
		this.arms = new Direction[]{a, b, c};
	}

	/** A run (two opposite arms) plus a branch; false for the corner shapes. */
	public boolean isStraight() {
		return arms[0] == arms[1].getOpposite();
	}

	/** For a straight shape: the run's axis. */
	public Direction.Axis runAxis() {
		return arms[0].getAxis();
	}

	/** For a straight shape: the branch. */
	public Direction branch() {
		return arms[2];
	}

	/** The arm in slot 0 (a), 1 (b) or 2 (c). */
	public Direction slot(int i) {
		return arms[i];
	}

	/** Which slot faces {@code d}, or -1 if no arm faces that way. */
	public int slotOf(Direction d) {
		for (int i = 0; i < 3; i++) {
			if (arms[i] == d) {
				return i;
			}
		}
		return -1;
	}

	/** The straight shape with this run axis and branch. */
	public static TShape of(Direction.Axis axis, Direction branch) {
		for (TShape s : values()) {
			if (s.isStraight() && s.runAxis() == axis && s.branch() == branch) {
				return s;
			}
		}
		throw new IllegalArgumentException(axis + "/" + branch);
	}

	/** The shape whose arms are exactly these three directions (in any order), or null. */
	public static TShape ofArms(Direction x, Direction y, Direction z) {
		for (TShape s : values()) {
			if (s.slotOf(x) >= 0 && s.slotOf(y) >= 0 && s.slotOf(z) >= 0 && x != y && y != z && x != z) {
				return s;
			}
		}
		return null;
	}

	/** The wrench's cycle of all 20 shapes for a click on a face along {@code axis} (see TPieceBlock#rotate). */
	public static List<TShape> wrenchCycle(Direction.Axis axis) {
		Direction start = axis == Direction.Axis.Y ? Direction.NORTH : Direction.UP;
		Direction[] r = new Direction[4];
		r[0] = start;
		for (int i = 1; i < 4; i++) {
			r[i] = r[i - 1].getClockWise(axis);
		}
		Direction pos = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
		List<TShape> cycle = new ArrayList<>(20);
		for (int i = 0; i < 4; i++) {
			cycle.add(TShape.ofArms(r[i], r[(i + 1) % 4], r[(i + 3) % 4])); // flat, branch r[i]
		}
		addAxisArmGroup(cycle, r, pos);
		for (int i = 0; i < 4; i++) {
			cycle.add(TShape.ofArms(pos, pos.getOpposite(), r[i])); // run along the axis, branch r[i]
		}
		addAxisArmGroup(cycle, r, pos.getOpposite());
		return List.copyOf(cycle);
	}

	/** One arm along the axis ({@code axisArm}), the other two like a pipe in the ring: 4 corners, then 2 straights. */
	private static void addAxisArmGroup(List<TShape> cycle, Direction[] r, Direction axisArm) {
		for (int i = 0; i < 4; i++) {
			cycle.add(TShape.ofArms(axisArm, r[i], r[(i + 1) % 4]));
		}
		cycle.add(TShape.ofArms(axisArm, r[0], r[2]));
		cycle.add(TShape.ofArms(axisArm, r[1], r[3]));
	}

	/**
	 * Which slot of {@code next} each arm of {@code old} becomes: an arm whose direction is in both keeps it; the arms
	 * that move are paired with the new directions, preferring quarter turns over half turns (first such pairing in
	 * slot order).
	 */
	public static int[] armMap(TShape old, TShape next) {
		int[] map = new int[3];
		List<Integer> moved = new ArrayList<>(3);
		List<Integer> freed = new ArrayList<>(3); // slots of next whose direction is new
		for (int i = 0; i < 3; i++) {
			map[i] = next.slotOf(old.slot(i));
			if (map[i] < 0) {
				moved.add(i);
			}
			if (old.slotOf(next.slot(i)) < 0) {
				freed.add(i);
			}
		}
		int[] best = null;
		int bestHalfTurns = Integer.MAX_VALUE;
		for (int[] perm : PERMUTATIONS[freed.size()]) {
			int halfTurns = 0;
			for (int k = 0; k < perm.length; k++) {
				if (old.slot(moved.get(k)) == next.slot(freed.get(perm[k])).getOpposite()) {
					halfTurns++;
				}
			}
			if (halfTurns < bestHalfTurns) {
				best = perm;
				bestHalfTurns = halfTurns;
			}
		}
		for (int k = 0; k < moved.size(); k++) {
			map[moved.get(k)] = freed.get(best[k]);
		}
		return map;
	}

	/** All orderings of 0..n-1 for n = 0..3 (at most three arms move at once). */
	private static final int[][][] PERMUTATIONS = {{{}}, {{0}}, {{0, 1}, {1, 0}},
			{{0, 1, 2}, {0, 2, 1}, {1, 0, 2}, {1, 2, 0}, {2, 0, 1}, {2, 1, 0}}};

	@Override
	public String getSerializedName() {
		return name().toLowerCase(java.util.Locale.ROOT);
	}
}
