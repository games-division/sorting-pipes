// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import dev.sortingpipes.block.entity.PipeNodeBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * An extractor with an on/off switch on its body. Everything else is the extractor's (filter, upgrade slot, contents,
 * oxidation, reversing, wrench). Switched off, it neither pulls nor passes items on (grey closed status); switched on,
 * the extractor's redstone rule still applies. The switch's on/off lives in the block entity, and the side it sits on
 * is derived (the first free side), so the block states stay the extractor's IN + OUT (DESIGN.md section 12).
 */
public class SwitchableExtractorBlock extends ExtractorBlock {
	private static final Direction[] SWITCH_ORDER = {Direction.UP, Direction.NORTH, Direction.EAST, Direction.SOUTH,
			Direction.WEST, Direction.DOWN};

	public SwitchableExtractorBlock(BlockBehaviour.Properties props) {
		super(props);
	}

	/** The side the switch sits on: the first of up, north, east, south, west, down not used by the funnel, exit or feed. */
	public static Direction switchSide(BlockGetter level, BlockPos pos, BlockState state) {
		Direction in = state.getValue(IN);
		Direction out = state.getValue(OUT);
		Direction feed = feedSide(level, pos, state);
		for (Direction d : SWITCH_ORDER) {
			if (d != in && d != out && d != feed) {
				return d;
			}
		}
		return in.getOpposite(); // unreachable: at most 3 of the 6 sides are used
	}

	/** The switch's box (housing + lever) on side {@code d}: 6x6 across, from the core face out to 1 px short of the edge. */
	private static VoxelShape switchShape(Direction d) {
		return switch (d) {
			case NORTH -> Block.box(5, 5, 0.5, 11, 11, 5);
			case SOUTH -> Block.box(5, 5, 11, 11, 11, 15.5);
			case WEST -> Block.box(0.5, 5, 5, 5, 11, 11);
			case EAST -> Block.box(11, 5, 5, 15.5, 11, 11);
			case DOWN -> Block.box(5, 0.5, 5, 11, 5, 11);
			case UP -> Block.box(5, 11, 5, 11, 15.5, 11);
		};
	}

	/** Did this click land on the switch? (A little slack, so a click on its edge counts.) */
	public static boolean hitsSwitch(BlockGetter level, BlockPos pos, BlockState state, Vec3 hit) {
		Vec3 local = hit.subtract(pos.getX(), pos.getY(), pos.getZ());
		return switchShape(switchSide(level, pos, state)).bounds().inflate(0.02).contains(local);
	}

	/** Flip the switch: lever click (as a vanilla lever), and the status straight away. */
	public static void toggle(Level level, BlockPos pos, Player player) {
		if (!(level.getBlockEntity(pos) instanceof PipeNodeBlockEntity be)) {
			return;
		}
		boolean on = !be.isSwitchedOn();
		be.setSwitchedOn(on);
		level.playSound(null, pos, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.3f, on ? 0.6f : 0.5f);
		if (player != null) {
			player.sendOverlayMessage(Component.translatable(on ? "sorting_pipes.switch.on" : "sorting_pipes.switch.off")
					.append(" · ").append(status(level, pos, level.getBlockState(pos))));
		}
	}

	/** Right-click on the switch toggles it; anywhere else, the extractor's own right-click (reverse / menu). */
	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (!player.isSecondaryUseActive() && hitsSwitch(level, pos, state, hit.getLocation())) {
			if (!level.isClientSide()) {
				toggle(level, pos, player);
			}
			return level.isClientSide() ? InteractionResult.SUCCESS : InteractionResult.SUCCESS_SERVER;
		}
		return super.useWithoutItem(state, level, pos, player, hit);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
		return Shapes.or(super.getShape(state, level, pos, ctx), switchShape(switchSide(level, pos, state)));
	}
}
