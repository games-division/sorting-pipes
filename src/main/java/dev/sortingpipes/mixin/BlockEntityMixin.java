// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.mixin;

import dev.sortingpipes.block.entity.PipeSleep;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Containers (and pipe pieces) call setChanged when their contents change: wake the pieces waiting on them. */
@Mixin(BlockEntity.class)
public abstract class BlockEntityMixin {
	@Inject(method = "setChanged(Lnet/minecraft/world/level/Level;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;)V",
			at = @At("HEAD"))
	private static void sortingpipes$wakeSleepers(Level level, BlockPos pos, BlockState state, CallbackInfo ci) {
		PipeSleep.hookRan();
		if (level instanceof ServerLevel server) {
			PipeSleep.changed(server, pos);
		}
	}
}
