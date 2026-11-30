// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Extractor: a pipe whose IN end is a funnel on a container. Every step it pulls items out of that container
 * (see PipeNodeBlockEntity) and sends them out of its OUT end like a pipe. The funnel never moves; right-click
 * reverses the flow through it (exit and inline feed side swap) and the wrench moves its exit.
 */
public class ExtractorBlock extends PipeBlock {
	public ExtractorBlock(BlockBehaviour.Properties props) {
		super(props);
	}

	/** Does the neighbour on side {@code d} push items into us through that face? */
	public static boolean feedsInto(BlockGetter level, BlockPos pos, Direction d) {
		BlockState n = level.getBlockState(pos.relative(d));
		Direction back = d.getOpposite();
		if (n.getBlock() instanceof PipeBlock) {
			return n.getValue(OUT) == back;
		}
		return n.getBlock() instanceof TPieceBlock && TPieceBlock.armFlow(n, back) == Flow.OUT;
	}

	/** Our inline feed side: the first side (not funnel or exit) a neighbour pushes into, or null. Derived, not stored. */
	public static Direction feedSide(BlockGetter level, BlockPos pos, BlockState state) {
		Direction in = state.getValue(IN);
		Direction out = state.getValue(OUT);
		for (Direction d : Direction.values()) {
			if (d != in && d != out && feedsInto(level, pos, d)) {
				return d;
			}
		}
		return null;
	}

	/** Can a pipe end on face {@code back} of the extractor {@code n} at {@code npos} push into it? (Free side, or ours.) */
	public static boolean acceptsFeed(BlockGetter level, BlockPos npos, BlockState n, Direction back) {
		if (back == n.getValue(IN) || back == n.getValue(OUT)) {
			return false;
		}
		Direction cur = feedSide(level, npos, n);
		return cur == null || cur == back;
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext ctx) {
		Level level = ctx.getLevel();
		BlockPos pos = ctx.getClickedPos();
		Direction face = ctx.getClickedFace();
		Direction toClicked = face.getOpposite();
		BlockPos src = pos.relative(toClicked);
		if (!PipeConnections.isContainer(level, src) && !PipeConnections.isFillSource(level, src)) {
			return super.getStateForPlacement(ctx); // not on a container: place like a pipe (it waits for a source)
		}
		// Inline: something already pushes into one of our sides, or a neighbouring extractor's loose exit can bend
		// round to us. Then items pass straight through: exit on the opposite side.
		Direction feed = null;
		for (Direction d : Direction.values()) {
			if (d != toClicked && feedsInto(level, pos, d)) {
				feed = d;
				break;
			}
		}
		if (feed == null) {
			feed = bendableExtractor(level, pos, toClicked);
		}
		if (feed != null && feed.getOpposite() != toClicked) {
			return ends(defaultBlockState(), toClicked, feed.getOpposite());
		}
		// Funnel on the clicked container; exit straight away from it, unless a pipe/T/container beside us can take it.
		Direction out = face;
		Direction side = cornerNeighbour(level, pos, toClicked, true);
		if (side != null && side != toClicked) {
			out = side;
		}
		return ends(defaultBlockState(), toClicked, intoNearbyContainer(level, pos, toClicked, out));
	}

	/** A side with a neighbouring extractor whose loose exit could bend round to feed us (null if none). */
	private static Direction bendableExtractor(BlockGetter level, BlockPos pos, Direction except) {
		for (Direction d : Direction.values()) {
			BlockPos npos = pos.relative(d);
			if (d != except && level.getBlockState(npos).getBlock() instanceof ExtractorBlock
					&& bendableEnd(level, npos, d.getOpposite(), OUT) == OUT) {
				return d;
			}
		}
		return null;
	}

	/** After placing inline: bend the upstream extractor's loose exit into our feed side (straight behind our exit). */
	@Override
	public void setPlacedBy(Level level, BlockPos pos, BlockState state, net.minecraft.world.entity.LivingEntity placer,
			net.minecraft.world.item.ItemStack stack) {
		super.setPlacedBy(level, pos, state, placer, stack);
		if (level.isClientSide()) {
			return;
		}
		Direction behind = state.getValue(OUT).getOpposite();
		BlockPos npos = pos.relative(behind);
		if (behind != state.getValue(IN) && level.getBlockState(npos).getBlock() instanceof ExtractorBlock) {
			bendToward(level, npos, behind.getOpposite(), OUT, true);
		}
	}

