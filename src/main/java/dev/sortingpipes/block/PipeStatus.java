// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import net.minecraft.util.StringRepresentable;

/** Exit indicator: green ok, amber jammed (full and stuck), red conflict, dark grey closed (redstone, unpowered). */
public enum PipeStatus implements StringRepresentable {
	OK("ok"),
	JAMMED("jammed"),
	CONFLICT("conflict"),
	/** Redstone-controlled and unpowered: items wait, an extractor doesn't pull (dark grey dot). */
	CLOSED("closed");

	private final String name;

	PipeStatus(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return name;
	}

	/** By serialized name; unknown names read as OK. */
	public static PipeStatus byName(String name) {
		for (PipeStatus p : values()) {
			if (p.getSerializedName().equals(name)) {
				return p;
			}
		}
		return OK;
	}
}
