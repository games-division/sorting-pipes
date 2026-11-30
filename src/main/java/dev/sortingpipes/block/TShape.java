// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import net.minecraft.core.Direction;
import static net.minecraft.core.Direction.*;
import net.minecraft.util.StringRepresentable;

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

	@Override
	public String getSerializedName() {
		return name().toLowerCase(java.util.Locale.ROOT);
	}
}
