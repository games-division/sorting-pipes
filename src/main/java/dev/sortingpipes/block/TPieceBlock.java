// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import dev.sortingpipes.block.entity.PipeNodeBlockEntity;
import dev.sortingpipes.registry.ModBlockEntities;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A T piece: a hub with three arms (a run plus a branch, see {@link TShape}). Each arm stores its own
 * {@link Flow} (in/out). It orients itself towards neighbouring pipes until three arms are joined, then locks.
 * Right-click an arm (empty hand) to flip that arm.
 */
public class TPieceBlock extends Block implements EntityBlock {
	public static final EnumProperty<TShape> SHAPE = EnumProperty.create("shape", TShape.class);
	public static final List<EnumProperty<Flow>> FLOWS = List.of(
			EnumProperty.create("a", Flow.class), EnumProperty.create("b", Flow.class), EnumProperty.create("c", Flow.class));
	public static final List<BooleanProperty> FLANGES = List.of(
			BooleanProperty.create("a_flange"), BooleanProperty.create("b_flange"), BooleanProperty.create("c_flange"));
	/** Arm has a filter set (blue pips when the arm is an exit). Kept in sync by the block entity. */
	public static final List<BooleanProperty> FILTERED = List.of(
			BooleanProperty.create("a_filtered"), BooleanProperty.create("b_filtered"), BooleanProperty.create("c_filtered"));
	/** ok / jammed (amber) / conflict (red: an arm disagrees with what it's joined to, or no way in / out). */
	public static final EnumProperty<PipeStatus> STATUS = EnumProperty.create("status", PipeStatus.class);

	private static final VoxelShape HUB = Block.box(4, 4, 4, 12, 12, 12);

	public TPieceBlock(BlockBehaviour.Properties props) {
		super(props);
		BlockState s = stateDefinition.any().setValue(SHAPE, TShape.Z_EAST).setValue(STATUS, PipeStatus.OK);
		for (int i = 0; i < 3; i++) {
			s = s.setValue(FLOWS.get(i), i == 1 ? Flow.IN : Flow.OUT).setValue(FLANGES.get(i), true)
					.setValue(FILTERED.get(i), false);
		}
		registerDefaultState(s);
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(SHAPE, STATUS);
		FLOWS.forEach(builder::add);
		FLANGES.forEach(builder::add);
		FILTERED.forEach(builder::add);
	}

	// ---- queries used by pipes ---------------------------------------------------------------

	public static boolean hasArm(BlockState s, Direction d) {
		return s.getValue(SHAPE).slotOf(d) >= 0;
	}

	/** Does any arm have this flow? A T with no OUT arm is blocked; one with no IN arm has no supply. */
	public static boolean anyArm(BlockState s, Flow f) {
		for (int i = 0; i < 3; i++) {
			if (s.getValue(FLOWS.get(i)) == f) {
				return true;
			}
		}
		return false;
	}

	/** The flow of the arm facing {@code d}, or null if there's no arm that way. */
	public static Flow armFlow(BlockState s, Direction d) {
		int slot = s.getValue(SHAPE).slotOf(d);
		return slot < 0 ? null : s.getValue(FLOWS.get(slot));
	}

	// ---- orientation -------------------------------------------------------------------------

	private static int score(BlockGetter level, BlockPos pos, TShape shape, boolean countBendable) {
		int n = 0;
		for (int i = 0; i < 3; i++) {
			Direction d = shape.slot(i);
			if (PipeConnections.canConnect(level, pos, d)
					|| (countBendable && PipeBlock.bendableEnd(level, pos.relative(d), d.getOpposite(), PipeBlock.OUT) != null)
					|| (countBendable && canTurnToward(level, pos.relative(d)))) {
				n++;
			}
		}
		return n;
	}

	/** Is there a T at {@code npos} that isn't locked yet (fewer than 3 arms joined), so it can turn an arm to us? */
	public static boolean canTurnToward(BlockGetter level, BlockPos npos) {
		BlockState n = level.getBlockState(npos);
		if (!(n.getBlock() instanceof TPieceBlock)) {
			return false;
		}
		return score(level, npos, n.getValue(SHAPE), false) < 3;
	}

	/** Best shape for the neighbours; ties keep {@code current}. Locked once three arms are joined. */
	private static TShape bestShape(BlockGetter level, BlockPos pos, TShape current, boolean countBendable) {
		int bestScore = score(level, pos, current, countBendable);
		if (!countBendable && bestScore >= 3) {
			return current;
		}
		TShape best = current;
		for (TShape s : TShape.values()) {
			int sc = score(level, pos, s, countBendable);
			if (sc > bestScore) {
				best = s;
				bestScore = sc;
			}
		}
		return best;
	}

