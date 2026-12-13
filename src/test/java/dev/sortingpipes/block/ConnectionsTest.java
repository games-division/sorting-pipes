// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.sortingpipes.TestGame;
import dev.sortingpipes.TestWorld;
import dev.sortingpipes.registry.ModBlocks;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** What pieces join, and when they show the red conflict (README "Pipes", "T, 4-way and star pieces"; DESIGN.md §4). */
class ConnectionsTest {
	private static final BlockPos O = BlockPos.ZERO;

	@BeforeAll
	static void start() {
		TestGame.start();
	}

	private static BlockState pipe(Direction in, Direction out) {
		return ModBlocks.COPPER_PIPE.defaultBlockState().setValue(PipeBlock.IN, in).setValue(PipeBlock.OUT, out);
	}

	private static BlockState extractor(Direction funnel, Direction exit) {
		return ModBlocks.COPPER_EXTRACTOR.defaultBlockState().setValue(PipeBlock.IN, funnel).setValue(PipeBlock.OUT, exit);
	}

	private static BlockState t(TShape shape, Flow a, Flow b, Flow c) {
		return ModBlocks.COPPER_T_PIECE.defaultBlockState().setValue(TPieceBlock.SHAPE, shape)
				.setValue(TPieceBlock.FLOWS.get(0), a).setValue(TPieceBlock.FLOWS.get(1), b).setValue(TPieceBlock.FLOWS.get(2), c);
	}

	// ---- joining ---------------------------------------------------------------------------------

	@Test
	void pipesJoinOnlyThroughTheirEnds() {
		TestWorld w = new TestWorld().set(O, pipe(Direction.WEST, Direction.EAST));
		assertTrue(PipeConnections.canConnect(w, O.west(), Direction.EAST), "its in end");
		assertTrue(PipeConnections.canConnect(w, O.east(), Direction.WEST), "its out end");
		assertFalse(PipeConnections.canConnect(w, O.north(), Direction.SOUTH), "passing by isn't enough");
		assertFalse(PipeConnections.canConnect(w, O.above(), Direction.DOWN));
	}

	@Test
	void junctionsJoinOnlyThroughAnArm() {
		TestWorld w = new TestWorld().set(O, t(TShape.Z_EAST, Flow.OUT, Flow.IN, Flow.OUT)); // arms south, north, east
		assertTrue(PipeConnections.canConnect(w, O.east(), Direction.WEST));
		assertTrue(PipeConnections.canConnect(w, O.north(), Direction.SOUTH));
		assertFalse(PipeConnections.canConnect(w, O.west(), Direction.EAST), "no arm faces west");
	}

	@Test
	void extractorsJoinOnAnyFaceButTheFunnel() {
		TestWorld w = new TestWorld().set(O, extractor(Direction.DOWN, Direction.UP));
		assertFalse(PipeConnections.canConnect(w, O.below(), Direction.UP), "the funnel sits on its container");
		for (Direction d : new Direction[]{Direction.UP, Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST}) {
			assertTrue(PipeConnections.canConnect(w, O.relative(d), d.getOpposite()), d.toString());
		}
	}

	@Test
	void containersJoinAndOtherBlocksDoNot() {
		TestWorld w = new TestWorld().set(O, new ChestBlockEntity(O, Blocks.CHEST.defaultBlockState()))
				.set(O.above(), Blocks.STONE.defaultBlockState())
				.set(O.below(), Blocks.WATER_CAULDRON.defaultBlockState());
		assertTrue(PipeConnections.canConnect(w, O.east(), Direction.WEST), "a chest");
		assertFalse(PipeConnections.canConnect(w, O.above().east(), Direction.WEST), "stone");
		assertFalse(PipeConnections.canConnect(w, O.north().north(), Direction.SOUTH), "air");
		assertTrue(PipeConnections.isContainer(w, O.below()), "pipes push bottles and buckets into cauldrons");
		assertTrue(PipeConnections.isFillSource(w, O.below()));
	}

