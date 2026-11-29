// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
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
 * A two-ended directional copper pipe: items enter through {@link #IN} and leave through {@link #OUT}.
 * Straight when the ends are opposite, a bend otherwise. No automatic junctions (that's the T piece's job).
 */
public class PipeBlock extends Block {
	public static final EnumProperty<Direction> IN = EnumProperty.create("in", Direction.class);
	public static final EnumProperty<Direction> OUT = EnumProperty.create("out", Direction.class);
	/** True when a connected neighbour pipe disagrees with this pipe's direction (red arrows). */
	public static final BooleanProperty CONFLICT = BooleanProperty.create("conflict");

	private static final VoxelShape CORE = Block.box(5, 5, 5, 11, 11, 11);

	public PipeBlock(BlockBehaviour.Properties props) {
		super(props);
		registerDefaultState(stateDefinition.any()
				.setValue(IN, Direction.SOUTH).setValue(OUT, Direction.NORTH).setValue(CONFLICT, false));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(IN, OUT, CONFLICT);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
		return Shapes.or(CORE, TPieceBlock.armShape(state.getValue(IN)), TPieceBlock.armShape(state.getValue(OUT)));
	}

	// ---- helpers -------------------------------------------------------------------------------

	private static BlockState ends(BlockState s, Direction in, Direction out) {
		return s.setValue(IN, in).setValue(OUT, out);
	}

	/** Is this end of the pipe free, i.e. not joined to another pipe/T/container? */
	private static boolean isLooseEnd(BlockGetter level, BlockPos pos, Direction end) {
		return !PipeConnections.canConnect(level, pos, end);
	}

	/** Does the pipe at {@code npos} have an end facing {@code towards}? Returns IN/OUT/null. */
	private static EnumProperty<Direction> endFacing(BlockState n, Direction towards) {
		if (!(n.getBlock() instanceof PipeBlock)) {
			return null;
		}
		if (n.getValue(OUT) == towards) {
			return OUT;
		}
		if (n.getValue(IN) == towards) {
			return IN;
		}
		return null;
	}

	// ---- placement: continue / bend an existing pipe, or face a container ----------------------

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext ctx) {
		Level level = ctx.getLevel();
		BlockPos pos = ctx.getClickedPos();
		Direction face = ctx.getClickedFace();          // from the clicked block towards the new pipe
		Direction toClicked = face.getOpposite();       // from the new pipe back to the clicked block
		BlockPos clickedPos = pos.relative(toClicked);
		BlockState clicked = level.getBlockState(clickedPos);

		Direction in;
		Direction out;
		if (clicked.getBlock() instanceof PipeBlock) {
			// Continue the clicked pipe's flow: if it flows out towards us (now or after bending), we take it in.
			boolean clickedOutLoose = isLooseEnd(level, clickedPos, clicked.getValue(OUT));
			boolean clickedInLoose = isLooseEnd(level, clickedPos, clicked.getValue(IN));
			if (clicked.getValue(OUT) == face || (clickedOutLoose && clicked.getValue(IN) != face)) {
				in = toClicked;
				out = face;                             // keep going straight away from it
			} else if (clicked.getValue(IN) == face || clickedInLoose) {
				in = face;                              // we feed into the clicked pipe
				out = toClicked;
			} else {
				return straightFromLook(ctx, face.getAxis());
			}
		} else if (PipeConnections.isContainer(level, clickedPos)) {
			// Looking at the container -> flow into it; looking away -> flow out of it.
			boolean intoContainer = ctx.getNearestLookingDirection() == toClicked;
			in = intoContainer ? face : toClicked;
			out = intoContainer ? toClicked : face;
		} else {
			return straightFromLook(ctx, face.getAxis());
		}
		return withConflict(level, pos, ends(defaultBlockState(), in, out));
	}

	private BlockState straightFromLook(BlockPlaceContext ctx, Direction.Axis axis) {
		Direction out = null;
		for (Direction look : ctx.getNearestLookingDirections()) {
			if (look.getAxis() == axis) {
				out = look;
				break;
			}
		}
		if (out == null) {
			out = ctx.getClickedFace();
		}
		return withConflict(ctx.getLevel(), ctx.getClickedPos(), ends(defaultBlockState(), out.getOpposite(), out));
	}

	/** After placing, bend the clicked pipe's loose end round to meet us (if it didn't already). */
	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.LivingEntity placer, ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (level.isClientSide()) {
			return;
		}
		for (Direction side : new Direction[]{state.getValue(IN), state.getValue(OUT)}) {
			BlockPos npos = pos.relative(side);
			BlockState n = level.getBlockState(npos);
			if (!(n.getBlock() instanceof PipeBlock) || endFacing(n, side.getOpposite()) != null) {
				continue; // not a pipe, or already joined to us
			}
			boolean weTakeFromIt = side == state.getValue(IN);
			EnumProperty<Direction> endToMove = weTakeFromIt ? OUT : IN;
			EnumProperty<Direction> otherEnd = weTakeFromIt ? IN : OUT;
			if (isLooseEnd(level, npos, n.getValue(endToMove)) && n.getValue(otherEnd) != side.getOpposite()) {
				BlockState bent = n.setValue(endToMove, side.getOpposite());
				level.setBlock(npos, withConflict(level, npos, bent), Block.UPDATE_ALL);
			}
		}
	}

	// ---- conflicts -------------------------------------------------------------------------------

	/**
	 * Conflict = a neighbouring pipe joined to one of our ends with the same kind of end:
	 * our OUT meets its OUT (both pushing) or our IN meets its IN (both pulling).
	 */
	public static boolean hasConflict(BlockGetter level, BlockPos pos, BlockState state) {
		for (EnumProperty<Direction> end : java.util.List.of(IN, OUT)) {
			Direction side = state.getValue(end);
			BlockState n = level.getBlockState(pos.relative(side));
			if (endFacing(n, side.getOpposite()) == end) {
				return true;
			}
		}
		return false;
	}

	private static BlockState withConflict(BlockGetter level, BlockPos pos, BlockState state) {
		return state.setValue(CONFLICT, hasConflict(level, pos, state));
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
			Direction dir, BlockPos neighborPos, BlockState neighborState, RandomSource random) {
		return withConflict(level, pos, state);
	}

	// ---- interaction: empty hand only (holding an item = normal use, e.g. placing more pipes) ----

	@Override
	protected InteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player,
			InteractionHand hand, BlockHitResult hit) {
		return stack.isEmpty() ? super.useItemOn(stack, state, level, pos, player, hand, hit) : InteractionResult.PASS;
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level.isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		if (player.isSecondaryUseActive()) {
			player.sendOverlayMessage(status(state));
			return InteractionResult.SUCCESS_SERVER;
		}
		BlockState reversed = withConflict(level, pos, ends(state, state.getValue(OUT), state.getValue(IN)));
		level.setBlock(pos, reversed, Block.UPDATE_ALL); // neighbours re-check their conflict via updateShape
		level.playSound(null, pos, SoundEvents.COPPER_BULB_TURN_ON, SoundSource.BLOCKS, 0.6f, 1.2f);
		player.sendOverlayMessage(status(reversed));
		return InteractionResult.SUCCESS_SERVER;
	}

	private static Component status(BlockState state) {
		// Item count and copper stage are placeholders until item movement and oxidation land.
		return Component.translatable("sorting_pipes.status.pipe",
				Component.translatable("sorting_pipes.dir." + state.getValue(IN).getSerializedName()),
				Component.translatable("sorting_pipes.dir." + state.getValue(OUT).getSerializedName()),
				0, 4,
				Component.translatable(state.getValue(CONFLICT) ? "sorting_pipes.status.conflict" : "sorting_pipes.status.ok"));
	}
}
