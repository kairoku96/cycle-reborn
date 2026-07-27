package kairoku.cycle.power;

import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

/**
 * The Prowler's Echo Marks. A marked victim carries up to 3 stacks for 10 s (the timer refreshes on
 * every new mark). Marks are private to the prowler who laid them: each prowler builds and spends
 * their own stacks on a victim, and only their client is told the count ({@code EchoMarkPayload}),
 * drawn as a floating badge above the victim that reads through walls (EchoMarkHud is screen-space).
 * The victim hears the resonance hum climb with each stack, but sees nothing.
 */
public final class EchoMarkHelper {
	private static final int DURATION_TICKS = 200; // 10 s
	public static final int MAX_STACKS = 3;

	private static final DustParticleOptions PULSE = new DustParticleOptions(0x4DE8FF, 0.7F);

	private static final class Mark {
		final ServerLevel level;
		int stacks;
		int ticks;

		Mark(ServerLevel level, int stacks) {
			this.level = level;
			this.stacks = stacks;
			this.ticks = DURATION_TICKS;
		}
	}

	/** Victim UUID -> (marking prowler UUID -> that prowler's own mark). */
	private static final Map<UUID, Map<UUID, Mark>> MARKS = new HashMap<>();

	private EchoMarkHelper() {
	}

	/** How many Echo Marks {@code owner} has personally sunk into {@code victim}. */
	public static int stacks(LivingEntity victim, ServerPlayer owner) {
		Map<UUID, Mark> byOwner = MARKS.get(victim.getUUID());
		Mark mark = byOwner == null ? null : byOwner.get(owner.getUUID());
		return mark == null ? 0 : mark.stacks;
	}

	/** Sinks one of {@code owner}'s Echo Marks into {@code victim} (max 3) and refreshes the 10 s timer. */
	public static void mark(LivingEntity victim, ServerPlayer owner) {
		Map<UUID, Mark> byOwner = MARKS.computeIfAbsent(victim.getUUID(), k -> new HashMap<>());
		Mark mark = byOwner.get(owner.getUUID());
		if (mark == null) {
			mark = new Mark((ServerLevel) victim.level(), 1);
			byOwner.put(owner.getUUID(), mark);
		} else {
			mark.stacks = Math.min(MAX_STACKS, mark.stacks + 1);
			mark.ticks = DURATION_TICKS;
		}
		kairoku.cycle.net.CycleNetworking.sendEchoMarks(owner, victim, mark.stacks);
		mark.level.sendParticles(PULSE, victim.getX(), victim.getY() + victim.getBbHeight() * 0.6,
				victim.getZ(), 10 + mark.stacks * 4, 0.35, 0.4, 0.35, 0.0);
		// The hum climbs in pitch with each stack, so the third mark is audible to both sides.
		mark.level.playSound(null, victim.getX(), victim.getY(), victim.getZ(),
				SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 0.8F, 0.9F + mark.stacks * 0.25F);
	}

	/** Consumes one of {@code owner}'s marks (the lunge reset), keeping the rest ticking. */
	public static void consumeOne(LivingEntity victim, ServerPlayer owner) {
		Map<UUID, Mark> byOwner = MARKS.get(victim.getUUID());
		Mark mark = byOwner == null ? null : byOwner.get(owner.getUUID());
		if (mark == null) {
			return;
		}
		if (--mark.stacks <= 0) {
			clear(victim, owner);
		} else {
			kairoku.cycle.net.CycleNetworking.sendEchoMarks(owner, victim, mark.stacks);
		}
	}

	/** Detonates every one of {@code owner}'s marks off {@code victim} (the 3-stack burst). */
	public static void clear(LivingEntity victim, ServerPlayer owner) {
		Map<UUID, Mark> byOwner = MARKS.get(victim.getUUID());
		if (byOwner != null && byOwner.remove(owner.getUUID()) != null) {
			if (byOwner.isEmpty()) {
				MARKS.remove(victim.getUUID());
			}
			kairoku.cycle.net.CycleNetworking.sendEchoMarks(owner, victim, 0);
		}
	}

	public static void tick(MinecraftServer server) {
		if (MARKS.isEmpty()) {
			return;
		}
		Iterator<Map.Entry<UUID, Map<UUID, Mark>>> victims = MARKS.entrySet().iterator();
		while (victims.hasNext()) {
			Map.Entry<UUID, Map<UUID, Mark>> entry = victims.next();
			Iterator<Map.Entry<UUID, Mark>> owners = entry.getValue().entrySet().iterator();
			while (owners.hasNext()) {
				Map.Entry<UUID, Mark> owned = owners.next();
				Mark mark = owned.getValue();
				LivingEntity victim = mark.level.getEntity(entry.getKey()) instanceof LivingEntity living
						? living : null;
				if (victim == null || !victim.isAlive() || --mark.ticks <= 0) {
					owners.remove();
					// Tell the owner's client the badge is gone (if they're still online to care).
					ServerPlayer owner = server.getPlayerList().getPlayer(owned.getKey());
					if (owner != null && victim != null) {
						kairoku.cycle.net.CycleNetworking.sendEchoMarks(owner, victim, 0);
					}
				}
			}
			if (entry.getValue().isEmpty()) {
				victims.remove();
			}
		}
	}
}
