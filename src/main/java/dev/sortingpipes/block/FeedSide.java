// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import net.minecraft.core.Direction;
import net.minecraft.util.StringRepresentable;

/** The side an inline extractor is fed through by an upstream pipe (or none). */
public enum FeedSide implements StringRepresentable {
	NONE(null), DOWN(Direction.DOWN), UP(Direction.UP), NORTH(Direction.NORTH), SOUTH(Direction.SOUTH),
	WEST(Direction.WEST), EAST(Direction.EAST);

	private final Direction dir;

	FeedSide(Direction dir) {
		this.dir = dir;
	}

	/** The direction, or null for NONE. */
	public Direction dir() {
		return dir;
	}

	public static FeedSide of(Direction d) {
		return d == null ? NONE : values()[d.ordinal() + 1];
	}

	@Override
	public String getSerializedName() {
		return name().toLowerCase(java.util.Locale.ROOT);
	}
}
