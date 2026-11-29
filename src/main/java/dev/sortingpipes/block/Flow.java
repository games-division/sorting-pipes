// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import net.minecraft.util.StringRepresentable;

/** Direction of an arm relative to its piece: items come IN through it, or go OUT through it. */
public enum Flow implements StringRepresentable {
	IN("in"),
	OUT("out");

	private final String name;

	Flow(String name) {
		this.name = name;
	}

	public Flow flipped() {
		return this == IN ? OUT : IN;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
