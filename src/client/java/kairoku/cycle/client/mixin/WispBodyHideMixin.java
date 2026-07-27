package kairoku.cycle.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import kairoku.cycle.client.ClientWisps;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Wisp Form (visual half): a Void player unraveled into smoke has no body to draw — the whole
 * avatar submit (model, armor, held items, every layer) is cancelled, leaving only the drifting
 * ink the server pours around them. The name display is still submitted by hand first, so a wisp's
 * name tag keeps floating (their position stays honest) unless the Shift+R veil is on, which
 * {@code VoidNameTagMixin} strips at extraction time. The mixin extends {@link EntityRenderer} so
 * the protected {@code submitNameDisplay} (declared there, not on the target) is reachable — a
 * plain {@code @Shadow} can't see inherited members.
 */
@Mixin(LivingEntityRenderer.class)
public abstract class WispBodyHideMixin extends EntityRenderer<LivingEntity, LivingEntityRenderState> {
	protected WispBodyHideMixin(EntityRendererProvider.Context context) {
		super(context);
	}

	@Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/LivingEntityRenderState;"
			+ "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;"
			+ "Lnet/minecraft/client/renderer/state/level/CameraRenderState;)V",
			at = @At("HEAD"), cancellable = true)
	private void cycle$hideWispBody(LivingEntityRenderState state, PoseStack poseStack,
			SubmitNodeCollector collector, CameraRenderState camera, CallbackInfo ci) {
		if (state instanceof AvatarRenderState avatar && ClientWisps.isWisp(avatar.id)) {
			this.submitNameDisplay(state, poseStack, collector, camera);
			ci.cancel();
		}
	}
}
