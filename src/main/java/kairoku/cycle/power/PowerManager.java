package kairoku.cycle.power;

import kairoku.cycle.CycleReborn;
import kairoku.cycle.data.PowerData;
import kairoku.cycle.data.PowerSaves;
import kairoku.cycle.net.CycleNetworking;
import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The heart of the archetype system: per-tick passive/weakness upkeep (environment-driven, mostly via
 * direct attribute modifiers per the engine-independence rule), and the activated-ability dispatch.
 */
public final class PowerManager {
	// Stable modifier ids so re-asserting every tick stays idempotent.
	private static final Identifier ID_WIND_FALL = CycleReborn.id("windrider_fall");
	private static final Identifier ID_WIND_KB = CycleReborn.id("windrider_kb");
	private static final Identifier ID_WIND_KB_AIR = CycleReborn.id("windrider_kb_air");
	private static final Identifier ID_WIND_MELEE = CycleReborn.id("windrider_melee");
	private static final Identifier ID_SPEED_BASE = CycleReborn.id("speedster_base");
	private static final Identifier ID_SPEED_MOMENTUM = CycleReborn.id("speedster_momentum");
	private static final Identifier ID_SPEED_OVERDRIVE = CycleReborn.id("speedster_overdrive");
	private static final Identifier ID_SPEED_OVERDRIVE_KB = CycleReborn.id("speedster_overdrive_kb");
	private static final Identifier ID_SPEED_FALL = CycleReborn.id("speedster_fragile_fall");
	private static final Identifier ID_SPEED_STEP = CycleReborn.id("speedster_step");
	private static final Identifier ID_VOID_BURN = CycleReborn.id("void_burning_time");
	private static final Identifier ID_AUTO_REACH = CycleReborn.id("full_auto_reach");
	private static final Identifier ID_AUTO_KB = CycleReborn.id("full_auto_knockback");
	private static final Identifier ID_AUTO_SLOW = CycleReborn.id("full_auto_firing_slow");
	private static final Identifier ID_BLAZE_ATTACK = CycleReborn.id("blaze_attack_speed");
	private static final Identifier ID_BLOOD_ATTACK_SPEED = CycleReborn.id("blood_attack_speed");
	private static final Identifier ID_BLOOD_MOVE = CycleReborn.id("blood_move_speed");
	private static final Identifier ID_BLOOD_ANEMIC = CycleReborn.id("blood_anemic_slow");
	private static final Identifier ID_BLOOD_SURGE_SPEED = CycleReborn.id("blood_surge_speed");
	private static final Identifier ID_BLOOD_SURGE_DAMAGE = CycleReborn.id("blood_surge_damage");
	private static final Identifier ID_HEALER_HP = CycleReborn.id("healer_frail_vessel");

	/** Adjudication reload duration (5 s). */
	public static final int RELOAD_TICKS = 100;

	private PowerManager() {
	}

	/** Rolls a starting power for players that don't have one yet — but never for a player who's been
	 *  deliberately left powerless ({@code /cycle set none}), so the clear actually sticks. */
	public static void ensurePower(ServerPlayer player, PowerData data) {
		PowerType current = data.getPower();
		// Migration: a save still holding a withheld archetype (Adaptation is admin-disabled this build)
		// is rerolled onto an accessible one, so no player keeps or inherits it across the update.
		if (current != null && !current.isPlayerAccessible()) {
			PowerType rerolled = PowerType.random(player.getRandom(), current);
			setPower(player, data, rerolled);
			player.sendSystemMessage(Component.literal("The cycle has withdrawn Adaptation — a new power "
					+ "takes its place.").withStyle(ChatFormatting.GRAY));
			announcePower(player, rerolled);
			CycleNetworking.sync(player);
			return;
		}
		if (current != null || data.isPowerless()) {
			return;
		}
		PowerType rolled = PowerType.random(player.getRandom(), null);
		data.setPower(rolled);
		PowerSaves.markDirty(player);
		player.sendSystemMessage(Component.literal("The cycle grants you a power — "
				+ data.getLives() + " lives remain.").withStyle(ChatFormatting.GRAY));
		announcePower(player, rolled);
	}

	/**
	 * Announces a power to its owner in chat: the name plus the full passive/active/weakness breakdown,
	 * as a single message. Fired on the first grant and on every reroll, so the details land without the
	 * player needing to open any menu.
	 */
	public static void announcePower(ServerPlayer player, PowerType power) {
		if (power == null) {
			return;
		}
		player.sendSystemMessage(Component.literal("✦ ")
				.append(Component.literal(power.displayName()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD))
				.append(Component.literal(" ✦").withStyle(ChatFormatting.GOLD))
				.append(Component.literal("\nPassive — " + power.passiveName() + ": "
						+ oneLine(power.passiveDescription())).withStyle(ChatFormatting.GREEN))
				.append(Component.literal("\nAbility — " + power.activeName() + ": "
						+ oneLine(power.activeDescription())).withStyle(ChatFormatting.GOLD))
				.append(Component.literal("\nWeakness — " + power.weaknessName() + ": "
						+ oneLine(power.weaknessDescription())).withStyle(ChatFormatting.RED)));
	}

	private static String oneLine(String description) {
		return description.replace('\n', ' ');
	}

	/** Swaps the player onto a new power, clearing every old modifier and transient state. Passing
	 *  {@code null} deliberately leaves them powerless (the flag stops the cycle re-dealing one). */
	public static void setPower(ServerPlayer player, PowerData data, PowerType type) {
		clearModifiers(player);
		boolean wasWisp = data.wisp;
		revokeWispFlight(player, data); // hand back the wisp's flight before the state resets
		// Lower any Dharma Wheel before the swap: once the power is gone its tick stops running, so
		// nothing would ever take the wheel back down.
		CycleNetworking.setWheel(player, false);
		data.resetTransient();
		data.setPower(type);
		data.setPowerless(type == null);
		if (wasWisp) {
			CycleNetworking.broadcastWisp(player); // the smoke re-forms into a body on every client
		}
		PowerSaves.markDirty(player);
		CycleNetworking.broadcastPowerTag(player); // refresh the power shown on the name tag
	}

	// ================================================================== tick

	public static void tick(ServerPlayer player, PowerData data) {
		data.tickCooldown();
		PowerType power = data.getPower();
		if (power == null) {
			return;
		}
		ServerLevel level = player.level();
		switch (power) {
			case ICE -> tickIce(player, level);
			case STORM -> tickStorm(player, level);
			case WINDRIDER -> tickWindrider(player, data);
			case VOID -> tickVoid(player, data, level);
			case SPEEDSTER -> tickSpeedster(player, data);
			case RIFT_STALKER -> tickRiftStalker(player, data);
			case FULL_AUTO -> tickFullAuto(player, data, level);
			case BLAZE -> tickBlaze(player, data);
			case ADAPTATION -> Adaptation.tick(player, data);
			case BLOOD_HUNTER -> tickBloodHunter(player, data);
			case TRANSCENDENCE -> tickTranscendence(player, data);
			case PROWLER -> tickProwler(player, data, level);
			case HEALER -> tickHealer(player);
			default -> {
			}
		}
	}

	private static void tickIce(ServerPlayer player, ServerLevel level) {
		player.setTicksFrozen(0); // immune to freezing
		if (inNether(level)) {
			// Melting Point: the Nether saps you.
			refresh(player, MobEffects.WEAKNESS, 0);
		} else if (player.isOnFire()) {
			refresh(player, MobEffects.SLOWNESS, 0);
		}
	}

	private static void tickStorm(ServerPlayer player, ServerLevel level) {
		if (!underSky(player)) {
			refresh(player, MobEffects.WEAKNESS, 0); // Grounded
		}
	}

