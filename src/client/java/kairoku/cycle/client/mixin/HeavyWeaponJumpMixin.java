package kairoku.cycle.client.mixin;

import kairoku.cycle.client.CycleKeybinds;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Heavy Weapon: the local player cannot jump while Adjudication is firing. */
@Mixin(LivingEntity.class)
public abstract class HeavyWeaponJumpMixin {
	@Inject(method = "jumpFromGround()V", at = @At("HEAD"), cancellable = true)
	private void cycle$blockJump(CallbackInfo ci) {
		Object self = this;
		if (CycleKeybinds.isFiring() && self == Minecraft.getInstance().player) {
			ci.cancel();
		}
	}
}
