// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import dev.sortingpipes.menu.FilterLayout;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/**
 * A star piece: a hub with an arm on every face. It has one shape, so it never re-orients and the wrench has nothing
 * to turn; each arm's flow is in the block state, named after its face. Block states: 2^6 = 64.
 */
public class StarPieceBlock extends JunctionBlock {
	/** The star's only shape: arms in {@link Direction} order (down, up, north, south, west, east). */
	public enum StarShape implements ArmShape {
		ALL;

		private static final Direction[] ARMS = Direction.values();

		@Override
		public Direction[] arms() {
			return ARMS;
		}
	}

	public static final List<EnumProperty<Flow>> FLOWS = List.of(EnumProperty.create("down", Flow.class),
			EnumProperty.create("up", Flow.class), EnumProperty.create("north", Flow.class),
			EnumProperty.create("south", Flow.class), EnumProperty.create("west", Flow.class),
			EnumProperty.create("east", Flow.class));

	public StarPieceBlock(BlockBehaviour.Properties props) {
		super(props);
	}

	@Override
	protected BlockState defaultState(BlockState any) {
		BlockState s = any;
		for (int i = 0; i < 6; i++) {
			s = s.setValue(FLOWS.get(i), i == 0 ? Flow.IN : Flow.OUT);
		}
		return s;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		FLOWS.forEach(builder::add);
	}

	@Override
	public List<EnumProperty<Flow>> flows() {
		return FLOWS;
	}

	@Override
	public ArmShape shape(BlockState s) {
		return StarShape.ALL;
	}

	@Override
	protected List<? extends ArmShape> shapes() {
		return List.of(StarShape.ALL);
	}

	@Override
	protected BlockState withShapeValue(BlockState s, ArmShape shape) {
		return s;
	}

	@Override
	protected ArmShape initialShape(Direction face, Direction branch) {
		return StarShape.ALL;
	}

	@Override
	protected List<? extends ArmShape> wrenchCycle(Direction.Axis axis) {
		return List.of(StarShape.ALL);
	}

	@Override
	protected int menuMode() {
		return FilterLayout.STAR;
	}

	@Override
	protected String key() {
		return "star_piece";
	}
}
