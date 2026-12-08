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
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A two-ended directional copper pipe: items enter through {@link #IN} and leave through {@link #OUT}.
 * Straight when the ends are opposite, a bend otherwise. No automatic junctions (that's the T piece's job).
 */
public class PipeBlock extends Block implements EntityBlock {
	public static final EnumProperty<Direction> IN = EnumProperty.create("in", Direction.class);
	public static final EnumProperty<Direction> OUT = EnumProperty.create("out", Direction.class);

	/** The menu layout of a plain pipe: its out and in ends, by direction (no filter). */
	public static dev.sortingpipes.menu.FilterLayout menuLayout(BlockPos pos, BlockState state) {
		return new dev.sortingpipes.menu.FilterLayout(pos, dev.sortingpipes.menu.FilterLayout.PIPE,
				dev.sortingpipes.menu.FilterLayout.packDirs(state.getValue(OUT).ordinal(), state.getValue(IN).ordinal()), 0);
	}

	private static final VoxelShape CORE = Block.box(5, 5, 5, 11, 11, 11);

	public PipeBlock(BlockBehaviour.Properties props) {
		super(props);
		registerDefaultState(stateDefinition.any()
				.setValue(IN, Direction.SOUTH).setValue(OUT, Direction.NORTH));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(IN, OUT); // identity only: everything else is derived (see Appearance)
	}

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

	/** Oxidation: age on random ticks (see PipeNodeBlockEntity#weather). */
	@Override
	protected void randomTick(BlockState state, net.minecraft.server.level.ServerLevel level, BlockPos pos, RandomSource random) {
		if (level.getBlockEntity(pos) instanceof PipeNodeBlockEntity be) {
			be.weather(random);
		}
	}

	private static int itemsIn(Level level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof PipeNodeBlockEntity be ? be.itemCount() : 0;
	}

	/** How many items the section holds at its copper stage. */
	private static int capacityOf(Level level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof PipeNodeBlockEntity be ? be.capacity() : PipeNodeBlockEntity.CAPACITY;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
		return Shapes.or(CORE, JunctionBlock.armShape(state.getValue(IN)), JunctionBlock.armShape(state.getValue(OUT)));
	}

	// ---- helpers -------------------------------------------------------------------------------

	protected static BlockState ends(BlockState s, Direction in, Direction out) {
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

	/**
	 * Placement starts from the clicked block: one end ALWAYS faces it, with the flow that block decides where it can.
	 * The other end checks the remaining 5 faces, keeps only live connection points (a container, extractor, pipe or
	 * T piece it can join properly; clashes don't count) and takes the first in this order: straight forward, left,
	 * right, up, down (relative to the way the pipe heads; for a vertical pipe, relative to the player's facing).
	 * With no live connection point, the pipe simply goes straight forward, flowing away from where it came from.
	 */
	@Override
	public BlockState getStateForPlacement(BlockPlaceContext ctx) {
		Level level = ctx.getLevel();
		BlockPos pos = ctx.getClickedPos();
		Direction forward = ctx.getClickedFace();        // from the clicked block, through the new pipe
		Direction toClicked = forward.getOpposite();
		Flow[] clickedFlows = flowsAt(level, pos, toClicked);

		Direction h = forward.getAxis().isHorizontal() ? forward : ctx.getHorizontalDirection();
		Direction[] order = forward.getAxis().isHorizontal()
				? new Direction[]{forward, forward.getCounterClockWise(), forward.getClockWise(), Direction.UP, Direction.DOWN}
				: new Direction[]{forward, h.getCounterClockWise(), h.getClockWise(), h, h.getOpposite()};

		for (Direction side : order) {
			Flow bestFlow = null;
			double bestScore = 0;
			for (Flow atClicked : clickedFlows) {
				Flow there = atClicked == Flow.IN ? Flow.OUT : Flow.IN;
				double s = endScore(level, pos, side, there);
				if (s > bestScore) { // only live, non-clashing connection points count
					bestScore = s;
					bestFlow = atClicked;
				}
			}
			if (bestFlow != null) {
				Direction in = bestFlow == Flow.IN ? toClicked : side;
				Direction out = bestFlow == Flow.IN ? side : toClicked;
				return ends(defaultBlockState(), in, out);
			}
		}
		// Nothing to connect to: straight forward, flowing away from the clicked block (unless that block takes from us).
		boolean intoClicked = clickedFlows.length == 1 && clickedFlows[0] == Flow.OUT;
		return ends(defaultBlockState(),
				intoClicked ? forward : toClicked, intoClicked ? toClicked : forward);
	}

	/** Which flow(s) our end facing the clicked block may have: decided by that block where it can be. */
	private static Flow[] flowsAt(BlockGetter level, BlockPos pos, Direction toClicked) {
		BlockPos npos = pos.relative(toClicked);
		BlockState n = level.getBlockState(npos);
		Direction back = toClicked.getOpposite();
		if (n.getBlock() instanceof ExtractorBlock && ExtractorBlock.acceptsFeed(level, npos, n, back)) {
			return new Flow[]{Flow.OUT}; // into an inline extractor's side
		}
		if (n.getBlock() instanceof PipeBlock) {
			EnumProperty<Direction> facing = endFacing(n, back);
			if (facing != null) {
				return new Flow[]{facing == OUT ? Flow.IN : Flow.OUT};
			}
			if (bendableEnd(level, npos, back, OUT) == OUT) {
				return new Flow[]{Flow.IN};   // its loose OUT bends to feed us
			}
			if (bendableEnd(level, npos, back, IN) == IN) {
				return new Flow[]{Flow.OUT};  // its loose IN bends to take from us
			}
		} else if (n.getBlock() instanceof JunctionBlock) {
			Flow arm = JunctionBlock.armFlow(n, back);
			if (arm != null) {
				return new Flow[]{arm.flipped()};
			}
		} else if (PipeConnections.hopperFeeds(level, pos, toClicked)) {
			return new Flow[]{Flow.IN};       // a hopper's spout points at us: take its items
		} else if (PipeConnections.isContainer(level, npos)) {
			return new Flow[]{Flow.OUT};      // into the container
		}
		return new Flow[]{Flow.IN, Flow.OUT}; // the clicked block doesn't decide: try both
	}

	/**
	 * How good would our end on {@code side} be, if it were {@code mine} (IN or OUT)?
	 * +3 fits a pipe end / T arm, +2 a loose pipe end that can bend to fit, container +2 (into) / +1 (out of),
	 * +1 an unlocked T that can turn an arm to us, -3 clashes (out meets out / in meets in), -0.5 a solid block.
	 */
	private static double endScore(BlockGetter level, BlockPos pos, Direction side, Flow mine) {
		BlockPos npos = pos.relative(side);
		BlockState n = level.getBlockState(npos);
		Direction back = side.getOpposite();
		if (n.getBlock() instanceof ExtractorBlock && back != n.getValue(IN) && back != n.getValue(OUT)) {
			return ExtractorBlock.acceptsFeed(level, npos, n, back) && mine == Flow.OUT ? 3 : -3; // feed an inline extractor
		}
		if (n.getBlock() instanceof PipeBlock) {
			EnumProperty<Direction> facing = endFacing(n, back);
			if (facing != null) {
				Flow theirs = facing == OUT ? Flow.OUT : Flow.IN;
				return theirs != mine ? 3 : -3;
			}
			EnumProperty<Direction> wanted = mine == Flow.IN ? OUT : IN; // the end of theirs that would meet ours
			return bendableEnd(level, npos, back, wanted) == wanted ? 2 : 0;
		}
		if (n.getBlock() instanceof JunctionBlock) {
			Flow arm = JunctionBlock.armFlow(n, back);
			if (arm != null) {
				return arm != mine ? 3 : -3;
			}
			return JunctionBlock.canTurnToward(level, npos) ? 1 : 0;
		}
		if (PipeConnections.hopperFeeds(level, pos, side)) {
			return mine == Flow.IN ? 3 : 0; // a hopper pointing at us feeds an IN end; an OUT end there gets nothing
		}
		if (PipeConnections.isContainer(level, npos)) {
			return mine == Flow.OUT ? 2 : 1;
		}
		return n.isAir() || n.canBeReplaced() ? 0 : -0.5;
	}

	/** If the exit end {@code out} would be loose, aim it at a container beside us instead (if there is one). */
	protected static Direction intoNearbyContainer(BlockGetter level, BlockPos pos, Direction in, Direction out) {
		if (!isLooseEnd(level, pos, out)) {
			return out;
		}
		for (Direction d : Direction.values()) {
			if (d != in && PipeConnections.isContainer(level, pos.relative(d)) && !PipeConnections.hopperFeeds(level, pos, d)) {
				return d;
			}
		}
		return out;
	}

	/**
	 * A side (other than {@code used}) where a neighbour can join our free end: for an outlet, a pipe whose IN faces
	 * us (or whose loose IN end can bend to us) or a T arm that flows IN; for an inlet, the reverse.
	 */
	protected static Direction cornerNeighbour(BlockGetter level, BlockPos pos, Direction used, boolean forOutlet) {
		for (Direction d : Direction.values()) {
			if (d == used) {
				continue;
			}
			BlockPos npos = pos.relative(d);
			BlockState n = level.getBlockState(npos);
			Direction back = d.getOpposite();
			if (n.getBlock() instanceof PipeBlock) {
				EnumProperty<Direction> want = forOutlet ? IN : OUT;
				if (endFacing(n, back) == want || bendableEnd(level, npos, back, want) == want) {
					return d;
				}
			} else if (n.getBlock() instanceof JunctionBlock) {
				Flow arm = JunctionBlock.armFlow(n, back);
				if (arm == (forOutlet ? Flow.IN : Flow.OUT)) {
					return d;
				}
			}
		}
		// Second choice: a T beside us that has no arm here yet but isn't locked, so it can turn one to us.
		for (Direction d : Direction.values()) {
			if (d != used && JunctionBlock.canTurnToward(level, pos.relative(d))
					&& JunctionBlock.armFlow(level.getBlockState(pos.relative(d)), d.getOpposite()) == null) {
				return d;
			}
		}
		return null;
	}

	/**
	 * How many neighbours agree with a pipe whose ends are (in, out)? A neighbour pushing towards one of our
	 * ends wants that end to be IN; one pulling from us wants it to be OUT.
	 */
	private static int agreement(BlockGetter level, BlockPos pos, Direction in, Direction out) {
		int score = 0;
		for (Direction side : new Direction[]{in, out}) {
			BlockState n = level.getBlockState(pos.relative(side));
			Direction back = side.getOpposite();
			Flow wants = null; // what OUR end at `side` should be
			if (n.getBlock() instanceof PipeBlock) {
				if (n.getValue(OUT) == back) wants = Flow.IN;
				else if (n.getValue(IN) == back) wants = Flow.OUT;
			} else if (n.getBlock() instanceof JunctionBlock) {
				Flow arm = JunctionBlock.armFlow(n, back);
				if (arm != null) wants = arm.flipped();
			}
			if (wants != null) {
				score += (wants == Flow.IN) == (side == in) ? 1 : -1;
			}
		}
		return score;
	}

	/**
	 * Wrench: step the pipe through every shape lying in the plane across {@code axis} (the clicked face's axis), in a
	 * fixed order: the 4 bends going round, then the 2 straights, then back to the first bend. Sneak steps backwards.
	 * Flow direction is kept consistent with the cycle (right-click still reverses it).
	 */
	public static void rotate(Level level, BlockPos pos, BlockState s, Direction.Axis axis, boolean clockwise) {
		// Ring of the 4 directions around the axis, clockwise.
		Direction start = axis == Direction.Axis.Y ? Direction.NORTH : Direction.UP;
		Direction[] ring = new Direction[4];
		ring[0] = start;
		for (int i = 1; i < 4; i++) {
			ring[i] = ring[i - 1].getClockWise(axis);
		}
		Direction[][] cycle = {
				{ring[0], ring[1]}, {ring[1], ring[2]}, {ring[2], ring[3]}, {ring[3], ring[0]}, // bends
				{ring[0], ring[2]}, {ring[1], ring[3]}};                                         // straights
		Direction in = s.getValue(IN);
		Direction out = s.getValue(OUT);
		int index = -1;
		boolean reversed = false;
		for (int i = 0; i < cycle.length; i++) {
			if (cycle[i][0] == in && cycle[i][1] == out) {
				index = i;
			} else if (cycle[i][0] == out && cycle[i][1] == in) {
				index = i;
				reversed = true;
			}
		}
		int next = index < 0 ? 0 : Math.floorMod(index + (clockwise ? 1 : -1), cycle.length);
		Direction nIn = reversed ? cycle[next][1] : cycle[next][0];
		Direction nOut = reversed ? cycle[next][0] : cycle[next][1];
		level.setBlock(pos, ends(s, nIn, nOut), Block.UPDATE_ALL);
	}

	/** Reverse a pipe (swap in/out) and refresh its arrows. Used when a new pipe adapts to an existing piece. */
	public static void reverse(Level level, BlockPos pos) {
		BlockState s = level.getBlockState(pos);
		if (s.getBlock() instanceof PipeBlock) {
			level.setBlock(pos, ends(s, s.getValue(OUT), s.getValue(IN)), Block.UPDATE_ALL);
		}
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
		Direction in = out.getOpposite();
		// Existing pipes/T arms at either end decide the direction; the look direction only breaks ties.
		if (agreement(ctx.getLevel(), ctx.getClickedPos(), out, in) > agreement(ctx.getLevel(), ctx.getClickedPos(), in, out)) {
			Direction tmp = in;
			in = out;
			out = tmp;
		}
		return ends(defaultBlockState(), in, intoNearbyContainer(ctx.getLevel(), ctx.getClickedPos(), in, out));
	}

	/** After placing, bend a neighbouring pipe's loose end round to meet us (if it isn't joined already). */
	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.LivingEntity placer, ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (level.isClientSide()) {
			return;
		}
		Direction in = state.getValue(IN);
		bendToward(level, pos.relative(in), in.getOpposite(), OUT, true);   // the pipe we take from must output to us
		Direction out = state.getValue(OUT);
		bendToward(level, pos.relative(out), out.getOpposite(), IN, true);  // the pipe we feed must take input from us
	}

	/**
	 * Which end of the pipe at {@code npos} could bend to face {@code towards} (the block next to it)?
	 * Only a loose (unconnected) end can move, and never onto the face its other end already uses.
	 * {@code preferred} is tried first (OUT = it will feed the new block, IN = the new block feeds it).
	 */
	public static EnumProperty<Direction> bendableEnd(BlockGetter level, BlockPos npos, Direction towards,
			EnumProperty<Direction> preferred) {
		BlockState n = level.getBlockState(npos);
		if (!(n.getBlock() instanceof PipeBlock) || endFacing(n, towards) != null) {
			return null; // not a pipe, or already joined towards us
		}
		EnumProperty<Direction> other = preferred == OUT ? IN : OUT;
		for (EnumProperty<Direction> end : java.util.List.of(preferred, other)) {
			EnumProperty<Direction> fixed = end == OUT ? IN : OUT;
			if (isLooseEnd(level, npos, n.getValue(end)) && n.getValue(fixed) != towards) {
				return end;
			}
		}
		return null;
	}

	/**
	 * Bend the pipe at {@code npos} so one of its loose ends faces {@code towards}. With {@code strict}, only the
	 * {@code preferred} end may move (pipe-to-pipe, so flows line up); otherwise either loose end (T pieces).
	 */
	public static boolean bendToward(Level level, BlockPos npos, Direction towards, EnumProperty<Direction> preferred,
			boolean strict) {
		EnumProperty<Direction> end = bendableEnd(level, npos, towards, preferred);
		if (end == null || (strict && end != preferred)) {
			return false;
		}
		BlockState bent = level.getBlockState(npos).setValue(end, towards);
		level.setBlock(npos, bent, Block.UPDATE_ALL);
		return true;
	}

	// ---- conflicts -------------------------------------------------------------------------------

	/**
	 * Conflict (red arrow) when one of our ends is joined to something that can't work with it:
	 * - another pipe with the same kind of end: OUT meets OUT (both pushing) or IN meets IN (both pulling);
	 * - a T piece arm with the same kind of flow (we push into an OUT arm, or pull from an IN arm);
	 * - a T piece we feed that has no OUT arm (blocked), or one we take from that has no IN arm.
	 */
	public static boolean hasConflict(BlockGetter level, BlockPos pos, BlockState state) {
		for (EnumProperty<Direction> end : java.util.List.of(IN, OUT)) {
			Direction side = state.getValue(end);
			BlockPos npos = pos.relative(side);
			BlockState n = level.getBlockState(npos);
			if (endFacing(n, side.getOpposite()) == end) {
				return true;
			}
			if (n.getBlock() instanceof ExtractorBlock && side.getOpposite() != n.getValue(IN) && side.getOpposite() != n.getValue(OUT)
					&& (end == IN || !ExtractorBlock.acceptsFeed(level, npos, n, side.getOpposite()))) {
				return true; // an extractor's side only takes a feed (and only one)
			}
			Flow arm = n.getBlock() instanceof JunctionBlock ? JunctionBlock.armFlow(n, side.getOpposite()) : null;
			if ((end == OUT && arm == Flow.OUT) || (end == IN && arm == Flow.IN)) {
				return true; // both pushing, or both pulling
			}
			if (end == OUT && arm == Flow.IN && !JunctionBlock.anyArm(n, Flow.OUT)) {
				return true; // we feed a T that has no way out (blocked)
			}
			if (end == IN && arm == Flow.OUT && !JunctionBlock.anyArm(n, Flow.IN)) {
				return true; // we take from a T that nothing feeds
			}
		}
		return false;
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
			Direction dir, BlockPos neighborPos, BlockState neighborState, RandomSource random) {
		if (level.getBlockEntity(pos) instanceof dev.sortingpipes.block.entity.PipeNodeBlockEntity node) {
			node.wake(); // a block changed beside us: look again
		}
		// A loose exit end turns into a container that appears beside us (passing pipes with both ends joined don't).
		if (dir != state.getValue(IN) && dir != state.getValue(OUT) && !ExtractorBlock.feedsInto(level, pos, dir)
				&& isLooseEnd(level, pos, state.getValue(OUT)) && PipeConnections.isContainer(level, neighborPos)
				&& !PipeConnections.hopperFeeds(level, pos, dir)) { // not into a hopper that pushes at us
			state = state.setValue(OUT, dir);
		}
		return state;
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
			player.sendOverlayMessage(status(level, pos, state));
			return InteractionResult.SUCCESS_SERVER;
		}
		BlockState reversed = ends(state, state.getValue(OUT), state.getValue(IN));
		level.setBlock(pos, reversed, Block.UPDATE_ALL); // neighbours re-check their conflict via updateShape
		level.playSound(null, pos, SoundEvents.COPPER_BULB_TURN_ON, SoundSource.BLOCKS, 0.6f, 1.2f);
		player.sendOverlayMessage(status(level, pos, reversed));
		return InteractionResult.SUCCESS_SERVER;
	}

	public static Component status(Level level, BlockPos pos, BlockState state) {
		String key = state.getBlock() instanceof ExtractorBlock ? "sorting_pipes.status.extractor" : "sorting_pipes.status.pipe";
		return Component.translatable(key,
				Component.translatable("sorting_pipes.dir." + state.getValue(IN).getSerializedName()),
				Component.translatable("sorting_pipes.dir." + state.getValue(OUT).getSerializedName()),
				itemsIn(level, pos), capacityOf(level, pos),
				Component.translatable(statusKey(level, pos, state)))
				.append(Weathering.describe(level, pos));
	}

	/** Status text key: as the status colour, but a switched-off switchable extractor says so rather than "redstone". */
	private static String statusKey(Level level, BlockPos pos, BlockState state) {
		PipeStatus st = Appearance.status(level, pos, state);
		if (st == PipeStatus.CLOSED && level.getBlockEntity(pos) instanceof PipeNodeBlockEntity be && !be.isSwitchedOn()) {
			return "sorting_pipes.status.switched_off";
		}
		return "sorting_pipes.status." + st.getSerializedName();
	}
}
