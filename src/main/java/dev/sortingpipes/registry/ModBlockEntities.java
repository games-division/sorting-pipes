// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.registry;

import dev.sortingpipes.SortingPipes;
import dev.sortingpipes.block.entity.PipeNodeBlockEntity;
import java.util.Set;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.entity.BlockEntityType;

/** One block entity type shared by pipes and T pieces (it holds the items in transit). */
public final class ModBlockEntities {
	private ModBlockEntities() {}

	public static BlockEntityType<PipeNodeBlockEntity> PIPE_NODE;

	public static void init() {
		PIPE_NODE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, SortingPipes.id("pipe_node"),
				new BlockEntityType<>(PipeNodeBlockEntity::new, Set.of(ModBlocks.COPPER_PIPE, ModBlocks.COPPER_T_PIECE, ModBlocks.COPPER_CROSS_PIECE, ModBlocks.COPPER_STAR_PIECE, ModBlocks.COPPER_EXTRACTOR,
						ModBlocks.COPPER_SWITCHABLE_EXTRACTOR)));
	}
}
