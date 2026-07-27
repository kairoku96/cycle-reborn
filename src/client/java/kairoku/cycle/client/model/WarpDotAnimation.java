package kairoku.cycle.client.model;

import net.minecraft.client.animation.AnimationChannel;
import net.minecraft.client.animation.AnimationDefinition;
import net.minecraft.client.animation.Keyframe;
import net.minecraft.client.animation.KeyframeAnimations;

/**
 * The warp-dot idle animation (exported from Blockbench): the core "dot" tumbles a full turn every 4s
 * while the flat "ring" counter-spins twice as fast, scaled out flat. Baked against {@link WarpDotModel}
 * and applied each frame by {@code WarpMarker}.
 */
public final class WarpDotAnimation {
	private WarpDotAnimation() {
	}

	public static final AnimationDefinition IDLE = AnimationDefinition.Builder.withLength(4.0F).looping()
			.addAnimation("dot", new AnimationChannel(AnimationChannel.Targets.ROTATION,
					new Keyframe(0.0F, KeyframeAnimations.degreeVec(0.0F, 0.0F, 0.0F),
							AnimationChannel.Interpolations.LINEAR),
					new Keyframe(4.0F, KeyframeAnimations.degreeVec(360.0F, -360.0F, 0.0F),
							AnimationChannel.Interpolations.LINEAR)))
			.addAnimation("dot", new AnimationChannel(AnimationChannel.Targets.POSITION,
					new Keyframe(0.0F, KeyframeAnimations.posVec(0.0F, 0.0F, 0.0F),
							AnimationChannel.Interpolations.LINEAR)))
			.addAnimation("ring", new AnimationChannel(AnimationChannel.Targets.ROTATION,
					new Keyframe(0.0F, KeyframeAnimations.degreeVec(0.0F, 0.0F, 0.0F),
							AnimationChannel.Interpolations.LINEAR),
					new Keyframe(4.0F, KeyframeAnimations.degreeVec(-180.0F, -720.0F, 0.0F),
							AnimationChannel.Interpolations.LINEAR)))
			.addAnimation("ring", new AnimationChannel(AnimationChannel.Targets.SCALE,
					new Keyframe(0.0F, KeyframeAnimations.scaleVec(2.0F, 1.0F, 2.0F),
							AnimationChannel.Interpolations.LINEAR)))
			.build();
}
