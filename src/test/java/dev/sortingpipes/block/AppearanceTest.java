// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.sortingpipes.TestGame;
import dev.sortingpipes.TestWorld;
import dev.sortingpipes.registry.ModBlocks;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Every piece in every state can be drawn: its look works out, using only part models the client has baked. */
class AppearanceTest {
	private static final Set<String> BAKED = new HashSet<>(Appearance.ALL_MODELS);

	@BeforeAll
	static void start() {
		TestGame.start();
	}

	private static List<Block> pieces() {
		return List.of(ModBlocks.COPPER_PIPE, ModBlocks.COPPER_T_PIECE, ModBlocks.COPPER_CROSS_PIECE,
				ModBlocks.COPPER_STAR_PIECE, ModBlocks.COPPER_EXTRACTOR, ModBlocks.COPPER_SWITCHABLE_EXTRACTOR);
	}

	@Test
	void everyStateBesideEveryKindOfNeighbour() {
		List<BlockState> neighbours = List.of(Blocks.AIR.defaultBlockState(), Blocks.HOPPER.defaultBlockState(),
				ModBlocks.COPPER_PIPE.defaultBlockState(), ModBlocks.COPPER_STAR_PIECE.defaultBlockState(),
				ModBlocks.COPPER_EXTRACTOR.defaultBlockState());
		BlockPos pos = BlockPos.ZERO;
		for (BlockState n : neighbours) {
			TestWorld world = new TestWorld();
			for (Direction d : Direction.values()) {
				world.set(pos.relative(d), n);
			}
			for (Block piece : pieces()) {
				for (BlockState s : piece.getStateDefinition().getPossibleStates()) {
					world.set(pos, s);
					List<Appearance.Part> parts = Appearance.compute(world, pos, s).parts();
					assertFalse(parts.isEmpty(), () -> "nothing to draw for " + s + " beside " + n);
					for (Appearance.Part p : parts) {
						assertTrue(BAKED.contains(p.model()), () -> p + " isn't baked (" + s + " beside " + n + ")");
					}
				}
			}
		}
	}
}
