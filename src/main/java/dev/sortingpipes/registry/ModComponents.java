// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.registry;

import com.mojang.serialization.Codec;
import dev.sortingpipes.SortingPipes;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.util.Unit;

/**
 * Item components that carry a section's copper state through break and place, as vanilla copper blocks do.
 * Only set when not fresh / when waxed, so fresh pipes keep stacking with newly crafted ones.
 */
public final class ModComponents {
	private ModComponents() {}

	/** Oxidation stage 1 exposed, 2 weathered, 3 oxidised. */
	public static final DataComponentType<Integer> OXIDATION = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
			SortingPipes.id("oxidation"), DataComponentType.<Integer>builder()
					.persistent(Codec.intRange(1, 3)).networkSynchronized(ByteBufCodecs.VAR_INT).build());

	/** Waxed: stops ageing. */
	public static final DataComponentType<Unit> WAXED = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
			SortingPipes.id("waxed"), DataComponentType.<Unit>builder()
					.persistent(Unit.CODEC).networkSynchronized(StreamCodec.unit(Unit.INSTANCE)).build());

	/** A crafter's remembered pattern: 9 slots, air = locked or unused (see CrafterPatterns). Saved with the crafter. */
	public static final DataComponentType<java.util.List<net.minecraft.world.item.Item>> CRAFTER_PATTERN = Registry.register(
			BuiltInRegistries.DATA_COMPONENT_TYPE, SortingPipes.id("crafter_pattern"),
			DataComponentType.<java.util.List<net.minecraft.world.item.Item>>builder()
					.persistent(BuiltInRegistries.ITEM.byNameCodec().listOf(9, 9)).build());

	public static void init() {}
}