	/** What flow an arm facing {@code d} should have to match its neighbour, or null if the neighbour doesn't say. */
	private static Flow flowFromNeighbour(BlockGetter level, BlockPos pos, Direction d) {
		BlockState n = level.getBlockState(pos.relative(d));
		Direction back = d.getOpposite();
		if (n.getBlock() instanceof PipeBlock) {
			if (n.getValue(PipeBlock.OUT) == back) {
				return Flow.IN;   // that pipe feeds us
			}
			if (n.getValue(PipeBlock.IN) == back) {
				return Flow.OUT;  // that pipe takes from us
			}
		} else if (n.getBlock() instanceof TPieceBlock) {
			Flow theirs = armFlow(n, back);
			return theirs == null ? null : theirs.flipped();
		}
		return null;
	}

	/**
	 * Set the shape. A NEW T ({@code fromNeighbours}) takes each arm's flow from what it joins (existing pieces win).
	 * An EXISTING T that re-orients keeps its flows: arms that stay keep theirs, and the arm that moved keeps the
	 * flow of the arm it replaced. New pipes then adapt to the T, not the other way round.
	 */
	private static BlockState withShape(BlockGetter level, BlockPos pos, BlockState old, TShape shape, boolean fromNeighbours) {
		BlockState s = old.setValue(SHAPE, shape);
		TShape oldShape = old.getValue(SHAPE);
		Flow removedFlow = null;
		for (int i = 0; i < 3; i++) {
			if (shape.slotOf(oldShape.slot(i)) < 0) {
				removedFlow = old.getValue(FLOWS.get(i));
			}
		}
		for (int i = 0; i < 3; i++) {
			Direction d = shape.slot(i);
			Flow f = fromNeighbours ? flowFromNeighbour(level, pos, d) : null;
			if (f == null) {
				Flow previous = armFlow(old, d);
				f = previous != null ? previous : (removedFlow != null ? removedFlow : Flow.OUT);
			}
			s = s.setValue(FLOWS.get(i), f);
		}
		return s;
	}

