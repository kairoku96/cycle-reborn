package kairoku.cycle.mixin;

import kairoku.cycle.data.PowerData;
import kairoku.cycle.data.PowerSaves;
import kairoku.cycle.power.PowerType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Flat damage rescales applied before vanilla's own invulnerability/absorption pipeline, so they
 * respect standard i-frames instead of stacking extra hits:
 * <ul>
 *   <li>Light Exposure — fire damage against a Void player is exactly doubled.</li>
 *   <li>Resonance Rupture — explosion damage against a Prowler is raised 25%.</li>
 *   <li>Windleap — spear damage dealt by a Windrider mid-dash is capped at 10 (5 hearts).</li>
 *   <li>The Vaporization Threshold — a single big blow of a kind the Mahoraga wheel has not yet
 *       started adapting to cuts deeper still, so the wheel is easy to burst down before it turns.</li>
 * </ul>
 */
@Mixin(LivingEntity.class)
public abstract class DamageTweaksMixin {
	@ModifyVariable(
			method = "hurtServer(Lnet/minecraft/server/level/ServerLevel;Lnet/minecraft/world/damagesource/DamageSource;F)Z",
			at = @At("HEAD"), argsOnly = true)
	private float cycle$tweakDamage(float amount, ServerLevel level, DamageSource source) {
		Object self = this;
		if (self instanceof ServerPlayer victim && source.is(DamageTypeTags.IS_FIRE)
				&& PowerSaves.getData(victim).getPower() == PowerType.VOID) {
			amount *= 2.0F;
		}
		if (self instanceof ServerPlayer victim
				&& PowerSaves.getData(victim).getPower() == PowerType.ADAPTATION) {
			PowerData data = PowerSaves.getData(victim);
			int category = kairoku.cycle.power.Adaptation.categorize(source);
			// Vaporization Threshold: a single big blow of a kind the wheel has not started adapting
			// to lands even harder — the wheel is easy to burst down before it turns.
			if (category >= 0
					&& kairoku.cycle.power.Adaptation.healFractionFor(data, category) <= 0.0F) {
				var config = kairoku.cycle.data.AdaptationConfig.get(level.getServer());
				if (amount > config.vaporizeThreshold) {
					amount *= config.vaporizeMult;
				}
			}
		}
		if (self instanceof ServerPlayer victim && source.is(DamageTypeTags.IS_EXPLOSION)
				&& PowerSaves.getData(victim).getPower() == PowerType.PROWLER) {
			amount *= 1.25F;
		}
		if (source.is(DamageTypes.SPEAR) && source.getEntity() instanceof ServerPlayer attacker) {
			PowerData data = PowerSaves.getData(attacker);
			if (data.getPower() == PowerType.WINDRIDER && data.windDashTicks > 0) {
				amount = Math.min(amount, 10.0F);
			}
		}
		return amount;
	}
}