	private static void tickWindrider(ServerPlayer player, PowerData data) {
		// Featherstep: 75% less fall damage — a hard landing still stings a little.
		set(player, Attributes.FALL_DAMAGE_MULTIPLIER, ID_WIND_FALL, -0.75, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		// Lightweight: grounded melee hits 10% softer (full strength in the air).
		set(player, Attributes.ATTACK_DAMAGE, ID_WIND_MELEE,
				player.onGround() ? -0.10 : null, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		// Lightweight baseline: +10% knockback taken; Featherstep: airborne, +20% resistance on top
		// nets +10% over vanilla.
		set(player, Attributes.KNOCKBACK_RESISTANCE, ID_WIND_KB, -0.10, AttributeModifier.Operation.ADD_VALUE);
		set(player, Attributes.KNOCKBACK_RESISTANCE, ID_WIND_KB_AIR,
				player.onGround() ? null : 0.20, AttributeModifier.Operation.ADD_VALUE);
		// The dash window during which spear damage is capped (DamageTweaksMixin) closes on landing.
		if (data.windDashTicks > 0 && (--data.windDashTicks == 0 || player.onGround())) {
			data.windDashTicks = 0;
		}
	}

	private static void tickVoid(ServerPlayer player, PowerData data, ServerLevel level) {
		int light = level.getMaxLocalRawBrightness(player.blockPosition());
		if (light < 5) {
			data.darknessTicks++;
		} else {
			data.darknessTicks = 0;
		}
		if (data.darknessTicks >= 40) {
			// Abyssal Adaption — long night vision so it never strobes, short combat buffs re-asserted.
			MobEffectInstance nv = player.getEffect(MobEffects.NIGHT_VISION);
			if (nv == null || nv.getDuration() < 220) {
				player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 300, 0, true, false, true));
			}
			// Smoke doesn't mend: the regeneration and resistance belong to the solid body only —
			// a wisp already has untouchability and flight, it doesn't get to outheal you too.
			if (!data.wisp) {
				refresh(player, MobEffects.REGENERATION, 1);
				refresh(player, MobEffects.RESISTANCE, 0);
			}
		}
		// Light Exposure: fire clings 50% longer (the exactly-doubled fire damage lives in DamageTweaksMixin).
		set(player, Attributes.BURNING_TIME, ID_VOID_BURN, 0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		// Abyssal Adaption: the undead stay neutral unless provoked — shed any unprovoked aggro.
		if (level.getGameTime() % 10 == 0) {
			for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(24.0))) {
				if (mob.isInvertedHealAndHarm() && mob.getTarget() == player
						&& mob.getLastHurtByMob() != player) {
					mob.setTarget(null);
				}
			}
		}
		tickWisp(player, data, level, light);
	}

	/**
	 * Wisp Form: in deep darkness (light under 4) the Void user's body unravels into black smoke —
	 * unhittable, unrendered, and drifting on creative-style flight. The smoke condenses back into a
	 * hittable body ({@code wispRevealTicks}) whenever the wisp touches the world: striking out or
	 * being struck holds it solid for 3 s, and placing, breaking, or interacting for 2 s (the
	 * CycleCombatEvents hooks). Only smoke flies: a materialized body loses the wisp's flight and
	 * drops. Shift+R while a wisp veils the name tag. State changes are broadcast so every
	 * watching client hides/shows the body.
	 */
	private static void tickWisp(ServerPlayer player, PowerData data, ServerLevel level, int light) {
		boolean dark = light < 4;
		if (data.wispRevealTicks > 0) {
			data.wispRevealTicks--;
		}
		boolean wispNow = dark && data.wispRevealTicks == 0;
		if (wispNow != data.wisp) {
			data.wisp = wispNow;
			if (!wispNow) {
				data.wispHideName = false; // the veil is a wisp trick — it lifts with the smoke
			}
			CycleNetworking.broadcastWisp(player);
			level.sendParticles(ParticleTypes.LARGE_SMOKE, player.getX(),
					player.getY() + player.getBbHeight() * 0.5, player.getZ(), 20, 0.3, 0.5, 0.3, 0.03);
			level.playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.SCULK_BLOCK_SPREAD, SoundSource.PLAYERS, 0.9F, wispNow ? 0.6F : 1.1F);
		}
		// Flight belongs to the smoke alone: a reveal materializes the body and takes the sky with it,
		// granted and revoked without touching creative.
		boolean wantFlight = data.wisp;
		if (wantFlight && !data.wispFlight && !player.getAbilities().mayfly) {
			player.getAbilities().mayfly = true;
			player.onUpdateAbilities();
			data.wispFlight = true;
		} else if (!wantFlight && data.wispFlight) {
			revokeWispFlight(player, data);
		}
		if (data.wisp) {
			player.fallDistance = 0.0F;
			// The body is smoke: a steady bleed of ink and soot marks where the wisp drifts.
			level.sendParticles(ParticleTypes.SQUID_INK, player.getX(),
					player.getY() + player.getBbHeight() * 0.5, player.getZ(), 2, 0.25, 0.45, 0.25, 0.01);
			level.sendParticles(ParticleTypes.SMOKE, player.getX(),
					player.getY() + player.getBbHeight() * 0.5, player.getZ(), 3, 0.25, 0.45, 0.25, 0.01);
			// Nothing can bite smoke: mobs drop the wisp as a target.
			for (Mob mob : level.getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(24.0))) {
				if (mob.getTarget() == player) {
					mob.setTarget(null);
				}
			}
		}
	}

	/** Takes back the wisp's flight without stomping creative/spectator abilities. */
	public static void revokeWispFlight(ServerPlayer player, PowerData data) {
		if (!data.wispFlight) {
			return;
		}
		data.wispFlight = false;
		if (!player.isCreative() && !player.isSpectator()) {
			player.getAbilities().mayfly = false;
			player.getAbilities().flying = false;
			player.onUpdateAbilities();
		}
	}

	private static void tickSpeedster(ServerPlayer player, PowerData data) {
		set(player, Attributes.MOVEMENT_SPEED, ID_SPEED_BASE, 0.05, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		set(player, Attributes.FALL_DAMAGE_MULTIPLIER, ID_SPEED_FALL, 0.25, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		// Nimble footing: the base 0.6 step height climbs past a full block (to 1.1), so a speedster runs
		// straight up 1-block steps without breaking stride. It must clear 1.0 outright — auto-stepping at
		// exactly 1.0 fails on block edges (collision epsilon), which is why 0.4 (→1.0) didn't take.
		set(player, Attributes.STEP_HEIGHT, ID_SPEED_STEP, 0.5, AttributeModifier.Operation.ADD_VALUE);
		// Momentum: sprinting winds the legs up toward the raised speed cap (+25% over ~5 s),
		// bleeding off 4x faster than it builds when the sprint stops.
		if (player.isSprinting()) {
			data.momentumTicks = Math.min(100, data.momentumTicks + 1);
		} else {
			data.momentumTicks = Math.max(0, data.momentumTicks - 4);
		}
		double momentum = data.momentumTicks / 100.0 * 0.25;
		set(player, Attributes.MOVEMENT_SPEED, ID_SPEED_MOMENTUM,
				momentum > 0.01 ? momentum : null, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		// The speed trail is reserved for Overdrive — ordinary sprinting winds up the legs silently, and
		// only the boosted burst below kicks up dust and smoke.
		if (data.overdriveTimer > 0) {
			// A spear held out (or charged) in the main hand bleeds the speed bonus: -25% every 0.2 s.
			if (player.getMainHandItem().is(ItemTags.SPEARS)) {
				if (++data.overdriveDecayCounter >= 4) {
					data.overdriveDecayCounter = 0;
					data.overdriveBonus *= 0.75;
				}
			} else {
				data.overdriveDecayCounter = 0;
			}
			set(player, Attributes.MOVEMENT_SPEED, ID_SPEED_OVERDRIVE,
					data.overdriveBonus > 0.01 ? data.overdriveBonus : null,
					AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			set(player, Attributes.KNOCKBACK_RESISTANCE, ID_SPEED_OVERDRIVE_KB, 0.5, AttributeModifier.Operation.ADD_VALUE);
			refresh(player, MobEffects.STRENGTH, 0);
			ServerLevel level = player.level();
			double px = player.getX();
			double py = player.getY();
			double pz = player.getZ();
			// Speed-blur dust: high position + velocity variance so the motes streak and scatter,
			// with campfire smoke pouring off the sprint.
			level.sendParticles(ParticleTypes.CRIT, px, py + 0.4, pz, 5, 0.45, 0.5, 0.45, 0.4);
			level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, px, py + 0.3, pz, 3, 0.3, 0.2, 0.3, 0.02);
			// The wind roar loops once: the clip runs ~half the 10 s burn, so a single replay at the
			// midpoint carries it through to the end.
			if (data.overdriveTimer == 100) {
				level.playSound(null, px, py, pz, SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, 0.7F, 1.8F);
			}
			// At these speeds a sonic boom cracks off every 0.3 s.
			if (data.overdriveTimer % 6 == 0) {
				level.sendParticles(ParticleTypes.SONIC_BOOM, px, py + 1.0, pz, 1, 0.0, 0.0, 0.0, 0.0);
				level.playSound(null, px, py, pz, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 0.5F, 1.6F);
			}
			if (--data.overdriveTimer == 0) {
				// The crash: Slowness II and Nausea for 10 s — a hard punish for the burst.
				player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 200, 1, false, true, true));
				player.addEffect(new MobEffectInstance(MobEffects.NAUSEA, 200, 0, false, true, true));
			}
		} else {
			set(player, Attributes.MOVEMENT_SPEED, ID_SPEED_OVERDRIVE, null, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			set(player, Attributes.KNOCKBACK_RESISTANCE, ID_SPEED_OVERDRIVE_KB, null, AttributeModifier.Operation.ADD_VALUE);
		}
	}

	private static void tickRiftStalker(ServerPlayer player, PowerData data) {
		if (data.tagTimer > 0 && --data.tagTimer == 0) {
			data.tagTarget = null;
			player.sendSystemMessage(Component.literal("Your tag has faded.").withStyle(ChatFormatting.GRAY), true);
		}
		// The recall matrix is fragile: it shatters beyond 100 blocks, on a dimension change, or
		// after 22 s (the transient timer also covers a relog — an unattended matrix never lingers).
		if (data.hasWarpPoint()) {
			boolean sameDimension = player.level().dimension().identifier().toString().equals(data.warpDimension());
			boolean expired = --data.warpTicks <= 0;
			if (!sameDimension || expired || player.position().distanceToSqr(
					data.warpX(), data.warpY(), data.warpZ()) > 100.0 * 100.0) {
				data.clearWarpPoint();
				PowerSaves.markDirty(player);
				player.sendSystemMessage(Component.literal(expired
						? "The recall matrix shatters — its charge is spent."
						: "The recall matrix shatters — too far.").withStyle(ChatFormatting.GRAY), true);
				player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.PLAYERS, 0.7F, 1.6F);
			}
		}
	}

	private static void tickFullAuto(ServerPlayer player, PowerData data, ServerLevel level) {
		set(player, Attributes.ENTITY_INTERACTION_RANGE, ID_AUTO_REACH, 0.5, AttributeModifier.Operation.ADD_VALUE);
		set(player, Attributes.ATTACK_KNOCKBACK, ID_AUTO_KB, 0.5, AttributeModifier.Operation.ADD_VALUE);

		if (!data.gunOut) {
			data.firing = false;
			data.reloadTicks = 0;
			set(player, Attributes.MOVEMENT_SPEED, ID_AUTO_SLOW, null, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			return;
		}
		if (data.reloadTicks > 0) {
			player.setSprinting(false);
			set(player, Attributes.MOVEMENT_SPEED, ID_AUTO_SLOW, -0.35, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			if (--data.reloadTicks == 0) {
				data.ammo = 40;
				level.playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.CROSSBOW_LOADING_END.value(), SoundSource.PLAYERS, 1.0F, 1.2F);
			}
			return;
		}
		boolean firing = data.firing && data.ammo > 0;
		if (firing) {
			player.setSprinting(false);
			set(player, Attributes.MOVEMENT_SPEED, ID_AUTO_SLOW, -0.60, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
			if (++data.fireTick % 2 == 0) {
				fireHitscan(player, data, level);
			}
		} else {
			set(player, Attributes.MOVEMENT_SPEED, ID_AUTO_SLOW, null, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		}
	}

	/** Durability a single round grinds out of a blocking shield. Worn armor (and the shield) is
	 *  chewed far more gently on top ({@link #wearArmor} lands its hit on only 2% of shots). */
	private static final int SHIELD_WEAR_PER_ROUND = 1;
	private static final int ARMOR_WEAR_PER_ROUND = 4;
	private static final net.minecraft.world.entity.EquipmentSlot[] ARMOR_SLOTS = {
			net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
			net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET };

	/**
	 * One Adjudication round: instant hitscan out to 30 blocks, 0.5 damage with 50% armor pierce.
	 * Rounds carry no knockback; a raised, facing shield still stops them at 1 durability per round,
	 * and worn armor/shields are only lightly ground down (a 2% grind chance per round).
	 */
	private static void fireHitscan(ServerPlayer player, PowerData data, ServerLevel level) {
		Vec3 from = player.getEyePosition();
		Vec3 dir = player.getLookAngle().normalize();
		Vec3 to = from.add(dir.scale(30.0));
		BlockHitResult blockHit = level.clip(new ClipContext(from, to,
				ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		Vec3 end = blockHit.getType() == HitResult.Type.MISS ? to : blockHit.getLocation();

		LivingEntity struck = firstAlongSegment(level, player, from, end);
		// The visible round is a hitscan tracer: a tight line of hot-pink dust laid down the whole
		// shot at once, so it reads as one very fast bullet streaking to the point of impact.
		Vec3 tracerEnd = struck != null ? struck.position().add(0, struck.getBbHeight() * 0.5, 0) : end;
		Vec3 muzzle = from.add(dir.scale(1.2)).add(0, -0.1, 0);
		double tracerDist = tracerEnd.distanceTo(muzzle);
		DustParticleOptions round = new DustParticleOptions(0xFF69B4, 0.5F);
		for (double d = 0.0; d < tracerDist; d += 0.4) {
			Vec3 p = muzzle.add(dir.scale(d));
			level.sendParticles(round, p.x, p.y, p.z, 1, 0.0, 0.0, 0.0, 0.0);
		}
		if (struck != null) {
			// A raised shield facing the shot still stops the round — but the rounds hammer the guard,
			// chewing heavy durability out of it so a shield only buys a few seconds under sustained fire.
			boolean shielded = struck.isBlocking()
					&& struck.getLookAngle().dot(dir) < 0.0;
			if (shielded) {
				ItemStack shield = struck.getUseItem();
				if (shield.isDamageableItem()) {
					shield.hurtAndBreak(SHIELD_WEAR_PER_ROUND, struck, struck.getUsedItemHand());
				}
				wearArmor(struck); // the 2% grind chews the guard too
				level.playSound(null, struck.getX(), struck.getY(), struck.getZ(),
						SoundEvents.SHIELD_BLOCK.value(), SoundSource.PLAYERS, 0.6F, 1.4F);
			} else {
				boolean invulnTarget = struck.invulnerableTime > 8
						|| (struck instanceof ServerPlayer sp && PowerSaves.getData(sp).isInvuln(level.getGameTime()));
				// Rounds carry no knockback: the victim's motion is restored around the hit.
				Vec3 momentum = struck.getDeltaMovement();
				if (invulnTarget) {
					Damage.bonus(level, player, struck, 0.125F); // 25% through active invulnerability
				} else {
					Damage.pierce(level, player, struck, 0.5F, 0.5F);
				}
				struck.setDeltaMovement(momentum);
				struck.hurtMarked = true;
				wearArmor(struck); // the rounds only lightly grind worn armor/shields (2% chance per round)
			}
		}
		level.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.DISPENSER_LAUNCH, SoundSource.PLAYERS, 0.4F, 1.7F);
		if (--data.ammo <= 0) {
			data.reloadTicks = RELOAD_TICKS;
			level.playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.CROSSBOW_LOADING_START.value(), SoundSource.PLAYERS, 1.0F, 0.8F);
		}
	}

	/**
	 * Each round has a 2% chance to grind {@link #ARMOR_WEAR_PER_ROUND} durability out of every worn
	 * armor piece (helmet through boots) and any carried shield, so the expected wear per shot stays
	 * light and a full set survives long under sustained fire.
	 */
	private static void wearArmor(LivingEntity target) {
		if (target.getRandom().nextFloat() >= 0.02F) {
			return;
		}
		for (net.minecraft.world.entity.EquipmentSlot slot : ARMOR_SLOTS) {
			ItemStack piece = target.getItemBySlot(slot);
			if (piece.isDamageableItem()) {
				piece.hurtAndBreak(ARMOR_WEAR_PER_ROUND, target, slot);
			}
		}
		for (net.minecraft.world.entity.EquipmentSlot hand : new net.minecraft.world.entity.EquipmentSlot[] {
				net.minecraft.world.entity.EquipmentSlot.MAINHAND, net.minecraft.world.entity.EquipmentSlot.OFFHAND }) {
			ItemStack held = target.getItemBySlot(hand);
			if (held.is(net.minecraft.world.item.Items.SHIELD) && held.isDamageableItem()) {
				held.hurtAndBreak(ARMOR_WEAR_PER_ROUND, target, hand);
			}
		}
	}

	private static void tickBlaze(ServerPlayer player, PowerData data) {
		player.setRemainingFireTicks(0); // Flameborn: permanent fire resistance
		ServerLevel level = player.level();
		// Overheated: doused (water, powder snow, or standing in the rain) — the inferno is locked and
		// the swing slows 25%, lasting until 2.5 s after the body dries off.
		if (player.isInWater() || player.isInPowderSnow || level.isRainingAt(player.blockPosition())) {
			data.wetLockTicks = 50;
		} else if (data.wetLockTicks > 0) {
			data.wetLockTicks--;
		}
		set(player, Attributes.ATTACK_SPEED, ID_BLAZE_ATTACK,
				data.wetLockTicks > 0 ? -0.25 : null, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		// Flameborn: bathing in open flame or lava slowly mends the body.
		if (player.isInLava() || level.getBlockState(player.blockPosition()).is(BlockTags.FIRE)) {
			refresh(player, MobEffects.REGENERATION, 0);
		}
		// The rocket-jump grace: the blast's own launch never breaks your legs (5 s covers the arc).
		if (data.blazeLaunchTicks > 0) {
			data.blazeLaunchTicks--;
			player.fallDistance = 0.0;
		}
	}

	private static void tickBloodHunter(ServerPlayer player, PowerData data) {
		if (data.bloodCapTimer > 0 && --data.bloodCapTimer == 0) {
			data.bloodMaxStacks = 10;
		}
		if (data.bloodNoDecayTimer > 0) {
			data.bloodNoDecayTimer--;
		}
		// Track the Blood Surge window so we can tell the player the moment it wears off.
		boolean surgeWasActive = data.surgeSpeedTimer > 0 || data.surgeDamageTimer > 0
				|| data.surgeLifestealTimer > 0;
		if (data.surgeSpeedTimer > 0) {
			data.surgeSpeedTimer--;
		}
		if (data.surgeDamageTimer > 0 && --data.surgeDamageTimer == 0) {
			data.surgeDamageBonus = 0.0;
		}
		if (data.surgeLifestealTimer > 0 && --data.surgeLifestealTimer == 0) {
			data.surgeLifesteal = 0.0;
		}
		boolean surgeNowActive = data.surgeSpeedTimer > 0 || data.surgeDamageTimer > 0
				|| data.surgeLifestealTimer > 0;
		if (surgeWasActive && !surgeNowActive) {
			player.sendSystemMessage(Component.literal("Blood Surge has faded.")
					.withStyle(ChatFormatting.DARK_RED), true);
			player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.6F, 0.7F);
		}
		data.bloodStacks = Math.min(data.bloodStacks, data.bloodMaxStacks);
		// Decay: 5 s out of the fight, then 1 stack per second.
		data.bloodIdleTicks++;
		if (data.bloodStacks > 0 && data.bloodIdleTicks > 100 && data.bloodNoDecayTimer == 0) {
			if (++data.bloodDecayCounter >= 20) {
				data.bloodDecayCounter = 0;
				data.bloodStacks--;
			}
		} else {
			data.bloodDecayCounter = 0;
		}

		set(player, Attributes.ATTACK_SPEED, ID_BLOOD_ATTACK_SPEED,
				data.bloodStacks > 0 ? data.bloodStacks * 0.05 : null, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		set(player, Attributes.MOVEMENT_SPEED, ID_BLOOD_MOVE,
				data.bloodStacks > 0 ? data.bloodStacks * 0.02 : null, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		// Vampiric Drain: anemic at zero stacks.
		set(player, Attributes.MOVEMENT_SPEED, ID_BLOOD_ANEMIC,
				data.bloodStacks == 0 ? -0.05 : null, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		set(player, Attributes.MOVEMENT_SPEED, ID_BLOOD_SURGE_SPEED,
				data.surgeSpeedTimer > 0 ? 0.10 : null, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
		set(player, Attributes.ATTACK_DAMAGE, ID_BLOOD_SURGE_DAMAGE,
				data.surgeDamageTimer > 0 ? data.surgeDamageBonus : null, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
	}

	private static void tickTranscendence(ServerPlayer player, PowerData data) {
		ServerLevel level = player.level();
		if (data.vulnerableAttackTicks > 0) {
			data.vulnerableAttackTicks--;
		}
		if (player.isUsingItem()) {
			data.vulnerableUseTicks = 20; // the flow returns 1 s after the item is lowered
		} else if (data.vulnerableUseTicks > 0) {
			data.vulnerableUseTicks--;
		}
		if (data.postDodgeTicks > 0) {
			data.postDodgeTicks--;
		}
		if (data.maneuverCooldown > 0) {
			data.maneuverCooldown--;
		}
		if (data.freeDodgeTicks > 0) {
			data.freeDodgeTicks--;
		}
		if (data.exhaustionTimer > 0) {
			data.exhaustionTimer--;
		}

		// The automatic barrage: shield-piercing strikes rain on the foe last slipped under Transcendence.
		if (data.barrageTicks > 0) {
			tickBarrage(player, data, level);
		}

		if (data.transcendTimer > 0) {
			level.sendParticles(ParticleTypes.END_ROD, player.getX(),
					player.getY() + 1.0, player.getZ(), 1, 0.3, 0.5, 0.3, 0.01);
			if (--data.transcendTimer == 0) {
				endTranscendence(player, data);
			}
		}
	}

	/** One strike of the automatic Transcendence barrage: a fully armor- and shield-piercing hit. */
	private static void tickBarrage(ServerPlayer player, PowerData data, ServerLevel level) {
		LivingEntity target = data.barrageTarget != null ? findByUuid(level, data.barrageTarget) : null;
		if (target == null || !target.isAlive() || target.distanceToSqr(player) > 49.0) {
			data.barrageTicks = 0;
			data.barrageTarget = null;
			return;
		}
		data.barrageTicks--;
		// Pierce the guard: a raised shield is knocked aside and briefly put on cooldown.
		if (target.isBlocking() && target instanceof ServerPlayer defender) {
			ItemStack shield = defender.getUseItem();
			defender.stopUsingItem();
			defender.getCooldowns().addCooldown(shield, 40);
		}
		// Fully armor-piercing, but soft: every strike draws from the barrage's shared 4-damage
		// (2-heart) budget — once it's spent, the flurry ends early, whatever the blade.
		float base = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
		float hit = Math.min(data.barrageBudget, Math.min(3.0F, base * 0.25F));
		if (hit <= 0.0F) {
			data.barrageTicks = 0;
			data.barrageTarget = null;
			return;
		}
		data.barrageBudget -= hit;
		Damage.pierce(level, player, target, hit, 1.0F);
		Vec3 at = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
		level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 6, 0.25, 0.35, 0.25, 0.15);
		level.playSound(null, at.x, at.y, at.z,
				SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 0.7F, 1.5F);
		if (data.barrageTicks == 0) {
			data.barrageTarget = null;
		}
	}

	/** Transcendence Exhaustion: the crash after perfect awareness. */
	private static void endTranscendence(ServerPlayer player, PowerData data) {
		data.transcendTimer = 0;
		data.barrageTicks = 0;
		data.barrageTarget = null;
		data.barrageBudget = 0.0F;
		data.exhaustionTimer = 200;
		player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 200, 1, false, true, true));
		player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200, 1, false, true, true));
		player.addEffect(new MobEffectInstance(MobEffects.MINING_FATIGUE, 200, 0, false, true, true));
		data.startCooldown(600); // 30 s

		player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.0F, 0.7F);
	}

	/** A spent kinetic spear charge winds back in 20 s. */
	public static final int SPEAR_RECHARGE_TICKS = 400;
	/** The spear holds two charges. */
	public static final int SPEAR_MAX_CHARGES = 2;
	/** The lunge's full cooldown (the shared cooldown slot — a consumed Echo Mark zeroes it). */
	public static final int LUNGE_COOLDOWN = 400;
	/** How long the absorption heart from popping an Echo Mark lasts (before it fades). */
	public static final int POP_ABSORB_TICKS = 200; // 10 s
	/**
	 * The lunge is a fixed track, not an impulse: velocity is SET to {@code LUNGE_STEP} blocks/tick
	 * for {@code LUNGE_TICKS} ticks (~7 blocks in 0.25 s regardless of prior momentum or friction),
	 * then killed dead — the crisp launch-and-stop of a set-distance dash. The client mirrors the
	 * same track ({@code CycleKeybinds}) for zero latency.
	 */
	public static final int LUNGE_TICKS = 5;
	public static final double LUNGE_STEP = 1.4;
	/** How far off the prowler's body the dash still connects (the generous pass-through skin). */
	private static final double LUNGE_HIT_RADIUS = 1.2;

	private static void tickProwler(ServerPlayer player, PowerData data, ServerLevel level) {
		if (data.ruptureLockTicks > 0) {
			data.ruptureLockTicks--;
		}
		// The absorption heart from popping a mark is temporary: when it runs out, peel a heart back off.
		if (data.popAbsorbTicks > 0 && --data.popAbsorbTicks == 0) {
			player.setAbsorptionAmount(Math.max(0.0F, player.getAbsorptionAmount() - 2.0F));
		}
		// A spent spear charge winds back every 20 s.
		if (data.spearCharges < SPEAR_MAX_CHARGES && ++data.spearRechargeTicks >= SPEAR_RECHARGE_TICKS) {
			data.spearRechargeTicks = 0;
			data.spearCharges++;
			level.playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.5F, 1.5F);
		}
		// The live lunge: a fixed track — velocity is SET (never added) to the same step every tick,
		// so the dash covers its set distance regardless of prior momentum, then stops dead. A wall
		// ends it early; bodies never do — the dash pierces THROUGH everyone on the track.
		if (data.lungeTicks > 0) {
			data.lungeTicks--;
			player.fallDistance = 0.0;
			if (data.lungeTicks == 0 || player.horizontalCollision) {
				data.lungeTicks = 0;
				player.setDeltaMovement(Vec3.ZERO); // the crisp dead stop at the end of the track
			} else {
				player.setDeltaMovement(data.lungeX * LUNGE_STEP, data.lungeY * LUNGE_STEP,
						data.lungeZ * LUNGE_STEP);
			}
			player.hurtMarked = true;
			Vec3 mid = player.position().add(0.0, player.getBbHeight() * 0.5, 0.0);
			level.sendParticles(ParticleTypes.CLOUD, mid.x, mid.y, mid.z, 2, 0.15, 0.15, 0.15, 0.02);
			// The dash itself carries no damage — it pierces clean through every body on the track.
			// Only passing through a foe carrying YOUR Echo Mark bites: the mark is consumed for 2
			// (1 heart) of fully armor-piercing damage, and the dash resets. Each body is spent
			// against exactly once per dash; another prowler's marks are not yours to spend.
			for (LivingEntity struck : level.getEntitiesOfClass(LivingEntity.class,
					player.getBoundingBox().inflate(LUNGE_HIT_RADIUS))) {
				if (struck == player || !struck.isAlive() || struck.isSpectator()
						|| !data.lungeVictims.add(struck.getUUID())) {
					continue;
				}
				if (EchoMarkHelper.stacks(struck, player) > 0) {
					EchoMarkHelper.consumeOne(struck, player);
					Damage.pierceNoKnockback(level, player, struck, 2.0F, 1.0F);
					Vec3 at = struck.position().add(0.0, struck.getBbHeight() * 0.5, 0.0);
					level.sendParticles(ParticleTypes.CRIT, at.x, at.y, at.z, 14, 0.3, 0.4, 0.3, 0.25);
					level.playSound(null, at.x, at.y, at.z,
							SoundEvents.PLAYER_ATTACK_STRONG, SoundSource.PLAYERS, 1.0F, 0.9F);
					grantPopAbsorb(player, data);
					data.setCooldown(0);
					player.sendSystemMessage(Component.literal("Echo consumed — dash reset.")
							.withStyle(ChatFormatting.AQUA), true);
					level.playSound(null, player.getX(), player.getY(), player.getZ(),
							SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.8F);
					CycleNetworking.sync(player);
				}
			}
		}
	}

	/**
	 * Resonance Rupture: explosion damage or a fall past 8 blocks locks the Prowler's kinetics
	 * (lunge and spear) for 3 s and shatters every absorption shield they carry.
	 */
	public static void rupture(ServerPlayer player, PowerData data) {
		boolean alreadyRuptured = data.ruptureLockTicks > 0;
		data.lungeTicks = 0;
		data.ruptureLockTicks = 60;
		data.popAbsorbTicks = 0;
		player.setAbsorptionAmount(0.0F);
		if (!alreadyRuptured) {
			player.sendSystemMessage(Component.literal("Resonance ruptured — kinetics locked 3s.")
					.withStyle(ChatFormatting.RED), true);
			player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.0F, 0.6F);
		}
		CycleNetworking.sync(player);
	}

	/**
	 * Popping an Echo Mark (a lunge through a marked foe, or the 3-stack detonation) feeds the Prowler a
	 * single absorption heart that lasts {@link #POP_ABSORB_TICKS} before it fades. Refreshes the timer
	 * on every pop, and only tops the shield up to the one heart — pops don't stack into a wall.
	 */
	public static void grantPopAbsorb(ServerPlayer player, PowerData data) {
		player.setAbsorptionAmount(Math.max(player.getAbsorptionAmount(), 2.0F));
		data.popAbsorbTicks = POP_ABSORB_TICKS;
	}

	/** The Pulse Talons double jump: the velocity is the client's (zero-latency); this is the world FX. */
	public static void prowlerDoubleJump(ServerPlayer player, PowerData data) {
		if (data.getPower() != PowerType.PROWLER) {
			return;
		}
		player.fallDistance = 0.0;
		ServerLevel level = player.level();
		level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY(), player.getZ(),
				10, 0.3, 0.05, 0.3, 0.04);
		level.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS, 0.6F, 1.6F);
	}

	/**
	 * The Kinetic Rush lunge (the Prowler's R ability): a set-distance dash — a fixed track of
	 * {@link #LUNGE_TICKS} × {@link #LUNGE_STEP} blocks that ends in a dead stop — whose cooldown is
	 * the shared slot, and the client pre-runs the identical track for a zero-latency launch.
	 * Anything the prowler's body passes through takes a knockback-free hit, and the dash carries on
	 * through them (see {@link #tickProwler}). A Resonance Rupture locks it (and the spear) for 3 s.
	 */
	private static void activateProwler(ServerPlayer player, PowerData data, boolean shift) {
		if (data.ruptureLockTicks > 0) {
			player.sendSystemMessage(Component.literal("Ruptured — kinetics locked ("
					+ (data.ruptureLockTicks / 20 + 1) + "s)").withStyle(ChatFormatting.RED), true);
			return;
		}
		Vec3 look = player.getLookAngle().normalize();
		// Mostly along the gaze but never a straight rocket up or down — the lunge stays a dash.
		Vec3 dash = new Vec3(look.x, Math.max(-0.35, Math.min(0.35, look.y)), look.z).normalize();
		data.lungeX = dash.x;
		data.lungeY = dash.y;
		data.lungeZ = dash.z;
		data.lungeVictims.clear();
		player.setDeltaMovement(dash.scale(LUNGE_STEP));
		player.hurtMarked = true;
		player.fallDistance = 0.0;
		data.lungeTicks = LUNGE_TICKS;
		data.startCooldown(LUNGE_COOLDOWN);
		ServerLevel level = player.level();
		level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 0.4, player.getZ(),
				12, 0.25, 0.2, 0.25, 0.06);
		level.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS, 1.0F, 0.8F);
	}

	/**
	 * Hurls a kinetic spear (the Prowler's shift+R): 2 charges, one back every 20 s, bursting on
	 * impact in a 5-block radius. Charge-gated rather than cooldown-gated, so it's independent of the
	 * lunge; a Resonance Rupture silently suppresses it.
	 */
	public static void prowlerSpear(ServerPlayer player, PowerData data) {
		if (data.getPower() != PowerType.PROWLER || data.ruptureLockTicks > 0) {
			return;
		}
		if (data.spearCharges <= 0) {
			player.sendSystemMessage(Component.literal("No spear charge ("
					+ ((SPEAR_RECHARGE_TICKS - data.spearRechargeTicks) / 20 + 1) + "s)")
					.withStyle(ChatFormatting.GRAY), true);
			return;
		}
		data.spearCharges--;
		PowerWorld.launchKineticSpear(player);
		CycleNetworking.sync(player);
	}

	private static void tickHealer(ServerPlayer player) {
		// Living Mend: permanent Regeneration I — surging to Regeneration II at 4 hearts or below,
		// so a Healer at death's door is genuinely hard to finish off.
		refresh(player, MobEffects.REGENERATION, player.getHealth() <= 8.0F ? 1 : 0);
		// Frail Vessel: 1 fewer heart of max health. Vanilla doesn't clamp current health when the
		// cap drops, so the first tick after a swap onto Healer trims any overflow by hand.
		set(player, Attributes.MAX_HEALTH, ID_HEALER_HP, -2.0, AttributeModifier.Operation.ADD_VALUE);
		float max = player.getMaxHealth();
		if (player.getHealth() > max) {
			player.setHealth(max);
		}
	}

	/** True while the flow state is broken and autododge cannot trigger. */
	public static boolean isVulnerable(ServerPlayer player, PowerData data) {
		return data.vulnerableAttackTicks > 0 || data.vulnerableUseTicks > 0 || data.postDodgeTicks > 0
				|| player.isSprinting() || player.isUsingItem() || player.isPassenger() || player.isFallFlying();
	}

	// ================================================================== activation

	public static void activate(ServerPlayer player, PowerData data, boolean shift) {
		PowerType power = data.getPower();
		if (power == null) {
			return;
		}
		// Adjudication is a toggle, not a cooldown ability; the Rift Stalker's sneak-discard is
		// likewise always available. The Prowler's shift+R hurls the kinetic spear, which is
		// charge-gated (independent of the lunge's cooldown), so it bypasses the readiness gate.
		// ...and the Void's shift+R is the wisp's free name-tag veil, never the domain.
		// ...and Adaptation's shift+R is the free cosmetic wheel toggle, never Divergent Sila.
		boolean uncooled = power == PowerType.FULL_AUTO
				|| (power == PowerType.ADAPTATION && shift)
				|| (power == PowerType.RIFT_STALKER && shift)
				|| (power == PowerType.PROWLER && shift)
				|| (power == PowerType.VOID && shift);
		if (!uncooled && !data.isReady()) {
			player.sendSystemMessage(Component.literal(power.activeName() + " recharging ("
					+ (data.getCooldown() / 20 + 1) + "s)").withStyle(ChatFormatting.GRAY), true);
			return;
		}
		ServerLevel level = player.level();
		switch (power) {
			case ICE -> activateIce(player, data, level);
			case STORM -> activateStorm(player, data, level);
			case WINDRIDER -> activateWindleap(player, data);
			case VOID -> activateVoidDomain(player, data, shift);
			case SPEEDSTER -> activateOverdrive(player, data);
			case RIFT_STALKER -> activateRiftWalk(player, data, level, shift);
			case FULL_AUTO -> activateAdjudication(player, data, shift);
			case BLAZE -> activateInferno(player, data);
			case ADAPTATION -> {
				if (shift) {
					Adaptation.toggleWheel(player, data);
				} else {
					Adaptation.activate(player, data);
				}
			}
			case BLOOD_HUNTER -> activateBloodSurge(player, data);
			case TRANSCENDENCE -> activateTranscendence(player, data);
			case PROWLER -> {
				if (shift) {
					prowlerSpear(player, data);
				} else {
					activateProwler(player, data, false);
				}
			}
			case HEALER -> activateHealingCircle(player, data, shift);
		}
		CycleNetworking.sync(player);
	}

	private static void activateIce(ServerPlayer player, PowerData data, ServerLevel level) {
		boolean nether = inNether(level);
		PowerWorld.launchIcicle(player, nether);
		data.startCooldown(nether ? 300 : 250); // 12.5 s; Melting Point: 15 s in the Nether
	}

	private static void activateStorm(ServerPlayer player, PowerData data, ServerLevel level) {
		Vec3 from = player.getEyePosition();
		Vec3 to = from.add(player.getLookAngle().scale(35.0));
		BlockHitResult hit = level.clip(new ClipContext(from, to,
				ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
		Vec3 target = hit.getType() == HitResult.Type.MISS ? to : hit.getLocation();

		boolean grounded = !underSky(player);
		boolean thunder = level.isThundering();
		if (!thunder) {
			// A charged bolt can flip the sky itself into a thunderstorm — but the flip never counts
			// as a thunder cast: the bolt that flipped it still lands as the clear/rain version.
			float flipChance = level.isRaining() ? 0.25F : 0.07F;
			if (player.getRandom().nextFloat() < flipChance) {
				var weather = level.getWeatherData();
				weather.setClearWeatherTime(0);
				weather.setRaining(true);
				weather.setRainTime(6000);
				weather.setThundering(true);
				weather.setThunderTime(6000);
				player.sendSystemMessage(Component.literal("The sky answers your call!")
						.withStyle(ChatFormatting.AQUA), true);
			}
		}
		// Grounded: bolts land at 75% strength.
		float groundedScale = grounded ? 0.75F : 1.0F;
		if (thunder) {
			PowerWorld.callLightning(player, target, 4.0F * groundedScale, 2, true);
			data.startCooldown(300); // 15 s
		} else {
			PowerWorld.callLightning(player, target, 6.0F * groundedScale, 1, false);
			data.startCooldown(400); // 20 s
		}
	}

	private static void activateWindleap(ServerPlayer player, PowerData data) {
		ServerLevel level = player.level();
		if (player.onGround()) {
			Vec3 v = player.getDeltaMovement();
			player.setDeltaMovement(v.x, 1.1, v.z);
			player.hurtMarked = true;
			player.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 40, 0, false, false, true));
			// The updraft takes everyone nearby along for the ride, gently.
			for (LivingEntity carried : level.getEntitiesOfClass(LivingEntity.class,
					player.getBoundingBox().inflate(5.0))) {
				if (carried == player || carried.distanceToSqr(player) > 25.0) {
					continue;
				}
				Vec3 cv = carried.getDeltaMovement();
				carried.setDeltaMovement(cv.x, 1.1, cv.z);
				carried.hurtMarked = true;
				carried.addEffect(new MobEffectInstance(MobEffects.SLOW_FALLING, 40, 0, false, false, true));
			}
			data.startCooldown(200); // 10 s
		} else {
			// Omnidirectional dash: it follows the crosshair — you dash wherever you're looking.
			Vec3 dash = player.getLookAngle().normalize();
			player.setDeltaMovement(dash.scale(1.6).add(0, Math.max(0.2, dash.y * 0.4), 0));
			player.hurtMarked = true;
			player.fallDistance = 0.0;
			data.windDashTicks = 30; // spear damage capped at 10 while the dash carries you (1.5 s)
			data.startCooldown(200); // 10 s
		}
		level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY(), player.getZ(),
				20, 0.4, 0.2, 0.4, 0.08);
		level.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.BREEZE_JUMP, SoundSource.PLAYERS, 1.0F, 1.2F);
	}

	/**
	 * Void Domain: a 12-block sphere of darkness unfolded from solid ground — blackout and an
	 * unpassable wall for everyone caught inside (PowerWorld). The caster is not invisible: they
	 * stalk the dark on even footing. The wall is opaque to the sky — only carried block light
	 * (read 8 levels dimmer) thins the blackout for the trapped.
	 * Shift+R belongs to Wisp Form instead: it veils/unveils the wisp's name tag, free of cooldown.
	 */
	private static void activateVoidDomain(ServerPlayer player, PowerData data, boolean shift) {
		if (shift) {
			if (!data.wisp) {
				player.sendSystemMessage(Component.literal("Only smoke can slip its name — become a wisp first.")
						.withStyle(ChatFormatting.GRAY), true);
				return;
			}
			data.wispHideName = !data.wispHideName;
			CycleNetworking.broadcastWisp(player);
			player.sendSystemMessage(Component.literal(data.wispHideName
					? "Your name fades into the smoke." : "Your name drifts back into view.")
					.withStyle(ChatFormatting.DARK_PURPLE), true);
			return;
		}
		if (!player.onGround()) {
			player.sendSystemMessage(Component.literal("The domain must be unfolded from solid ground.")
					.withStyle(ChatFormatting.GRAY), true);
			return;
		}
		PowerWorld.spawnVoidDomain(player);
		data.startCooldown(PowerWorld.DOMAIN_TICKS + 400); // 10 s domain + 20 s cooldown once it closes
	}

	private static void activateOverdrive(ServerPlayer player, PowerData data) {
		data.overdriveTimer = 200;
		data.overdriveBonus = 0.70; // +70% speed, bled off by a carried spear
		data.overdriveDecayCounter = 0;
		data.startCooldown(600); // 10 s burn + 20 s cooldown after it ends
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, 0.7F, 1.8F);
	}

	/**
	 * Rift Walk, the Rift Stalker's dual-mode active. Aiming at a creature within 5 blocks works the
	 * tag; aiming at nothing works the recall matrix. A live tag always resolves first (the strike),
	 * and sneak-activating discards whichever anchor is out, free of cooldown. Planting either anchor
	 * costs only 2 s of the 15 s cooldown (the 13 s first-cast rebate); the jump itself costs the full 15.
	 */
	private static void activateRiftWalk(ServerPlayer player, PowerData data, ServerLevel level, boolean shift) {
		LivingEntity aimed = firstAlongSegment(level, player, player.getEyePosition(),
				player.getEyePosition().add(player.getLookAngle().scale(5.0)));
		if (shift) {
			if (data.tagTarget != null) {
				data.tagTarget = null;
				data.tagTimer = 0;
				player.sendSystemMessage(Component.literal("Tag discarded.").withStyle(ChatFormatting.GRAY), true);
			} else if (data.hasWarpPoint()) {
				data.clearWarpPoint();
				PowerSaves.markDirty(player);
				player.sendSystemMessage(Component.literal("Recall matrix discarded.")
						.withStyle(ChatFormatting.GRAY), true);
			}
			return;
		}
		// A live tag resolves first: warp behind the target and strike.
		if (data.tagTarget != null) {
			LivingEntity target = findByUuid(level, data.tagTarget);
			data.tagTarget = null;
			data.tagTimer = 0;
			if (target == null || !target.isAlive()) {
				player.sendSystemMessage(Component.literal("Your tag has faded.").withStyle(ChatFormatting.GRAY), true);
				return;
			}
			ServerLevel targetLevel = (ServerLevel) target.level();
			Vec3 facing = target.getLookAngle();
			Vec3 flat = new Vec3(facing.x, 0.0, facing.z);
			flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0, 0, 1) : flat.normalize();
			Vec3 behind = target.position().subtract(flat.scale(1.5));
			// Arrive facing the target's back.
			player.setYRot((float) (Math.toDegrees(Math.atan2(-flat.x, flat.z))));
			player.setXRot(0.0F);
			PowerWorld.teleport(player, targetLevel, behind);
			float weapon = (float) player.getAttributeValue(Attributes.ATTACK_DAMAGE);
			Damage.pierce(targetLevel, player, target, weapon, 0.0F);
			Damage.bonus(targetLevel, player, target, 3.0F); // the true armor-piercing rider
			target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0, false, true, true));
			target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 1, false, true, true));
			data.startCooldown(300); // 15 s
			return;
		}
		// Looking at a creature: plant the tag (12 s to spend it; the 2 s cooldown keeps it cheap).
		if (aimed != null) {
			data.tagTarget = aimed.getUUID();
			data.tagTimer = 240;
			data.startCooldown(40);
			player.sendSystemMessage(Component.literal("Tagged ")
					.append(aimed.getDisplayName()).withStyle(ChatFormatting.LIGHT_PURPLE), true);
			level.playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 0.8F);
			return;
		}
		// Looking at nothing: work the recall matrix (22 s before its charge is spent).
		if (!data.hasWarpPoint()) {
			data.setWarpPoint(level.dimension().identifier().toString(),
					player.getX(), player.getY(), player.getZ());
			data.warpTicks = 440;
			data.startCooldown(40);
			PowerSaves.markDirty(player);
			player.sendSystemMessage(Component.literal(String.format("Recall matrix set: %.0f %.0f %.0f",
					player.getX(), player.getY(), player.getZ())).withStyle(ChatFormatting.LIGHT_PURPLE), true);
			level.playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.RESPAWN_ANCHOR_SET_SPAWN, SoundSource.PLAYERS, 0.8F, 1.4F);
			return;
		}
		Vec3 dest = new Vec3(data.warpX(), data.warpY(), data.warpZ());
		PowerWorld.teleport(player, level, dest);
		data.clearWarpPoint();
		data.startCooldown(300); // 15 s
		PowerSaves.markDirty(player);
	}

	private static void activateAdjudication(ServerPlayer player, PowerData data, boolean shift) {
		if (shift) {
			// Reload on demand, any time the mag isn't already full or cycling.
			if (data.gunOut && data.reloadTicks == 0 && data.ammo < 40) {
				data.reloadTicks = RELOAD_TICKS;
				data.firing = false;
				player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
						SoundEvents.CROSSBOW_LOADING_START.value(), SoundSource.PLAYERS, 1.0F, 0.8F);
			}
			return;
		}
		data.gunOut = !data.gunOut;
		data.firing = false;
		player.sendSystemMessage(Component.literal(data.gunOut
				? "Adjudication drawn — hold attack to fire, sneak-activate to reload." : "Adjudication stowed.")
				.withStyle(ChatFormatting.GRAY), true);
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.PLAYERS, 0.7F, data.gunOut ? 1.4F : 0.9F);
	}

	private static void activateInferno(ServerPlayer player, PowerData data) {
		if (data.wetLockTicks > 0) {
			player.sendSystemMessage(Component.literal("Too damp — the inferno sputters.")
					.withStyle(ChatFormatting.GRAY), true);
			return;
		}
		PowerWorld.launchFireball(player);
		data.startCooldown(300); // 15 s
	}

	private static void activateBloodSurge(ServerPlayer player, PowerData data) {
		ServerLevel level = player.level();
		int stacks = data.bloodStacks;
		if (stacks == 0) {
			Vec3 look = player.getLookAngle().normalize();
			player.setDeltaMovement(look.scale(1.7));
			player.hurtMarked = true;
			player.fallDistance = 0.0;
			data.bloodStacks = 1;
			data.bloodMaxStacks = 5;
			data.bloodCapTimer = 100;
			data.startCooldown(200); // 25 s less the 15 s desperate-dash rebate
		} else if (stacks <= 4) {
			data.bloodStacks = Math.min(data.bloodMaxStacks, 5);
			data.surgeSpeedTimer = 200;
			data.startCooldown(500);
			surgeMessage(player, "Blood Surge: +10% speed for 10s.");
		} else if (stacks <= 9) {
			data.bloodStacks -= 5;
			data.surgeDamageBonus = 0.15;
			data.surgeDamageTimer = 160; // +15% damage for 8 s
			data.surgeLifesteal = 0.12;
			data.surgeLifestealTimer = 160; // 12% lifesteal for 8 s
			data.startCooldown(500);
			surgeMessage(player, "Blood Surge: +15% damage & 12% lifesteal for 8s.");
		} else {
			data.bloodStacks = 0;
			data.surgeDamageBonus = 0.25;
			data.surgeDamageTimer = 200; // +25% damage for 10 s
			data.surgeLifesteal = 0.25;
			data.surgeLifestealTimer = 200; // 25% lifesteal for 10 s
			data.bloodNoDecayTimer = 200;
			data.startCooldown(500);
			surgeMessage(player, "Blood Surge: +25% damage & 25% lifesteal for 10s.");
		}
		data.bloodIdleTicks = 0;
		level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, player.getX(), player.getY() + 1.0, player.getZ(),
				12, 0.4, 0.6, 0.4, 0.05);
		level.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 0.5F, 1.6F);
	}

	/** Action-bar note on what a Blood Surge granted and how long it lasts (the fade is announced in tick). */
	private static void surgeMessage(ServerPlayer player, String text) {
		player.sendSystemMessage(Component.literal(text).withStyle(ChatFormatting.RED), true);
	}

	private static void activateTranscendence(ServerPlayer player, PowerData data) {
		if (data.transcendTimer > 0) {
			return;
		}
		data.transcendTimer = 300; // 15 seconds of perfect awareness
		player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 1.4F);
	}

	/**
	 * Healing Circle, the Healer's dual-mode active. The plain cast consecrates the ground at the
	 * caster's feet: a 5 s, 5-block circle that mends the caster a full heart each second and
	 * everyone else inside half a heart, on a 20 s cooldown. Sneak-cast turns the current inward
	 * instead — an instant 4-heart self heal on a 20 s cooldown, and any healing past full max
	 * overflows into up to 2 absorption hearts.
	 */
	private static void activateHealingCircle(ServerPlayer player, PowerData data, boolean shift) {
		ServerLevel level = player.level();
		if (shift) {
			float missing = player.getMaxHealth() - player.getHealth();
			player.heal(8.0F);
			// Overheal: whatever the burst couldn't fit into the health bar hardens into absorption.
			float overflow = 8.0F - missing;
			if (overflow > 0.0F) {
				float shield = Math.min(4.0F, player.getAbsorptionAmount() + overflow);
				if (shield > player.getAbsorptionAmount()) {
					player.setAbsorptionAmount(shield);
				}
			}
			level.sendParticles(ParticleTypes.HEART, player.getX(), player.getY() + 1.0, player.getZ(),
					8, 0.4, 0.5, 0.4, 0.02);
			level.playSound(null, player.getX(), player.getY(), player.getZ(),
					SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7F, 1.8F);
			data.startCooldown(400); // 20 s
			return;
		}
		PowerWorld.spawnHealCircle(player);
		data.startCooldown(400); // 20 s
	}

	// ================================================================== helpers

	public static boolean inNether(ServerLevel level) {
		return level.dimension() == Level.NETHER;
	}

	public static boolean underSky(ServerPlayer player) {
		return player.level().canSeeSky(player.blockPosition());
	}

	/** Storm passive damage bonus for the current sky (0 when Grounded): +5% clear, +10% rain, +20% thunder. */
	public static float stormBonus(ServerPlayer player) {
		if (!underSky(player)) {
			return 0.0F;
		}
		ServerLevel level = player.level();
		if (level.isThundering()) {
			return 0.20F;
		}
		return level.isRaining() ? 0.10F : 0.05F;
	}

	public static LivingEntity findByUuid(ServerLevel level, java.util.UUID uuid) {
		for (ServerLevel searched : level.getServer().getAllLevels()) {
			if (searched.getEntity(uuid) instanceof LivingEntity living) {
				return living;
			}
		}
		return null;
	}

	/** The closest living entity intersecting the from→to look segment (excluding the owner). */
	public static LivingEntity firstAlongSegment(ServerLevel level, ServerPlayer owner, Vec3 from, Vec3 to) {
		AABB sweep = new AABB(from, to).inflate(1.0);
		LivingEntity best = null;
		double bestDist = Double.MAX_VALUE;
		for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, sweep)) {
			if (candidate == owner || !candidate.isAlive() || candidate.isSpectator()) {
				continue;
			}
			if (candidate.getBoundingBox().inflate(0.3).clip(from, to).isPresent()) {
				double dist = candidate.position().distanceToSqr(from);
				if (dist < bestDist) {
					bestDist = dist;
					best = candidate;
				}
			}
		}
		return best;
	}

	/** Strips every modifier this mod manages (used when the power changes). */
	public static void clearModifiers(ServerPlayer player) {
		remove(player, Attributes.FALL_DAMAGE_MULTIPLIER, ID_WIND_FALL);
		remove(player, Attributes.KNOCKBACK_RESISTANCE, ID_WIND_KB);
		remove(player, Attributes.KNOCKBACK_RESISTANCE, ID_WIND_KB_AIR);
		remove(player, Attributes.ATTACK_DAMAGE, ID_WIND_MELEE);
		remove(player, Attributes.MOVEMENT_SPEED, ID_SPEED_BASE);
		remove(player, Attributes.MOVEMENT_SPEED, ID_SPEED_MOMENTUM);
		remove(player, Attributes.MOVEMENT_SPEED, ID_SPEED_OVERDRIVE);
		remove(player, Attributes.KNOCKBACK_RESISTANCE, ID_SPEED_OVERDRIVE_KB);
		remove(player, Attributes.FALL_DAMAGE_MULTIPLIER, ID_SPEED_FALL);
		remove(player, Attributes.STEP_HEIGHT, ID_SPEED_STEP);
		remove(player, Attributes.BURNING_TIME, ID_VOID_BURN);
		remove(player, Attributes.ENTITY_INTERACTION_RANGE, ID_AUTO_REACH);
		remove(player, Attributes.ATTACK_KNOCKBACK, ID_AUTO_KB);
		remove(player, Attributes.MOVEMENT_SPEED, ID_AUTO_SLOW);
		remove(player, Attributes.ATTACK_SPEED, ID_BLAZE_ATTACK);
		remove(player, Attributes.ATTACK_SPEED, ID_BLOOD_ATTACK_SPEED);
		remove(player, Attributes.MOVEMENT_SPEED, ID_BLOOD_MOVE);
		remove(player, Attributes.MOVEMENT_SPEED, ID_BLOOD_ANEMIC);
		remove(player, Attributes.MOVEMENT_SPEED, ID_BLOOD_SURGE_SPEED);
		remove(player, Attributes.ATTACK_DAMAGE, ID_BLOOD_SURGE_DAMAGE);
		remove(player, Attributes.MAX_HEALTH, ID_HEALER_HP);
	}

	private static void refresh(ServerPlayer player, Holder<net.minecraft.world.effect.MobEffect> effect, int amplifier) {
		MobEffectInstance current = player.getEffect(effect);
		if (current == null || current.getDuration() < 30 || current.getAmplifier() < amplifier) {
			player.addEffect(new MobEffectInstance(effect, 60, amplifier, true, false, true));
		}
	}

	private static void set(ServerPlayer player, Holder<Attribute> attribute, Identifier id, Double amount,
							AttributeModifier.Operation op) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance == null) {
			return;
		}
		if (amount == null) {
			instance.removeModifier(id);
		} else {
			AttributeModifier existing = instance.getModifier(id);
			if (existing == null || existing.amount() != amount || existing.operation() != op) {
				instance.addOrUpdateTransientModifier(new AttributeModifier(id, amount, op));
			}
		}
	}

	private static void remove(ServerPlayer player, Holder<Attribute> attribute, Identifier id) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance != null) {
			instance.removeModifier(id);
		}
	}
}
