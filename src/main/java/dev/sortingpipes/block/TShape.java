// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;

/**
 * The 12 ways a T piece can sit: a run along one axis plus a perpendicular branch.
 * Arm slots: A = the run's positive end (east/up/south), B = its negative end, C = the branch.
 */
public enum TShape implements StringRepresentable {
	X_UP(Direction.Axis.X, Direction.UP), X_DOWN(Direction.Axis.X, Direction.DOWN),
	X_NORTH(Direction.Axis.X, Direction.NORTH), X_SOUTH(Direction.Axis.X, Direction.SOUTH),
	Y_NORTH(Direction.Axis.Y, Direction.NORTH), Y_SOUTH(Direction.Axis.Y, Direction.SOUTH),
	Y_EAST(Direction.Axis.Y, Direction.EAST), Y_WEST(Direction.Axis.Y, Direction.WEST),
	Z_UP(Direction.Axis.Z, Direction.UP), Z_DOWN(Direction.Axis.Z, Direction.DOWN),
	Z_EAST(Direction.Axis.Z, Direction.EAST), Z_WEST(Direction.Axis.Z, Direction.WEST);

	public final Direction.Axis axis;
	public final Direction branch;

	TShape(Direction.Axis axis, Direction branch) {
		this.axis = axis;
		this.branch = branch;
	}

	/** Slot 0 = A (run, positive end), 1 = B (run, negative end), 2 = C (branch). */
	public Direction slot(int i) {
		return switch (i) {
			case 0 -> Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
			case 1 -> Direction.fromAxisAndDirection(axis, Direction.AxisDirection.NEGATIVE);
			default -> branch;
		};
	}

	/** Which slot faces {@code d}, or -1 if no arm faces that way. */
	public int slotOf(Direction d) {
		for (int i = 0; i < 3; i++) {
			if (slot(i) == d) {
				return i;
			}
		}
		return -1;
	}

	public static TShape of(Direction.Axis axis, Direction branch) {
		for (TShape s : values()) {
			if (s.axis == axis && s.branch == branch) {
				return s;
			}
		}
		throw new IllegalArgumentException(axis + "/" + branch);
	}

	@Override
	public String getSerializedName() {
		return name().toLowerCase(java.util.Locale.ROOT);
	}
}
