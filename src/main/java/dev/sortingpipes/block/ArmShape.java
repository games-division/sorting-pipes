// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Direction;

/**
 * One way a junction piece can sit: its arm directions in slot order (T piece: 3 arms, see {@link TShape}; 4-way:
 * 4, see {@link CrossShape}; star: all 6). Each slot has its own flow block-state property and its own filters.
 */
public interface ArmShape {
	/** The arm directions in slot order. */
	Direction[] arms();

	default int armCount() {
		return arms().length;
	}

	/** The arm in slot {@code i}. */
	default Direction slot(int i) {
		return arms()[i];
	}

	/** Which slot faces {@code d}, or -1 if no arm faces that way. */
	default int slotOf(Direction d) {
		Direction[] a = arms();
		for (int i = 0; i < a.length; i++) {
			if (a[i] == d) {
				return i;
			}
		}
		return -1;
	}

	/** Does this shape have arms on exactly these directions (any order)? */
	default boolean hasExactly(Direction... dirs) {
		if (dirs.length != armCount()) {
			return false;
		}
		for (Direction d : dirs) {
			if (slotOf(d) < 0) {
				return false;
			}
		}
		return true;
	}

	/**
	 * Which slot of {@code next} each arm of {@code old} becomes: an arm whose direction is in both keeps it; the arms
	 * that move are paired with the new directions, preferring quarter turns over half turns (first such pairing in
	 * slot order). Both shapes have the same number of arms.
	 */
	static int[] armMap(ArmShape old, ArmShape next) {
		int n = old.armCount();
		int[] map = new int[n];
		List<Integer> moved = new ArrayList<>(n);
		List<Integer> freed = new ArrayList<>(n); // slots of next whose direction is new
		for (int i = 0; i < n; i++) {
			map[i] = next.slotOf(old.slot(i));
			if (map[i] < 0) {
				moved.add(i);
			}
			if (old.slotOf(next.slot(i)) < 0) {
				freed.add(i);
			}
		}
		int[] best = null;
		int bestHalfTurns = Integer.MAX_VALUE;
		for (int[] perm : permutations(freed.size())) {
			int halfTurns = 0;
			for (int k = 0; k < perm.length; k++) {
				if (old.slot(moved.get(k)) == next.slot(freed.get(perm[k])).getOpposite()) {
					halfTurns++;
				}
			}
			if (halfTurns < bestHalfTurns) {
				best = perm;
				bestHalfTurns = halfTurns;
			}
		}
		for (int k = 0; k < moved.size(); k++) {
			map[moved.get(k)] = freed.get(best[k]);
		}
		return map;
	}

	/** All orderings of 0..n-1, in lexicographic order (n is at most 3: two shapes share all but 3 arms at most). */
	private static List<int[]> permutations(int n) {
		List<int[]> out = new ArrayList<>();
		permute(new int[n], new boolean[n], 0, out);
		return out;
	}

	private static void permute(int[] cur, boolean[] used, int k, List<int[]> out) {
		if (k == cur.length) {
			out.add(cur.clone());
			return;
		}
		for (int i = 0; i < cur.length; i++) {
			if (!used[i]) {
				used[i] = true;
				cur[k] = i;
				permute(cur, used, k + 1, out);
				used[i] = false;
			}
		}
	}
}
