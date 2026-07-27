package kairoku.cycle.client.mixin;

import kairoku.cycle.client.CycleKeybinds;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/**
 * Heavy Weapon: while Adjudication is firing, the local player's mouse-look turn rate is cut to a
 * sluggish 35% (the "reduced turning speed" clause).
 */
@Mixin(Entity.class)
public abstract class HeavyWeaponTurnMixin {
	@ModifyVariable(method = "turn(DD)V", at = @At("HEAD"), ordinal = 0, argsOnly = true)
	private double cycle$turnYaw(double yaw) {
		return isHeavyFiring() ? yaw * 0.35 : yaw;
	}

	@ModifyVariable(method = "turn(DD)V", at = @At("HEAD"), ordinal = 1, argsOnly = true)
	private double cycle$turnPitch(double pitch) {
		return isHeavyFiring() ? pitch * 0.35 : pitch;
	}

	private boolean isHeavyFiring() {
		Object self = this;
		return CycleKeybinds.isFiring() && self == Minecraft.getInstance().player;
	}
}