	/**
	 * Right-click (empty hand): reverse the extractor, like a pipe. Its exit and its inline feed side swap; with no
	 * feed, the exit moves to the opposite side (unless that's the funnel, which stays on its container: then nothing
	 * changes and the player is told to use the wrench). Neighbours aren't touched: like pipes, they show red until
	 * the player reverses them too. Sneak + right-click: filter menu (usually opened earlier, by SneakUse).
	 */
	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level.isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		if (player.isSecondaryUseActive()) {
			openFilters(level, pos, state, player);
			return InteractionResult.SUCCESS_SERVER;
		}
		if (!reverseLine(level, pos)) {
			player.sendOverlayMessage(net.minecraft.network.chat.Component.translatable("sorting_pipes.extractor.no_reverse"));
			return InteractionResult.SUCCESS_SERVER;
		}
		level.playSound(null, pos, net.minecraft.sounds.SoundEvents.COPPER_BULB_TURN_ON, net.minecraft.sounds.SoundSource.BLOCKS,
				0.6f, 1.2f);
		player.sendOverlayMessage(status(level, pos, level.getBlockState(pos)));
		return InteractionResult.SUCCESS_SERVER;
	}

	/**
	 * The connected line of extractors through {@code start}: extractors joined exit-to-feed (a row under furnaces,
	 * cauldrons, hives...), followed both ways. A lone extractor is a line of one.
	 */
	public static java.util.List<BlockPos> line(BlockGetter level, BlockPos start) {
		java.util.List<BlockPos> found = new java.util.ArrayList<>();
		java.util.ArrayDeque<BlockPos> todo = new java.util.ArrayDeque<>(java.util.List.of(start));
		while (!todo.isEmpty()) {
			BlockPos p = todo.poll();
			BlockState s = level.getBlockState(p);
			if (found.contains(p) || !(s.getBlock() instanceof ExtractorBlock)) {
				continue;
			}
			found.add(p);
			Direction out = s.getValue(OUT); // downstream: the extractor we feed
			BlockPos next = p.relative(out);
			BlockState ns = level.getBlockState(next);
			if (ns.getBlock() instanceof ExtractorBlock && feedSide(level, next, ns) == out.getOpposite()) {
				todo.add(next);
			}
			Direction feed = feedSide(level, p, s); // upstream: the extractor feeding us
			if (feed != null && level.getBlockState(p.relative(feed)).getBlock() instanceof ExtractorBlock) {
				todo.add(p.relative(feed));
			}
		}
		return found;
	}

	/**
	 * Reverse the whole connected line of extractors through {@code pos}, so items run the other way along it: each
	 * one's exit and feed side swap; the old first one (no feed) sends its exit straight out the far end. Funnels never
	 * move. False (nothing changed) if an exit would have to go onto a funnel. Pieces attached beyond the line aren't
	 * touched: like pipes, they show red until the player re-routes them.
	 */
	public static boolean reverseLine(Level level, BlockPos pos) {
		java.util.List<BlockPos> line = line(level, pos);
		java.util.Map<BlockPos, BlockState> reversed = new java.util.LinkedHashMap<>();
		for (BlockPos p : line) { // work everything out from the old states first
			BlockState s = level.getBlockState(p);
			Direction feed = feedSide(level, p, s);
			Direction exit = feed != null ? feed : s.getValue(OUT).getOpposite();
			if (exit == s.getValue(IN)) {
				return false;
			}
			reversed.put(p, s.setValue(OUT, exit));
		}
		reversed.forEach((p, s) -> level.setBlock(p, s, Block.UPDATE_ALL));
		return true;
	}

	/**
	 * Wrench: move the exit to the next side in a fixed order (sneak: the previous one): straight out from the funnel
	 * first, then the 4 sides around the funnel's axis going clockwise (north first for a funnel on the top or bottom,
	 * up first otherwise, as for the pipe wrench). The funnel stays put. A feed on the new exit side shows red.
	 */
	public static void moveExit(Level level, BlockPos pos, BlockState state, boolean forward) {
		Direction in = state.getValue(IN);
		Direction[] order = new Direction[5];
		order[0] = in.getOpposite();
		order[1] = in.getAxis() == Direction.Axis.Y ? Direction.NORTH : Direction.UP;
		for (int i = 2; i < 5; i++) {
			order[i] = order[i - 1].getClockWise(in.getAxis());
		}
		int index = java.util.Arrays.asList(order).indexOf(state.getValue(OUT));
		Direction exit = order[Math.floorMod(index + (forward ? 1 : -1), order.length)];
		level.setBlock(pos, state.setValue(OUT, exit), Block.UPDATE_ALL);
	}

	public void openFilters(Level level, BlockPos pos, BlockState state, Player player) {
		if (level.getBlockEntity(pos) instanceof dev.sortingpipes.block.entity.PipeNodeBlockEntity be) {
			var layout = new dev.sortingpipes.menu.FilterLayout(pos, dev.sortingpipes.menu.FilterLayout.EXTRACTOR, state.getValue(OUT).ordinal(), 1);
			dev.sortingpipes.registry.ModMenus.open(player, be, layout,
					net.minecraft.network.chat.Component.translatable("sorting_pipes.menu.extractor_title"));
			player.sendOverlayMessage(status(level, pos, state)); // right-click now reverses: the status shows here
		}
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
		VoxelShape shape = Shapes.or(Block.box(5, 5, 5, 11, 11, 11), funnelShape(state.getValue(IN)), TPieceBlock.armShape(state.getValue(OUT)));
		Direction feed = feedSide(level, pos, state);
		return feed == null ? shape : Shapes.or(shape, TPieceBlock.armShape(feed));
	}

	/** Stepped funnel on face {@code d}: 12x12 mouth, then 10x10 and 8x8, 3 px each (into the pipe core). */
	private static VoxelShape funnelShape(Direction d) {
		return Shapes.or(slab(d, 2, 0, 3), slab(d, 3, 3, 6), slab(d, 4, 6, 9));
	}

	/** A square slab against face {@code d}: inset {@code inset} px on the other two axes, {@code d0}..{@code d1} px deep. */
	private static VoxelShape slab(Direction d, double inset, double d0, double d1) {
		double lo = inset;
		double hi = 16 - inset;
		return switch (d) {
			case NORTH -> Block.box(lo, lo, d0, hi, hi, d1);
			case SOUTH -> Block.box(lo, lo, 16 - d1, hi, hi, 16 - d0);
			case WEST -> Block.box(d0, lo, lo, d1, hi, hi);
			case EAST -> Block.box(16 - d1, lo, lo, 16 - d0, hi, hi);
			case DOWN -> Block.box(lo, d0, lo, hi, d1, hi);
			case UP -> Block.box(lo, 16 - d1, lo, hi, 16 - d0, hi);
		};
	}
}
