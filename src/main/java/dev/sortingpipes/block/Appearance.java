// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import dev.sortingpipes.block.entity.PipeNodeBlockEntity;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.HopperBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * What a pipe piece looks like, worked out from its block state (identity: ends / orientation / flows), its neighbours
 * (flanges, feed arm, conflict) and its block entity's render data (status, filter marks, oxidation stage).
 * Plain data, common code: the Fabric client draws it (PipeNodeModel); a Polymer version can reuse it later.
 * Block states only hold identity; see DESIGN.md section 12.
 */
public record Appearance(List<Part> parts, int stage) {
	/** One part model (models/block/&lt;model&gt;.json, authored facing north) turned to face {@code facing} (null: as is). */
	public record Part(String model, Direction facing) {}

	/** Every part model name {@link #compute} can return (the client bakes these, plus their oxidation copies). */
	public static final List<String> ALL_MODELS = allModels();

	private static List<String> allModels() {
		List<String> m = new ArrayList<>(List.of("copper_pipe_in", "copper_pipe_out", "copper_pipe_out_jammed",
				"copper_pipe_out_conflict", "copper_pipe_out_closed", "copper_pipe_out_filtered", "copper_pipe_out_blocked", "copper_pipe_flange",
				"copper_pipe_hopper_socket", "copper_pipe_hopper_offset", "copper_pipe_hopper_spout",
				"copper_extractor_funnel", "copper_t_hub", "copper_t_hub_conflict", "copper_t_hub_jammed", "copper_t_hub_closed", "copper_t_arm_in",
				"copper_extractor_switch_on", "copper_extractor_switch_off"));
		for (int n = 1; n <= 6; n++) { // exit number (pips) 1..6: T piece up to 3, 4-way up to 4, star up to 6
			for (String look : List.of("ok", "conflict", "filtered", "blocked")) { // jams and closed show on the hub
				m.add("copper_t_arm_out" + n + "_" + look);
			}
		}
		return List.copyOf(m);
	}

	/** The block entity's render data (or the defaults when there isn't one, e.g. in an item or before it syncs). */
	public static PipeNodeBlockEntity.RenderData data(BlockGetter level, BlockPos pos) {
		return level.getBlockEntityRenderData(pos) instanceof PipeNodeBlockEntity.RenderData d ? d : PipeNodeBlockEntity.RenderData.DEFAULT;
	}

	/** Status shown to the player: conflict (derived from neighbours) wins over the block entity's ok/jammed/closed. */
	public static PipeStatus status(BlockGetter level, BlockPos pos, BlockState state) {
		boolean conflict = state.getBlock() instanceof JunctionBlock
				? JunctionBlock.hasConflict(level, pos, state)
				: state.getBlock() instanceof PipeBlock && PipeBlock.hasConflict(level, pos, state);
		return conflict ? PipeStatus.CONFLICT : data(level, pos).status();
	}

	public static Appearance compute(BlockGetter level, BlockPos pos, BlockState state) {
		PipeNodeBlockEntity.RenderData data = data(level, pos);
		PipeStatus status = status(level, pos, state);
		List<Part> parts = new ArrayList<>(8);
		if (state.getBlock() instanceof JunctionBlock) {
			ArmShape shape = JunctionBlock.shapeOf(state);
			// Conflict, jam and closed show on the hub (red / amber / grey); jam and closed keep the exits' own pips
			// (green, or blue = filtered), so the filter marks stay visible.
			parts.add(new Part(switch (status) {
				case CONFLICT -> "copper_t_hub_conflict";
				case JAMMED -> "copper_t_hub_jammed";
				case CLOSED -> "copper_t_hub_closed";
				default -> "copper_t_hub";
			}, null));
			int outs = 0;
			for (int i = 0; i < shape.armCount(); i++) {
				Direction d = shape.slot(i);
				if (JunctionBlock.flow(state, i) == Flow.IN) {
					parts.add(new Part("copper_t_arm_in", d));
					endCap(level, pos, d, false, parts);
				} else {
					outs++; // pips: this is exit number 1, 2, 3... (round-robin order)
					String look = status == PipeStatus.CONFLICT ? "conflict"
							: (data.filterMask() & (1 << i)) == 0 ? "ok"
							: (data.blockMask() & (1 << i)) != 0 ? "blocked" : "filtered"; // blue = allow, purple = block
					parts.add(new Part("copper_t_arm_out" + outs + "_" + look, d));
					endCap(level, pos, d, true, parts);
				}
			}
		} else if (state.getBlock() instanceof PipeBlock) {
			Direction in = state.getValue(PipeBlock.IN);
			Direction out = state.getValue(PipeBlock.OUT);
			boolean extractor = state.getBlock() instanceof ExtractorBlock;
			String suffix = status != PipeStatus.OK ? "_" + status.getSerializedName()
					: extractor && (data.filterMask() & 1) != 0 ? ((data.blockMask() & 1) != 0 ? "_blocked" : "_filtered") : "";
			parts.add(new Part("copper_pipe_out" + suffix, out));
			if (extractor) {
				parts.add(new Part("copper_extractor_funnel", in));
				Direction feed = ExtractorBlock.feedSide(level, pos, state);
				if (feed != null) {
					parts.add(new Part("copper_pipe_in", feed)); // inline feed arm (always pipe-joined: no flange)
				}
				if (state.getBlock() instanceof SwitchableExtractorBlock) {
					parts.add(new Part(data.switchedOn() ? "copper_extractor_switch_on" : "copper_extractor_switch_off",
							SwitchableExtractorBlock.switchSide(level, pos, state)));
				}
			} else {
				parts.add(new Part("copper_pipe_in", in));
				endCap(level, pos, in, false, parts);
			}
			endCap(level, pos, out, true, parts);
		}
		return new Appearance(List.copyOf(parts), data.stage());
	}

	/**
	 * What finishes an end that isn't joined to another pipe or T piece: normally a flange. Against a vanilla hopper
	 * whose spout points at this end, a hopper socket the spout plugs into instead: a centred collar when the hopper
	 * is above (spout pointing down), an offset reducer down to the spout's centre (2 px below the pipe's) when it is
	 * beside us. An exit ({@code out}) into any other face of a hopper gets a short spout reaching into it.
	 */
	private static void endCap(BlockGetter level, BlockPos pos, Direction d, boolean out, List<Part> parts) {
		if (PipeConnections.joinedToPipe(level, pos, d)) {
			return;
		}
		BlockState n = level.getBlockState(pos.relative(d));
		if (n.getBlock() instanceof HopperBlock) {
			if (n.getValue(HopperBlock.FACING) == d.getOpposite()) {
				parts.add(new Part(d.getAxis().isVertical() ? "copper_pipe_hopper_socket" : "copper_pipe_hopper_offset", d));
				return;
			}
			if (out) {
				parts.add(new Part("copper_pipe_hopper_spout", d));
				return;
			}
		}
		parts.add(new Part("copper_pipe_flange", d));
	}
}
