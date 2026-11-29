// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import net.minecraft.util.StringRepresentable;

/** Indicator colour on a pipe/T exit: green (ok), amber (jammed: full and can't pass items on), red (conflict). */
public enum PipeStatus implements StringRepresentable {
	OK("ok"),
	JAMMED("jammed"),
	CONFLICT("conflict");

	private final String name;

	PipeStatus(String name) {
		this.name = name;
	}

	@Override
	public String getSerializedName() {
		return name;
	}
}
