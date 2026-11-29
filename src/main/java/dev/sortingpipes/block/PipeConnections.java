// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.Container;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;

/** Shared rules for what a pipe piece can connect to. */
public final class PipeConnections {
	private PipeConnections() {}

	/**
	 * Can a piece at {@code pos} connect through its {@code side} face to whatever is next to it?
	 * Pipes connect through either of their two ends; T pieces only through an arm facing us;
	 * any block entity that is a vanilla {@link Container} (chest, barrel, hopper...) connects.
	 */
	public static boolean canConnect(BlockGetter level, BlockPos pos, Direction side) {
		BlockPos npos = pos.relative(side);
		BlockState n = level.getBlockState(npos);
		if (n.getBlock() instanceof PipeBlock) {
			Direction back = side.getOpposite();
			return n.getValue(PipeBlock.IN) == back || n.getValue(PipeBlock.OUT) == back;
		}
		if (n.getBlock() instanceof TPieceBlock) {
			return TPieceBlock.hasArm(n, side.getOpposite());
		}
		return isContainer(level, npos);
	}

	/** Joined to another pipe or T piece through {@code side} (a pipe-to-pipe joint: no flange drawn). */
	public static boolean joinedToPipe(BlockGetter level, BlockPos pos, Direction side) {
		BlockState n = level.getBlockState(pos.relative(side));
		return (n.getBlock() instanceof PipeBlock || n.getBlock() instanceof TPieceBlock) && canConnect(level, pos, side);
	}

	/** Any block entity that is a vanilla {@link Container} (chest, barrel, hopper, furnace...). */
	public static boolean isContainer(BlockGetter level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof Container;
	}
}
