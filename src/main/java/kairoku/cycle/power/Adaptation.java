package kairoku.cycle.power;

import kairoku.cycle.data.AdaptationConfig;
import kairoku.cycle.data.PowerData;
import kairoku.cycle.data.PowerSaves;
import kairoku.cycle.net.CycleNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

/**
 * Adaptation (the Mahoraga wheel — freely rollable): the body sorts every wound into three kinds —
 * melee, ranged, and magic (abilities, fire, and blasts merged) — and heals back a growing share of
 * every blow of a kind it has turned toward.
 *
 * <p><b>Passive.</b> Each kind carries a healing fraction: every blow of a kind is mended by that
 * kind's live fraction (50% melee healing → half of every melee blow comes back). The fraction climbs
 * only on a <i>counter</i> — a hit that lands off the kind's cooldown AND wins the adaptation roll —
 * and a counter mends a flat {@code counterHealPct} of itself (default 75%) on top of teaching the
 * body. The wheel counts <b>all three kinds at once</b>, dropping to <b>two</b> once some kind is
 * already <b>fully adapted</b> (100%); a new kind never overwrites the old one on contact — it must
 * reach 100% itself, and when it does the previous 100% kind is cancelled (only one kind is ever
 * mended whole at a time). {@code CalyrexYT} alone escapes both limits: the wheel counts all three
 * and holds every one of them whole at once, and the active removes them one at a time.
 *
 * <p><b>Weakness — the Vaporization Threshold.</b> Whether a counter lands is a roll: the bigger the
 * blow the less likely it adapts, the lower the bearer's health the more likely it does. And a single
 * blow past four hearts of a kind the wheel has NOT started adapting to is multiplied — the wheel is
 * easy to burst down before it turns (that rescale is a flat one in
 * {@link kairoku.cycle.mixin.DamageTweaksMixin} so it respects vanilla i-frames).
 *
 * <p><b>Active — the Sword of Extermination.</b> A forward cleave; if the wheel is carrying any
 * adaptation, the active consumes the strongest one for a heavier armor-bypassing cleave that also
 * heaps a delay onto a struck opponent's own ability. Every number lives in {@link AdaptationConfig}
 * ({@code /cycle adaptation …}).
 */
public final class Adaptation {
	public static final int MELEE = 0;
	public static final int RANGED = 1;
	public static final int MAGIC = 2;
	public static final int CATEGORIES = 3;
	private static final String[] NAMES = {"Melee", "Ranged", "Magic"};

	/** The Sword of Extermination's cleave: reach and forward-cone tightness. */
	private static final double SWORD_RANGE = 4.0;
	private static final double SWORD_CONE = 0.35; // dot(look, toTarget) threshold
	/** How long the wheel keeps hanging overhead after the last blow traded (8 s of "in combat"). */
	private static final int COMBAT_TICKS = 160;

	private Adaptation() {
	}

	/** The display name of a damage kind ({@code MELEE}/{@code RANGED}/{@code MAGIC}). */
	public static String name(int category) {
		return NAMES[category];
	}

