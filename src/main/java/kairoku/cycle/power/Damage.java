package kairoku.cycle.power;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

/** Small damage helpers shared by the archetypes. */
public final class Damage {
	private Damage() {
	}

	/**
	 * Deals {@code amount} split into a normal player-attack part and an armor-bypassing magic part —
	 * the standard "X% armor pierce" model. Invulnerability frames are reset around both parts so the
	 * full amount always lands.
	 */
	public static void pierce(ServerLevel level, ServerPlayer attacker, LivingEntity target,
							  float amount, float pierceFraction) {
		float pierced = amount * pierceFraction;
		float normal = amount - pierced;
		target.invulnerableTime = 0;
		if (normal > 0.0F) {
			target.hurtServer(level, level.damageSources().playerAttack(attacker), normal);
			target.invulnerableTime = 0;
		}
		if (pierced > 0.0F) {
			target.hurtServer(level, level.damageSources().indirectMagic(attacker, attacker), pierced);
			target.invulnerableTime = 0;
		}
	}

	/**
	 * {@link #pierce} minus the shove: the victim's momentum is snapshotted and restored around the
	 * hit, so the blow never knocks them out of reach (the Prowler's kinetics bite without pushing).
	 */
	public static void pierceNoKnockback(ServerLevel level, ServerPlayer attacker, LivingEntity target,
										 float amount, float pierceFraction) {
		net.minecraft.world.phys.Vec3 momentum = target.getDeltaMovement();
		pierce(level, attacker, target, amount, pierceFraction);
		target.setDeltaMovement(momentum);
		target.hurtMarked = true; // force the restored motion out to clients over the knockback packet
	}

	/** Armor-bypassing bonus damage credited to the attacker (used for percentage damage riders). */
	public static void bonus(ServerLevel level, ServerPlayer attacker, LivingEntity target, float amount) {
		if (amount <= 0.0F) {
			return;
		}
		target.invulnerableTime = 0;
		target.hurtServer(level, level.damageSources().indirectMagic(attacker, attacker), amount);
		target.invulnerableTime = 0;
	}
}
