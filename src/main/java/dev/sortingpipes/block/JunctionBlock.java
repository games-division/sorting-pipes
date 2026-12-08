// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import dev.sortingpipes.block.entity.PipeNodeBlockEntity;
import dev.sortingpipes.menu.FilterLayout;
import dev.sortingpipes.registry.ModBlockEntities;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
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
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A junction piece: a hub with N arms (T piece 3, 4-way 4, star 6), each with its own {@link Flow} (in/out) in the
 * block state. It orients itself towards neighbouring pipes until every arm is joined, then locks. Right-click an arm
 * (empty hand) to flip that arm. Items leave through the OUT arms in turn (round-robin in slot order), filtered arms
 * first. Everything here is shared; the subclasses only say which shapes they have.
 */
public abstract class JunctionBlock extends Block implements EntityBlock {
	private static final VoxelShape HUB = Block.box(4, 4, 4, 12, 12, 12);

	protected JunctionBlock(BlockBehaviour.Properties props) {
		super(props);
		registerDefaultState(defaultState(stateDefinition.any()));
	}

	// ---- what the subclass decides -------------------------------------------------------------

	/** The default block state (called from the constructor: may only use static properties). */
	protected abstract BlockState defaultState(BlockState any);

	/** The flow property of each arm slot. */
	public abstract List<EnumProperty<Flow>> flows();

	/** The shape of this state. */
	public abstract ArmShape shape(BlockState s);

	/** Every shape this piece can take (searched when it orients itself). */
	protected abstract List<? extends ArmShape> shapes();

	/** {@code s} with its shape property set (flows untouched). */
	protected abstract BlockState withShapeValue(BlockState s, ArmShape shape);

	/** A new piece's shape before it looks at its neighbours: clicked face and the player's look decide. */
	protected abstract ArmShape initialShape(Direction face, Direction branch);

	/** The wrench's cycle of shapes for a click on a face along {@code axis}. */
	protected abstract List<? extends ArmShape> wrenchCycle(Direction.Axis axis);

	/** The menu layout mode (FilterLayout.T, CROSS or STAR). */
	protected abstract int menuMode();

	/** Lang key part: "t_piece", "cross_piece" or "star_piece" (menu title, status line, click hint). */
	protected abstract String key();

	// ---- queries used by pipes ---------------------------------------------------------------

	public static ArmShape shapeOf(BlockState s) {
		return ((JunctionBlock) s.getBlock()).shape(s);
	}

	/** The flow of arm slot {@code slot}. */
	public static Flow flow(BlockState s, int slot) {
		return s.getValue(((JunctionBlock) s.getBlock()).flows().get(slot));
	}

	public static boolean hasArm(BlockState s, Direction d) {
		return shapeOf(s).slotOf(d) >= 0;
	}

	/** Does any arm have this flow? A junction with no OUT arm is blocked; one with no IN arm has no supply. */
	public static boolean anyArm(BlockState s, Flow f) {
		int n = shapeOf(s).armCount();
		for (int i = 0; i < n; i++) {
			if (flow(s, i) == f) {
				return true;
			}
		}
		return false;
	}

	/** The flow of the arm facing {@code d}, or null if there's no arm that way (or it's not a junction). */
	public static Flow armFlow(BlockState s, Direction d) {
		if (!(s.getBlock() instanceof JunctionBlock)) {
			return null;
		}
		int slot = shapeOf(s).slotOf(d);
		return slot < 0 ? null : flow(s, slot);
	}

	// ---- orientation -------------------------------------------------------------------------

	private static int score(BlockGetter level, BlockPos pos, ArmShape shape, boolean countBendable) {
		int n = 0;
		for (int i = 0; i < shape.armCount(); i++) {
			Direction d = shape.slot(i);
			if (PipeConnections.canConnect(level, pos, d)
					|| (countBendable && PipeBlock.bendableEnd(level, pos.relative(d), d.getOpposite(), PipeBlock.OUT) != null)
					|| (countBendable && canTurnToward(level, pos.relative(d)))) {
				n++;
			}
		}
		return n;
	}

	/** Is there a junction at {@code npos} that isn't locked yet (not every arm joined), so it can turn an arm to us? */
	public static boolean canTurnToward(BlockGetter level, BlockPos npos) {
		BlockState n = level.getBlockState(npos);
		if (!(n.getBlock() instanceof JunctionBlock j) || j.shapes().size() < 2) {
			return false;
		}
		ArmShape shape = j.shape(n);
		return score(level, npos, shape, false) < shape.armCount();
	}

