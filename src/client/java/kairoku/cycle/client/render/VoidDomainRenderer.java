package kairoku.cycle.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import kairoku.cycle.client.ClientVoidDomains;
import kairoku.cycle.power.PowerWorld;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * The Void Domain's visible face: a huge translucent sphere of near-black void, hand-built as a
 * UV-sphere of position+color quads ({@code submitCustomGeometry} on the debug-quads render type,
 * which needs no texture or light) so the domain reads from the OUTSIDE like an unfolded pocket of
 * night. Slow alpha bands drift across the shell so it churns rather than sitting flat, every quad
 * is emitted in both windings (visible from inside and out regardless of culling), and a new domain
 * unfolds from nothing over its first half second — the domain-expansion snap.
 */
public final class VoidDomainRenderer {
	private static final float RADIUS = (float) PowerWorld.DOMAIN_RADIUS;
	private static final int STACKS = 20;
	private static final int SLICES = 36;
	/** The shell's near-black violet, ARGB alpha applied per vertex. */
	private static final int BASE_RGB = 0x10001A;
	/** How long the unfold takes (seconds). */
	private static final float UNFOLD_SECONDS = 0.6F;

	private VoidDomainRenderer() {
	}

	public static void register() {
		LevelRenderEvents.COLLECT_SUBMITS.register(VoidDomainRenderer::render);
	}

	private static void render(LevelRenderContext ctx) {
		var domains = ClientVoidDomains.active();
		if (domains.isEmpty()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			return;
		}
		Vec3 cam = client.gameRenderer.mainCamera().position();
		long now = System.nanoTime();
		// Wrapped small so the float time stays precise (same trap as KeyframeAnimation timing).
		float time = (now % 1_000_000_000_000L) / 1.0E9F;
		PoseStack pose = ctx.poseStack();
		for (ClientVoidDomains.Domain domain : domains) {
			float age = (now - domain.firstSeenNanos()) / 1.0E9F;
			float grow = Math.min(1.0F, age / UNFOLD_SECONDS);
			grow = 1.0F - (1.0F - grow) * (1.0F - grow) * (1.0F - grow); // ease-out: snaps open, settles
			float radius = RADIUS * grow;
			pose.pushPose();
			pose.translate(domain.center().x - cam.x, domain.center().y - cam.y, domain.center().z - cam.z);
			ctx.submitNodeCollector().submitCustomGeometry(pose, RenderTypes.debugQuads(),
					(p, buffer) -> sphere(p, buffer, radius, time));
			pose.popPose();
		}
	}

	/** The full UV sphere, each quad emitted in both windings so no culling mode can hide it. */
	private static void sphere(PoseStack.Pose pose, VertexConsumer buffer, float radius, float time) {
		for (int stack = 0; stack < STACKS; stack++) {
			float phi0 = (float) Math.PI * stack / STACKS;
			float phi1 = (float) Math.PI * (stack + 1) / STACKS;
			for (int slice = 0; slice < SLICES; slice++) {
				float theta0 = (float) (Math.PI * 2) * slice / SLICES;
				float theta1 = (float) (Math.PI * 2) * (slice + 1) / SLICES;
				vertex(pose, buffer, radius, phi0, theta0, time);
				vertex(pose, buffer, radius, phi0, theta1, time);
				vertex(pose, buffer, radius, phi1, theta1, time);
				vertex(pose, buffer, radius, phi1, theta0, time);
				vertex(pose, buffer, radius, phi0, theta0, time);
				vertex(pose, buffer, radius, phi1, theta0, time);
				vertex(pose, buffer, radius, phi1, theta1, time);
				vertex(pose, buffer, radius, phi0, theta1, time);
			}
		}
	}

	private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float radius,
							   float phi, float theta, float time) {
		float sinPhi = Mth.sin(phi);
		float x = radius * sinPhi * Mth.cos(theta);
		float y = radius * Mth.cos(phi);
		float z = radius * sinPhi * Mth.sin(theta);
		// Slow diagonal bands of deeper dark drift around the shell so the void visibly churns.
		float band = Mth.sin(theta * 3.0F + phi * 4.0F - time * 1.2F);
		int alpha = Mth.clamp((int) (0x6E + 0x24 * band), 0x30, 0xA8);
		buffer.addVertex(pose, x, y, z).setColor((alpha << 24) | BASE_RGB);
	}
}
