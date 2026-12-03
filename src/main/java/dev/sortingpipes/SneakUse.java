// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes;

import dev.sortingpipes.block.ExtractorBlock;
import dev.sortingpipes.block.PipeBlock;
import dev.sortingpipes.block.JunctionBlock;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ArmorStandItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.BoatItem;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.FireChargeItem;
import net.minecraft.world.item.FlintAndSteelItem;
import net.minecraft.world.item.HangingEntityItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Empty-hand controls, also with a "neutral" item in the main hand (one with nothing of its own to do on a pipe piece:
 * pickaxe, sword, shears, sticks, food...). Owner, 2026-12-03: tools that wouldn't do anything else act like an empty hand.
 * - Sneak + right-click opens the panel: filters + upgrade slot (T piece, extractor), upgrade slot only (plain pipe).
 *   Vanilla skips a block's own use action while sneaking if EITHER hand holds something (e.g. a totem in the
 *   off-hand), so this hooks in earlier, through Fabric's use-block event, and only looks at the main hand.
 * - Plain right-click with a neutral item: the block's empty-hand action (reverse, flip a T arm, toggle a switch).
 *   With a truly empty main hand vanilla already does that, whatever the off-hand holds.
 * Items with their own use keep it: block items (placing), the wrench, honeycomb, axes, and items that put something
 * against the clicked face (buckets, flint and steel, fire charges, spawn eggs, frames/paintings, armour stands, boats).
 */
public final class SneakUse {
	private SneakUse() {}

	/** Does {@code stack} have nothing of its own to do on a pipe piece (so the click acts as an empty hand)? */
	public static boolean isNeutral(ItemStack stack) {
		if (stack.isEmpty()) {
			return true;
		}
		Item item = stack.getItem();
		return !(item instanceof BlockItem || item instanceof dev.sortingpipes.item.WrenchItem
				|| stack.is(Items.HONEYCOMB) || stack.is(ItemTags.AXES)
				|| item instanceof BucketItem || item instanceof FlintAndSteelItem || item instanceof FireChargeItem
				|| item instanceof SpawnEggItem || item instanceof HangingEntityItem || item instanceof ArmorStandItem
				|| item instanceof BoatItem);
	}

	public static void register() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			if (hand != InteractionHand.MAIN_HAND || player.isSpectator() || !isNeutral(player.getMainHandItem())) {
				return InteractionResult.PASS;
			}
			BlockState state = level.getBlockState(hit.getBlockPos());
			if (!player.isSecondaryUseActive()) {
				if (player.getMainHandItem().isEmpty()
						|| !(state.getBlock() instanceof PipeBlock || state.getBlock() instanceof JunctionBlock)) {
					return InteractionResult.PASS; // empty hand: vanilla calls the block's own action
				}
				return state.useWithoutItem(level, player, hit); // neutral item: as if the hand were empty
			}
			if (state.getBlock() instanceof JunctionBlock t) {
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