	/** Recompute flanges (arms not joined to a pipe/T) and the conflict flag. */
	private static BlockState refresh(BlockGetter level, BlockPos pos, BlockState s) {
		TShape shape = s.getValue(SHAPE);
		boolean anyIn = false;
		boolean anyOut = false;
		boolean mismatch = false;
		for (int i = 0; i < 3; i++) {
			Direction d = shape.slot(i);
			Flow f = s.getValue(FLOWS.get(i));
			anyIn |= f == Flow.IN;
			anyOut |= f == Flow.OUT;
			boolean joined = PipeConnections.joinedToPipe(level, pos, d);
			s = s.setValue(FLANGES.get(i), !joined);
			Flow expected = flowFromNeighbour(level, pos, d);
			if (joined && expected != null && expected != f) {
				mismatch = true;
			}
		}
		boolean conflict = mismatch || !anyIn || !anyOut;
		return s.setValue(STATUS, conflict ? PipeStatus.CONFLICT
				: s.getValue(STATUS) == PipeStatus.CONFLICT ? PipeStatus.OK : s.getValue(STATUS));
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext ctx) {
		Level level = ctx.getLevel();
		BlockPos pos = ctx.getClickedPos();
		Direction face = ctx.getClickedFace();
		Direction branch = null;
		for (Direction look : ctx.getNearestLookingDirections()) {
			if (look.getAxis() != face.getAxis()) {
				branch = look;
				break;
			}
		}
		TShape initial = TShape.of(face.getAxis(), branch);
		TShape shape = bestShape(level, pos, initial, true);
		// Default: the arm towards what we placed against comes IN, the other two go OUT (a splitter).
		BlockState s = defaultBlockState().setValue(SHAPE, shape);
		for (int i = 0; i < 3; i++) {
			s = s.setValue(FLOWS.get(i), shape.slot(i) == face.getOpposite() ? Flow.IN : Flow.OUT);
		}
		return refresh(level, pos, withShape(level, pos, s, shape, true));
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (level.isClientSide()) {
			return;
		}
		TShape shape = state.getValue(SHAPE);
		for (int i = 0; i < 3; i++) {
			Direction d = shape.slot(i);
			// Bend a loose pipe end to us; it feeds an IN arm, and is fed by an OUT arm.
			boolean armIn = state.getValue(FLOWS.get(i)) == Flow.IN;
			PipeBlock.bendToward(level, pos.relative(d), d.getOpposite(), armIn ? PipeBlock.OUT : PipeBlock.IN, false);
		}
		// This T is the new piece: take each arm's flow from the (existing) pipes now joined to it.
		BlockState adopted = refresh(level, pos, withShape(level, pos, level.getBlockState(pos), shape, true));
		if (adopted != level.getBlockState(pos)) {
			level.setBlock(pos, adopted, Block.UPDATE_ALL);
		}
		level.scheduleTick(pos, this, 1);
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
			Direction dir, BlockPos neighborPos, BlockState neighborState, RandomSource random) {
		ticks.scheduleTick(pos, this, 1);
		TShape current = state.getValue(SHAPE);
		boolean wrenched = level.getBlockEntity(pos) instanceof PipeNodeBlockEntity be && be.isWrenched();
		TShape best = wrenched ? current : bestShape(level, pos, current, false); // a wrenched T stays put
		BlockState s = best == current ? state : withShape(level, pos, state, best, false);
		return refresh(level, pos, s);
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		BlockState s = refresh(level, pos, state);
		if (s != state) {
			level.setBlock(pos, s, Block.UPDATE_ALL);
		}
		TShape shape = s.getValue(SHAPE);
		for (int i = 0; i < 3; i++) {
			Direction d = shape.slot(i);
			BlockPos npos = pos.relative(d);
			BlockState n = level.getBlockState(npos);
			if (n.getBlock() instanceof PipeBlock) {
				Flow arm = s.getValue(FLOWS.get(i));
				Direction back = d.getOpposite();
				boolean pipePushes = n.getValue(PipeBlock.OUT) == back;
				boolean pipePulls = n.getValue(PipeBlock.IN) == back;
				boolean disagrees = (pipePushes && arm == Flow.OUT) || (pipePulls && arm == Flow.IN);
				Direction otherEnd = pipePushes ? n.getValue(PipeBlock.IN) : n.getValue(PipeBlock.OUT);
				if (disagrees && !PipeConnections.canConnect(level, npos, otherEnd)) {
					PipeBlock.reverse(level, npos); // a new, dangling pipe adapts to the existing T
				} else {
					BlockState updated = PipeBlock.withConflict(level, npos, n);
					if (updated != n) {
						level.setBlock(npos, updated, Block.UPDATE_CLIENTS);
					}
				}
			}
		}
	}

	/**
	 * Wrench: turn the T a quarter turn around {@code axis}. Each arm keeps its flow and its filters; the T is then
	 * marked as wrenched so it no longer re-orients itself.
	 */
	public void rotate(Level level, BlockPos pos, BlockState state, Direction.Axis axis, boolean clockwise) {
		TShape shape = state.getValue(SHAPE);
		if (shape.axis == axis || shape.branch.getAxis() == axis) {
			// Not lying in the plane across the clicked axis: first lay it flat in that plane. Arms keep their slot
			// (flow and filters stay with a, b, c); later clicks turn it within the plane.
			Direction.Axis third = otherAxis(axis, shape.axis == axis ? shape.branch.getAxis() : shape.axis);
			Direction.Axis run = shape.axis == axis ? shape.branch.getAxis() : shape.axis;
			TShape flat = TShape.of(run, Direction.fromAxisAndDirection(third, Direction.AxisDirection.POSITIVE));
			if (level.getBlockEntity(pos) instanceof PipeNodeBlockEntity be) {
				be.setWrenched(true);
			}
			level.setBlock(pos, refresh(level, pos, state.setValue(SHAPE, flat)), Block.UPDATE_ALL);
			level.scheduleTick(pos, this, 1);
			return;
		}
		Direction[] turned = new Direction[3];
		for (int i = 0; i < 3; i++) {
			turned[i] = dev.sortingpipes.item.WrenchItem.turn(shape.slot(i), axis, clockwise);
		}
		TShape next = TShape.of(turned[0].getAxis(), turned[2]);
		int[] map = new int[3]; // old slot i -> new slot map[i]
		BlockState s = state.setValue(SHAPE, next);
		for (int i = 0; i < 3; i++) {
			map[i] = next.slotOf(turned[i]);
			s = s.setValue(FLOWS.get(map[i]), state.getValue(FLOWS.get(i)))
					.setValue(FILTERED.get(map[i]), state.getValue(FILTERED.get(i)));
		}
		if (level.getBlockEntity(pos) instanceof PipeNodeBlockEntity be) {
			be.permuteArms(map);
			be.setWrenched(true);
		}
		level.setBlock(pos, refresh(level, pos, s), Block.UPDATE_ALL);
		level.scheduleTick(pos, this, 1);
	}

