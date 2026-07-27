package kairoku.cycle.client.mixin;

import kairoku.cycle.client.ClientPowerTags;
import kairoku.cycle.power.PowerType;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.world.entity.Avatar;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Void stealth name tags. Two rules: a wisp that has drawn the Shift+R veil loses its name tag
 * outright; and vanilla still floats a player's name tag while they're invisible, which would hand
 * the Void Domain caster's position straight to everyone nearby, so an invisible Void player's tag
 * is suppressed too. An unveiled wisp deliberately keeps its tag — the smoke hides the body, not
 * the name.
 */
@Mixin(AvatarRenderer.class)
public abstract class VoidNameTagMixin {
	@Inject(method = "shouldShowName(Lnet/minecraft/world/entity/Avatar;D)Z",
			at = @At("HEAD"), cancellable = true)
	private void cycle$hideVoidNameTag(Avatar entity, double distanceSq, CallbackInfoReturnable<Boolean> cir) {
		if (kairoku.cycle.client.ClientWisps.hidesName(entity.getId())) {
			cir.setReturnValue(false);
			return;
		}
		if (entity.isInvisible() && ClientPowerTags.get(entity.getId()) == PowerType.VOID) {
			cir.setReturnValue(false);
		}
	}
}
