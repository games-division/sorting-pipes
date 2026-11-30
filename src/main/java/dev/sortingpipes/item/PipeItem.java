// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.item;

import dev.sortingpipes.registry.ModComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/** Pipe, T piece and extractor items: named after their copper state, like vanilla ("Waxed Exposed Copper Pipe"). */
public class PipeItem extends BlockItem {
	private static final String[] STAGES = {null, "exposed", "weathered", "oxidized"};

	public PipeItem(Block block, Properties props) {
		super(block, props);
	}

	@Override
	public Component getName(ItemStack stack) {
		Component name = super.getName(stack);
		Integer stage = stack.get(ModComponents.OXIDATION);
		if (stage != null && stage >= 1 && stage <= 3) {
			name = Component.translatable("sorting_pipes.item_stage." + STAGES[stage], name);
		}
		if (stack.has(ModComponents.WAXED)) {
			name = Component.translatable("sorting_pipes.item_stage.waxed", name);
		}
		return name;
	}
}
