// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes;

import dev.sortingpipes.registry.ModBlockEntities;
import dev.sortingpipes.registry.ModBlocks;
import dev.sortingpipes.registry.ModComponents;
import dev.sortingpipes.registry.ModCreativeTab;
import dev.sortingpipes.registry.ModItems;
import dev.sortingpipes.registry.ModMenus;
import net.fabricmc.api.ModInitializer;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class SortingPipes implements ModInitializer {
	public static final String MOD_ID = "sorting_pipes";
	public static final Logger LOGGER = LoggerFactory.getLogger("Sorting Pipes");

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		ModComponents.init();
		ModBlocks.init();
		ModBlockEntities.init();
		ModItems.init();
		ModMenus.init();
		ModCreativeTab.init();
		SneakUse.register();
		dev.sortingpipes.block.Weathering.register();
		LOGGER.info("Sorting Pipes loaded");
	}
}
