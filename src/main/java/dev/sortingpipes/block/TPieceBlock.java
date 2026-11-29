// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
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
import java.util.EnumMap;
import java.util.Map;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A T piece: a hub with exactly three arms (two opposite + one branch). It orients itself towards
 * neighbouring pipes/containers until three arms are connected, then stays locked.
 */
public class TPieceBlock extends Block {

	private static final VoxelShape HUB = Block.box(4, 4, 4, 12, 12, 12);

	public TPieceBlock(BlockBehaviour.Properties props) {
		super(props);
		registerDefaultState(withArms(stateDefinition.any(), EnumSet.of(Direction.NORTH, Direction.SOUTH, Direction.EAST)));
	}

	private static final Map<Direction, EnumProperty<ArmState>> ARMS = new EnumMap<>(Direction.class);
	static {
		for (Direction d : Direction.values()) {
			ARMS.put(d, EnumProperty.create(d.getSerializedName(), ArmState.class));
		}
	}

	public static EnumProperty<ArmState> arm(Direction d) {
		return ARMS.get(d);
	}

	public static boolean hasArm(BlockState s, Direction d) {
		return s.getValue(arm(d)) != ArmState.NONE;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		for (Direction d : Direction.values()) {
			builder.add(arm(d));
		}
	}

	private static Set<Direction> arms(BlockState s) {
		Set<Direction> out = EnumSet.noneOf(Direction.class);
		for (Direction d : Direction.values()) {
			if (hasArm(s, d)) {
				out.add(d);
			}
		}
		return out;
	}

	/** Set the arm layout; every arm starts as OPEN (flanged) until {@link #withJoins} checks the neighbours. */
	private static BlockState withArms(BlockState s, Set<Direction> arms) {
		for (Direction d : Direction.values()) {
			s = s.setValue(arm(d), arms.contains(d) ? ArmState.OPEN : ArmState.NONE);
		}
		return s;
	}

	/** Arms joined to a pipe/T lose their flange (JOINED); the rest keep it (OPEN). */
	private static BlockState withJoins(BlockGetter level, BlockPos pos, BlockState s) {
		for (Direction d : Direction.values()) {
			if (hasArm(s, d)) {
				s = s.setValue(arm(d), PipeConnections.joinedToPipe(level, pos, d) ? ArmState.JOINED : ArmState.OPEN);
			}
		}
		return s;
	}

	/** All 12 T shapes: an axis (both ends) plus one perpendicular branch. */
	private static List<Set<Direction>> allShapes() {
		List<Set<Direction>> out = new ArrayList<>(12);
		for (Direction.Axis axis : Direction.Axis.values()) {
			Direction pos = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
			for (Direction branch : Direction.values()) {
				if (branch.getAxis() != axis) {
					out.add(EnumSet.of(pos, pos.getOpposite(), branch));
				}
			}
		}
		return out;
	}

	private static int connectedCount(BlockGetter level, BlockPos pos, Set<Direction> arms) {
		int n = 0;
		for (Direction d : arms) {
			if (PipeConnections.canConnect(level, pos, d)) {
				n++;
			}
		}
		return n;
	}

	/** Like {@link #connectedCount} but also counts neighbouring pipes with a loose end that could bend to us. */
	private static int attachableCount(BlockGetter level, BlockPos pos, Set<Direction> arms) {
		int n = 0;
		for (Direction d : arms) {
			if (PipeConnections.canConnect(level, pos, d)
					|| PipeBlock.bendableEnd(level, pos.relative(d), d.getOpposite(), PipeBlock.OUT) != null) {
				n++;
			}
		}
		return n;
	}

	/**
	 * Re-orient to cover as many connectable neighbours as possible, unless already locked
	 * (three connected arms). Ties keep the current shape, so the placement choice sticks.
	 */
	private static Set<Direction> bestArms(BlockGetter level, BlockPos pos, Set<Direction> current) {
		int currentScore = connectedCount(level, pos, current);
		if (currentScore >= 3) {
			return current; // locked
		}
		Set<Direction> best = current;
		int bestScore = currentScore;
		for (Set<Direction> shape : allShapes()) {
			int score = connectedCount(level, pos, shape);
			if (score > bestScore) {
				best = shape;
				bestScore = score;
			}
		}
		return best;
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext ctx) {
		Direction face = ctx.getClickedFace();
		// Initial shape: main run along the clicked face's axis, branch towards where the player looks.
		Direction branch = null;
		for (Direction look : ctx.getNearestLookingDirections()) {
			if (look.getAxis() != face.getAxis()) {
				branch = look;
				break;
			}
		}
		Set<Direction> best = EnumSet.of(face, face.getOpposite(), branch);
		int bestScore = attachableCount(ctx.getLevel(), ctx.getClickedPos(), best);
		for (Set<Direction> shape : allShapes()) {
			int score = attachableCount(ctx.getLevel(), ctx.getClickedPos(), shape);
			if (score > bestScore) {
				best = shape;
				bestScore = score;
			}
		}
		return withJoins(ctx.getLevel(), ctx.getClickedPos(), withArms(defaultBlockState(), best));
	}

