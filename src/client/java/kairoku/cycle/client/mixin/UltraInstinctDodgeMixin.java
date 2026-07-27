package kairoku.cycle.client.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import kairoku.cycle.client.ClientFx;
import kairoku.cycle.net.CycleNetworking.DodgeFxPayload;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.util.Mth;
import org.joml.Quaternionf;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Ultra-instinct autododge (visual half): while a Transcendence dodge plays on a player, their whole
 * model performs the maneuver the server chose — a full shoulder roll along the travel line, a
 * springing backflip, or a front flip over the attacker — as one smooth eased 360° tumble about the
 * horizontal axis perpendicular to the travel direction, head tipping toward the motion. A light yaw
 * counter-twist rides on top so the spin corkscrews instead of reading flat. The rotation pivots at
 * the body's centre (lower for the ground roll), wraps the vanilla player submit on the pose stack,
 * so it composes with every pose and camera mode and every watching client sees it, and the easing
 * lands the model exactly upright with zero residual spin.
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class UltraInstinctDodgeMixin {
	/** Tumble pivot height for the airborne flips (~the player's centre of mass). */
	private static final float FLIP_PIVOT = 0.95F;
	/** Tumble pivot height for the ground roll (a tucked body turns lower). */
	private static final float ROLL_PIVOT = 0.5F;
	/** Peak of the stylistic yaw corkscrew layered over the tumble. */
	private static final float TWIST_DEGREES = 25.0F;

	@Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;"
			+ "Lnet/minecraft/client/renderer/state/level/CameraRenderState;DDD"
			+ "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V",
			at = @At("HEAD"))
	private void cycle$dodgeTumblePush(EntityRenderState state, CameraRenderState camera, double x, double y,
			double z, PoseStack poseStack, SubmitNodeCollector collector, CallbackInfo ci) {
		if (!(state instanceof AvatarRenderState avatar)) {
			return;
		}
		ClientFx.Dodge dodge = ClientFx.dodge(avatar.id);
		if (dodge == null) {
			return;
		}
		float p = Mth.clamp(dodge.progress(), 0.0F, 1.0F);
		// Ease-in-out cubic: the body winds up, snaps through the tumble, and settles softly upright.
		float eased = p < 0.5F ? 4.0F * p * p * p : 1.0F - (float) Math.pow(-2.0F * p + 2.0F, 3.0) / 2.0F;
		float angle = eased * 2.0F * (float) Math.PI; // one full rotation, back to upright at p = 1

		// Tumble axis: horizontal, perpendicular to the travel direction, oriented so the head tips
		// toward the motion (axis = up × travel). Degenerate direction falls back to the body's right
		// axis, which reads as a plain backflip.
		float ax = dodge.dirZ();
		float az = -dodge.dirX();
		float len = Mth.sqrt(ax * ax + az * az);
		if (len > 1.0E-4F) {
			ax /= len;
			az /= len;
		} else {
			float yawRad = (float) Math.toRadians(avatar.bodyRot);
			ax = -Mth.cos(yawRad);
			az = -Mth.sin(yawRad);
		}

		// The corkscrew: a sin wave that rises and dies out over the maneuver, twisting about the spine.
		float twist = Mth.sin(p * (float) Math.PI) * (float) Math.toRadians(TWIST_DEGREES);

		float pivot = dodge.maneuver() == DodgeFxPayload.ROLL ? ROLL_PIVOT : FLIP_PIVOT;
		poseStack.pushPose();
		poseStack.translate(x, y + pivot, z);
		poseStack.mulPose(new Quaternionf().rotationAxis(angle, ax, 0.0F, az).rotateY(twist));
		poseStack.translate(-x, -(y + pivot), -z);
	}

	@Inject(method = "submit(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;"
			+ "Lnet/minecraft/client/renderer/state/level/CameraRenderState;DDD"
			+ "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;)V",
			at = @At("RETURN"))
	private void cycle$dodgeTumblePop(EntityRenderState state, CameraRenderState camera, double x, double y,
			double z, PoseStack poseStack, SubmitNodeCollector collector, CallbackInfo ci) {
		if (state instanceof AvatarRenderState avatar && ClientFx.dodge(avatar.id) != null) {
			poseStack.popPose();
		}
	}
}
