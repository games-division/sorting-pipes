// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.client;

import com.mojang.math.Quadrant;
import com.mojang.serialization.MapCodec;
import dev.sortingpipes.SortingPipes;
import dev.sortingpipes.block.Appearance;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import net.fabricmc.fabric.api.client.model.loading.v1.CustomUnbakedBlockStateModel;
import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.block.dispatch.Variant;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.ResolvableModel;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The block model for pipes, T pieces and extractors. Their block states only say what the piece is; the look is
 * worked out by {@link Appearance} (neighbours + block entity render data) when the chunk is meshed, and drawn from the
 * part models in models/block (each baked at the 6 facings, plus their _s1.._s3 oxidation copies).
 */
public final class PipeNodeModel implements BlockStateModel {
	public static final Identifier TYPE = Identifier.fromNamespaceAndPath("sorting_pipes", "pipe_node");

	/** Referenced from the blockstate files: {"variants": {"": {"fabric:type": "sorting_pipes:pipe_node"}}}. */
	public record Unbaked() implements CustomUnbakedBlockStateModel {
		public static final MapCodec<Unbaked> CODEC = MapCodec.unit(new Unbaked());

		@Override
		public MapCodec<? extends CustomUnbakedBlockStateModel> codec() {
			return CODEC;
		}

		@Override
		public void resolveDependencies(ResolvableModel.Resolver resolver) {
			for (String model : Appearance.ALL_MODELS) {
				for (int stage = 0; stage < 4; stage++) {
					resolver.markDependency(modelId(model, stage));
				}
			}
		}

		@Override
		public BlockStateModel bake(ModelBaker baker) {
			return new PipeNodeModel(parts(baker)); // every pipe block shares one baked table
		}
	}

	private record Key(String model, int stage, Direction facing) {}

	/*
	 * The shared table is cached here, not with baker.compute(): vanilla calls bake() from inside its own
	 * baker.compute() (ConcurrentHashMap.computeIfAbsent) for the block state, and a nested computeIfAbsent on the same
	 * map isn't allowed. It sometimes failed with "Recursive update" and left a block without a model (0.10.11; seen
	 * with Continuity installed). One table per reload: the baker is new each reload.
	 */
	private static final Object PARTS_LOCK = new Object();
	private static java.lang.ref.WeakReference<ModelBaker> partsBaker = new java.lang.ref.WeakReference<>(null);
	private static Map<Key, BlockStateModelPart> partsTable;

	private static Map<Key, BlockStateModelPart> parts(ModelBaker baker) {
		synchronized (PARTS_LOCK) { // baking parts never touches the baker's cache, so this can't deadlock with it
			if (partsBaker.get() != baker || partsTable == null) {
				partsTable = bakeParts(baker);
				partsBaker = new java.lang.ref.WeakReference<>(baker);
			}
			return partsTable;
		}
	}

	private static Identifier modelId(String model, int stage) {
		return Identifier.fromNamespaceAndPath("sorting_pipes", "block/" + model + (stage > 0 ? "_s" + stage : ""));
	}

	/** Part models are authored facing north; turn them like the old blockstate did (x/y in 90° steps). */
	private static Map<Key, BlockStateModelPart> bakeParts(ModelBaker baker) {
		Map<Key, BlockStateModelPart> parts = new HashMap<>();
		Direction[] facings = {null, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST, Direction.UP, Direction.DOWN};
		for (String model : Appearance.ALL_MODELS) {
			for (int stage = 0; stage < 4; stage++) {
				for (Direction facing : facings) {
					int x = facing == Direction.UP ? 270 : facing == Direction.DOWN ? 90 : 0;
					int y = facing == Direction.SOUTH ? 180 : facing == Direction.EAST ? 90 : facing == Direction.WEST ? 270 : 0;
					Variant v = new Variant(modelId(model, stage),
							new Variant.SimpleModelState(Quadrant.parseJson(x), Quadrant.parseJson(y), Quadrant.R0, false));
					parts.put(new Key(model, stage, facing), v.bake(baker));
				}
			}
		}
		return Map.copyOf(parts);
	}

	private final Map<Key, BlockStateModelPart> parts;
	private final int flags;

	private PipeNodeModel(Map<Key, BlockStateModelPart> parts) {
		this.parts = parts;
		int f = 0;
		for (BlockStateModelPart p : parts.values()) {
			f |= p.materialFlags();
		}
		this.flags = f;
	}

	private BlockStateModelPart part(Appearance.Part p, int stage) {
		return parts.get(new Key(p.model(), stage, p.facing()));
	}

	/** The baked parts to draw at {@code pos}. All worked out before any is drawn, so a block is drawn whole or not at all. */
	private List<BlockStateModelPart> lookParts(BlockAndTintGetter level, BlockPos pos, BlockState state) {
		Appearance look = Appearance.compute(level, pos, state);
		List<BlockStateModelPart> out = new ArrayList<>(look.parts().size());
		for (Appearance.Part p : look.parts()) {
			BlockStateModelPart baked = part(p, look.stage());
			if (baked == null) {
				throw new IllegalStateException("no model for " + p + " at stage " + look.stage());
			}
			out.add(baked);
		}
		return out;
	}

	/** Has a block that couldn't be drawn been logged? */
	private static volatile boolean warned;

	/** Never throws for a look it can't work out: that would crash the game while drawing a chunk (0.10.13). */
	@Override
	public void emitQuads(QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random,
			Predicate<Direction> cullTest) {
		List<BlockStateModelPart> look;
		try {
			look = lookParts(level, pos, state);
		} catch (RuntimeException e) {
			if (!warned) { // once: this runs for every block each time a chunk is drawn
				warned = true;
				SortingPipes.LOGGER.error("Can't work out the look of {} at {}; not drawing it", state, pos, e);
			}
			return;
		}
		for (BlockStateModelPart p : look) {
			p.emitQuads(emitter, cullTest);
		}
	}

	/** Without a level (rare): a plain straight pipe. */
	@Override
	public void collectParts(RandomSource random, List<BlockStateModelPart> out) {
		out.add(part(new Appearance.Part("copper_pipe_in", Direction.SOUTH), 0));
		out.add(part(new Appearance.Part("copper_pipe_out", Direction.NORTH), 0));
	}

	@Override
	public Material.Baked particleMaterial() {
		return part(new Appearance.Part("copper_pipe_flange", null), 0).particleMaterial();
	}

	/** Breaking particles match the oxidation stage. */
	@Override
	public Material.Baked particleMaterial(BlockAndTintGetter level, BlockPos pos, BlockState state) {
		return part(new Appearance.Part("copper_pipe_flange", null), Appearance.data(level, pos).stage()).particleMaterial();
	}

	@Override
	public int materialFlags() {
		return flags;
	}
}
