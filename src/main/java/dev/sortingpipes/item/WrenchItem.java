// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.item;

import dev.sortingpipes.block.ExtractorBlock;
import dev.sortingpipes.block.PipeBlock;
import dev.sortingpipes.block.JunctionBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Plumber's wrench: right-click a pipe, T piece or 4-way piece to step it through its shapes for the axis of the clicked face
 * (see PipeBlock#rotate, JunctionBlock#rotate), or an extractor to move its exit round (ExtractorBlock#moveExit); sneak
 * to step the other way. A wrenched T or 4-way piece keeps the shape you give it.
 */
public class WrenchItem extends Item {
	public WrenchItem(Properties props) {
		super(props);
	}

	@Override
	public InteractionResult useOn(UseOnContext ctx) {
		Level level = ctx.getLevel();
		BlockPos pos = ctx.getClickedPos();
		BlockState state = level.getBlockState(pos);
		Direction.Axis axis = ctx.getClickedFace().getAxis();
		boolean clockwise = !ctx.isSecondaryUseActive();
		if (state.getBlock() instanceof ExtractorBlock) {
			if (!level.isClientSide()) {
				ExtractorBlock.moveExit(level, pos, state, clockwise); // the funnel stays on its container
				level.playSound(null, pos, SoundEvents.COPPER_BULB_TURN_OFF, SoundSource.BLOCKS, 0.7f, 1.4f);
			}
			return InteractionResult.SUCCESS;
		}
		if (state.getBlock() instanceof JunctionBlock t) {
			if (!level.isClientSide()) {
				if (t.rotate(level, pos, state, axis, clockwise)) {
					level.playSound(null, pos, SoundEvents.COPPER_BULB_TURN_OFF, SoundSource.BLOCKS, 0.7f, 1.4f);
				} else if (ctx.getPlayer() != null) { // the star: an arm on every face, nothing to turn
					ctx.getPlayer().sendOverlayMessage(net.minecraft.network.chat.Component.translatable("sorting_pipes.status.wrench_star"));
				}
			}
			return InteractionResult.SUCCESS;
		}
		if (state.getBlock() instanceof PipeBlock) {
			if (!level.isClientSide()) {
				PipeBlock.rotate(level, pos, state, axis, clockwise);
				level.playSound(null, pos, SoundEvents.COPPER_BULB_TURN_OFF, SoundSource.BLOCKS, 0.7f, 1.4f);
			}
			return InteractionResult.SUCCESS;
		}
		return InteractionResult.PASS;
	}
}
