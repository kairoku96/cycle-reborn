package kairoku.cycle.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import kairoku.cycle.client.ClientShockwaves;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The technique shockwave's visible face: an expanding semi-transparent sphere (the anime Shinra
 * Tensei wavefront), built the same way as the Void Domain shell — a UV sphere of position+color
 * quads on the debug-quads render type, every quad in both windings so it reads from inside and
 * out. The sphere eases outward to its full radius over its grow time, then thins to nothing over
 * its fade time; drifting alpha bands keep the shell churning while it lives.
 */
public final class ShockwaveRenderer {
	private static final int STACKS = 24;
	private static final int SLICES = 44;

	private ShockwaveRenderer() {
	}

	public static void register() {
		LevelRenderEvents.COLLECT_SUBMITS.register(ShockwaveRenderer::render);
	}

	private static void render(LevelRenderContext ctx) {
		var waves = ClientShockwaves.active();
		if (waves.isEmpty()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			return;
		}
		Vec3 cam = client.gameRenderer.mainCamera().position();
		long now = System.nanoTime();
		float time = (now % 1_000_000_000_000L) / 1.0E9F;
		PoseStack pose = ctx.poseStack();
		for (ClientShockwaves.Wave wave : waves) {
			long age = now - wave.startNanos();
			float radius;
			float fade;
			if (age <= wave.growNanos()) {
				float grow = age / (float) wave.growNanos();
				radius = wave.maxRadius() * (1.0F - (1.0F - grow) * (1.0F - grow)); // ease-out expansion
				fade = 1.0F;
			} else {
				radius = wave.maxRadius();
				float f = (age - wave.growNanos()) / (float) Math.max(1, wave.fadeNanos());
				fade = Math.max(0.0F, 1.0F - f * f);
			}
			if (radius < 0.1F || fade <= 0.0F) {
				continue;
			}
			int baseAlpha = (wave.color() >>> 24) & 0xFF;
			int rgb = wave.color() & 0xFFFFFF;
			int alpha = (int) (baseAlpha * fade);
			float r = radius;
			pose.pushPose();
			pose.translate(wave.center().x - cam.x, wave.center().y - cam.y, wave.center().z - cam.z);
			ctx.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.debugQuads(),
					(p, buffer) -> sphere(p, buffer, r, time, rgb, alpha));
			pose.popPose();
		}
	}

	private static void sphere(PoseStack.Pose pose, VertexConsumer buffer, float radius, float time,
							   int rgb, int alpha) {
		for (int stack = 0; stack < STACKS; stack++) {
			float phi0 = (float) Math.PI * stack / STACKS;
			float phi1 = (float) Math.PI * (stack + 1) / STACKS;
			for (int slice = 0; slice < SLICES; slice++) {
				float theta0 = (float) (Math.PI * 2) * slice / SLICES;
				float theta1 = (float) (Math.PI * 2) * (slice + 1) / SLICES;
				vertex(pose, buffer, radius, phi0, theta0, time, rgb, alpha);
				vertex(pose, buffer, radius, phi0, theta1, time, rgb, alpha);
				vertex(pose, buffer, radius, phi1, theta1, time, rgb, alpha);
				vertex(pose, buffer, radius, phi1, theta0, time, rgb, alpha);
				vertex(pose, buffer, radius, phi0, theta0, time, rgb, alpha);
				vertex(pose, buffer, radius, phi1, theta0, time, rgb, alpha);
				vertex(pose, buffer, radius, phi1, theta1, time, rgb, alpha);
				vertex(pose, buffer, radius, phi0, theta1, time, rgb, alpha);
			}
		}
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float radius,
							   float phi, float theta, float time, int rgb, int alpha) {
		float sinPhi = Mth.sin(phi);
		float x = radius * sinPhi * Mth.cos(theta);
		float y = radius * Mth.cos(phi);
		float z = radius * sinPhi * Mth.sin(theta);
		// Fast-drifting pressure bands so the wavefront churns instead of reading as a flat bubble.
		float band = Mth.sin(theta * 4.0F + phi * 5.0F + time * 3.5F);
		int a = Mth.clamp((int) (alpha * (0.75F + 0.25F * band)), 0, 255);
		buffer.addVertex(pose, x, y, z).setColor((a << 24) | rgb);
	}
}
