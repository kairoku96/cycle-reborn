package kairoku.cycle.power;

import kairoku.cycle.data.PowerData;
import kairoku.cycle.data.PowerSaves;
import kairoku.cycle.entity.IcicleEntity;
import kairoku.cycle.net.CycleNetworking;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.UUID;

/**
 * All pending world effects the archetypes leave behind: inferno fireballs (server-simulated ray
 * projectiles), delayed lightning strikes, void domains, and the Spatial Echo teleport trails —
 * ticked once per server tick from {@code CycleServerTick} — plus the Icicle Spear launcher (a real
 * projectile entity that ticks itself).
 */
public final class PowerWorld {
	private PowerWorld() {
	}

	// ---- icicle spears ----

	/** Hurls an Icicle Spear entity from the caster's eye ({@link kairoku.cycle.entity.IcicleEntity}). */
	public static void launchIcicle(ServerPlayer owner, boolean nerfed) {
		ServerLevel level = owner.level();
		IcicleEntity icicle = new IcicleEntity(level, owner, nerfed);
		icicle.shootFromRotation(owner, owner.getXRot(), owner.getYRot(), 0.0F, 3.0F, 0.0F);
		level.addFreshEntity(icicle);
		level.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
				SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 0.8F, 1.6F);
	}

	// ---- kinetic spears ----

	/** Hurls a Kinetic Spear entity from the caster's eye ({@link kairoku.cycle.entity.KineticSpearEntity}). */
	public static void launchKineticSpear(ServerPlayer owner) {
		ServerLevel level = owner.level();
		kairoku.cycle.entity.KineticSpearEntity spear =
				new kairoku.cycle.entity.KineticSpearEntity(level, owner);
		spear.shootFromRotation(owner, owner.getXRot(), owner.getYRot(), 0.0F, 2.0F, 0.0F);
		level.addFreshEntity(spear);
		level.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
				SoundEvents.DISPENSER_LAUNCH, SoundSource.PLAYERS, 0.8F, 1.3F);
	}

	// ---- inferno fireballs ----

	private static final class Fireball {
		final ServerLevel level;
		final UUID owner;
		Vec3 pos;
		final Vec3 step;
		int life = 60;

		Fireball(ServerLevel level, UUID owner, Vec3 pos, Vec3 dir) {
			this.level = level;
			this.owner = owner;
			this.pos = pos;
			this.step = dir.scale(1.2);
		}
	}

	private static final List<Fireball> FIREBALLS = new ArrayList<>();

	/** An explosion calculator that breaks blocks and knocks entities but never damages them. */
	public static final net.minecraft.world.level.ExplosionDamageCalculator HARMLESS_TO_ENTITIES =
			new net.minecraft.world.level.ExplosionDamageCalculator() {
				@Override
				public float getEntityDamageAmount(net.minecraft.world.level.Explosion explosion,
												   net.minecraft.world.entity.Entity entity, float seenPercent) {
					return 0.0F;
				}
			};

	public static void launchFireball(ServerPlayer owner) {
		ServerLevel level = owner.level();
		Vec3 eye = owner.getEyePosition();
		Vec3 dir = owner.getLookAngle().normalize();
		FIREBALLS.add(new Fireball(level, owner.getUUID(), eye.add(dir.scale(0.8)), dir));
		level.playSound(null, owner.getX(), owner.getY(), owner.getZ(),
				SoundEvents.BLAZE_SHOOT, SoundSource.PLAYERS, 1.0F, 0.8F);
	}

	private static void tickFireballs(MinecraftServer server) {
		Iterator<Fireball> it = FIREBALLS.iterator();
		while (it.hasNext()) {
			Fireball ball = it.next();
			ServerPlayer owner = server.getPlayerList().getPlayer(ball.owner);
			if (owner == null || --ball.life <= 0) {
				it.remove();
				continue;
			}
			Vec3 from = ball.pos;
			Vec3 to = from.add(ball.step);
			ball.level.sendParticles(ParticleTypes.FLAME, from.x, from.y, from.z, 6, 0.15, 0.15, 0.15, 0.01);
			ball.level.sendParticles(ParticleTypes.LARGE_SMOKE, from.x, from.y, from.z, 2, 0.1, 0.1, 0.1, 0.0);

			BlockHitResult blockHit = ball.level.clip(new ClipContext(from, to,
					ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, owner));
			Vec3 end = blockHit.getType() == HitResult.Type.MISS ? to : blockHit.getLocation();
			LivingEntity struck = firstAlongSegment(ball.level, owner, from, end);
			if (struck != null || blockHit.getType() != HitResult.Type.MISS) {
				Vec3 at = struck != null ? struck.position().add(0, struck.getBbHeight() * 0.5, 0) : end;
				infernoExplosion(ball.level, owner, at);
				it.remove();
				continue;
			}
			ball.pos = to;
		}
	}

	/**
	 * Inferno Blast impact: a power-2 terrain explosion that tears blocks and shoves bodies but deals
	 * no entity damage of its own — the shot's bite is the heat rider, a flat 4 (2 hearts) with 25%
	 * armor pierce. The blaze caster takes no damage but is launched with 3x knockback, unmitigated
	 * by armor or knockback resistance.
	 */
	private static void infernoExplosion(ServerLevel level, ServerPlayer owner, Vec3 at) {
		level.explode(owner, null, HARMLESS_TO_ENTITIES, at.x, at.y, at.z, 2.0F, true,
				Level.ExplosionInteraction.TNT);
		for (LivingEntity caught : level.getEntitiesOfClass(LivingEntity.class, AABB.ofSize(at, 8.0, 8.0, 8.0))) {
			if (caught == owner || caught.distanceToSqr(at.x, at.y, at.z) > 16.0) {
				continue;
			}
			Damage.pierce(level, owner, caught, 4.0F, 0.25F); // the blast itself is harmless
		}
		// Burning ground.
		BlockPos center = BlockPos.containing(at);
		for (int dx = -2; dx <= 2; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				if (level.getRandom().nextFloat() > 0.5F) {
					continue;
				}
				BlockPos ground = findGround(level, center.offset(dx, 2, dz), 5);
				if (ground != null && level.getBlockState(ground).isAir()) {
					level.setBlockAndUpdate(ground, Blocks.FIRE.defaultBlockState());
				}
			}
		}
		// 3x self-knockback, deliberately ignoring knockback resistance and netherite.
		double distSq = owner.distanceToSqr(at.x, at.y, at.z);
		if (distSq < 36.0) {
			Vec3 away = owner.position().add(0, 0.5, 0).subtract(at);
			away = away.lengthSqr() < 1.0E-4 ? new Vec3(0, 1, 0) : away.normalize();
			double strength = 1.8 * (1.0 - Math.sqrt(distSq) / 6.0);
			owner.setDeltaMovement(owner.getDeltaMovement().add(
					away.x * strength, Math.min(1.4, Math.abs(away.y * strength) + 0.4), away.z * strength));
			owner.hurtMarked = true;
			// The launch is a tool, not a punishment: a 5 s fall-damage grace (ticked down in
			// PowerManager.tickBlaze) turns the 3x self-knockback into an intentional rocket jump.
			PowerSaves.getData(owner).blazeLaunchTicks = 100;
		}
	}

	private static BlockPos findGround(ServerLevel level, BlockPos start, int depth) {
		BlockPos pos = start;
		for (int i = 0; i < depth; i++) {
			if (level.getBlockState(pos).isAir() && !level.getBlockState(pos.below()).isAir()) {
				return pos;
			}
			pos = pos.below();
		}
		return null;
	}

	// ---- delayed lightning strikes ----

	private static final class Strike {
		final ServerLevel level;
		final UUID owner;
		final Vec3 pos;
		int delay;
		final float damage;
		final boolean explode;

		Strike(ServerLevel level, UUID owner, Vec3 pos, int delay, float damage, boolean explode) {
			this.level = level;
			this.owner = owner;
			this.pos = pos;
			this.delay = delay;
			this.damage = damage;
			this.explode = explode;
		}
	}

	private static final List<Strike> STRIKES = new ArrayList<>();

	/** Calls {@code strikes} lightning bolts at {@code pos} — the first lands instantly (the hold-to-cast
	 *  charge on the client is the only wind-up now), follow-up bolts stagger 0.25 s apart. */
	public static void callLightning(ServerPlayer owner, Vec3 pos, float damage, int strikes, boolean explode) {
		ServerLevel level = owner.level();
		for (int i = 0; i < strikes; i++) {
			STRIKES.add(new Strike(level, owner.getUUID(), pos, i * 5, damage, explode && i == 0));
		}
		level.sendParticles(ParticleTypes.ELECTRIC_SPARK, pos.x, pos.y + 0.2, pos.z, 20, 0.6, 0.2, 0.6, 0.1);
	}

	private static void tickStrikes(MinecraftServer server) {
		Iterator<Strike> it = STRIKES.iterator();
		while (it.hasNext()) {
			Strike strike = it.next();
			if (--strike.delay > 0) {
				continue;
			}
			it.remove();
			ServerPlayer owner = server.getPlayerList().getPlayer(strike.owner);
			if (owner == null) {
				continue;
			}
			LightningBolt bolt = EntityTypes.LIGHTNING_BOLT.create(strike.level, EntitySpawnReason.EVENT);
			if (bolt != null) {
				bolt.snapTo(strike.pos.x, strike.pos.y, strike.pos.z, 0.0F, 0.0F);
				bolt.setVisualOnly(true); // damage + fire are ours, so the bolt itself stays cosmetic
				bolt.setCause(owner);
				strike.level.addFreshEntity(bolt);
			}
			for (LivingEntity caught : strike.level.getEntitiesOfClass(LivingEntity.class,
					AABB.ofSize(strike.pos, 6.0, 6.0, 6.0))) {
				if (caught == owner || caught.distanceToSqr(strike.pos.x, strike.pos.y, strike.pos.z) > 9.0) {
					continue;
				}
				// 25% of the bolt bites straight through armor; the rest lands as true lightning.
				float pierced = strike.damage * 0.25F;
				caught.invulnerableTime = 0;
				caught.hurtServer(strike.level, strike.level.damageSources().lightningBolt(),
						strike.damage - pierced);
				caught.invulnerableTime = 0;
				caught.hurtServer(strike.level, strike.level.damageSources().indirectMagic(owner, owner), pierced);
				caught.invulnerableTime = 0;
				caught.setRemainingFireTicks(100);
			}
			if (strike.explode) {
				strike.level.explode(owner, strike.pos.x, strike.pos.y, strike.pos.z, 1.0F,
						Level.ExplosionInteraction.MOB);
			}
		}
	}

	// ---- void domains ----

	/** The Void Domain's reach: a 12-block sphere centered on the caster's feet at cast time. */
	public static final double DOMAIN_RADIUS = 12.0;
	/** How long the domain holds (10 s). */
	public static final int DOMAIN_TICKS = 200;

	private static int nextDomainId = 0;

	private static final class Domain {
		final ServerLevel level;
		final UUID owner;
		final Vec3 center;
		final int id;
		int ticks = DOMAIN_TICKS;
		/** Everyone the wall has claimed: inside when the domain rose, or who stepped in after. */
		final java.util.Set<UUID> trapped = new java.util.HashSet<>();

		Domain(ServerLevel level, UUID owner, Vec3 center) {
			this.level = level;
			this.owner = owner;
			this.center = center;
			this.id = nextDomainId++;
		}
	}

	private static final List<Domain> DOMAINS = new ArrayList<>();

	/** Unfolds a Void Domain at the caster's feet — the sphere every nearby client renders. */
	public static void spawnVoidDomain(ServerPlayer owner) {
		Domain domain = new Domain(owner.level(), owner.getUUID(), owner.position());
		DOMAINS.add(domain);
		broadcastDomain(domain);
		domain.level.playSound(null, domain.center.x, domain.center.y, domain.center.z,
				SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.2F, 0.4F);
		domain.level.playSound(null, domain.center.x, domain.center.y, domain.center.z,
				SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 0.5F);
	}

	/** Sends the domain sphere (or, with ticks 0, its closing) to every player in its level. */
	private static void broadcastDomain(Domain domain) {
		CycleNetworking.VoidDomainPayload payload = new CycleNetworking.VoidDomainPayload(
				domain.id, domain.center.x, domain.center.y, domain.center.z, domain.ticks);
		for (ServerPlayer viewer : net.fabricmc.fabric.api.networking.v1.PlayerLookup.level(domain.level)) {
			ServerPlayNetworking.send(viewer, payload);
		}
	}

	private static void tickDomains(MinecraftServer server) {
		Iterator<Domain> it = DOMAINS.iterator();
		while (it.hasNext()) {
			Domain domain = it.next();
			if (--domain.ticks <= 0) {
				domain.ticks = 0;
				broadcastDomain(domain); // ticks 0 = the sphere closes on every client
				it.remove();
				continue;
			}
			// Re-broadcast once a second so players who arrive mid-domain still see the sphere.
			if (domain.ticks % 20 == 0) {
				broadcastDomain(domain);
			}
			Vec3 center = domain.center;
			for (LivingEntity caught : domain.level.getEntitiesOfClass(LivingEntity.class,
					AABB.ofSize(center, DOMAIN_RADIUS * 2 + 4, DOMAIN_RADIUS * 2 + 4, DOMAIN_RADIUS * 2 + 4))) {
				if (caught.getUUID().equals(domain.owner)) {
					// The dark weighs on its own maker too: Slowness I while inside the sphere.
					if (caught.isAlive() && caught.position().distanceTo(center) < DOMAIN_RADIUS) {
						caught.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 40, 0, false, false, true));
					}
					continue;
				}
				if (!caught.isAlive() || caught.isSpectator()) {
					continue;
				}
				double dist = caught.position().distanceTo(center);
				// The wall claims anyone properly inside; a body that never entered is never touched.
				if (!domain.trapped.contains(caught.getUUID())) {
					if (dist < DOMAIN_RADIUS - 1.0) {
						domain.trapped.add(caught.getUUID());
					} else {
						continue;
					}
				}
				if (caught instanceof ServerPlayer player) {
					// Players get the true blackout: their whole screen goes black (VoidBlackout on the
					// client), leaving only UI, held item, and name tags. Refreshed every tick inside,
					// so it lingers ~2 s after the domain closes. The wall is opaque to the sky: sunlight
					// never reaches inside (the domain starts at light 0 even at noon) — only carried
					// light (block light) pushes the darkness back, read 8 levels dimmer (a level-13
					// lantern sees as 5, glowstone's 15 as 7). A torch is real counterplay; the sun isn't.
					int light = domain.level.getBrightness(net.minecraft.world.level.LightLayer.BLOCK,
							player.blockPosition());
					int alpha = light > 8 ? 255 * 8 / light : 255;
					ServerPlayNetworking.send(player, new CycleNetworking.BlackoutPayload(40, alpha));
				} else {
					// Mobs have no screen — potion blindness still cripples their AI.
					caught.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false, false));
					caught.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 40, 0, false, false, false));
				}
				// The wall: outward momentum dies against it, and a body that presses through is set back.
				if (dist > DOMAIN_RADIUS - 0.75) {
					Vec3 out = caught.position().subtract(center);
					out = out.lengthSqr() < 1.0E-4 ? new Vec3(0, 1, 0) : out.normalize();
					Vec3 v = caught.getDeltaMovement();
					double outward = v.dot(out);
					if (outward > 0.0) {
						caught.setDeltaMovement(v.subtract(out.scale(outward)));
						caught.hurtMarked = true;
					}
					if (dist > DOMAIN_RADIUS - 0.25) {
						Vec3 back = center.add(out.scale(DOMAIN_RADIUS - 1.0));
						if (caught instanceof ServerPlayer player) {
							player.teleportTo(domain.level, back.x, back.y, back.z, java.util.Set.of(),
									player.getYRot(), player.getXRot(), false);
						} else {
							caught.teleportTo(back.x, back.y, back.z);
						}
						domain.level.sendParticles(ParticleTypes.SQUID_INK,
								back.x, back.y + caught.getBbHeight() * 0.5, back.z, 10, 0.3, 0.4, 0.3, 0.05);
						domain.level.playSound(null, back.x, back.y, back.z,
								SoundEvents.SCULK_BLOCK_PLACE, SoundSource.PLAYERS, 0.8F, 0.6F);
					}
				}
			}
			// A thin drift of ink inside — the sphere itself is drawn by the clients.
			for (int i = 0; i < 4; i++) {
				double angle = domain.level.getRandom().nextDouble() * Math.PI * 2;
				double radius = domain.level.getRandom().nextDouble() * (DOMAIN_RADIUS - 1.0);
				domain.level.sendParticles(ParticleTypes.SQUID_INK,
						center.x + Math.cos(angle) * radius,
						center.y + domain.level.getRandom().nextDouble() * 4.0,
						center.z + Math.sin(angle) * radius, 1, 0.1, 0.1, 0.1, 0.02);
			}
		}
	}

	// ---- healing circles ----

	/** The Healing Circle's reach (was 2 — the old ring was too small to matter in a fight). */
	public static final double HEAL_RADIUS = 5.0;

	private static final class HealCircle {
		final ServerLevel level;
		final UUID owner;
		final Vec3 center;
		int ticks = 100; // 5 s

		HealCircle(ServerLevel level, UUID owner, Vec3 center) {
			this.level = level;
			this.owner = owner;
			this.center = center;
		}
	}

	private static final List<HealCircle> HEAL_CIRCLES = new ArrayList<>();

	/** Consecrates the ground at the caster's feet: a 5 s, 5-block healing circle that favors its maker. */
	public static void spawnHealCircle(ServerPlayer owner) {
		HEAL_CIRCLES.add(new HealCircle(owner.level(), owner.getUUID(), owner.position()));
		owner.level().playSound(null, owner.getX(), owner.getY(), owner.getZ(),
				SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8F, 1.6F);
	}

	private static void tickHealCircles() {
		Iterator<HealCircle> it = HEAL_CIRCLES.iterator();
		while (it.hasNext()) {
			HealCircle circle = it.next();
			// The consecrated ring: a glowing circumference so its reach reads exactly.
			for (int i = 0; i < 6; i++) {
				double angle = circle.level.getRandom().nextDouble() * Math.PI * 2;
				circle.level.sendParticles(ParticleTypes.HAPPY_VILLAGER,
						circle.center.x + Math.cos(angle) * HEAL_RADIUS,
						circle.center.y + circle.level.getRandom().nextDouble() * 0.5,
						circle.center.z + Math.sin(angle) * HEAL_RADIUS, 1, 0.05, 0.05, 0.05, 0.0);
			}
			// The circle serves its maker first: a full heart each second for the caster, half a
			// heart for everyone else inside — friend or foe alike.
			if (circle.ticks % 20 == 0) {
				double reach = HEAL_RADIUS * 2.0;
				for (LivingEntity mended : circle.level.getEntitiesOfClass(LivingEntity.class,
						AABB.ofSize(circle.center, reach, 6.0, reach))) {
					if (!mended.isAlive() || mended.distanceToSqr(
							circle.center.x, circle.center.y, circle.center.z) > HEAL_RADIUS * HEAL_RADIUS) {
						continue;
					}
					mended.heal(mended.getUUID().equals(circle.owner) ? 2.0F : 1.0F);
					circle.level.sendParticles(ParticleTypes.HEART,
							mended.getX(), mended.getY() + mended.getBbHeight() + 0.3, mended.getZ(),
							1, 0.2, 0.1, 0.2, 0.0);
				}
			}
			if (--circle.ticks <= 0) {
				it.remove();
			}
		}
	}

	// ---- spatial echo trails ----

	private static final class Trail {
		final ServerLevel level;
		final Vec3 from;
		final Vec3 to;
		int ticks = 100;

		Trail(ServerLevel level, Vec3 from, Vec3 to) {
			this.level = level;
			this.from = from;
			this.to = to;
		}
	}

	private static final List<Trail> TRAILS = new ArrayList<>();

	public static void addTrail(ServerLevel level, Vec3 from, Vec3 to) {
		TRAILS.add(new Trail(level, from.add(0, 1, 0), to.add(0, 1, 0)));
	}

	private static void tickTrails() {
		Iterator<Trail> it = TRAILS.iterator();
		while (it.hasNext()) {
			Trail trail = it.next();
			if (--trail.ticks <= 0) {
				it.remove();
				continue;
			}
			if (trail.ticks % 5 != 0) {
				continue;
			}
			Vec3 delta = trail.to.subtract(trail.from);
			int samples = Math.max(2, (int) (delta.length() / 1.5));
			for (int i = 0; i <= samples; i++) {
				Vec3 p = trail.from.add(delta.scale(i / (double) samples));
				trail.level.sendParticles(ParticleTypes.PORTAL, p.x, p.y, p.z, 2, 0.1, 0.1, 0.1, 0.02);
			}
		}
	}

	// ---- shared helpers ----

	/**
	 * Teleports the player (cross-dimension safe), leaving a Spatial Echo trail and granting the
	 * Spatial Affinity 0.5 s invulnerability when the traveler is a Rift Stalker.
	 */
	public static void teleport(ServerPlayer player, ServerLevel dest, Vec3 to) {
		ServerLevel fromLevel = player.level();
		Vec3 from = player.position();
		player.teleportTo(dest, to.x, to.y, to.z, java.util.Set.of(), player.getYRot(), player.getXRot(), false);
		player.fallDistance = 0.0;
		PowerData data = PowerSaves.getData(player);
		if (data.getPower() == PowerType.RIFT_STALKER) {
			data.grantInvuln(dest.getGameTime(), 10);
			if (fromLevel == dest) {
				addTrail(dest, from, to); // Spatial Echo: the jump stays traceable for 5 seconds
			} else {
				addTrail(fromLevel, from, from.add(0, 2, 0));
				addTrail(dest, to.add(0, 2, 0), to);
			}
		}
		dest.playSound(null, to.x, to.y, to.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 1.0F);
	}

	/** The closest living entity intersecting the from→to segment (excluding the owner). */
	private static LivingEntity firstAlongSegment(ServerLevel level, ServerPlayer owner, Vec3 from, Vec3 to) {
		AABB sweep = new AABB(from, to).inflate(0.5);
		LivingEntity best = null;
		double bestDist = Double.MAX_VALUE;
		for (LivingEntity candidate : level.getEntitiesOfClass(LivingEntity.class, sweep)) {
			if (candidate == owner || !candidate.isAlive()) {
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

	public static void tick(MinecraftServer server) {
		tickFireballs(server);
		tickStrikes(server);
		tickDomains(server);
		tickHealCircles();
		tickTrails();
	}
}
