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
 * 4-way and star (0.10.0): a hub diagram with a tab per arm (arms drawn where they point: up, down, west, east, and
 * north / south as diagonals going into / out of the screen); the selected arm's filter grid, pager and crafter
 * pattern tile are shown beside it, one arm at a time.
 *
 * @param pos       the block
 * @param mode      0 = T piece (three arms), 1 = extractor (one grid), 2 = plain pipe (upgrade slot only),
 *                  3 = 4-way piece (four arms), 4 = star piece (six arms)
 * @param dirs      per arm slot (a, b, c...): Direction ordinal of that arm (3 bits each)
 * @param flows     per arm slot: 0 = in (greyed, no filter), 1 = out
 */
public record FilterLayout(BlockPos pos, int mode, int dirs, int flows) {
	public static final StreamCodec<ByteBuf, FilterLayout> STREAM_CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, FilterLayout::pos,
			ByteBufCodecs.VAR_INT, FilterLayout::mode,
			ByteBufCodecs.VAR_INT, FilterLayout::dirs,
			ByteBufCodecs.VAR_INT, FilterLayout::flows,
			FilterLayout::new);

	public static final int COLS = 3;
	public static final int ROWS = 2;
	public static final int PER_PAGE = COLS * ROWS; // 3 x 2 grid
	public static final int PAGES = 10;             // 60 filter items per arm
	/** Storage stride per arm in the block entity (unchanged since 0.6.1, so saved filters keep their places). */
	public static final int PER_ARM = 64;
	public static final int SLOT = 18;
	public static final int GRID_W = COLS * SLOT;
	public static final int GRID_H = ROWS * SLOT;

	// Panel geometry (pixels inside the screen image).
	public static final int T_WIDTH = 200;
	/** Extra height on every panel for the contents row (above "Inventory"). */
	public static final int CONTENTS_H = 28;
	public static final int T_HEIGHT = 194 + CONTENTS_H;
	public static final int X_WIDTH = 176;
	public static final int X_HEIGHT = 154 + CONTENTS_H;
	public static final int PAGER = 10; // each small page button is 10 x 10
	public static final int P_WIDTH = 176;
	public static final int P_HEIGHT = 134 + CONTENTS_H;
	public static final int J_WIDTH = 200;
	public static final int J_HEIGHT = 184 + CONTENTS_H;
	/** Junction menu: centre of the hub diagram, and the size of an arm tab. */
	public static final int HUB_X = 50, HUB_Y = 56, TAB = 14;
	public static final int T = 0, EXTRACTOR = 1, PIPE = 2, CROSS = 3, STAR = 4;
	/** Most arms any piece has (the star). */
	public static final int MAX_ARMS = 6;

	/** 4-way or star: one arm's filter at a time, picked on the hub diagram. */
	public boolean junction() {
		return mode == CROSS || mode == STAR;
	}

	/** Junction menu: top-left of the tab for arm slot i, placed where the arm points (see the class comment). */
	public int tabX(int arm) {
		int[] dx = {0, 0, 21, -21, -24, 24}; // down, up, north, south, west, east
		return HUB_X + dx[dir(arm)] - TAB / 2;
	}

	public int tabY(int arm) {
		int[] dy = {24, -24, -21, 21, 0, 0};
		return HUB_Y + dy[dir(arm)] - TAB / 2;
	}

	public boolean extractor() {
		return mode == EXTRACTOR;
	}

	public boolean pipe() {
		return mode == PIPE;
	}

	/** Top-left of the upgrade (redstone) slot: T = on the hub, extractor = left of its grid, pipe = centred. */
	public int upgradeX() {
		return switch (mode) {
			case T -> T_WIDTH / 2 - SLOT / 2;
			case CROSS, STAR -> HUB_X - SLOT / 2;
			case EXTRACTOR -> gridX(0) - 30;
			default -> P_WIDTH / 2 - SLOT / 2;
		};
	}

	public int upgradeY() {
		return switch (mode) {
			case T, EXTRACTOR -> gridY(0) + GRID_H / 2 - SLOT / 2;
			case CROSS, STAR -> HUB_Y - SLOT / 2;
			default -> 22;
		};
	}

	public int arms() {
		return switch (mode) {
			case T -> 3;
			case CROSS -> 4;
			case STAR -> 6;
			case EXTRACTOR -> 1;
			default -> 0;
		};
	}

	/** Direction ordinal of arm slot i (packed 3 bits per arm). */
	public int dir(int arm) {
		return (dirs >> (arm * 3)) & 7;
	}

	public boolean isOut(int arm) {
		return (mode != T && !junction()) || ((flows >> arm) & 1) == 1;
	}

	public int width() {
		return switch (mode) { case T -> T_WIDTH; case CROSS, STAR -> J_WIDTH; case EXTRACTOR -> X_WIDTH; default -> P_WIDTH; };
	}

	public int height() {
		return switch (mode) { case T -> T_HEIGHT; case CROSS, STAR -> J_HEIGHT; case EXTRACTOR -> X_HEIGHT; default -> P_HEIGHT; };
	}

	/** Top-left of arm slot i's 3x2 grid. Slot a (run +) = right, b (run -) = left, c (branch) = below the hub. */
	public int gridX(int arm) {
		if (mode == EXTRACTOR) {
			return (X_WIDTH - GRID_W) / 2;
		}
		if (junction()) {
			return 100; // every arm's grid in the same place: only the selected arm's is shown
		}
		return switch (arm) {
			case 0 -> T_WIDTH - 22 - GRID_W;   // right arm, pager outside it
			case 1 -> 22;                      // left arm, pager outside it
			default -> (T_WIDTH - GRID_W) / 2; // branch, under the hub
		};
	}

	public int gridY(int arm) {
		if (mode == EXTRACTOR) {
			return 18;
		}
		if (junction()) {
			return 32;
		}
		return arm == 2 ? 58 : 18;
	}

	/** Top-left of arm i's pager (back above forward), on the grid's outer side (left arm: left; others: right). */
	public int pagerX(int arm) {
		if (mode == T && arm == 1) {
			return gridX(arm) - PAGER - 3;
		}
		return gridX(arm) + GRID_W + 3;
	}

	public int pagerY(int arm) {
		return gridY(arm) + (GRID_H - 2 * PAGER - 2) / 2;
	}

	/** Contents row (4 slots, take-only), centred above the inventory label. */
	public int contentsX() {
		return (width() - 4 * SLOT) / 2;
	}

	public int contentsY() {
		return invY() - 11 - SLOT - 4;
	}

	/** Crafter-pattern display slots: one per arm on a T, 4-way or star piece, one for a pipe's or extractor's exit. */
	public int patterns() {
		return mode == T || junction() ? arms() : 1;
	}

	/**
	 * Top-left of pattern slot p, next to that exit's filter area (never in it). T piece: right and left arms under the
	 * outer end of their grid, the branch left of its grid (bottom-aligned; its pager is on the right). Extractor: right
	 * of the grid and pager, mirroring the upgrade slot. Pipe: on the run, towards the exit side of the upgrade slot.
	 */
	public int patternX(int p) {
		return switch (mode) {
			case T -> switch (p) {
				case 0 -> gridX(0) + GRID_W - SLOT;
				case 1 -> gridX(1);
				default -> gridX(2) - 4 - SLOT;
			};
			case EXTRACTOR, CROSS, STAR -> gridX(p) + GRID_W + 20;
			default -> upgradeX() + SLOT + 30;
		};
	}

	public int patternY(int p) {
		return switch (mode) {
			case T -> p == 2 ? gridY(2) + GRID_H - SLOT : gridY(p) + GRID_H + 4;
			case CROSS, STAR -> gridY(p) + (GRID_H - SLOT) / 2;
			default -> upgradeY();
		};
	}

	/** Player inventory top-left. */
	public int invX() {
		return (width() - 9 * SLOT) / 2;
	}

	public int invY() {
		return height() - 84;
	}

	public static int packDirs(int... dirs) {
		int packed = 0;
		for (int i = 0; i < dirs.length; i++) {
			packed |= dirs[i] << (3 * i);
		}
		return packed;
	}
}