	/**
	 * Sorts a damage source into the wheel's three kinds, or -1 for wounds the wheel never learns
	 * (falls, drowning, starving, the void…). Magic is the merged bucket: fire and lava, explosions,
	 * lightning, freezing, withering, dragon's breath, and spell damage — which is also how every
	 * archetype ability arrives (indirect magic credited to the caster).
	 *
	 * <p>Anything delivered by a projectile is ranged, tag or no tag — a tipped arrow's shaft is a
	 * projectile blow, and so is the instant-damage (harming) rider it applies on impact, which arrives
	 * as indirect magic but still carries the arrow as its direct entity. Catching that here (before the
	 * magic bucket) folds every part of a tipped arrow — arrow damage and potion damage alike — into
	 * ranged.
	 */
	public static int categorize(DamageSource source) {
		if (source.is(DamageTypeTags.IS_PROJECTILE)
				|| source.getDirectEntity() instanceof Projectile) {
			return RANGED;
		}
		if (source.is(DamageTypeTags.IS_FIRE) || source.is(DamageTypeTags.IS_EXPLOSION)
				|| source.is(DamageTypeTags.IS_LIGHTNING)
				|| source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC)
				|| source.is(DamageTypes.FREEZE) || source.is(DamageTypes.WITHER)
				|| source.is(DamageTypes.DRAGON_BREATH) || source.is(DamageTypes.SONIC_BOOM)) {
			return MAGIC;
		}
		if (source.getDirectEntity() instanceof LivingEntity) {
			return MELEE;
		}
		return -1;
	}

	/** The wheel's live healing share of the given kind — the fraction of a blow of it that mends. */
	public static float healFractionFor(PowerData data, int category) {
		return category >= 0 && category < CATEGORIES ? data.adaptFraction[category] : 0.0F;
	}

	/** True while the given kind is mended whole (fully adapted). At most one kind is, ever. */
	public static boolean isFullyAdapted(PowerData data, int category) {
		return category >= 0 && category < CATEGORIES && data.adaptFraction[category] >= 1.0F;
	}

	/**
	 * CalyrexYT alone bends the wheel past its own law: it turns to all three kinds at once and keeps
	 * every one of them whole (no "one kind fully adapted at a time" cancellation, no counter cap).
	 */
	public static boolean unlimitedAdaptation(ServerPlayer player) {
		return "CalyrexYT".equals(player.getName().getString());
	}

	/**
	 * How many kinds may hold a counter at once: all three normally, dropping to two once some kind has
	 * been mended whole — except CalyrexYT, who always counts all three.
	 */
	private static int maxCounters(ServerPlayer player, PowerData data) {
		if (unlimitedAdaptation(player)) {
			return CATEGORIES;
		}
		return anyFullyAdapted(data) ? 2 : CATEGORIES;
	}

	private static boolean anyFullyAdapted(PowerData data) {
		for (int i = 0; i < CATEGORIES; i++) {
			if (data.adaptFraction[i] >= 1.0F) {
				return true;
			}
		}
		return false;
	}

	private static int countingCount(PowerData data) {
		int n = 0;
		for (int i = 0; i < CATEGORIES; i++) {
			if (data.adaptCounting[i]) {
				n++;
			}
		}
		return n;
	}

	/**
	 * The Vaporization Threshold's probability: a hit of {@code damage} HP lands as a counter with
	 * this chance — falling with the size of the blow, rising as the bearer's health drops. Kept off
	 * the extremes so there is always a sliver either way.
	 */
	public static float adaptChance(AdaptationConfig config, ServerPlayer player, float damage) {
		float maxHp = player.getMaxHealth();
		float missing = maxHp > 0.0F ? 1.0F - player.getHealth() / maxHp : 0.0F;
		float dmgFactor = Math.min(1.0F, damage / config.chanceDamageRef);
		float chance = (config.baseChancePct + config.healthBonusPct * missing
				- config.damagePenaltyPct * dmgFactor) / 100.0F;
		return Math.min(1.0F, Math.max(0.02F, chance));
	}

	/**
	 * A wound landed (called from the incoming-damage event, before the blow is applied). Sorts it,
	 * claims a counter slot for its kind if one is free, and — off the kind's cooldown — rolls to
	 * land a counter (the Vaporization Threshold). The mend itself is resolved into
	 * {@link PowerData#adaptPendingHeal} and applied after the blow lands, in {@link #healAfterDamage}.
	 */
	public static void onHit(ServerPlayer player, PowerData data, DamageSource source, float amount) {
		data.adaptPendingHeal = 0.0F; // default: this blow mends nothing unless a kind covers it
		int category = categorize(source);
		if (category < 0) {
			return; // a kind the wheel never learns — no mend, no counting
		}
		AdaptationConfig config = AdaptationConfig.get(player.level().getServer());
		enterCombat(data); // taking a blow keeps the wheel overhead

		// Claim a counter slot for this kind if it isn't already counting and isn't already whole.
		if (!data.adaptCounting[category] && !isFullyAdapted(data, category)
				&& countingCount(data) < maxCounters(player, data)) {
			data.adaptCounting[category] = true;
			data.adaptCd[category] = 0; // let the first counter land at once
		}

		boolean counter = false;
		if (data.adaptCounting[category] && data.adaptCd[category] <= 0) {
			data.adaptCd[category] = config.cdFor(category); // rate-limit the attempts either way
			if (player.getRandom().nextFloat() < adaptChance(config, player, amount)) {
				counter = true;
				boolean wasFull = data.adaptFraction[category] >= 1.0F;
				data.adaptFraction[category] = Math.min(1.0F,
						data.adaptFraction[category] + config.healPerHit(category));
				boolean becameFull = !wasFull && data.adaptFraction[category] >= 1.0F;
				if (becameFull) {
					onKindFullyAdapted(player, data, category);
				}
				// Melee turns the wheel 45°, ranged/magic 90°. The counter that fully adapts a kind is
				// the "final" turn: the client plays the louder final sound and delays the turn to it.
				int pulse;
				if (category == MELEE) {
					pulse = becameFull ? CycleNetworking.WheelPayload.TURN45_FINAL
							: CycleNetworking.WheelPayload.TURN45;
				} else {
					pulse = becameFull ? CycleNetworking.WheelPayload.TURN90_FINAL
							: CycleNetworking.WheelPayload.TURN90;
				}
				CycleNetworking.pulseWheel(player, pulse);
			}
		}

		// Resolve the mend: a counter mends the greater of its (post-climb) fraction or the flat
		// counter share; any other blow of an adapted kind mends its live fraction.
		data.adaptPendingHeal = counter
				? Math.max(data.adaptFraction[category], config.counterHealPct)
				: data.adaptFraction[category];

		// Audible tell: striking a kind the wheel has turned toward rings a chime whose pitch climbs
		// with the adaptation — a low ping early, and an unmistakable resonant toll once it is whole.
		playAdaptationChime(player, category, data.adaptFraction[category]);
	}

	/**
	 * Rings the wheel's adaptation chime at the bearer (heard by the attacker and anyone nearby): a
	 * short ping whose pitch rises with the kind's healing fraction, hinting at how far the wheel has
	 * turned — and a distinct, resonant toll the moment the kind is mended whole (100%).
	 */
	private static void playAdaptationChime(ServerPlayer player, int category, float fraction) {
		if (fraction <= 0.0F) {
			return; // the wheel hasn't turned toward this kind yet — nothing to tell
		}
		ServerLevel level = player.level();
		if (fraction >= 1.0F) {
			// Fully adapted: an obvious, resonant toll that reads clearly apart from the climbing pings.
			level.playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.2F, 1.0F);
			level.playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.AMETHYST_CLUSTER_BREAK, SoundSource.PLAYERS, 0.7F, 0.8F);
		} else {
			// Climbing ping: pitch tracks progress (0% → 0.7, 100% → 1.9), volume swells a touch too.
			float pitch = 0.7F + fraction * 1.2F;
			level.playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.PLAYERS, 0.6F + fraction * 0.4F, pitch);
		}
	}

	/**
	 * A kind just reached 100%: it stops holding a counter (it is whole), and any OTHER kind that was
	 * mended whole is cancelled — only ever one kind is fully adapted at a time.
	 */
	private static void onKindFullyAdapted(ServerPlayer player, PowerData data, int category) {
		data.adaptCounting[category] = false;
		// One kind whole at a time — a new 100% cancels the old. CalyrexYT is the exception: the wheel
		// holds every kind it has mended whole all at once.
		if (!unlimitedAdaptation(player)) {
			for (int i = 0; i < CATEGORIES; i++) {
				if (i != category && data.adaptFraction[i] >= 1.0F) {
					data.adaptFraction[i] = 0.0F;
					data.adaptCounting[i] = false;
					data.adaptCd[i] = 0;
				}
			}
		}
		// The final-turn sound and particle burst are played client-side by the renderer (timed to the
		// audio), so no server sound here — just the message.
		player.sendSystemMessage(Component.literal("The wheel turns fully — " + NAMES[category]
				+ " mended whole.").withStyle(ChatFormatting.AQUA), true);
	}

	/**
	 * The blow has landed for {@code dealt} HP — mend back the share the wheel resolved for it (called
	 * from the after-damage event, so the heal never overspills a full bar to no effect).
	 */
	public static void healAfterDamage(ServerPlayer player, PowerData data, float dealt) {
		float fraction = data.adaptPendingHeal;
		data.adaptPendingHeal = 0.0F;
		if (fraction > 0.0F && dealt > 0.0F) {
			player.heal(dealt * fraction);
		}
	}

	/**
	 * Per-tick upkeep: the per-kind counter cooldowns run down, and the Dharma Wheel overhead is
	 * raised or lowered to match (manifested while in combat or while the wheel holds an adaptation —
	 * purely cosmetic, and edge-sent so it never re-spawns).
	 */
	public static void tick(ServerPlayer player, PowerData data) {
		for (int i = 0; i < CATEGORIES; i++) {
			if (data.adaptCd[i] > 0) {
				data.adaptCd[i]--;
			}
		}
		if (data.adaptCombatTicks > 0) {
			data.adaptCombatTicks--;
		}
		if (data.adaptWheelHidden) {
			// Put away by hand: it rests demanifested and the combat rules never raise it.
			CycleNetworking.setWheelState(player, CycleNetworking.WheelPayload.DEMANIFEST);
		} else {
			CycleNetworking.setWheel(player, shouldManifest(data));
		}
	}

	/**
	 * Shift + ability puts the wheel away, or calls it back. Purely cosmetic — the adaptation itself
	 * never stops working, and a wheel that is away still flashes briefly when it turns.
	 */
	public static void toggleWheel(ServerPlayer player, PowerData data) {
		data.adaptWheelHidden = !data.adaptWheelHidden;
		PowerSaves.markDirty(player);
		if (data.adaptWheelHidden) {
			CycleNetworking.setWheelState(player, CycleNetworking.WheelPayload.DEMANIFEST);
		} else {
			// Called back: raise it now if there is anything to show, otherwise it waits for combat.
			CycleNetworking.setWheelState(player, shouldManifest(data)
					? CycleNetworking.WheelPayload.MANIFEST : CycleNetworking.WheelPayload.HIDDEN);
		}
		ServerLevel level = player.level();
		level.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.7F,
				data.adaptWheelHidden ? 0.7F : 1.3F);
		player.sendSystemMessage(Component.literal(data.adaptWheelHidden
				? "The wheel settles out of sight." : "The wheel turns back into view.")
				.withStyle(ChatFormatting.AQUA), true);
	}

	/** The wheel hangs overhead while a fight is live or the body is carrying/counting an adaptation. */
	private static boolean shouldManifest(PowerData data) {
		if (data.adaptCombatTicks > 0) {
			return true;
		}
		for (int i = 0; i < CATEGORIES; i++) {
			if (data.adaptFraction[i] > 0.0F || data.adaptCounting[i]) {
				return true;
			}
		}
		return false;
	}

	/** Refreshes the combat window that keeps the wheel up (any blow traded, taken or dealt). */
	public static void enterCombat(PowerData data) {
		data.adaptCombatTicks = COMBAT_TICKS;
	}

	/**
	 * The Sword of Extermination: a forward cleave. Un-adapted it lands a base blow; if the wheel is
	 * carrying an adaptation, the active consumes the strongest one for a heavier armor-bypassing
	 * cleave that also heaps a delay onto every struck opponent's own ability. Either way it always
	 * fires (its own cooldown starts here) — the adaptation only sharpens it.
	 */
	public static void activate(ServerPlayer player, PowerData data) {
		AdaptationConfig config = AdaptationConfig.get(player.level().getServer());
		ServerLevel level = player.level();
		Vec3 at = player.position();
		Vec3 look = player.getLookAngle();
		enterCombat(data);
		// The sword picks one adaptation to spend — the strongest, so a kind mended whole is chosen
		// first (this is how CalyrexYT, who can carry all three whole at once, removes them one at a
		// time). Consuming a fully-adapted kind is what powers the armor-bypassing true-damage cleave.
		int best = strongestAdaptation(data);
		boolean empowered = best >= 0;
		boolean wasWhole = empowered && data.adaptFraction[best] >= 1.0F;
		int spent = best;
		if (empowered) {
			data.adaptFraction[best] = 0.0F; // the sword consumes that adaptation
			data.adaptCounting[best] = false;
			data.adaptCd[best] = 0;
		}
		// The wheel swells overhead and spins hard for the whole cleave.
		CycleNetworking.pulseWheel(player, CycleNetworking.WheelPayload.ULT);
		Vec3 flat = new Vec3(look.x, 0.0, look.z);
		flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : flat.normalize();

		for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class,
				player.getBoundingBox().inflate(SWORD_RANGE))) {
			if (target == player) {
				continue;
			}
			Vec3 to = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0)
					.subtract(player.getEyePosition());
			if (to.lengthSqr() > 1.0E-4 && to.normalize().dot(look) < SWORD_CONE) {
				continue; // behind or beside the cleave — the sword only cuts forward
			}
			if (empowered) {
				Damage.pierce(level, player, target, config.swordTrueDamage, 1.0F); // true damage, armor-bypassing
				delayOpponentAbility(target, config.enemyCdPenalty);
			} else {
				target.invulnerableTime = 0;
				target.hurtServer(level, level.damageSources().playerAttack(player), config.swordDamage);
			}
			Vec3 shove = new Vec3(target.getX() - at.x, 0.0, target.getZ() - at.z);
			shove = shove.lengthSqr() < 1.0E-4 ? flat : shove.normalize();
			target.push(shove.x * 0.6, 0.25, shove.z * 0.6);
			target.hurtMarked = true;
		}

		Vec3 front = at.add(flat.scale(1.5));
		CycleNetworking.broadcastShockwave(level, front.x, at.y + 1.0, front.z,
				(float) SWORD_RANGE, 4, 6, empowered ? 0xC0FF6060 : 0xB0E8E8F0);
		level.playSound(null, at.x, at.y, at.z,
				SoundEvents.MACE_SMASH_GROUND_HEAVY, SoundSource.PLAYERS, 1.2F, empowered ? 0.7F : 0.9F);
		level.playSound(null, at.x, at.y, at.z,
				SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 0.7F, 1.3F);
		level.sendParticles(ParticleTypes.SWEEP_ATTACK, front.x, at.y + 1.0, front.z,
				6, 1.2, 0.4, 1.2, 0.0);
		if (empowered) {
			String msg = wasWhole
					? "Sword of Extermination — " + NAMES[spent] + " adaptation torn out (true cleave)."
					: "Sword of Extermination — " + NAMES[spent] + " adaptation spent.";
			player.sendSystemMessage(Component.literal(msg).withStyle(ChatFormatting.RED), true);
		}
		data.startCooldown(config.swordCd);
	}

	/** The kind carrying the most adaptation (fully-adapted first), or -1 if the wheel holds none. */
	private static int strongestAdaptation(PowerData data) {
		int best = -1;
		for (int i = 0; i < CATEGORIES; i++) {
			if (data.adaptFraction[i] > 0.0F
					&& (best < 0 || data.adaptFraction[i] > data.adaptFraction[best])) {
				best = i;
			}
		}
		return best;
	}

	/** Heaps the configured delay onto a struck opponent's own ability cooldown (players only). */
	private static void delayOpponentAbility(LivingEntity target, int penaltyTicks) {
		if (penaltyTicks <= 0 || !(target instanceof ServerPlayer opponent)) {
			return;
		}
		PowerData opponentData = PowerSaves.getData(opponent);
		if (opponentData.getPower() == null) {
			return;
		}
		opponentData.setCooldown(opponentData.getCooldown() + penaltyTicks);
		CycleNetworking.sync(opponent);
	}

	/** The HUD overlay line: every kind the wheel is turned to and how far its healing has climbed. */
	public static String overlay(PowerData data) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < CATEGORIES; i++) {
			if (data.adaptFraction[i] <= 0.0F && !data.adaptCounting[i]) {
				continue;
			}
			int pct = Math.round(data.adaptFraction[i] * 100.0F);
			append(sb, NAMES[i] + (pct >= 100 ? " ✔100%" : " " + pct + "%"));
		}
		return sb.toString();
	}

	private static void append(StringBuilder sb, String part) {
		if (sb.length() > 0) {
			sb.append(" · ");
		}
		sb.append(part);
	}
}