	/** Best shape for the neighbours; ties keep {@code current}. Locked once every arm is joined. */
	private ArmShape bestShape(BlockGetter level, BlockPos pos, ArmShape current, boolean countBendable) {
		int bestScore = score(level, pos, current, countBendable);
		if (!countBendable && bestScore >= current.armCount()) {
			return current;
		}
		ArmShape best = current;
		for (ArmShape s : shapes()) {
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
		} else if (n.getBlock() instanceof JunctionBlock) {
			Flow theirs = armFlow(n, back);
			return theirs == null ? null : theirs.flipped();
		} else if (PipeConnections.hopperFeeds(level, pos, d)) {
			return Flow.IN;       // a hopper's spout points at us (a new piece's arm there takes its items)
		} else if (PipeConnections.isContainer(level, pos.relative(d), back)) {
			return Flow.OUT;      // a chest, barrel... beside us: the arm there fills it
		}
		return null;
	}

	/**
	 * Set the shape. A NEW piece ({@code fromNeighbours}) takes each arm's flow from what it joins (existing pieces win).
	 * An EXISTING piece that re-orients keeps its flows: arms that stay keep theirs, and an arm that moved keeps the
	 * flow of the arm it replaced. New pipes then adapt to the piece, not the other way round.
	 */
	private BlockState withShape(BlockGetter level, BlockPos pos, BlockState old, ArmShape shape, boolean fromNeighbours) {
		BlockState s = withShapeValue(old, shape);
		ArmShape oldShape = shape(old);
		List<EnumProperty<Flow>> flows = flows();
		Flow removedFlow = null;
		for (int i = 0; i < oldShape.armCount(); i++) {
			if (shape.slotOf(oldShape.slot(i)) < 0) {
				removedFlow = old.getValue(flows.get(i));
			}
		}
		for (int i = 0; i < shape.armCount(); i++) {
			Direction d = shape.slot(i);
			Flow f = fromNeighbours ? flowFromNeighbour(level, pos, d) : null;
			if (f == null) {
				Flow previous = armFlow(old, d);
				f = previous != null ? previous : (removedFlow != null ? removedFlow : Flow.OUT);
			}
			s = s.setValue(flows.get(i), f);
		}
		// Never lose the last way in: a new piece always keeps one (every arm may meet a container, which says OUT), and
		// a piece that re-orients keeps one if it had one (several arms may move and all take the same removed flow).
		if ((fromNeighbours || anyArm(old, Flow.IN)) && !anyArm(s, Flow.IN)) {
			s = s.setValue(flows.get(keepInSlot(level, pos, old, shape)), Flow.IN);
		}
		return s;
	}

	/**
	 * Which arm of {@code shape} to make IN when none is: an arm that was IN before, else a new arm (one that moved),
	 * else an arm whose neighbour doesn't ask for OUT, else the first arm. Always a valid slot.
	 */
	private static int keepInSlot(BlockGetter level, BlockPos pos, BlockState old, ArmShape shape) {
		for (int i = 0; i < shape.armCount(); i++) {
			if (armFlow(old, shape.slot(i)) == Flow.IN) {
				return i;
			}
		}
		for (int i = 0; i < shape.armCount(); i++) {
			if (armFlow(old, shape.slot(i)) == null && flowFromNeighbour(level, pos, shape.slot(i)) != Flow.OUT) {
				return i;
			}
		}
		for (int i = 0; i < shape.armCount(); i++) {
			if (flowFromNeighbour(level, pos, shape.slot(i)) != Flow.OUT) {
				return i;
			}
		}
		return 0;
	}

