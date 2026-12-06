// This Source Code Form is subject to the terms of the Mozilla Public
// License, v. 2.0. If a copy of the MPL was not distributed with this
// file, You can obtain one at https://mozilla.org/MPL/2.0/.
package dev.sortingpipes.block.entity;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/**
 * Pieces that can't do anything until a neighbour changes (a full container ahead, an empty one behind, a jammed pipe
 * ahead) sleep instead of retrying every step. Each sleeper registers the block entities it waits on here; when one of
 * those changes (BlockEntity#setChanged, hooked by BlockEntityMixin) its sleepers wake. Block changes beside a piece wake
 * it through updateShape, and a sleeper always wakes after {@link PipeNodeBlockEntity#MAX_SLEEP_TICKS} as a backstop.
 */
public final class PipeSleep {
	/** Per level: watched block entity position -> positions of the pieces waiting on it. */
	private static final Map<ServerLevel, Long2ObjectOpenHashMap<LongOpenHashSet>> WATCHED = new WeakHashMap<>();

	private PipeSleep() {
	}

	static void watch(ServerLevel level, BlockPos target, BlockPos sleeper) {
		WATCHED.computeIfAbsent(level, l -> new Long2ObjectOpenHashMap<>())
				.computeIfAbsent(target.asLong(), k -> new LongOpenHashSet()).add(sleeper.asLong());
	}

	/** A block entity at {@code pos} changed: wake every piece waiting on it. */
	public static void changed(ServerLevel level, BlockPos pos) {
		Long2ObjectOpenHashMap<LongOpenHashSet> watched = WATCHED.get(level);
		if (watched == null || watched.isEmpty()) {
			return;
		}
		LongOpenHashSet sleepers = watched.remove(pos.asLong());
		if (sleepers == null) {
			return;
		}
		BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
		for (long s : sleepers) {
			p.set(s);
			if (level.isLoaded(p) && level.getBlockEntity(p) instanceof PipeNodeBlockEntity be) {
				be.wake();
			}
		}
	}
}
