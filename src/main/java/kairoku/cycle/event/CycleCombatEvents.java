package kairoku.cycle.event;

import kairoku.cycle.data.PowerData;
import kairoku.cycle.data.PowerSaves;
import kairoku.cycle.net.CycleNetworking;
import kairoku.cycle.power.Damage;
import kairoku.cycle.power.EchoMarkHelper;
import kairoku.cycle.power.FreezeHelper;
import kairoku.cycle.power.PowerManager;
import kairoku.cycle.power.PowerType;
import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * Incoming-damage weaknesses/immunities (Blaze Flameborn, Spatial Affinity, the Parallel World's
 * untouchability and Spatial Tear, the Transcendence Flow autododge) and outgoing melee riders
 * (Frozen Touch, Eye of the Storm, Bloodlust, the Time Skip, the Perfect Counter). The flat damage
 * rescales (Void's doubled fire, the Windrider spear cap) live in {@code DamageTweaksMixin} so they
 * respect vanilla invulnerability frames.
 */
public final class CycleCombatEvents {
	/** Reentrancy guard: our own bonus-damage calls must not multiply themselves. */
	private static boolean applyingRider = false;

	/** Hits in the automatic Transcendence barrage triggered by a slip (one per tick, ~0.3 s of fire). */
	private static final int BARRAGE_HITS = 6;

	private CycleCombatEvents() {
	}

	public static void register() {
		ServerLivingEntityEvents.ALLOW_DAMAGE.register(CycleCombatEvents::allowDamage);
		ServerLivingEntityEvents.AFTER_DAMAGE.register(CycleCombatEvents::afterDamage);
		AttackEntityCallback.EVENT.register((player, world, hand, target, hitResult) -> {
			if (world.isClientSide() || !(player instanceof ServerPlayer attacker)) {
				return InteractionResult.PASS;
			}
			if (target instanceof LivingEntity victim) {
				onMelee(attacker, victim);
			}
			return InteractionResult.PASS;
		});
		// Wisp Form counterplay: touching the world condenses the smoke into a hittable body for 2 s —
		// a wisp can't mine, build, or work levers from inside its untouchability.
		net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents.AFTER.register(
				(world, player, pos, state, blockEntity) -> {
					if (player instanceof ServerPlayer breaker) {
						revealWisp(breaker, 40);
					}
				});
		net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.register((player, world, hand, hitResult) -> {
			if (!world.isClientSide() && player instanceof ServerPlayer user) {
				revealWisp(user, 40);
			}
			return InteractionResult.PASS;
		});
		net.fabricmc.fabric.api.event.player.UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
			if (!world.isClientSide() && player instanceof ServerPlayer user) {
				revealWisp(user, 40);
			}
			return InteractionResult.PASS;
		});
	}

	/** Condenses a Void player's Wisp Form into a hittable body for {@code ticks} (no-op for others). */
	private static void revealWisp(ServerPlayer player, int ticks) {
		PowerData data = PowerSaves.getData(player);
		if (data.getPower() == PowerType.VOID && (data.wisp || data.wispRevealTicks > 0)) {
			data.wispRevealTicks = Math.max(data.wispRevealTicks, ticks);
		}
	}

	/**
	 * After a blow lands, the Mahoraga wheel mends back its live healing share of the kind it is
	 * turned to — done here, on the amount actually taken, so the heal never overspills a full bar to
	 * no effect (a no-op for every other power).
	 */
	private static void afterDamage(LivingEntity entity, DamageSource source,
									float baseDamageTaken, float damageTaken, boolean blocked) {
		if (!(entity instanceof ServerPlayer player)) {
			return;
		}
		PowerData data = PowerSaves.getData(player);
		if (data.getPower() != PowerType.ADAPTATION) {
			return;
		}
		kairoku.cycle.power.Adaptation.healAfterDamage(player, data, damageTaken);
	}

	private static boolean allowDamage(LivingEntity entity, DamageSource source, float amount) {
		if (applyingRider || !(entity instanceof ServerPlayer player)) {
			return true;
		}
		PowerData data = PowerSaves.getData(player);
		PowerType power = data.getPower();
		if (power == null) {
			return true;
		}
		ServerLevel level = player.level();
		switch (power) {
			case ICE -> {
				if (source.is(DamageTypes.FREEZE)) {
					return false; // immune to freezing damage
				}
			}
			case STORM -> {
				// Static Discharge: a charged body bites back at direct contact — a 5% chance the
				// jolt locks the attacker up for half a second (no reflected damage). Direct contact
				// only: an arrow's shaft carries no charge back to the archer.
				if (source.getDirectEntity() instanceof LivingEntity attacker && attacker != player) {
					staticDischarge(player, level, attacker);
				}
			}
			case VOID -> {
				// Wisp Form: smoke has no body to strike — but the blow condenses it. The hit that
				// finds only smoke passes clean through, and the body materializes (hittable) for
				// 5 s: swing into the wisp and there's a real window to punish it.
				if (data.wisp && isBodilyAttack(source)) {
					data.wispRevealTicks = Math.max(data.wispRevealTicks, 100);
					level.sendParticles(ParticleTypes.SQUID_INK, player.getX(),
							player.getY() + player.getBbHeight() * 0.5, player.getZ(),
							8, 0.3, 0.4, 0.3, 0.04);
					level.playSound(null, player.getX(), player.getY(), player.getZ(),
							SoundEvents.SCULK_BLOCK_SPREAD, SoundSource.PLAYERS, 0.6F, 1.4F);
					return false;
				}
			}
			case RIFT_STALKER -> {
				if (source.is(DamageTypes.ENDER_PEARL)) {
					data.grantInvuln(level.getGameTime(), 10); // pearls count as teleportation
					return false;
				}
				if (data.isInvuln(level.getGameTime())) {
					return false; // Spatial Affinity: 0.5 s of post-teleport intangibility
				}
			}
			case BLAZE -> {
				// Flameborn's heat: a body that lands a direct blow on the blaze has a 10% chance of
				// being seared alight for 3 s (the mirror of Storm's static discharge — arrows carry
				// no heat back).
				if (source.getDirectEntity() instanceof LivingEntity attacker && attacker != player
						&& attacker.getRemainingFireTicks() < 60
						&& player.getRandom().nextFloat() < 0.10F) {
					attacker.setRemainingFireTicks(60);
				}
				if (source.is(DamageTypeTags.IS_FIRE)) {
					player.setRemainingFireTicks(0);
					return false; // Flameborn
				}
				if (source.is(DamageTypeTags.IS_EXPLOSION) && source.getEntity() == player) {
					return false; // immune to your own Inferno Blast (the 4x knockback is applied manually)
				}
			}
			case BLOOD_HUNTER -> {
				if (data.bloodStacks == 0 && source.is(DamageTypeTags.IS_PROJECTILE)) {
					extra(player, level, source, amount * 0.25F); // Vampiric Drain: exposed while bloodless
				}
			}
			case TRANSCENDENCE -> {
				if (tryAutododge(player, data, level, source)) {
					return false;
				}
			}
			case ADAPTATION -> {
				// The Mahoraga wheel claims/advances a counter for whatever kind is hurting it and
				// rolls to climb that kind's healing fraction (the Vaporization Threshold roll) — all
				// in Adaptation.onHit, which also resolves the mend for this blow. The mend itself
				// lands after the blow, in the AFTER_DAMAGE hook, and the big-blow rescale is a flat
				// one in DamageTweaksMixin so it respects vanilla i-frames.
				kairoku.cycle.power.Adaptation.onHit(player, data, source, amount);
			}
			case PROWLER -> {
				// Resonance Rupture: a blast, a fall past 8 blocks — or ANY hit taken mid-dash —
				// shatters the stored kinetics. Dashing into someone who's ready is a real risk.
				// (The +25% explosion damage itself is a flat rescale in DamageTweaksMixin.)
				if (data.lungeTicks > 0
						|| source.is(DamageTypeTags.IS_EXPLOSION)
						|| (source.is(DamageTypeTags.IS_FALL) && player.fallDistance > 8.0)) {
					PowerManager.rupture(player, data);
				}
			}
			default -> {
			}
		}
		return true;
	}

	/** A blow delivered by a body or a projectile or a blast — the attacks smoke simply lets through. */
	private static boolean isBodilyAttack(DamageSource source) {
		return source.getDirectEntity() != null
				|| source.is(DamageTypeTags.IS_PROJECTILE)
				|| source.is(DamageTypeTags.IS_EXPLOSION);
	}

	/**
	 * Eye of the Storm's static bite: no damage bites back anymore — the discharge is purely the
	 * 5% half-second lock, a dead stop and Slowness deep enough to zero the attacker's stride.
	 */
	private static void staticDischarge(ServerPlayer player, ServerLevel level, LivingEntity attacker) {
		Vec3 at = attacker.position().add(0.0, attacker.getBbHeight() * 0.5, 0.0);
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 6, 0.25, 0.35, 0.25, 0.15);
		if (player.getRandom().nextFloat() < 0.05F) {
			attacker.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 10, 19, false, true, true));
			attacker.setDeltaMovement(Vec3.ZERO);
			attacker.hurtMarked = true;
			level.sendParticles(ParticleTypes.ELECTRIC_SPARK, at.x, at.y, at.z, 18, 0.3, 0.5, 0.3, 0.4);
			level.playSound(null, at.x, at.y, at.z,
					SoundEvents.TRIDENT_THUNDER.value(), SoundSource.PLAYERS, 0.4F, 1.8F);
		}
	}

	/** Applies a weakness rider as an extra hit of the same source, guarded against recursion. */
	private static void extra(ServerPlayer player, ServerLevel level, DamageSource source, float amount) {
		if (amount <= 0.0F) {
			return;
		}
		applyingRider = true;
		try {
			player.invulnerableTime = 0;
			player.hurtServer(level, source, amount);
		} finally {
			applyingRider = false;
		}
	}

	// ---- Transcendence Flow autododge ----

	private static boolean tryAutododge(ServerPlayer player, PowerData data, ServerLevel level, DamageSource source) {
		if (data.exhaustionTimer > 0 || !isDodgeable(source) || !inVisionCone(player, source)) {
			return false;
		}
		// The flow never reads your own hand: self-inflicted damage (your own blast, your own
		// barrage) is not dodged — otherwise a self-hit under Transcendence marked YOU as the
		// barrage target and the dodge-barrage-dodge loop fed itself forever.
		if (source.getEntity() == player) {
			return false;
		}
		boolean transcendent = data.transcendTimer > 0;
		if (transcendent) {
			// Perfect awareness: every readable attack is slipped, no exceptions.
			performDodge(player, data, level, source, true);
			return true;
		}
		// Flow State: 40% dodge with no cooldown between saves — the body never tires. The 0.4 s
		// answer window opened by a dodge or a strike still bypasses the vulnerable-state gate.
		boolean freeWindow = data.freeDodgeTicks > 0;
		if (!freeWindow && PowerManager.isVulnerable(player, data)) {
			return false;
		}
		if (player.getRandom().nextFloat() >= 0.40F) {
			return false;
		}
		performDodge(player, data, level, source, false);
		return true;
	}

	/**
	 * The ultra-instinct read: the body flows out of the attack's path with one of three maneuvers —
	 * a roll, a springing backflip, or a forward flip that lands cleanly behind the attacker — while the
	 * eyes stay locked on the opponent. A moving dodger slips along their own line of motion (roll with
	 * lateral movement, backflip with a retreat, flip-behind when flowing into the attacker); only a
	 * standing body picks its maneuver on pure instinct. Under Transcendence the slip answers on its
	 * own, marking the attacker for the automatic shield-piercing barrage.
	 */
	private static void performDodge(ServerPlayer player, PowerData data, ServerLevel level, DamageSource source,
			boolean transcendent) {
		data.postDodgeTicks = 10;
		data.freeDodgeTicks = 8; // each dodge opens the next 0.4 s window
		// 0.2 s between physical maneuvers: a flurry of hits is still slipped, but the body only rolls,
		// backflips, or flips behind once per window — no stutter-stepping through the whole barrage.
		if (data.maneuverCooldown > 0) {
			return;
		}
		data.maneuverCooldown = 4;
		LivingEntity attacker = source.getEntity() instanceof LivingEntity living ? living : null;

		Vec3 away = dodgeDirection(player, source);
		Vec3 move = intentDirection(player);
		int choice;
		Vec3 dir;
		if (move != null) {
			dir = move;
			double alongAway = move.dot(away);
			if (attacker != null && alongAway < -0.35) {
				choice = 2; // flowing into the attacker: flip clean over and behind them
			} else if (alongAway > 0.35) {
				choice = 1; // retreating: spring the backflip along the line already taken
			} else {
				choice = 0; // lateral motion: roll with it
			}
		} else {
			dir = away;
			choice = player.getRandom().nextInt(3);
		}

		int maneuver;
		Vec3 travel;
		Vec3 flipTravel = choice == 2 && attacker != null ? frontFlipBehind(player, level, attacker) : null;
		if (flipTravel != null) {
			maneuver = CycleNetworking.DodgeFxPayload.FLIP_BEHIND;
			travel = flipTravel;
		} else if (choice == 1) {
			backflip(player, dir); // spring up and along the escape line
			maneuver = CycleNetworking.DodgeFxPayload.BACKFLIP;
			travel = dir;
		} else {
			maneuver = CycleNetworking.DodgeFxPayload.ROLL;
			travel = move != null ? directedRoll(player, level, dir) : sideRoll(player, level, away);
		}
		// Keep the eyes on the opponent through the whole motion (a look-at packet to the dodger's client).
		if (attacker != null) {
			player.lookAt(EntityAnchorArgument.Anchor.EYES, attacker, EntityAnchorArgument.Anchor.EYES);
		}
		player.hurtMarked = true;
		// The visible tumble every watching client renders (UltraInstinctDodgeMixin).
		CycleNetworking.broadcastDodge(player, maneuver, (float) travel.x, (float) travel.z);
		level.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.BREEZE_DEFLECT, SoundSource.PLAYERS, 0.9F, 1.5F);
		if (transcendent && attacker != null) {
			data.barrageTarget = attacker.getUUID();
			data.barrageTicks = BARRAGE_HITS;
			data.barrageBudget = 4.0F; // one dodge's whole barrage shares 2 hearts, however hard the blade hits
		}
	}

	/**
	 * The dodger's own horizontal line of motion, or null when they are standing still (the threshold
	 * asks for a deliberate walk, not knockback drift or a sneak-creep).
	 */
	private static Vec3 intentDirection(ServerPlayer player) {
		Vec3 move = player.getKnownMovement();
		Vec3 flat = new Vec3(move.x, 0.0, move.z);
		return flat.lengthSqr() > 2.0E-3 ? flat.normalize() : null;
	}

	/** A springing backflip: a long launch with real lift along the escape line, clear of the attacker's reach. */
	private static void backflip(ServerPlayer player, Vec3 away) {
		player.setDeltaMovement(away.x * 1.15, 0.45, away.z * 1.15);
	}

	/** A lateral roll perpendicular to the attack line, biased toward whichever side is clear of blocks. */
	private static Vec3 sideRoll(ServerPlayer player, ServerLevel level, Vec3 away) {
		Vec3 side = new Vec3(-away.z, 0.0, away.x);
		side = side.lengthSqr() < 1.0E-4 ? new Vec3(1.0, 0.0, 0.0) : side.normalize();
		if (!sideClear(player, level, side) && sideClear(player, level, side.reverse())) {
			side = side.reverse();
		}
		player.setDeltaMovement(side.x * 1.0, 0.1, side.z * 1.0);
		return side;
	}

	/** A roll straight along the dodger's own line of motion, mirrored only if that way is walled off. */
	private static Vec3 directedRoll(ServerPlayer player, ServerLevel level, Vec3 dir) {
		Vec3 roll = dir;
		if (!sideClear(player, level, roll) && sideClear(player, level, roll.reverse())) {
			roll = roll.reverse();
		}
		player.setDeltaMovement(roll.x * 1.0, 0.1, roll.z * 1.0);
		return roll;
	}

	/** True when the player's bounding box can shift ~1.5 blocks along {@code dir} without hitting terrain. */
	private static boolean sideClear(ServerPlayer player, ServerLevel level, Vec3 dir) {
		return level.noCollision(player, player.getBoundingBox().move(dir.x * 1.5, 0.0, dir.z * 1.5));
	}

	/**
	 * A forward flip that plants the dodger just behind the attacker's back — but only when that landing
	 * spot is clear, so the flow never punches you into a wall. Returns the horizontal travel direction of
	 * the flip, or null (fall back to a roll) if the space is blocked.
	 */
	private static Vec3 frontFlipBehind(ServerPlayer player, ServerLevel level, LivingEntity attacker) {
		Vec3 facing = attacker.getLookAngle();
		Vec3 flat = new Vec3(facing.x, 0.0, facing.z);
		flat = flat.lengthSqr() < 1.0E-4 ? new Vec3(0.0, 0.0, 1.0) : flat.normalize();
		Vec3 behind = attacker.position().subtract(flat.scale(1.2));
		Vec3 from = player.position();
		if (!level.noCollision(player, player.getBoundingBox().move(behind.subtract(from)))) {
			return null;
		}
		float yaw = (float) Math.toDegrees(Math.atan2(-flat.x, flat.z));
		player.teleportTo(level, behind.x, behind.y, behind.z, java.util.Set.of(), yaw, 0.0F, false);
		player.fallDistance = 0.0;
		level.sendParticles(ParticleTypes.END_ROD, behind.x, behind.y + 1.0, behind.z, 12, 0.2, 0.4, 0.2, 0.02);
		Vec3 travel = new Vec3(behind.x - from.x, 0.0, behind.z - from.z);
		return travel.lengthSqr() > 1.0E-4 ? travel.normalize() : flat.reverse();
	}

	/**
	 * The flow reads only what the eyes can see: an attack arriving from the rear half-space (behind
	 * the dodger's facing, ~180° cone) always lands — flanking beats the flow, in both Flow State and
	 * full Transcendence. Attacks with no source position stay readable (the body feels them coming).
	 */
	private static boolean inVisionCone(ServerPlayer player, DamageSource source) {
		Vec3 origin = source.getSourcePosition();
		if (origin == null) {
			return true;
		}
		Vec3 toAttack = new Vec3(origin.x - player.getX(), 0.0, origin.z - player.getZ());
		if (toAttack.lengthSqr() < 1.0E-4) {
			return true; // point-blank on top of the dodger: no meaningful facing to judge
		}
		Vec3 look = player.getLookAngle();
		Vec3 facing = new Vec3(look.x, 0.0, look.z);
		if (facing.lengthSqr() < 1.0E-4) {
			return true; // staring straight up or down: the whole horizon is peripheral
		}
		return toAttack.normalize().dot(facing.normalize()) > 0.0;
	}

	/** Horizontal unit vector pointing away from the incoming attack (falls back to the player's rear). */
	private static Vec3 dodgeDirection(ServerPlayer player, DamageSource source) {
		Vec3 origin = source.getSourcePosition();
		if (origin != null) {
			Vec3 away = new Vec3(player.getX() - origin.x, 0.0, player.getZ() - origin.z);
			if (away.lengthSqr() > 1.0E-4) {
				return away.normalize();
			}
		}
		Vec3 look = player.getLookAngle();
		Vec3 back = new Vec3(-look.x, 0.0, -look.z);
		return back.lengthSqr() > 1.0E-4 ? back.normalize() : new Vec3(0.0, 0.0, 1.0);
	}

	/**
	 * Melee, projectiles, explosions, and power-born (ability) projectiles can be read; lava, potion
	 * magic, and the void cannot. Ability damage arrives as indirect magic credited directly to the
	 * casting player, which is how it's told apart from potions.
	 */
	private static boolean isDodgeable(DamageSource source) {
		boolean abilityMagic = (source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC))
				&& source.getDirectEntity() instanceof ServerPlayer;
		if (!abilityMagic && (source.is(DamageTypes.LAVA) || source.is(DamageTypes.MAGIC)
				|| source.is(DamageTypes.INDIRECT_MAGIC) || source.is(DamageTypes.FELL_OUT_OF_WORLD)
				|| source.is(DamageTypeTags.BYPASSES_INVULNERABILITY))) {
			return false;
		}
		return source.getDirectEntity() instanceof LivingEntity
				|| source.is(DamageTypeTags.IS_PROJECTILE)
				|| source.is(DamageTypeTags.IS_EXPLOSION);
	}

	/** A held sword/axe/pickaxe/shovel/hoe/mace/trident/spear counts as a weapon or tool; a fist or any
	 * other item does not. Used to keep freeze/skip stacking off blades so lockdowns stay escapable. */
	private static boolean isWeaponOrTool(ItemStack stack) {
		return !stack.isEmpty() && (stack.is(ItemTags.WEAPON_ENCHANTABLE)
				|| stack.is(ItemTags.MINING_ENCHANTABLE) || stack.is(ItemTags.SPEARS));
	}

	// ---- outgoing melee riders ----

	private static void onMelee(ServerPlayer attacker, LivingEntity victim) {
		PowerData data = PowerSaves.getData(attacker);
		PowerType power = data.getPower();
		if (power == null) {
			return;
		}
		ServerLevel level = attacker.level();
		switch (power) {
			case ICE -> {
				// Frozen Touch: melee frost — 1 s per hit (visual + movement slow), halved while burning,
				// dead in the Nether. A blade lands the initial frost but never stacks it; only bare hands
				// and non-weapons pile it higher, so sword-spam can't build an inescapable freeze lockdown.
				if (!PowerManager.inNether(level)
						&& (!isWeaponOrTool(attacker.getMainHandItem()) || FreezeHelper.remaining(victim) <= 0)) {
					FreezeHelper.freeze(victim, attacker.isOnFire() ? 10 : 20);
					level.sendParticles(ParticleTypes.SNOWFLAKE, victim.getX(),
							victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(), 8, 0.3, 0.3, 0.3, 0.02);
				}
			}
			case STORM -> {
				float pct = PowerManager.stormBonus(attacker);
				if (pct > 0.0F) {
					float base = (float) attacker.getAttributeValue(Attributes.ATTACK_DAMAGE);
					Damage.bonus(level, attacker, victim, base * pct);
				}
			}
			case WINDRIDER -> {
				// Airborne predator: a body off the ground — flung skyward by your Windleap, or just
				// mid-jump — takes 20% extra from your blows. The launch is a combo starter.
				if (!victim.onGround()) {
					float base = (float) attacker.getAttributeValue(Attributes.ATTACK_DAMAGE);
					Damage.bonus(level, attacker, victim, base * 0.20F);
					level.sendParticles(ParticleTypes.GUST, victim.getX(),
							victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
				}
			}
			case VOID -> {
				// Striking out of Wisp Form materializes the body: hittable for 3 s, then the
				// darkness takes it back (tickWisp handles the re-unravel and the broadcast).
				if (data.wisp || data.wispRevealTicks > 0) {
					data.wispRevealTicks = 60;
				}
			}
			case BLOOD_HUNTER -> {
				data.bloodIdleTicks = 0;
				float base = (float) attacker.getAttributeValue(Attributes.ATTACK_DAMAGE);
				if (attacker.getAttackStrengthScale(0.5F) > 0.9F) {
					data.bloodStacks = Math.min(data.bloodMaxStacks, data.bloodStacks + 1);
					level.sendParticles(ParticleTypes.DAMAGE_INDICATOR, victim.getX(),
							victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(), 3, 0.2, 0.2, 0.2, 0.0);
				}
				// Blood Surge lifesteal (Bloodlust's own lifesteal is gone). Pre-scaled: the Vampiric
				// Drain heal mixin cuts all healing to 65%, and this is the exempt lifesteal.
				if (data.surgeLifestealTimer > 0) {
					attacker.heal(base * (float) data.surgeLifesteal / 0.65F);
				}
			}
			case TRANSCENDENCE -> {
				// The Perfect Counter is no longer a manual swing — under Transcendence the barrage answers
				// on its own (PowerManager). A swing still breaks the passive flow but opens a free window.
				data.vulnerableAttackTicks = 60; // attacking breaks the flow for 3 s
				data.freeDodgeTicks = 8; // ...but the strike itself opens a 0.4 s free answer window
			}
			case ADAPTATION -> {
				// Swinging on someone counts as a live fight: the Dharma Wheel stays manifested.
				kairoku.cycle.power.Adaptation.enterCombat(data);
			}
			case PROWLER -> {
				// Pulse Talons. A blow against a target carrying 3 of YOUR Echo Marks detonates them:
				// 3 true (armor-bypassing) damage, and the pop feeds a temporary absorption heart back.
				// Marks are per-prowler — another prowler's stacks are invisible and unspendable here.
				if (EchoMarkHelper.stacks(victim, attacker) >= EchoMarkHelper.MAX_STACKS) {
					EchoMarkHelper.clear(victim, attacker);
					Damage.bonus(level, attacker, victim, 3.0F);
					PowerManager.grantPopAbsorb(attacker, data);
					level.sendParticles(ParticleTypes.SONIC_BOOM, victim.getX(),
							victim.getY() + victim.getBbHeight() * 0.5, victim.getZ(), 1, 0.0, 0.0, 0.0, 0.0);
					level.playSound(null, victim.getX(), victim.getY(), victim.getZ(),
							SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 1.0F, 0.6F);
				} else if (attacker.getAttackStrengthScale(0.5F) > 0.9F) {
					// Only a fully charged swing sinks a new mark — spam clicks carry no echo.
					EchoMarkHelper.mark(victim, attacker);
				}
			}
			default -> {
			}
		}
	}
}
