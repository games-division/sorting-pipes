// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.registry;

import dev.sortingpipes.SortingPipes;
import dev.sortingpipes.block.entity.PipeNodeBlockEntity;
import dev.sortingpipes.menu.FilterLayout;
import dev.sortingpipes.menu.FilterMenu;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuProvider;
import net.fabricmc.fabric.api.menu.v1.ExtendedMenuType;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;

/** The filter panel menu type (layout sent to the client when it opens). */
public final class ModMenus {
	private ModMenus() {}

	public static ExtendedMenuType<FilterMenu, FilterLayout> FILTER;

	public static void init() {
		FILTER = Registry.register(BuiltInRegistries.MENU, SortingPipes.id("filter"),
				new ExtendedMenuType<>(FilterMenu::client, FilterLayout.STREAM_CODEC));
	}

	/** Open the filter panel for a pipe-node block entity. */
	public static void open(Player player, PipeNodeBlockEntity be, FilterLayout layout, Component title) {
		player.openMenu(new ExtendedMenuProvider<FilterLayout>() {
			@Override
			public FilterLayout getScreenOpeningData(ServerPlayer p) {
				return layout;
			}

			@Override
			public Component getDisplayName() {
				return title;
			}

			@Override
			public AbstractContainerMenu createMenu(int id, Inventory inv, Player p) {
				return FilterMenu.server(id, inv, layout, be);
			}
		});
	}
}
