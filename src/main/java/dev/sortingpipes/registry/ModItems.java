// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.registry;

import dev.sortingpipes.SortingPipes;
import dev.sortingpipes.item.WrenchItem;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;

/** Non-block items: the plumber's wrench. */
public final class ModItems {
	private ModItems() {}

	private static final ResourceKey<Item> WRENCH_KEY = ResourceKey.create(Registries.ITEM, SortingPipes.id("copper_wrench"));
	public static final Item COPPER_WRENCH = Registry.register(BuiltInRegistries.ITEM, WRENCH_KEY,
			new WrenchItem(new Item.Properties().setId(WRENCH_KEY).stacksTo(1)));

	public static void init() {}
}