	/** The axis that is neither {@code a} nor {@code b}. */
	private static Direction.Axis otherAxis(Direction.Axis a, Direction.Axis b) {
		for (Direction.Axis x : Direction.Axis.values()) {
			if (x != a && x != b) {
				return x;
			}
		}
		return a;
	}

	// ---- shape ---------------------------------------------------------------------------------

	// ---- block entity: items in transit -------------------------------------------------------

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new PipeNodeBlockEntity(pos, state);
	}

	@Override
	@SuppressWarnings("unchecked")
	public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
		if (level.isClientSide() || type != ModBlockEntities.PIPE_NODE) {
			return null;
		}
		return (BlockEntityTicker<T>) (BlockEntityTicker<PipeNodeBlockEntity>) PipeNodeBlockEntity::serverTick;
	}

	private static int itemsIn(Level level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof PipeNodeBlockEntity be ? be.itemCount() : 0;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
		VoxelShape shape = HUB;
		TShape t = state.getValue(SHAPE);
		for (int i = 0; i < 3; i++) {
			shape = Shapes.or(shape, armShape(t.slot(i)));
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

	// ---- interaction: empty hand only; click an arm to flip it --------------------------------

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
		TShape shape = state.getValue(SHAPE);
		if (player.isSecondaryUseActive()) {
			openFilters(level, pos, state, player);
			return InteractionResult.SUCCESS_SERVER;
		}
		// Which arm was clicked: the direction from the block centre with the largest offset.
		Vec3 rel = hit.getLocation().subtract(Vec3.atCenterOf(pos));
		Direction clicked = Direction.getApproximateNearest(rel.x, rel.y, rel.z);
		int slot = shape.slotOf(clicked);
		if (slot < 0) {
			player.sendOverlayMessage(Component.translatable("sorting_pipes.status.click_arm"));
			return InteractionResult.SUCCESS_SERVER;
		}
		BlockState flipped = refresh(level, pos, state.setValue(FLOWS.get(slot), state.getValue(FLOWS.get(slot)).flipped()));
		level.setBlock(pos, flipped, Block.UPDATE_ALL);
		level.scheduleTick(pos, this, 1);
		level.playSound(null, pos, SoundEvents.COPPER_BULB_TURN_ON, SoundSource.BLOCKS, 0.6f, 1.2f);
		player.sendOverlayMessage(status(level, pos, flipped));
		return InteractionResult.SUCCESS_SERVER;
	}

	public void openFilters(Level level, BlockPos pos, BlockState state, Player player) {
		if (!(level.getBlockEntity(pos) instanceof PipeNodeBlockEntity be)) {
			return;
		}
		TShape shape = state.getValue(SHAPE);
		int flows = 0;
		for (int i = 0; i < 3; i++) {
			if (state.getValue(FLOWS.get(i)) == Flow.OUT) {
				flows |= 1 << i;
			}
		}
		var layout = new dev.sortingpipes.menu.FilterLayout(pos, dev.sortingpipes.menu.FilterLayout.T, dev.sortingpipes.menu.FilterLayout.packDirs(
				shape.slot(0).ordinal(), shape.slot(1).ordinal(), shape.slot(2).ordinal()), flows);
		dev.sortingpipes.registry.ModMenus.open(player, be, layout, Component.translatable("sorting_pipes.menu.t_title"));
	}

	private static Component status(Level level, BlockPos pos, BlockState state) {
		TShape shape = state.getValue(SHAPE);
		Component[] arms = new Component[3];
		for (int i = 0; i < 3; i++) {
			arms[i] = Component.translatable("sorting_pipes.status.arm",
					Component.translatable("sorting_pipes.dir." + shape.slot(i).getSerializedName()),
					Component.translatable("sorting_pipes.flow." + state.getValue(FLOWS.get(i)).getSerializedName()));
		}
		return Component.translatable("sorting_pipes.status.t_piece", arms[0], arms[1], arms[2],
				itemsIn(level, pos), PipeNodeBlockEntity.CAPACITY,
				Component.translatable("sorting_pipes.status." + state.getValue(STATUS).getSerializedName()));
	}
}
