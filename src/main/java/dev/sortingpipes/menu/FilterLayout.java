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
 * menu (slot positions) and screen (drawing).
 * <p>
 * Every menu (0.10.2; 4-way and star since 0.10.1) has the same "hub and panels" layout: a copper hub in the middle
 * column holds the redstone slot, and each end of the piece gets a <b>panel</b> in a left or right column beside it,
 * joined to the hub by a short pipe. A panel: a label line (direction and role; page buttons at its right end), under
 * it one row (an exit's filter as 6 tiles, or a strip for an end without a filter), and the crafter pattern tile on the
 * panel's outer side. Panels, by piece:
 * <ul>
 *   <li>T: arm a (run +) right, arm b (run -) left, both level with the hub (the run goes straight through it); the
 *   branch (arm c) below the right arm, its pipe going down out of the hub and across.</li>
 *   <li>4-way / star: arms placed where they point (axis gizmo seen from the front, north up-right, south down-left):
 *   the leftmost half in the left column, each column top to bottom.</li>
 *   <li>Extractor: the exit (filter) right, the funnel (where items come from) left, drawn as a funnel on the hub.</li>
 *   <li>Pipe: the out end right (a short strip; its crafter tile when it feeds one), the in end left. No filter.</li>
 * </ul>
 * Panel p is arm p for the T, 4-way, star and the extractor's exit (panel 0); the extractor's funnel and the pipe's
 * in end are panel 1, the pipe's out end panel 0 (so crafter pattern slot p is always on panel p).
 *
 * @param pos       the block
 * @param mode      0 = T piece (three arms), 1 = extractor (one grid), 2 = plain pipe (upgrade slot only),
 *                  3 = 4-way piece (four arms), 4 = star piece (six arms)
 * @param dirs      per panel (a, b, c...): Direction ordinal of that end (3 bits each); extractor and pipe: out, in
 * @param flows     per arm slot: 0 = in (greyed, no filter), 1 = out
 */
public record FilterLayout(BlockPos pos, int mode, int dirs, int flows) {
	public static final StreamCodec<ByteBuf, FilterLayout> STREAM_CODEC = StreamCodec.composite(
			BlockPos.STREAM_CODEC, FilterLayout::pos,
			ByteBufCodecs.VAR_INT, FilterLayout::mode,
			ByteBufCodecs.VAR_INT, FilterLayout::dirs,
			ByteBufCodecs.VAR_INT, FilterLayout::flows,
			FilterLayout::new);

	/** One row of 6 filter tiles per page (the old 3 x 2 grid, turned). */
	public static final int COLS = 6;
	public static final int PER_PAGE = 6;
	public static final int PAGES = 10;             // 60 filter items per arm
	/** Storage stride per arm in the block entity (unchanged since 0.6.1, so saved filters keep their places). */
	public static final int PER_ARM = 64;
	public static final int SLOT = 18;
	/** A filter row's width and height. */
	public static final int ROW_W = COLS * SLOT;
	public static final int ROW_H = SLOT;
	public static final int PAGER = 10; // each small page button is 10 x 10

	/** Width of most menus (two panel columns and the hub column), and of the pipe's (short strips). */
	public static final int WIDE = 320;
	public static final int PIPE_ROW_W = 60;
	public static final int PIPE_WIDTH = 2 * (6 + 22 + 2 + PIPE_ROW_W) + 44;
	/** Left column's row x: margin, pattern tile and frame, gap. */
	public static final int LEFT_X = 6 + 22 + 2;
	/** Top of the first panel, the label line above each row, and the row pitch (star / everything else). */
	public static final int TOP = 16, LABEL = 11, STAR_PITCH = 31, PITCH = 40;
	public static final int T = 0, EXTRACTOR = 1, PIPE = 2, CROSS = 3, STAR = 4;
	/** Most arms any piece has (the star). */
	public static final int MAX_ARMS = 6;

	/** 4-way or star piece. */
	public boolean junction() {
		return mode == CROSS || mode == STAR;
	}

	public boolean extractor() {
		return mode == EXTRACTOR;
	}

	public boolean pipe() {
		return mode == PIPE;
	}

	/** Arms with a filter slot set (T 3, 4-way 4, star 6, extractor 1, pipe 0). */
	public int arms() {
		return switch (mode) {
			case T -> 3;
			case CROSS -> 4;
			case STAR -> 6;
			case EXTRACTOR -> 1;
			default -> 0;
		};
	}

	/** Panels: one per arm, plus the extractor's funnel; the pipe's out and in ends. */
	public int panels() {
		return mode == EXTRACTOR || mode == PIPE ? 2 : arms();
	}

	/** Direction ordinal of panel / arm slot i (packed 3 bits each). */
	public int dir(int panel) {
		return (dirs >> (panel * 3)) & 7;
	}

	/** Arm i is an exit (has a filter). The extractor's one arm always is. */
	public boolean isOut(int arm) {
		return arm < arms() && (mode == EXTRACTOR || ((flows >> arm) & 1) == 1);
	}

	/** Panel p is an end where items come in (no filter, no crafter): IN arms, the funnel, the pipe's in end. */
	public boolean panelIn(int p) {
		return mode == EXTRACTOR || mode == PIPE ? p == 1 : !isOut(p);
	}

	/** Panel p shows a filter row (an exit arm). */
	public boolean panelFilter(int p) {
		return p < arms() && isOut(p);
	}

	/** Gizmo position of each direction (down, up, north, south, west, east): north up-right, south down-left. */
	private static final int[] GIZMO_X = {0, 0, 21, -21, -24, 24};
	private static final int[] GIZMO_Y = {24, -24, -21, 21, 0, 0};

	/** Where panel p goes, as side * 3 + row (side 0 = left column, 1 = right). See the class comment. */
	public int place(int p) {
		if (mode == T) {
			return switch (p) { case 0 -> 3; case 1 -> 0; default -> 4; };
		}
		if (!junction()) {
			return p == 0 ? 3 : 0;
		}
		int n = arms();
		java.util.Comparator<Integer> byX = java.util.Comparator.<Integer>comparingInt(a -> GIZMO_X[dir(a)])
				.thenComparingInt(a -> GIZMO_Y[dir(a)]);
		java.util.Comparator<Integer> byY = java.util.Comparator.<Integer>comparingInt(a -> GIZMO_Y[dir(a)])
				.thenComparingInt(a -> GIZMO_X[dir(a)]);
		java.util.List<Integer> all = new java.util.ArrayList<>();
		for (int i = 0; i < n; i++) {
			all.add(i);
		}
		all.sort(byX);
		int side = all.indexOf(p) < n / 2 ? 0 : 1;
		java.util.List<Integer> column = new java.util.ArrayList<>(side == 0 ? all.subList(0, n / 2) : all.subList(n / 2, n));
		column.sort(byY);
		return side * 3 + column.indexOf(p);
	}

	/** Is panel p in the left column? */
	public boolean leftSide(int p) {
		return place(p) < 3;
	}

	/** Rows of panels (4-way 2, star 3, T 2, extractor and pipe 1). */
	public int rows() {
		return switch (mode) {
			case CROSS, STAR -> arms() / 2;
			case T -> 2;
			default -> 1;
		};
	}

	/** Top of row r's panels (the label line; the row starts {@link #LABEL} below). */
	public int panelTop(int row) {
		return TOP + row * (mode == STAR ? STAR_PITCH : PITCH);
	}

	/** Top of panel p. */
	public int armTop(int p) {
		return panelTop(place(p) % 3);
	}

	/** Centre of the hub: the middle column; level with the first row, or between the rows on a 4-way / star. */
	public int hubX() {
		return width() / 2;
	}

	public int hubY() {
		int last = junction() ? rows() - 1 : 0;
		return (panelTop(0) + panelTop(last)) / 2 + LABEL + SLOT / 2;
	}

	/** Width of a panel's row (a filter row, or the pipe's shorter strips). */
	public int rowW() {
		return mode == PIPE ? PIPE_ROW_W : ROW_W;
	}

	/** Top-left of the redstone slot: in the hub. */
	public int upgradeX() {
		return hubX() - SLOT / 2;
	}

	public int upgradeY() {
		return hubY() - SLOT / 2;
	}

	public int width() {
		return mode == PIPE ? PIPE_WIDTH : WIDE;
	}

	/** Last row's tile frame (2 below the row), a 2 px gap, then the inventory label and inventory. */
	public int height() {
		return panelTop(rows() - 1) + LABEL + SLOT + 2 + 2 + 11 + 84;
	}

	/** Top-left of panel p's row (arm p's filter tiles). */
	public int gridX(int p) {
		return leftSide(p) ? LEFT_X : width() - LEFT_X - rowW();
	}

	public int gridY(int p) {
		return armTop(p) + LABEL;
	}

	/** Top-left of arm i's back button; the forward button is {@link #PAGER} + 2 to its right. End of the label line. */
	public int pagerX(int arm) {
		return gridX(arm) + rowW() - 2 * PAGER - 2;
	}

	public int pagerY(int arm) {
		return armTop(arm);
	}

	/** Top-left of arm i's Allow / Block toggle (0.10.5): on the label line, just left of the page buttons. */
	public int toggleX(int arm) {
		return pagerX(arm) - PAGER - 2;
	}

	public int toggleY(int arm) {
		return pagerY(arm);
	}

	/** Gap between the inventory and the contents column. */
	public static final int CONTENTS_GAP = 6;
	/** Copper casing either side of the contents column, and the pipe stubs above and below it. */
	public static final int CASING = 2, STUB_W = 16, STUB_TOP_H = 9, STUB_BOTTOM_H = 8;

	/**
	 * Contents column (0.10.3; 4 slots, take-only), right of the player inventory: drawn as a short length of pipe that
	 * items flow down through (0.10.4): a pipe start above, an outlet below, copper casing along the sides. The oldest
	 * item (next to leave) is at the bottom: slot i (0 = oldest) sits in position 3 - i. Inventory and column are
	 * centred together.
	 */
	public int contentsX() {
		return invX() + 9 * SLOT + CONTENTS_GAP;
	}

	public int contentsY(int i) {
		return invY() + (3 - i) * SLOT;
	}

	/** Left of the pipe start above the column (on the "Inventory" label's line) and of the outlet below it. */
	public int stubX() {
		return contentsX() + (SLOT - STUB_W) / 2;
	}

	public int stubTopY() {
		return invY() - STUB_TOP_H;
	}

	public int stubBottomY() {
		return invY() + 4 * SLOT;
	}

	/** Crafter-pattern display slots: one per arm on a T, 4-way or star piece, one for a pipe's or extractor's exit. */
	public int patterns() {
		return mode == T || junction() ? arms() : 1;
	}

	/** Top-left of pattern slot p: on panel p's outer side, level with its row (frame 2 px off the row). */
	public int patternX(int p) {
		return leftSide(p) ? gridX(p) - 22 : gridX(p) + rowW() + 4;
	}

	public int patternY(int p) {
		return gridY(p);
	}

	/** Player inventory top-left: inventory plus the contents column beside it, centred. */
	public int invX() {
		return (width() - (9 * SLOT + CONTENTS_GAP + SLOT)) / 2;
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
