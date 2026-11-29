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
 * (see PipeNodeBlockEntity) and sends them out of its OUT end like a pipe. It can't be flipped.
 */
public class ExtractorBlock extends PipeBlock {
	/** A filter is set: only matching items are pulled (blue exit dot). Kept in sync by the block entity. */
	public static final net.minecraft.world.level.block.state.properties.BooleanProperty FILTERED =
			net.minecraft.world.level.block.state.properties.BooleanProperty.create("filtered");

	/** Inline feed: the side an upstream pipe/extractor/T pushes items into us through (they pass straight on). */
	public static final net.minecraft.world.level.block.state.properties.EnumProperty<FeedSide> FEED =
			net.minecraft.world.level.block.state.properties.EnumProperty.create("feed", FeedSide.class);

	public ExtractorBlock(BlockBehaviour.Properties props) {
		super(props);
		registerDefaultState(defaultBlockState().setValue(FILTERED, false).setValue(FEED, FeedSide.NONE));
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

	/** Our feed side: the current one while it still feeds us, otherwise the first side (not funnel/exit) that does. */
	public static FeedSide computeFeed(BlockGetter level, BlockPos pos, BlockState state) {
		Direction in = state.getValue(IN);
		Direction out = state.getValue(OUT);
		Direction cur = state.getValue(FEED).dir();
		if (cur != null && cur != in && cur != out && feedsInto(level, pos, cur)) {
			return state.getValue(FEED);
		}
		for (Direction d : Direction.values()) {
			if (d != in && d != out && feedsInto(level, pos, d)) {
				return FeedSide.of(d);
			}
		}
		return FeedSide.NONE;
	}

	/** Can a pipe end on face {@code back} of extractor {@code n} push into it? (A side face, free or already ours.) */
	public static boolean acceptsFeed(BlockState n, Direction back) {
		if (back == n.getValue(IN) || back == n.getValue(OUT)) {
			return false;
		}
		Direction cur = n.getValue(FEED).dir();
		return cur == null || cur == back;
	}

	@Override
	protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
		super.createBlockStateDefinition(builder);
		builder.add(FILTERED, FEED);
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
			return withConflict(level, pos, ends(defaultBlockState(), toClicked, feed.getOpposite()));
		}
		// Funnel on the clicked container; exit straight away from it, unless a pipe/T/container beside us can take it.
		Direction out = face;
		Direction side = cornerNeighbour(level, pos, toClicked, true);
		if (side != null && side != toClicked) {
			out = side;
		}
		return withConflict(level, pos, ends(defaultBlockState(), toClicked, intoNearbyContainer(level, pos, toClicked, out)));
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
		if (behind != state.getValue(IN) && level.getBlockState(npos).getBlock() instanceof ExtractorBlock
				&& bendToward(level, npos, behind.getOpposite(), OUT, true)) {
			level.setBlock(pos, withConflict(level, pos, level.getBlockState(pos)), Block.UPDATE_ALL);
		}
	}

	/** No flipping (the funnel must stay on its container). Right-click: status. Sneak + right-click: filter menu. */
	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (level.isClientSide()) {
			return InteractionResult.SUCCESS;
		}
		if (player.isSecondaryUseActive()) {
			openFilters(level, pos, state, player);
			return InteractionResult.SUCCESS_SERVER;
		}
		player.sendOverlayMessage(status(level, pos, state));
		return InteractionResult.SUCCESS_SERVER;
	}

	public void openFilters(Level level, BlockPos pos, BlockState state, Player player) {
		if (level.getBlockEntity(pos) instanceof dev.sortingpipes.block.entity.PipeNodeBlockEntity be) {
			var layout = new dev.sortingpipes.menu.FilterLayout(pos, dev.sortingpipes.menu.FilterLayout.EXTRACTOR, state.getValue(OUT).ordinal(), 1);
			dev.sortingpipes.registry.ModMenus.open(player, be, layout,
					net.minecraft.network.chat.Component.translatable("sorting_pipes.menu.extractor_title"));
		}
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
		VoxelShape shape = Shapes.or(Block.box(5, 5, 5, 11, 11, 11), funnelShape(state.getValue(IN)), TPieceBlock.armShape(state.getValue(OUT)));
		Direction feed = state.getValue(FEED).dir();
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
