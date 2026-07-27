package kairoku.cycle.entity;

import kairoku.cycle.power.Damage;
import kairoku.cycle.power.FreezeHelper;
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
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The Ice archetype's Icicle Spear, as a real projectile entity: flies dead straight (no gravity, no
 * drag) at 3 blocks/tick for up to 10 ticks (~30 blocks), rendered as a hurled pointed-dripstone
 * spike. Direct hits take 8 damage with 25% armor pierce (+25% on already-frozen targets) plus a 3 s
 * managed freeze — which slows only as much as vanilla frost does; any impact shatters it into a
 * 3-block frost burst that chips and freezes everything nearby. The {@code nerfed} flag is the
 * Melting Point weakness: a spear cast from inside the Nether cannot apply freeze at all.
 */
public class IcicleEntity extends ThrowableItemProjectile {
	private boolean nerfed = false;

	public IcicleEntity(EntityType<? extends IcicleEntity> type, Level level) {
		super(type, level);
	}

	public IcicleEntity(Level level, LivingEntity owner, boolean nerfed) {
		super(ModEntities.ICICLE, owner, level, new ItemStack(Items.POINTED_DRIPSTONE));
		this.nerfed = nerfed;
	}

	@Override
	protected Item getDefaultItem() {
		return Items.POINTED_DRIPSTONE;
	}

	@Override
	protected double getDefaultGravity() {
		return 0.0; // a spear of ice hurled flat — no arc
	}

	@Override
	protected float getAirDrag() {
		return 1.0F;
	}

	@Override
	public void tick() {
		super.tick();
		if (this.level() instanceof ServerLevel level) {
			// Frost trail.
			level.sendParticles(ParticleTypes.SNOWFLAKE, getX(), getY(), getZ(), 4, 0.1, 0.1, 0.1, 0.01);
			level.sendParticles(ParticleTypes.ITEM_SNOWBALL, getX(), getY(), getZ(), 2, 0.05, 0.05, 0.05, 0.0);
			if (this.tickCount > 10) {
				discard(); // ~30-block max flight — the spear is a mid-range tool, not a sniper round
			}
		}
	}

	@Override
	protected void onHitEntity(EntityHitResult hit) {
		super.onHitEntity(hit);
		if (!(this.level() instanceof ServerLevel level)
				|| !(getOwner() instanceof ServerPlayer owner)
				|| !(hit.getEntity() instanceof LivingEntity struck)) {
			return;
		}
		boolean frozen = struck.getTicksFrozen() > 0 || FreezeHelper.remaining(struck) > 0;
		float dmg = 8.0F * (frozen ? 1.25F : 1.0F); // +25% against a target already frozen
		Damage.pierce(level, owner, struck, dmg, 0.25F);
		if (!nerfed) {
			FreezeHelper.freeze(struck, 60); // held at full frost for 3 seconds
		}
		burst(level, owner, struck.position().add(0, struck.getBbHeight() * 0.5, 0), struck);
	}

	@Override
	protected void onHitBlock(BlockHitResult hit) {
		super.onHitBlock(hit);
		if (this.level() instanceof ServerLevel level && getOwner() instanceof ServerPlayer owner) {
			burst(level, owner, hit.getLocation(), null);
		}
	}

	@Override
	protected void onHit(HitResult hit) {
		super.onHit(hit);
		if (!this.level().isClientSide()) {
			discard();
		}
	}

	/** The icicle shatters: a 3-block frost burst that freezes and chips everything caught in it. */
	private void burst(ServerLevel level, ServerPlayer owner, Vec3 at, LivingEntity except) {
		level.sendParticles(ParticleTypes.SNOWFLAKE, at.x, at.y, at.z, 60, 1.2, 1.2, 1.2, 0.15);
		level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y, at.z, 1, 0, 0, 0, 0);
		level.playSound(null, at.x, at.y, at.z, SoundEvents.GLASS_BREAK, SoundSource.PLAYERS, 1.2F, 0.7F);
		for (LivingEntity caught : level.getEntitiesOfClass(LivingEntity.class,
				AABB.ofSize(at, 6.0, 6.0, 6.0))) {
			if (caught == owner || caught == except || caught.distanceToSqr(at.x, at.y, at.z) > 9.0) {
				continue;
			}
			Damage.pierce(level, owner, caught, 4.0F, 0.0F);
			if (!nerfed) {
				FreezeHelper.freeze(caught, 60);
			}
		}
	}
}
