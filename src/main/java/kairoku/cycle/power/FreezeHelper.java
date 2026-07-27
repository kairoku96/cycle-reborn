package kairoku.cycle.power;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * Managed Powder Snow Freeze. Vanilla frost decays 2 ticks/tick outside powder snow, so "freeze for
 * N seconds" is enforced here: while a target's managed timer runs, its {@code ticksFrozen} is held
 * at full (frost overlay + freeze damage cadence); when it expires vanilla decay takes over.
 * Reapplying adds time. The movement penalty is purely vanilla's own frozen-speed slow — nothing
 * here stacks extra slowness on top of it.
 */
public final class FreezeHelper {
	/** Entity UUID -> remaining managed freeze ticks. */
	private static final Map<UUID, Integer> FROZEN = new HashMap<>();

	private FreezeHelper() {
	}

	/** Adds {@code ticks} of managed freeze (stacks additively, capped at 30 seconds). */
	public static void freeze(LivingEntity target, int ticks) {
		if (!target.canFreeze()) {
			return;
		}
		FROZEN.merge(target.getUUID(), Math.min(600, ticks),
				(existing, added) -> Math.min(600, existing + added));
		// The frost lands the same tick as the hit — overlay, slow, and damage cadence start
		// immediately instead of waiting for the next manager pass.
		holdFullFrost(target);
	}

	/** Remaining managed freeze ticks on the target (0 when not frozen by us). */
	public static int remaining(Entity target) {
		return FROZEN.getOrDefault(target.getUUID(), 0);
	}

	public static void tick(MinecraftServer server) {
		if (FROZEN.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, Integer>> it = FROZEN.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<UUID, Integer> entry = it.next();
			LivingEntity target = findEntity(server, entry.getKey());
			if (target == null || !target.isAlive()) {
				it.remove();
				continue;
			}
			holdFullFrost(target);
			int left = entry.getValue() - 1;
			entry.setValue(left);
			if (left <= 0) {
				it.remove();
				target.setTicksFrozen(target.getTicksRequiredToFreeze());
			}
		}
	}

	/** Holds the frost at "fully frozen + a bit" so the overlay and damage cadence stay maxed. */
	private static void holdFullFrost(LivingEntity target) {
		int full = target.getTicksRequiredToFreeze() + 40;
		if (target.getTicksFrozen() < full) {
			target.setTicksFrozen(full);
		}
	}

	private static LivingEntity findEntity(MinecraftServer server, UUID uuid) {
		for (ServerLevel level : server.getAllLevels()) {
			if (level.getEntity(uuid) instanceof LivingEntity living) {
				return living;
			}
		}
		return null;
	}
}
