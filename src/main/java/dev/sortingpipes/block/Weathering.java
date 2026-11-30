// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block;

import dev.sortingpipes.block.entity.PipeNodeBlockEntity;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.LevelEvent;

/**
 * Copper oxidation on pipes, T pieces and extractors, as on vanilla copper: sections age through exposed, weathered and
 * oxidised (each passes one item fewer per step), honeycomb waxes a section so it stops ageing, and an axe removes the
 * wax or scrapes it back a stage.
 */
public final class Weathering {
	private Weathering() {}

	private static final String[] STAGES = {"fresh", "exposed", "weathered", "oxidized"};

	/** " · Exposed (waxed)" for the status message. */
	public static Component describe(Level level, BlockPos pos) {
		if (!(level.getBlockEntity(pos) instanceof PipeNodeBlockEntity be)) {
			return Component.empty();
		}
		Component stage = Component.translatable("sorting_pipes.stage." + STAGES[be.stage()]);
		return be.isWaxed()
				? Component.translatable("sorting_pipes.status.stage_waxed", stage)
				: Component.translatable("sorting_pipes.status.stage", stage);
	}

	public static void register() {
		UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
			ItemStack stack = player.getItemInHand(hand);
			boolean honeycomb = stack.is(Items.HONEYCOMB);
			boolean axe = stack.is(ItemTags.AXES);
			if ((!honeycomb && !axe) || player.isSpectator()) {
				return InteractionResult.PASS;
			}
			BlockPos pos = hit.getBlockPos();
			if (!(level.getBlockEntity(pos) instanceof PipeNodeBlockEntity be)) {
				return InteractionResult.PASS;
			}
			if (honeycomb) {
				if (be.isWaxed()) {
					return InteractionResult.PASS;
				}
				if (!level.isClientSide()) {
					be.setWaxed(true);
					stack.consume(1, player);
					level.playSound(null, pos, SoundEvents.HONEYCOMB_WAX_ON, SoundSource.BLOCKS, 1f, 1f);
					level.levelEvent(player, LevelEvent.PARTICLES_WAX_ON, pos, 0);
				}
				return InteractionResult.SUCCESS;
			}
			if (!be.isWaxed() && be.stage() == 0) {
				return InteractionResult.PASS; // nothing to scrape
			}
			if (!level.isClientSide()) {
				if (be.isWaxed()) {
					be.setWaxed(false);
					level.playSound(null, pos, SoundEvents.AXE_WAX_OFF.value(), SoundSource.BLOCKS, 1f, 1f);
					level.levelEvent(player, LevelEvent.PARTICLES_WAX_OFF, pos, 0);
				} else {
					be.setStage(be.stage() - 1);
					level.playSound(null, pos, SoundEvents.AXE_SCRAPE.value(), SoundSource.BLOCKS, 1f, 1f);
					level.levelEvent(player, LevelEvent.PARTICLES_SCRAPE, pos, 0);
				}
				stack.hurtAndBreak(1, player, hand);
			}
			return InteractionResult.SUCCESS;
		});
	}
}
