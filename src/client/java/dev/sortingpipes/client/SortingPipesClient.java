// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.client;

import dev.sortingpipes.registry.ModMenus;
import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.gui.screens.MenuScreens;

/** Client-only setup: the filter panel screen. */
public final class SortingPipesClient implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		net.fabricmc.fabric.api.client.model.loading.v1.CustomUnbakedBlockStateModel.register(PipeNodeModel.TYPE, PipeNodeModel.Unbaked.CODEC);
		ControlHints.register();
		// 26.4: menu screens live in a client registry, keyed by the menu type's id.
		net.minecraft.core.Registry.register(net.minecraft.client.core.registries.BuiltInClientRegistries.MENU_SCREEN,
				net.minecraft.core.registries.BuiltInRegistries.MENU.getKey(ModMenus.FILTER),
				(MenuScreens.ScreenConstructor<dev.sortingpipes.menu.FilterMenu, FilterScreen>) FilterScreen::new);
	}
}