	/** Conflict (red): an arm disagrees with the piece it's joined to, or there's no way in or no way out. Derived. */
	public static boolean hasConflict(BlockGetter level, BlockPos pos, BlockState s) {
		ArmShape shape = shapeOf(s);
		boolean anyIn = false;
		boolean anyOut = false;
		for (int i = 0; i < shape.armCount(); i++) {
			Direction d = shape.slot(i);
			Flow f = flow(s, i);
			anyIn |= f == Flow.IN;
			anyOut |= f == Flow.OUT;
			Flow expected = flowFromNeighbour(level, pos, d);
			if (expected != null && expected != f && PipeConnections.joinedToPipe(level, pos, d)) {
				return true;
			}
		}
		return !anyIn || !anyOut;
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
		ArmShape shape = bestShape(level, pos, initialShape(face, branch), true);
		// Default: the arm towards what we placed against comes IN, the others go OUT (a splitter). Placed against a
		// container, the arm into it goes OUT and the arm opposite comes IN (a pipe running past drops items off).
		// The best shape need not have an arm towards what we clicked, so every choice here is checked against it.
		Direction in = face.getOpposite();
		if (PipeConnections.isContainer(level, pos.relative(in), face) && !PipeConnections.hopperFeeds(level, pos, in)) {
			in = shape.slotOf(face) >= 0 ? face : null;
			for (int i = 0; in == null && i < shape.armCount(); i++) {
				if (shape.slot(i) != face.getOpposite()) {
					in = shape.slot(i);
				}
			}
		}
		if (in == null || shape.slotOf(in) < 0) {
			// No arm that way: prefer the arm opposite what we clicked, then any arm not into a container, then the first.
			in = shape.slotOf(face) >= 0 ? face : null;
			for (int i = 0; in == null && i < shape.armCount(); i++) {
				if (!PipeConnections.isContainer(level, pos.relative(shape.slot(i)), shape.slot(i).getOpposite())) {
					in = shape.slot(i);
				}
			}
			if (in == null) {
				in = shape.slot(0);
			}
		}
		BlockState s = withShapeValue(defaultBlockState(), shape);
		for (int i = 0; i < shape.armCount(); i++) {
			s = s.setValue(flows().get(i), shape.slot(i) == in ? Flow.IN : Flow.OUT);
		}
		// Arms take their flows from their neighbours; if every arm meets a container, withShape keeps the arm `in` IN.
		return withShape(level, pos, s, shape, true);
	}

	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, LivingEntity placer, ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (level.isClientSide()) {
			return;
		}
		ArmShape shape = shape(state);
		for (int i = 0; i < shape.armCount(); i++) {
			Direction d = shape.slot(i);
			// Bend a loose pipe end to us; it feeds an IN arm, and is fed by an OUT arm.
			boolean armIn = state.getValue(flows().get(i)) == Flow.IN;
			PipeBlock.bendToward(level, pos.relative(d), d.getOpposite(), armIn ? PipeBlock.OUT : PipeBlock.IN, false);
		}
		// This piece is the new one: take each arm's flow from the (existing) pipes now joined to it.
		BlockState adopted = withShape(level, pos, level.getBlockState(pos), shape, true);
		if (adopted != level.getBlockState(pos)) {
			level.setBlock(pos, adopted, Block.UPDATE_ALL);
		}
		level.scheduleTick(pos, this, 1);
	}

	@Override
	protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos,
			Direction dir, BlockPos neighborPos, BlockState neighborState, RandomSource random) {
		if (level.getBlockEntity(pos) instanceof dev.sortingpipes.block.entity.PipeNodeBlockEntity node) {
			node.wake(); // a block changed beside us: look again
		}
		ticks.scheduleTick(pos, this, 1);
		ArmShape current = shape(state);
		boolean wrenched = level.getBlockEntity(pos) instanceof PipeNodeBlockEntity be && be.isWrenched();
		ArmShape best = wrenched ? current : bestShape(level, pos, current, false); // a wrenched piece stays put
		return best == current ? state : withShape(level, pos, state, best, false);
	}

	@Override
	protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		ArmShape shape = shape(state);
		for (int i = 0; i < shape.armCount(); i++) {
			Direction d = shape.slot(i);
			BlockPos npos = pos.relative(d);
			BlockState n = level.getBlockState(npos);
			if (n.getBlock() instanceof PipeBlock) {
				Flow arm = state.getValue(flows().get(i));
				Direction back = d.getOpposite();
				boolean pipePushes = n.getValue(PipeBlock.OUT) == back;
				boolean pipePulls = n.getValue(PipeBlock.IN) == back;
				boolean disagrees = (pipePushes && arm == Flow.OUT) || (pipePulls && arm == Flow.IN);
				Direction otherEnd = pipePushes ? n.getValue(PipeBlock.IN) : n.getValue(PipeBlock.OUT);
				if (disagrees && !PipeConnections.canConnect(level, npos, otherEnd)) {
					PipeBlock.reverse(level, npos); // a new, dangling pipe adapts to the existing piece
				}
			}
		}
	}

	/**
	 * Wrench: step the piece through its shapes in a fixed cycle for the clicked face's axis (see the subclass's
	 * wrenchCycle); sneak steps backwards. Arms that keep their direction keep their flow and filters; an arm that moves
	 * takes its flow and filters with it (to a new direction a quarter turn away where possible). The piece is then
	 * marked as wrenched so it no longer re-orients itself. Returns false if this piece has only one shape.
	 */
	public boolean rotate(Level level, BlockPos pos, BlockState state, Direction.Axis axis, boolean clockwise) {
		List<? extends ArmShape> cycle = wrenchCycle(axis);
		if (cycle.size() < 2) {
			return false;
		}
		ArmShape shape = shape(state);
		ArmShape next = cycle.get(Math.floorMod(cycle.indexOf(shape) + (clockwise ? 1 : -1), cycle.size()));
		int[] map = ArmShape.armMap(shape, next); // old slot i -> new slot map[i]
		BlockState s = withShapeValue(state, next);
		for (int i = 0; i < map.length; i++) {
			s = s.setValue(flows().get(map[i]), state.getValue(flows().get(i)));
		}
		if (level.getBlockEntity(pos) instanceof PipeNodeBlockEntity be) {
			be.permuteArms(map);
			be.setWrenched(true);
		}
		level.setBlock(pos, s, Block.UPDATE_ALL);
		level.scheduleTick(pos, this, 1);
		return true;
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

	private static int itemsIn(Level level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof PipeNodeBlockEntity be ? be.itemCount() : 0;
	}

	/** How many items the section holds at its copper stage. */
	private static int capacityOf(Level level, BlockPos pos) {
		return level.getBlockEntity(pos) instanceof PipeNodeBlockEntity be ? be.capacity() : PipeNodeBlockEntity.CAPACITY;
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
		VoxelShape shape = HUB;
		ArmShape t = shape(state);
		for (int i = 0; i < t.armCount(); i++) {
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

	/** Oxidation: age on random ticks (see PipeNodeBlockEntity#weather). */
	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		if (level.getBlockEntity(pos) instanceof PipeNodeBlockEntity be) {
			be.weather(random);
		}
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level.isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		ArmShape shape = shape(state);
		if (player.isSecondaryUseActive()) {
			openFilters(level, pos, state, player);
			return InteractionResult.SUCCESS_SERVER;
		}
		// Which arm was clicked: the direction from the block centre with the largest offset.
		Vec3 rel = hit.getLocation().subtract(Vec3.atCenterOf(pos));
		Direction clicked = Direction.getApproximateNearest(rel.x, rel.y, rel.z);
		int slot = shape.slotOf(clicked);
		if (slot < 0) {
			player.sendOverlayMessage(Component.translatable("sorting_pipes.status.click_arm." + key()));
			return InteractionResult.SUCCESS_SERVER;
		}
		BlockState flipped = state.setValue(flows().get(slot), state.getValue(flows().get(slot)).flipped());
		level.setBlock(pos, flipped, Block.UPDATE_ALL);
		level.scheduleTick(pos, this, 1);
		level.playSound(null, pos, SoundEvents.COPPER_BULB_TURN_ON, SoundSource.BLOCKS, 0.6f, 1.2f);
		player.sendOverlayMessage(status(level, pos, flipped));
		return InteractionResult.SUCCESS_SERVER;
	}

	public void openFilters(Level level, BlockPos pos, BlockState state, Player player) {
		if (level.getBlockEntity(pos) instanceof PipeNodeBlockEntity be) {
			dev.sortingpipes.registry.ModMenus.open(player, be, menuLayout(pos, state),
					Component.translatable("sorting_pipes.menu." + key() + "_title"));
		}
	}

	/** The menu layout for this piece: its mode, each arm's direction, and which arms are exits. */
	public FilterLayout menuLayout(BlockPos pos, BlockState state) {
		ArmShape shape = shape(state);
		int flowBits = 0;
		int[] dirs = new int[shape.armCount()];
		for (int i = 0; i < shape.armCount(); i++) {
			if (state.getValue(flows().get(i)) == Flow.OUT) {
				flowBits |= 1 << i;
			}
			dirs[i] = shape.slot(i).ordinal();
		}
		return new FilterLayout(pos, menuMode(), FilterLayout.packDirs(dirs), flowBits);
	}

	/** The overlay status line: each arm's direction and flow, contents, status and copper stage. */
	public Component status(Level level, BlockPos pos, BlockState state) {
		ArmShape shape = shape(state);
		MutableComponent arms = Component.empty();
		for (int i = 0; i < shape.armCount(); i++) {
			if (i > 0) {
				arms.append(" · ");
			}
			arms.append(Component.translatable("sorting_pipes.status.arm",
					Component.translatable("sorting_pipes.dir." + shape.slot(i).getSerializedName()),
					Component.translatable("sorting_pipes.flow." + state.getValue(flows().get(i)).getSerializedName())));
		}
		return Component.translatable("sorting_pipes.status." + key(), arms, itemsIn(level, pos), capacityOf(level, pos),
				Component.translatable("sorting_pipes.status." + Appearance.status(level, pos, state).getSerializedName()))
				.append(Weathering.describe(level, pos));
	}
}
