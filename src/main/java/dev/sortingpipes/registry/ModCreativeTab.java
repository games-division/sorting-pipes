// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.registry;

import dev.sortingpipes.SortingPipes;
import net.fabricmc.fabric.api.creativetab.v1.FabricCreativeModeTab;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;

/** The "Sorting Pipes" creative inventory tab. */
public final class ModCreativeTab {
	private ModCreativeTab() {}

	public static final ResourceKey<CreativeModeTab> KEY =
			ResourceKey.create(Registries.CREATIVE_MODE_TAB, SortingPipes.id("sorting_pipes"));

	public static void init() {
		Registry.register(BuiltInRegistries.CREATIVE_MODE_TAB, KEY, FabricCreativeModeTab.builder()
				.title(Component.translatable("itemGroup.sorting_pipes"))
				.icon(() -> new ItemStack(ModBlocks.COPPER_PIPE_ITEM))
				.displayItems((params, output) -> {
					output.accept(ModBlocks.COPPER_PIPE_ITEM);
					output.accept(ModBlocks.COPPER_T_PIECE_ITEM);
					output.accept(ModBlocks.COPPER_CROSS_PIECE_ITEM);
					output.accept(ModBlocks.COPPER_STAR_PIECE_ITEM);
					output.accept(ModBlocks.COPPER_EXTRACTOR_ITEM);
					output.accept(ModBlocks.COPPER_SWITCHABLE_EXTRACTOR_ITEM);
					output.accept(ModItems.COPPER_WRENCH);
				})
				.build());
	}
}
