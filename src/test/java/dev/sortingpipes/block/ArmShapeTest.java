// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

import java.util.Arrays;
import java.util.List;
import net.minecraft.core.Direction;
import org.junit.jupiter.api.Test;

/** README / DESIGN.md: arms that stay keep their flow and filters; a moved arm takes its own along. */
class ArmShapeTest {
	private static void checkMap(ArmShape old, ArmShape next) {
		int[] map = ArmShape.armMap(old, next);
		int[] sorted = map.clone();
		Arrays.sort(sorted);
		int[] identity = new int[old.armCount()];
		Arrays.setAll(identity, i -> i);
		assertArrayEquals(identity, sorted, old + " -> " + next + ": every arm lands in its own slot");
		for (int i = 0; i < old.armCount(); i++) {
			if (next.slotOf(old.slot(i)) >= 0) {
				assertSame(old.slot(i), next.slot(map[i]), old + " -> " + next + ": an arm that stays keeps its direction");
			}
		}
	}

	@Test
	void everyTAndCrossChangeIsAPermutationThatKeepsStayingArms() {
		for (List<? extends ArmShape> shapes : List.of(List.of(TShape.values()), List.of(CrossShape.values()))) {
			for (ArmShape a : shapes) {
				for (ArmShape b : shapes) {
					checkMap(a, b);
				}
			}
		}
	}

	@Test
	void sameShapeMapsToItself() {
		assertArrayEquals(new int[]{0, 1, 2}, ArmShape.armMap(TShape.CORNER_UP_NORTH_EAST, TShape.CORNER_UP_NORTH_EAST));
	}

	@Test
	void movedArmsPreferQuarterTurns() {
		// X_UP (east, west, up) -> CORNER_DOWN_NORTH_WEST (west, north, down): west stays; east and up move to north
		// and down. East -> down and up -> north are quarter turns; up -> down would be a half turn.
		int[] map = ArmShape.armMap(TShape.X_UP, TShape.CORNER_DOWN_NORTH_WEST);
		assertSame(Direction.DOWN, TShape.CORNER_DOWN_NORTH_WEST.slot(map[0]), "east arm");
		assertSame(Direction.WEST, TShape.CORNER_DOWN_NORTH_WEST.slot(map[1]), "west arm stays");
		assertSame(Direction.NORTH, TShape.CORNER_DOWN_NORTH_WEST.slot(map[2]), "up arm");
	}

	@Test
	void halfTurnOnlyWhenThereIsNoOtherWay() {
		int[] map = ArmShape.armMap(TShape.Z_EAST, TShape.Z_WEST);
		assertArrayEquals(new int[]{0, 1, 2}, map);
		assertEquals(Direction.WEST, TShape.Z_WEST.slot(map[2]));
	}
}
