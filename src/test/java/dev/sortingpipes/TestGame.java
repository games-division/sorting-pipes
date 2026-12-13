// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes;

import java.util.List;
import net.minecraft.SharedConstants;
import net.minecraft.core.WritableRegistry;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.repository.ServerPacksSource;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.tags.TagLoader;
import net.minecraft.world.item.Item;
import net.minecraft.core.component.DataComponentInitializers;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;

/** Starts Minecraft's registries and registers the mod's blocks, items and block entity type, and binds item components and vanilla item tags, once per test JVM. */
public final class TestGame {
	private TestGame() {}

	private static boolean started;

	public static synchronized void start() {
		if (started) {
			return;
		}
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		new SortingPipes().onInitialize();
		// Item default components (stack sizes, tools...) are bound when data loads; tests have no server, so bind them here.
		BuiltInRegistries.DATA_COMPONENT_INITIALIZERS.build(VanillaRegistries.createWorldLookup())
				.forEach(DataComponentInitializers.PendingComponents::apply);
		// Likewise the vanilla item tags (axes...), from the vanilla data pack.
		try (MultiPackResourceManager resources = new MultiPackResourceManager(PackType.SERVER_DATA,
				List.of(ServerPacksSource.createVanillaPackSource().fullResources()))) {
			TagLoader.loadTagsForRegistry(resources, (WritableRegistry<Item>) BuiltInRegistries.ITEM);
		}
		BuiltInRegistries.ITEM.freeze(); // binds the loaded tags to the items
		started = true;
	}
}
