// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes;

import java.util.HashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;

/** A few blocks (and block entities) in empty air: enough for the neighbour checks that only read blocks. */
public final class TestWorld implements BlockGetter {
	private final Map<BlockPos, BlockState> blocks = new HashMap<>();
	private final Map<BlockPos, BlockEntity> entities = new HashMap<>();

	public TestWorld set(BlockPos pos, BlockState state) {
		blocks.put(pos, state);
		return this;
	}

	public TestWorld set(BlockPos pos, BlockEntity be) {
		blocks.put(pos, be.getBlockState());
		entities.put(pos, be);
		return this;
	}

	@Override
	public BlockEntity getBlockEntity(BlockPos pos) {
		return entities.get(pos);
	}

	@Override
	public BlockState getBlockState(BlockPos pos) {
		return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
	}

	@Override
	public FluidState getFluidState(BlockPos pos) {
		return getBlockState(pos).getFluidState();
	}

	@Override
	public int getHeight() {
		return 384;
	}

	@Override
	public int getMinY() {
		return -64;
	}
}
