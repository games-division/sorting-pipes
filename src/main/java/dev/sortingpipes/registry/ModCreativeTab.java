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
					// Every piece at each copper stage (fresh, exposed, weathered, oxidised), then the same waxed,
					// in the order vanilla lists its copper blocks.
					net.minecraft.world.item.Item[] pieces = {ModBlocks.COPPER_PIPE_ITEM, ModBlocks.COPPER_T_PIECE_ITEM,
							ModBlocks.COPPER_CROSS_PIECE_ITEM, ModBlocks.COPPER_STAR_PIECE_ITEM, ModBlocks.COPPER_EXTRACTOR_ITEM,
							ModBlocks.COPPER_SWITCHABLE_EXTRACTOR_ITEM};
					for (net.minecraft.world.item.Item piece : pieces) {
						for (boolean waxed : new boolean[]{false, true}) {
							for (int stage = 0; stage <= 3; stage++) {
								ItemStack s = new ItemStack(piece);
								if (stage > 0) {
									s.set(ModComponents.OXIDATION, stage);
								}
								if (waxed) {
									s.set(ModComponents.WAXED, net.minecraft.util.Unit.INSTANCE);
								}
								output.accept(s);
							}
						}
					}
					output.accept(ModItems.COPPER_WRENCH);
				})
				.build());
	}
}
