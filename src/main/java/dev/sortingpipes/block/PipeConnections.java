// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.fabricmc.fabric.api.transfer.v1.item.ItemStorage;
import net.minecraft.world.Container;
import net.minecraft.world.WorldlyContainerHolder;
import net.minecraft.world.level.Level;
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
		if (n.getBlock() instanceof ExtractorBlock) {
			return side.getOpposite() != n.getValue(PipeBlock.IN); // any face but the funnel (exit, or an inline feed)
		}
		if (n.getBlock() instanceof PipeBlock) {
			Direction back = side.getOpposite();
			return n.getValue(PipeBlock.IN) == back || n.getValue(PipeBlock.OUT) == back;
		}
		if (n.getBlock() instanceof TPieceBlock) {
			return TPieceBlock.hasArm(n, side.getOpposite());
		}
		BlockState self = level.getBlockState(pos);
		if (self.getBlock() instanceof ExtractorBlock && self.getValue(PipeBlock.IN) == side && isFillSource(level, npos)) {
			return true; // an extractor's funnel on a cauldron or hive
		}
		return isContainer(level, npos, side.getOpposite());
	}

	/** A block an extractor fills things from as they pass: a cauldron (buckets, bottles) or a hive (bottles, shears). */
	public static boolean isFillSource(BlockGetter level, BlockPos pos) {
		var b = level.getBlockState(pos).getBlock();
		return b instanceof net.minecraft.world.level.block.AbstractCauldronBlock
				|| b instanceof net.minecraft.world.level.block.BeehiveBlock;
	}

	/** Joined to another pipe or T piece through {@code side} (a pipe-to-pipe joint: no flange drawn). */
	public static boolean joinedToPipe(BlockGetter level, BlockPos pos, Direction side) {
		BlockState n = level.getBlockState(pos.relative(side));
		return (n.getBlock() instanceof PipeBlock || n.getBlock() instanceof TPieceBlock) && canConnect(level, pos, side);
	}

	/**
	 * Anything that holds items: a vanilla {@link Container} (chest, barrel, hopper, furnace, crafter...), a block
	 * like the composter, or another mod's block exposed through Fabric's item transfer API.
	 */
	public static boolean isContainer(BlockGetter level, BlockPos pos) {
		return isContainer(level, pos, null);
	}

	/** As {@link #isContainer(BlockGetter, BlockPos)}, checked through {@code face} when known (null: any face). */
	public static boolean isContainer(BlockGetter level, BlockPos pos, Direction face) {
		if (level.getBlockEntity(pos) instanceof Container) {
			return true;
		}
		BlockState state = level.getBlockState(pos);
		if (state.getBlock() instanceof WorldlyContainerHolder) {
			return true;
		}
		if (level instanceof Level world && !state.isAir()) {
			if (face != null) {
				return ItemStorage.SIDED.find(world, pos, state, null, face) != null;
			}
			for (Direction d : Direction.values()) {
				if (ItemStorage.SIDED.find(world, pos, state, null, d) != null) {
					return true;
				}
			}
		}
		return false;
	}
}
