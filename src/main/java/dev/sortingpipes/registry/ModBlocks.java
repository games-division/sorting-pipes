// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.registry;

import dev.sortingpipes.SortingPipes;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Block and block-item registration. Stage 1: the copper pipe as a placeholder block. */
public final class ModBlocks {
	private ModBlocks() {}

	public static final Block COPPER_PIPE = registerBlock("copper_pipe",
			BlockBehaviour.Properties.of()
					.strength(3.0f, 6.0f)
					.sound(SoundType.COPPER)
					.requiresCorrectToolForDrops()
					.noOcclusion());

	public static final Item COPPER_PIPE_ITEM = registerBlockItem("copper_pipe", COPPER_PIPE);

	private static Block registerBlock(String name, BlockBehaviour.Properties props) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, SortingPipes.id(name));
		return Registry.register(BuiltInRegistries.BLOCK, key, new Block(props.setId(key)));
	}

	private static Item registerBlockItem(String name, Block block) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, SortingPipes.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key,
				new BlockItem(block, new Item.Properties().setId(key).useBlockDescriptionPrefix()));
	}

	/** Forces class loading so the static registrations above run during mod init. */
	public static void init() {}
}
