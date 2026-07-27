package kairoku.cycle.entity;

import kairoku.cycle.power.Damage;
import kairoku.cycle.power.EchoMarkHelper;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.throwableitemprojectile.ThrowableItemProjectile;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The Prowler's kinetic spear, as a real projectile entity: a hurled shard of stored kinetics that
 * flies dead straight (no gravity, no drag) at 2 blocks/tick for up to 40 ticks. Any impact detonates
 * it in a kinetic burst that bites without shoving — no knockback at all, so victims stay exactly
 * where the lunge wants them: everything within 5 blocks takes half a heart of true (armor-bypassing)
 * damage and is sunk an Echo Mark — the spear is a setup tool now, not a nuke.
 */
public class KineticSpearEntity extends ThrowableItemProjectile {
	/** The burst reaches this far. */
	private static final double BURST_RADIUS = 5.0;

	private static final DustParticleOptions PULSE = new DustParticleOptions(0x4DE8FF, 0.8F);

	public KineticSpearEntity(EntityType<? extends KineticSpearEntity> type, Level level) {
		super(type, level);
	}

	public KineticSpearEntity(Level level, LivingEntity owner) {
		super(ModEntities.KINETIC_SPEAR, owner, level, new ItemStack(Items.AMETHYST_SHARD));
	}

	@Override
	protected Item getDefaultItem() {
		return Items.AMETHYST_SHARD;
	}

	@Override
	protected double getDefaultGravity() {
		return 0.0; // pure kinetic energy holds its line
	}

	@Override
	protected float getAirDrag() {
		return 1.0F;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level() instanceof ServerLevel level) {
			level.sendParticles(PULSE, getX(), getY(), getZ(), 3, 0.08, 0.08, 0.08, 0.0);
			if (this.tickCount > 40) {
				discard(); // 80-block max flight
			}
		}
	}

	@Override
	protected void onHit(HitResult hit) {
		super.onHit(hit);
		if (!(this.level() instanceof ServerLevel level)) {
			return;
		}
		if (getOwner() instanceof ServerPlayer owner) {
			burst(level, owner, hit.getType() == HitResult.Type.ENTITY
					? position().add(0, getBbHeight() * 0.5, 0) : hit.getLocation());
		}
		discard();
	}

	/**
	 * The kinetic burst: no explosion, no shove — a pure resonance pulse whose only touch is the
	 * bite: half a heart of knockback-free true damage and an Echo Mark for everything caught inside
	 * the radius, left standing exactly where they were for the lunge to follow.
	 */
	private void burst(ServerLevel level, ServerPlayer owner, Vec3 at) {
		level.sendParticles(PULSE, at.x, at.y, at.z, 70, 1.8, 1.4, 1.8, 0.0);
		level.playSound(null, at.x, at.y, at.z,
				SoundEvents.AMETHYST_BLOCK_BREAK, SoundSource.PLAYERS, 1.4F, 0.7F);
		double reach = BURST_RADIUS * 2.0;
		for (LivingEntity caught : level.getEntitiesOfClass(LivingEntity.class,
				AABB.ofSize(at, reach, reach, reach))) {
			if (caught == owner || !caught.isAlive()
					|| caught.distanceToSqr(at.x, at.y, at.z) > BURST_RADIUS * BURST_RADIUS) {
				continue;
			}
			Damage.pierceNoKnockback(level, owner, caught, 1.0F, 1.0F);
			EchoMarkHelper.mark(caught, owner);
			level.sendParticles(ParticleTypes.CRIT, caught.getX(),
					caught.getY() + caught.getBbHeight() * 0.5, caught.getZ(), 6, 0.2, 0.3, 0.2, 0.15);
		}
	}
}
