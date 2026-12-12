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
import dev.sortingpipes.block.ExtractorBlock;
import dev.sortingpipes.block.PipeBlock;
import dev.sortingpipes.block.TPieceBlock;
import java.util.function.Function;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.sounds.BlockSoundSets;
import net.minecraft.world.level.block.state.BlockBehaviour;

/** Block and block-item registration: copper pipe, T piece, 4-way piece, star piece, extractor and switchable extractor. */
public final class ModBlocks {
	private ModBlocks() {}

	public static final Block COPPER_PIPE = registerBlock("copper_pipe", PipeBlock::new, pipeProps());
	public static final Item COPPER_PIPE_ITEM = registerBlockItem("copper_pipe", COPPER_PIPE);

	public static final Block COPPER_T_PIECE = registerBlock("copper_t_piece", TPieceBlock::new, pipeProps());
	public static final Item COPPER_T_PIECE_ITEM = registerBlockItem("copper_t_piece", COPPER_T_PIECE);

	public static final Block COPPER_CROSS_PIECE = registerBlock("copper_cross_piece", dev.sortingpipes.block.CrossPieceBlock::new, pipeProps());
	public static final Item COPPER_CROSS_PIECE_ITEM = registerBlockItem("copper_cross_piece", COPPER_CROSS_PIECE);

	public static final Block COPPER_STAR_PIECE = registerBlock("copper_star_piece", dev.sortingpipes.block.StarPieceBlock::new, pipeProps());
	public static final Item COPPER_STAR_PIECE_ITEM = registerBlockItem("copper_star_piece", COPPER_STAR_PIECE);

	public static final Block COPPER_EXTRACTOR = registerBlock("copper_extractor", ExtractorBlock::new, pipeProps());
	public static final Item COPPER_EXTRACTOR_ITEM = registerBlockItem("copper_extractor", COPPER_EXTRACTOR);

	public static final Block COPPER_SWITCHABLE_EXTRACTOR = registerBlock("copper_switchable_extractor",
			dev.sortingpipes.block.SwitchableExtractorBlock::new, pipeProps());
	public static final Item COPPER_SWITCHABLE_EXTRACTOR_ITEM = registerBlockItem("copper_switchable_extractor", COPPER_SWITCHABLE_EXTRACTOR);

	private static BlockBehaviour.Properties pipeProps() {
		return BlockBehaviour.Properties.of()
				.strength(3.0f, 6.0f)
				.sound(BlockSoundSets.COPPER)
				.requiresCorrectToolForDrops()
				.noOcclusion()
				.randomTicks(); // oxidation
	}

	private static Block registerBlock(String name, Function<BlockBehaviour.Properties, Block> factory,
			BlockBehaviour.Properties props) {
		ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, SortingPipes.id(name));
		return Registry.register(BuiltInRegistries.BLOCK, key, factory.apply(props.setId(key)));
	}

	private static Item registerBlockItem(String name, Block block) {
		ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, SortingPipes.id(name));
		return Registry.register(BuiltInRegistries.ITEM, key,
				new dev.sortingpipes.item.PipeItem(block, new Item.Properties().setId(key).useBlockDescriptionPrefix()));
	}

	/** Forces class loading so the static registrations above run during mod init. */
	public static void init() {}
}