	@Test
	void aHopperFeedsOnlyTheFaceItsSpoutPointsAt() {
		TestWorld w = new TestWorld().set(O.above(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
		assertTrue(PipeConnections.hopperFeeds(w, O, Direction.UP));
		assertFalse(PipeConnections.hopperFeeds(w, O.north().below(), Direction.UP), "a hopper above something else");
		w.set(O.west(), Blocks.HOPPER.defaultBlockState().setValue(HopperBlock.FACING, Direction.DOWN));
		assertFalse(PipeConnections.hopperFeeds(w, O, Direction.WEST), "pointing down, not at us");
	}

	// ---- pipe conflicts --------------------------------------------------------------------------

	@Test
	void pipesFlowingTheSameWayAgree() {
		TestWorld w = new TestWorld().set(O, pipe(Direction.WEST, Direction.EAST)).set(O.east(), pipe(Direction.WEST, Direction.EAST));
		assertFalse(PipeBlock.hasConflict(w, O, w.getBlockState(O)));
		assertFalse(PipeBlock.hasConflict(w, O.east(), w.getBlockState(O.east())));
	}

	@Test
	void outMeetingOutIsAConflict() {
		TestWorld w = new TestWorld().set(O, pipe(Direction.WEST, Direction.EAST)).set(O.east(), pipe(Direction.EAST, Direction.WEST));
		assertTrue(PipeBlock.hasConflict(w, O, w.getBlockState(O)));
		assertTrue(PipeBlock.hasConflict(w, O.east(), w.getBlockState(O.east())));
	}

	@Test
	void inMeetingInIsAConflict() {
		TestWorld w = new TestWorld().set(O, pipe(Direction.EAST, Direction.WEST)).set(O.east(), pipe(Direction.WEST, Direction.EAST));
		assertTrue(PipeBlock.hasConflict(w, O, w.getBlockState(O)));
	}

	@Test
	void openEndsAndContainersAreNoConflict() {
		TestWorld w = new TestWorld().set(O, pipe(Direction.WEST, Direction.EAST))
				.set(O.east(), new ChestBlockEntity(O.east(), Blocks.CHEST.defaultBlockState()));
		assertFalse(PipeBlock.hasConflict(w, O, w.getBlockState(O)));
	}

	@Test
	void pipeIntoAJunction() {
		BlockPos tp = O.east(); // Z_EAST at tp: arms south (a), north (b), east (c); none faces west
		BlockState into = t(TShape.X_NORTH, Flow.IN, Flow.OUT, Flow.OUT); // arms east (a), west (b), north (c)
		TestWorld w = new TestWorld().set(O, pipe(Direction.WEST, Direction.EAST)).set(tp, into);
		assertTrue(PipeBlock.hasConflict(w, O, w.getBlockState(O)), "pushing into an OUT arm");
		w.set(tp, t(TShape.X_NORTH, Flow.OUT, Flow.IN, Flow.OUT));
		assertFalse(PipeBlock.hasConflict(w, O, w.getBlockState(O)), "pushing into an IN arm of a T with an exit");
		w.set(tp, t(TShape.X_NORTH, Flow.IN, Flow.IN, Flow.IN));
		assertTrue(PipeBlock.hasConflict(w, O, w.getBlockState(O)), "feeding a T with no way out");
	}

	@Test
	void anExtractorSideTakesOneFeed() {
		BlockPos ex = O.east();
		TestWorld w = new TestWorld().set(ex, extractor(Direction.DOWN, Direction.EAST))
				.set(O, pipe(Direction.WEST, Direction.EAST));
		assertTrue(ExtractorBlock.acceptsFeed(w, ex, w.getBlockState(ex), Direction.WEST));
		assertFalse(PipeBlock.hasConflict(w, O, w.getBlockState(O)), "a pipe feeding the side passes through");
		assertSame(Direction.WEST, ExtractorBlock.feedSide(w, ex, w.getBlockState(ex)));
		w.set(ex.north(), pipe(Direction.NORTH, Direction.SOUTH)); // a second pipe feeding another side
		BlockState e = w.getBlockState(ex);
		assertTrue(ExtractorBlock.acceptsFeed(w, ex, e, Direction.WEST) != ExtractorBlock.acceptsFeed(w, ex, e, Direction.NORTH),
				"only one side takes a feed");
		assertTrue(PipeBlock.hasConflict(w, O, w.getBlockState(O)) != PipeBlock.hasConflict(w, ex.north(), w.getBlockState(ex.north())),
				"the other feeder shows a conflict");
		assertFalse(ExtractorBlock.acceptsFeed(w, ex, w.getBlockState(ex), Direction.DOWN), "never the funnel");
	}

	// ---- junction conflicts ----------------------------------------------------------------------

	@Test
	void aJunctionNeedsAtLeastOneInAndOneOut() {
		TestWorld w = new TestWorld();
		assertFalse(JunctionBlock.hasConflict(w, O, t(TShape.Z_EAST, Flow.OUT, Flow.IN, Flow.OUT)));
		assertTrue(JunctionBlock.hasConflict(w, O, t(TShape.Z_EAST, Flow.OUT, Flow.OUT, Flow.OUT)), "no way in");
		assertTrue(JunctionBlock.hasConflict(w, O, t(TShape.Z_EAST, Flow.IN, Flow.IN, Flow.IN)), "no way out");
	}

	@Test
	void anArmDisagreeingWithAJoinedPipeIsAConflict() {
		BlockState tee = t(TShape.Z_EAST, Flow.OUT, Flow.IN, Flow.OUT); // east arm (c) is OUT
		TestWorld w = new TestWorld().set(O, tee).set(O.east(), pipe(Direction.WEST, Direction.EAST));
		assertFalse(JunctionBlock.hasConflict(w, O, tee), "the pipe takes from our exit");
		w.set(O.east(), pipe(Direction.EAST, Direction.WEST));
		assertTrue(JunctionBlock.hasConflict(w, O, tee), "the pipe pushes into our exit");
	}

	@Test
	void armQueries() {
		BlockState tee = t(TShape.Z_EAST, Flow.OUT, Flow.IN, Flow.OUT);
		assertSame(TShape.Z_EAST, JunctionBlock.shapeOf(tee));
		assertSame(Flow.IN, JunctionBlock.armFlow(tee, Direction.NORTH));
		assertSame(Flow.OUT, JunctionBlock.armFlow(tee, Direction.EAST));
		assertNull(JunctionBlock.armFlow(tee, Direction.WEST));
		assertNull(JunctionBlock.armFlow(pipe(Direction.WEST, Direction.EAST), Direction.WEST), "not a junction");
		assertTrue(JunctionBlock.anyArm(tee, Flow.IN));
		assertFalse(JunctionBlock.anyArm(t(TShape.Z_EAST, Flow.OUT, Flow.OUT, Flow.OUT), Flow.IN));
	}

	// ---- block states (DESIGN.md §12: identity only) -----------------------------------------------

	@Test
	void blockStateCounts() {
		assertEquals(160, ModBlocks.COPPER_T_PIECE.getStateDefinition().getPossibleStates().size(), "T: 20 shapes x 2^3");
		assertEquals(240, ModBlocks.COPPER_CROSS_PIECE.getStateDefinition().getPossibleStates().size(), "4-way: 15 x 2^4");
		assertEquals(64, ModBlocks.COPPER_STAR_PIECE.getStateDefinition().getPossibleStates().size(), "star: 2^6");
		Set<Property<?>> pipeProps = Set.copyOf(ModBlocks.COPPER_PIPE.getStateDefinition().getProperties());
		assertEquals(Set.of(PipeBlock.IN, PipeBlock.OUT), pipeProps, "pipe: in and out only");
		assertEquals(pipeProps, Set.copyOf(ModBlocks.COPPER_EXTRACTOR.getStateDefinition().getProperties()));
	}

	@Test
	void newStarHasOneInAndTheRestOut() {
		BlockState star = ModBlocks.COPPER_STAR_PIECE.defaultBlockState();
		assertFalse(JunctionBlock.hasConflict(new TestWorld(), O, star));
	}

	// ---- a new piece's starting shape (DESIGN.md §3) -------------------------------------------------

	@Test
	void newTAndFourWayStartFromTheClickedFaceAndTheLook() {
		TPieceBlock tBlock = (TPieceBlock) ModBlocks.COPPER_T_PIECE;
		CrossPieceBlock crossBlock = (CrossPieceBlock) ModBlocks.COPPER_CROSS_PIECE;
		for (Direction face : Direction.values()) {
			for (Direction look : Direction.values()) {
				if (look.getAxis() == face.getAxis()) {
					continue;
				}
				ArmShape tShape = tBlock.initialShape(face, look);
				assertSame(TShape.of(face.getAxis(), look), tShape, "T: run along the clicked face's axis, branch to the look");
				ArmShape cross = crossBlock.initialShape(face, look);
				assertTrue(cross.hasExactly(face, face.getOpposite(), look, look.getOpposite()),
						"4-way: the flat cross containing the face's axis and the look");
			}
		}
		assertEquals(TShape.wrenchCycle(Direction.Axis.Y), tBlock.wrenchCycle(Direction.Axis.Y));
		assertEquals(CrossShape.wrenchCycle(Direction.Axis.X), crossBlock.wrenchCycle(Direction.Axis.X));
	}
}
