package kairoku.cycle.mixin;

import kairoku.cycle.power.PowerChecks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.block.PowderSnowBlock;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Frozen Touch: Ice players never sink into powder snow — it bears them like stone. */
@Mixin(PowderSnowBlock.class)
public abstract class PowderSnowFootingMixin {
	@Inject(method = "canEntityWalkOnPowderSnow(Lnet/minecraft/world/entity/Entity;)Z",
			at = @At("HEAD"), cancellable = true)
	private static void cycle$iceFooting(Entity entity, CallbackInfoReturnable<Boolean> cir) {
		if (PowerChecks.isIce(entity)) {
			cir.setReturnValue(true);
		}
	}
}
