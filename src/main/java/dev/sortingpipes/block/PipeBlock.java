// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import java.util.EnumMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A straight, directional copper pipe. Items flow towards {@link #FLOW}.
 * Thin tube (6 px) with a flanged rim (8 px) at each end, along the flow axis.
 */
public class PipeBlock extends Block {
	/** The direction items travel in. The pipe's axis is this direction's axis. */
	public static final EnumProperty<Direction> FLOW = EnumProperty.create("flow", Direction.class);
	/** True when a connected pipe on the same line points the opposite way (red arrow). */
	public static final BooleanProperty CONFLICT = BooleanProperty.create("conflict");

	private static final Map<Direction.Axis, VoxelShape> SHAPES = new EnumMap<>(Direction.Axis.class);
	static {
		SHAPES.put(Direction.Axis.Z, Shapes.or(Block.box(5, 5, 0, 11, 11, 16),
				Block.box(4, 4, 0, 12, 12, 2), Block.box(4, 4, 14, 12, 12, 16)));
		SHAPES.put(Direction.Axis.X, Shapes.or(Block.box(0, 5, 5, 16, 11, 11),
				Block.box(0, 4, 4, 2, 12, 12), Block.box(14, 4, 4, 16, 12, 12)));
		SHAPES.put(Direction.Axis.Y, Shapes.or(Block.box(5, 0, 5, 11, 16, 11),
				Block.box(4, 0, 4, 12, 2, 12), Block.box(4, 14, 4, 12, 16, 12)));
	}

	public PipeBlock(BlockBehaviour.Properties props) {
		super(props);
		registerDefaultState(stateDefinition.any().setValue(FLOW, Direction.NORTH).setValue(CONFLICT, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(FLOW, CONFLICT);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
		return SHAPES.get(state.getValue(FLOW).getAxis());
	}

	// ---- placement: axis from the clicked face, direction inherited from a pipe on the same line ----

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext ctx) {
		Level level = ctx.getLevel();
		BlockPos pos = ctx.getClickedPos();
		Direction face = ctx.getClickedFace();
		Direction.Axis axis = face.getAxis();

		Direction flow = null;
		// 1) The block we placed against, then 2) the block at the far end: copy a same-axis pipe's direction.
		for (Direction side : new Direction[]{face.getOpposite(), face}) {
			BlockState n = level.getBlockState(pos.relative(side));
			if (n.getBlock() instanceof PipeBlock && n.getValue(FLOW).getAxis() == axis) {
				flow = n.getValue(FLOW);
				break;
			}
		}
		// 3) Otherwise follow where the player is looking, along this axis.
		if (flow == null) {
			for (Direction look : ctx.getNearestLookingDirections()) {
				if (look.getAxis() == axis) {
					flow = look;
					break;
				}
			}
		}
		if (flow == null) {
			flow = face;
		}
		return defaultBlockState().setValue(FLOW, flow).setValue(CONFLICT, hasConflict(level, pos, flow));
	}

	// ---- conflicts: a same-line neighbour pipe pointing the other way ----

	public static boolean hasConflict(BlockGetter level, BlockPos pos, Direction flow) {
		for (Direction end : new Direction[]{flow, flow.getOpposite()}) {
			BlockState n = level.getBlockState(pos.relative(end));
			if (n.getBlock() instanceof PipeBlock && n.getValue(FLOW) == flow.getOpposite()) {
				return true;
			}
		}
		return false;
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
			Direction dir, BlockPos neighborPos, BlockState neighborState, RandomSource random) {
		if (dir.getAxis() != state.getValue(FLOW).getAxis()) {
			return state;
		}
		return state.setValue(CONFLICT, hasConflict(level, pos, state.getValue(FLOW)));
	}

	// ---- interaction: right-click flips, sneak + right-click shows status ----

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level.isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		if (player.isSecondaryUseActive()) {
			player.sendOverlayMessage(status(state));
			return InteractionResult.SUCCESS_SERVER;
		}
		Direction flipped = state.getValue(FLOW).getOpposite();
		BlockState next = state.setValue(FLOW, flipped).setValue(CONFLICT, hasConflict(level, pos, flipped));
		level.setBlock(pos, next, Block.UPDATE_ALL); // neighbours re-check their own conflict via updateShape
		level.playSound(null, pos, SoundEvents.COPPER_BULB_TURN_ON, SoundSource.BLOCKS, 0.6f, 1.2f);
		player.sendOverlayMessage(status(next));
		return InteractionResult.SUCCESS_SERVER;
	}

	private static Component status(BlockState state) {
		Direction flow = state.getValue(FLOW);
		boolean conflict = state.getValue(CONFLICT);
		// Item count and copper stage are placeholders until item movement and oxidation land (stages 2b/4).
		return Component.translatable("sorting_pipes.status.pipe",
				Component.translatable("sorting_pipes.dir." + flow.getSerializedName()),
				0, 4,
				Component.translatable(conflict ? "sorting_pipes.status.conflict" : "sorting_pipes.status.ok"));
	}
}
