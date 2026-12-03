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
 * A T piece: a hub with three arms (a run plus a branch, or a corner, see {@link TShape}); everything else is
 * {@link JunctionBlock}'s. Block states: shape (20) x the three arm flows (a, b, c) = 160, unchanged since 0.8.
 */
public class TPieceBlock extends JunctionBlock {
	public static final EnumProperty<TShape> SHAPE = EnumProperty.create("shape", TShape.class);
	public static final List<EnumProperty<Flow>> FLOWS = List.of(
			EnumProperty.create("a", Flow.class), EnumProperty.create("b", Flow.class), EnumProperty.create("c", Flow.class));

	public TPieceBlock(BlockBehaviour.Properties props) {
		super(props);
	}

	@Override
	protected BlockState defaultState(BlockState any) {
		BlockState s = any.setValue(SHAPE, TShape.Z_EAST);
		for (int i = 0; i < 3; i++) {
			s = s.setValue(FLOWS.get(i), i == 1 ? Flow.IN : Flow.OUT);
		}
		return s;
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
		builder.add(SHAPE); // identity only: orientation + arm flows; the rest is derived (see Appearance)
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
		return Arrays.asList(TShape.values());
	}

	@Override
	protected BlockState withShapeValue(BlockState s, ArmShape shape) {
		return s.setValue(SHAPE, (TShape) shape);
	}

	/** The run along the clicked face's axis, the branch towards where the player looks. */
	@Override
	protected ArmShape initialShape(Direction face, Direction branch) {
		return TShape.of(face.getAxis(), branch);
	}

	/**
	 * All 20 shapes for the clicked face's axis. Seen down the axis, with the ring of 4 sides around it in clockwise
	 * order (r0..r3: north first for a top/bottom click, up first otherwise): flat across the axis (branch r0..r3); one
	 * arm on the axis's positive end with the other two like a pipe in the ring (4 corners going round, then the 2 Ts
	 * whose branch is that arm); run along the axis (branch r0..r3); as before with the arm on the negative end.
	 */
	@Override
	protected List<? extends ArmShape> wrenchCycle(Direction.Axis axis) {
		return TShape.wrenchCycle(axis);
	}

	@Override
	protected int menuMode() {
		return FilterLayout.T;
	}

	@Override
	protected String key() {
		return "t_piece";
	}
}
