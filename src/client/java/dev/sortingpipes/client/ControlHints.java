// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.client;

import dev.sortingpipes.registry.ModBlocks;
import dev.sortingpipes.registry.ModItems;
import java.util.Map;
import net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;

/**
 * Item tooltips that teach the controls: "Hold Shift for controls", and with Shift held, how to use the piece.
 * Text lives in the lang file as sorting_pipes.hint.&lt;item&gt;.1, .2, ... (lines are shown until one is missing).
 */
public final class ControlHints {
	private ControlHints() {}

	public static void register() {
		Map<Item, String> keys = Map.of(
				ModBlocks.COPPER_PIPE_ITEM, "copper_pipe",
				ModBlocks.COPPER_T_PIECE_ITEM, "copper_t_piece",
				ModBlocks.COPPER_CROSS_PIECE_ITEM, "copper_cross_piece",
				ModBlocks.COPPER_STAR_PIECE_ITEM, "copper_star_piece",
				ModBlocks.COPPER_EXTRACTOR_ITEM, "copper_extractor",
				ModBlocks.COPPER_SWITCHABLE_EXTRACTOR_ITEM, "copper_switchable_extractor",
				ModItems.COPPER_WRENCH, "copper_wrench");
		ItemTooltipCallback.EVENT.register((stack, context, flag, lines) -> {
			String key = keys.get(stack.getItem());
			if (key == null) {
				return;
			}
			if (!Minecraft.getInstance().hasShiftDown()) {
				lines.add(Component.translatable("sorting_pipes.hint.shift").withStyle(ChatFormatting.DARK_GRAY));
				return;
			}
			var lang = net.minecraft.locale.Language.getInstance();
			for (int i = 1; lang.has("sorting_pipes.hint." + key + "." + i); i++) {
				lines.add(Component.translatable("sorting_pipes.hint." + key + "." + i).withStyle(ChatFormatting.GRAY));
			}
		});
	}
}
