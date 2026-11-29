// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.menu;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * What the filter screen needs to know, sent to the client when the menu opens, plus the panel geometry shared by
 * menu (slot positions) and screen (drawing). T piece: run drawn left/right, branch drawn below the hub, always.
 *
 * @param pos       the block
 * @param extractor true = single filter grid (extractor), false = T piece (three arms)
 * @param dirs      per arm slot (a, b, c): Direction ordinal of that arm
 * @param flows     per arm slot: 0 = in (greyed, no filter), 1 = out
 */
public record FilterLayout(BlockPos pos, boolean extractor, int dirs, int flows) {
	public static final StreamCodec<ByteBuf, FilterLayout> STREAM_CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, FilterLayout::pos,
			ByteBufCodecs.BOOL, FilterLayout::extractor,
			ByteBufCodecs.VAR_INT, FilterLayout::dirs,
			ByteBufCodecs.VAR_INT, FilterLayout::flows,
			FilterLayout::new);

	public static final int PER_PAGE = 16;   // 4 x 4 grid
	public static final int PAGES = 4;
	public static final int PER_ARM = PER_PAGE * PAGES; // 64 filter items per arm
	public static final int SLOT = 18;

	// Panel geometry (pixels inside the screen image).
	public static final int T_WIDTH = 232;
	public static final int T_HEIGHT = 298;
	public static final int X_WIDTH = 176;
	public static final int X_HEIGHT = 214;

	public int arms() {
		return extractor ? 1 : 3;
	}

	/** Direction ordinal of arm slot i (packed 3 bits per arm). */
	public int dir(int arm) {
		return (dirs >> (arm * 3)) & 7;
	}

	public boolean isOut(int arm) {
		return extractor || ((flows >> arm) & 1) == 1;
	}

	public int width() {
		return extractor ? X_WIDTH : T_WIDTH;
	}

	public int height() {
		return extractor ? X_HEIGHT : T_HEIGHT;
	}

	/** Top-left of arm slot i's 4x4 grid. Slot a (run +) = right, b (run -) = left, c (branch) = below the hub. */
	public int gridX(int arm) {
		if (extractor) {
			return (X_WIDTH - 4 * SLOT) / 2;
		}
		return switch (arm) {
			case 0 -> T_WIDTH - 10 - 4 * SLOT;
			case 1 -> 10;
			default -> (T_WIDTH - 4 * SLOT) / 2;
		};
	}

	public int gridY(int arm) {
		if (extractor) {
			return 30;
		}
		return arm == 2 ? 140 : 30;
	}

	/** Player inventory top-left. */
	public int invX() {
		return (width() - 9 * SLOT) / 2;
	}

	public int invY() {
		return height() - 84;
	}

	public static int packDirs(int a, int b, int c) {
		return a | (b << 3) | (c << 6);
	}
}
