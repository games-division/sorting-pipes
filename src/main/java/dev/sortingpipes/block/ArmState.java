// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import net.minecraft.util.StringRepresentable;

/** One face of a T piece: no arm, an arm joined to a pipe/T (no flange), or an arm with a flange (open/container). */
public enum ArmState implements StringRepresentable {
	NONE("none"),
	JOINED("joined"),
	OPEN("open");

	private final String name;

	ArmState(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
