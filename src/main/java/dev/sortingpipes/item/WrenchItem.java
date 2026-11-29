// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.item;

import dev.sortingpipes.block.ExtractorBlock;
import dev.sortingpipes.block.PipeBlock;
import dev.sortingpipes.block.TPieceBlock;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Plumber's wrench: right-click a pipe or T piece to turn it a quarter turn (clockwise) around the axis of the
 * clicked face; sneak to turn it the other way. A wrenched T piece keeps the orientation you give it.
 */
public class WrenchItem extends Item {
	public WrenchItem(Properties props) {
		super(props);
	}

	/** Rotate {@code d} a quarter turn around {@code axis} (directions along the axis don't move). */
	public static Direction turn(Direction d, Direction.Axis axis, boolean clockwise) {
		if (d.getAxis() == axis) {
			return d;
		}
		return clockwise ? d.getClockWise(axis) : d.getCounterClockWise(axis);
	}

	@Override
	public InteractionResult useOn(UseOnContext ctx) {
		Level level = ctx.getLevel();
		BlockPos pos = ctx.getClickedPos();
		BlockState state = level.getBlockState(pos);
		Direction.Axis axis = ctx.getClickedFace().getAxis();
		boolean clockwise = !ctx.isSecondaryUseActive();
		if (state.getBlock() instanceof ExtractorBlock) {
			if (!level.isClientSide() && ctx.getPlayer() != null) {
				ctx.getPlayer().sendOverlayMessage(Component.translatable("sorting_pipes.wrench.extractor"));
			}
			return InteractionResult.SUCCESS;
		}
		if (state.getBlock() instanceof TPieceBlock t) {
			if (!level.isClientSide()) {
				t.rotate(level, pos, state, axis, clockwise);
				level.playSound(null, pos, SoundEvents.COPPER_BULB_TURN_OFF, SoundSource.BLOCKS, 0.7f, 1.4f);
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
