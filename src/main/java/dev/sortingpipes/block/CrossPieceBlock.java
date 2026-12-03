// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import dev.sortingpipes.menu.FilterLayout;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;

/**
 * A 4-way piece: a hub with four arms, as a flat cross or a 3D shape (see {@link CrossShape}). Like the T piece it
 * turns to meet its neighbours until all four arms are joined, and the wrench steps it through all 15 shapes.
 * Block states: shape (15) x the four arm flows (a..d) = 240.
 */
public class CrossPieceBlock extends JunctionBlock {
	public static final EnumProperty<CrossShape> SHAPE = EnumProperty.create("shape", CrossShape.class);
	public static final List<EnumProperty<Flow>> FLOWS = List.of(EnumProperty.create("a", Flow.class),
			EnumProperty.create("b", Flow.class), EnumProperty.create("c", Flow.class), EnumProperty.create("d", Flow.class));

	public CrossPieceBlock(BlockBehaviour.Properties props) {
		super(props);
	}

	@Override
	protected BlockState defaultState(BlockState any) {
		BlockState s = any.setValue(SHAPE, CrossShape.FLAT_Y);
		for (int i = 0; i < 4; i++) {
			s = s.setValue(FLOWS.get(i), i == 0 ? Flow.IN : Flow.OUT);
		}
		return s;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(SHAPE);
		FLOWS.forEach(builder::add);
	}

	@Override
	public List<EnumProperty<Flow>> flows() {
		return FLOWS;
	}

	@Override
	public ArmShape shape(BlockState s) {
		return s.getValue(SHAPE);
	}

	@Override
	protected List<? extends ArmShape> shapes() {
		return Arrays.asList(CrossShape.values());
	}

	@Override
	protected BlockState withShapeValue(BlockState s, ArmShape shape) {
		return s.setValue(SHAPE, (CrossShape) shape);
	}

	/**
	 * As the T piece: a run along the clicked face's axis and a branch towards where the player looks, plus the arm
	 * opposite the branch: the flat cross across the remaining axis.
	 */
	@Override
	protected ArmShape initialShape(Direction face, Direction branch) {
		for (Direction.Axis axis : Direction.Axis.values()) {
			if (axis != face.getAxis() && axis != branch.getAxis()) {
				return CrossShape.flatAcross(axis);
			}
		}
		return CrossShape.FLAT_Y;
	}

	@Override
	protected List<? extends ArmShape> wrenchCycle(Direction.Axis axis) {
		return CrossShape.wrenchCycle(axis);
	}

	@Override
	protected int menuMode() {
		return FilterLayout.CROSS;
	}

	@Override
	protected String key() {
		return "cross_piece";
	}
}
