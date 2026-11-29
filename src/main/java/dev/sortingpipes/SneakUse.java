// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes;

import dev.sortingpipes.block.ExtractorBlock;
import dev.sortingpipes.block.PipeBlock;
import dev.sortingpipes.block.TPieceBlock;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Sneak + right-click with an empty MAIN hand opens the panel: filters + upgrade slot (T piece, extractor),
 * upgrade slot only (plain pipe).
 * Vanilla skips a block's own use action while sneaking if EITHER hand holds something (e.g. a totem in the
 * off-hand), so this hooks in earlier, through Fabric's use-block event, and only looks at the main hand.
 */
public final class SneakUse {
	private SneakUse() {}

	public static void register() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (hand != InteractionHand.MAIN_HAND || !player.isSecondaryUseActive() || !player.getMainHandItem().isEmpty()
					|| player.isSpectator()) {
				return InteractionResult.PASS;
			}
			BlockState state = level.getBlockState(hit.getBlockPos());
			if (state.getBlock() instanceof TPieceBlock t) {
				if (!level.isClientSide()) {
					t.openFilters(level, hit.getBlockPos(), state, player);
				}
				return InteractionResult.SUCCESS;
			}
			if (state.getBlock() instanceof ExtractorBlock e) {
				if (!level.isClientSide()) {
					e.openFilters(level, hit.getBlockPos(), state, player);
				}
				return InteractionResult.SUCCESS;
			}
			if (state.getBlock() instanceof PipeBlock) {
				if (!level.isClientSide()
						&& level.getBlockEntity(hit.getBlockPos()) instanceof dev.sortingpipes.block.entity.PipeNodeBlockEntity be) {
					var layout = new dev.sortingpipes.menu.FilterLayout(hit.getBlockPos(), dev.sortingpipes.menu.FilterLayout.PIPE, 0, 0);
					dev.sortingpipes.registry.ModMenus.open(player, be, layout,
							net.minecraft.network.chat.Component.translatable("sorting_pipes.menu.pipe_title"));
					player.sendOverlayMessage(PipeBlock.status(level, hit.getBlockPos(), state));
				}
				return InteractionResult.SUCCESS;
			}
			return InteractionResult.PASS;
		});
	}
}