	/** After placing, bend neighbouring pipes' loose ends round to join our arms. */
	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.LivingEntity placer,
			ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (level.isClientSide()) {
			return;
		}
		for (Direction d : arms(state)) {
			PipeBlock.bendToward(level, pos.relative(d), d.getOpposite(), PipeBlock.OUT, false);
		}
		level.scheduleTick(pos, this, 1); // then set the joined pipes' conflict arrows
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
			Direction dir, BlockPos neighborPos, BlockState neighborState, RandomSource random) {
		// A pipe on one arm changed: re-check the pipes on the other arms next tick (their conflict depends on us).
		ticks.scheduleTick(pos, this, 1);
		Set<Direction> current = arms(state);
		Set<Direction> best = bestArms(level, pos, current);
		return withJoins(level, pos, best.equals(current) ? state : withArms(state, best));
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		for (Direction d : arms(state)) {
			BlockPos npos = pos.relative(d);
			BlockState n = level.getBlockState(npos);
			if (n.getBlock() instanceof PipeBlock) {
				BlockState updated = PipeBlock.withConflict(level, npos, n);
				if (updated != n) {
					level.setBlock(npos, updated, Block.UPDATE_CLIENTS);
				}
			}
		}
	}

	// ---- what flows through this T (for the pipes' conflict arrows) ---------------------------

	/** Some arm can take items away: a pipe whose IN faces us, a container, or an open (unconnected) arm. */
	public static boolean hasExit(BlockGetter level, BlockPos pos, BlockState state) {
		for (Direction d : arms(state)) {
			BlockState n = level.getBlockState(pos.relative(d));
			if (n.getBlock() instanceof PipeBlock) {
				if (n.getValue(PipeBlock.IN) == d.getOpposite()) {
					return true;
				}
			} else if (!(n.getBlock() instanceof TPieceBlock)) {
				return true; // a container, or an open arm (items will spill out there)
			}
		}
		return false;
	}

	/** Some arm brings items in: a pipe whose OUT faces us. */
	public static boolean hasInput(BlockGetter level, BlockPos pos, BlockState state) {
		for (Direction d : arms(state)) {
			BlockState n = level.getBlockState(pos.relative(d));
			if (n.getBlock() instanceof PipeBlock && n.getValue(PipeBlock.OUT) == d.getOpposite()) {
				return true;
			}
		}
		return false;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
		VoxelShape shape = HUB;
		for (Direction d : arms(state)) {
			shape = Shapes.or(shape, armShape(d));
		}
		return shape;
	}

	public static VoxelShape armShape(Direction d) {
		return switch (d) {
			case NORTH -> Shapes.or(Block.box(5, 5, 0, 11, 11, 4), Block.box(4, 4, 0, 12, 12, 2));
			case SOUTH -> Shapes.or(Block.box(5, 5, 12, 11, 11, 16), Block.box(4, 4, 14, 12, 12, 16));
			case WEST -> Shapes.or(Block.box(0, 5, 5, 4, 11, 11), Block.box(0, 4, 4, 2, 12, 12));
			case EAST -> Shapes.or(Block.box(12, 5, 5, 16, 11, 11), Block.box(14, 4, 4, 16, 12, 12));
			case DOWN -> Shapes.or(Block.box(5, 0, 5, 11, 4, 11), Block.box(4, 0, 4, 12, 2, 12));
			case UP -> Shapes.or(Block.box(5, 12, 5, 11, 16, 11), Block.box(4, 14, 4, 12, 16, 12));
		};
	}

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
		int connected = connectedCount(level, pos, arms(state));
		player.sendOverlayMessage(Component.translatable("sorting_pipes.status.t_piece", connected,
				Component.translatable(connected >= 3 ? "sorting_pipes.status.locked" : "sorting_pipes.status.auto")));
		return InteractionResult.SUCCESS_SERVER;
	}
}
