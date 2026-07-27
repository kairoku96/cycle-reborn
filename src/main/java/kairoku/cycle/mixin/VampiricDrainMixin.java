package kairoku.cycle.mixin;

import kairoku.cycle.data.PowerSaves;
import kairoku.cycle.power.PowerType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Vampiric Drain: a Blood Hunter's healing from food and potions lands at only 65%, applied at the
 * shared entry point. The Blood Surge lifesteal is exempt: it pre-divides its heal by 0.65 so it
 * passes through this unchanged.
 */
@Mixin(LivingEntity.class)
public abstract class VampiricDrainMixin {
	@ModifyVariable(method = "heal(F)V", at = @At("HEAD"), argsOnly = true)
	private float cycle$drainHealing(float amount) {
		Object self = this;
		if (self instanceof ServerPlayer player
				&& PowerSaves.getData(player).getPower() == PowerType.BLOOD_HUNTER) {
			return amount * 0.65F;
		}
		return amount;
	}
}
