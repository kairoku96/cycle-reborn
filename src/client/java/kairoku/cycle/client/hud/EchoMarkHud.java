package kairoku.cycle.client.hud;

import kairoku.cycle.client.ClientEchoMarks;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.Map;

/**
 * The Echo Mark tags: every marked entity carries a floating UI badge above its head — one cyan
 * diamond per stack, flaring bright white-cyan at the full 3 (detonation ready). World positions are
 * re-projected onto the HUD by hand (the same camera-basis math as {@link BlackoutHud}), so the tag
 * needs no entity-renderer hook and stays crisp at any distance.
 */
public final class EchoMarkHud implements HudElement {
	private static final double TAG_RANGE = 48.0;
	private static final int COL_MARK = 0xFF4DE8FF;
	private static final int COL_FULL = 0xFFB8F6FF;

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft client = Minecraft.getInstance();
		if (client.level == null || client.player == null || ClientEchoMarks.all().isEmpty()) {
			return;
		}
		float partial = delta.getGameTimeDeltaPartialTick(false);

		Camera camera = client.gameRenderer.mainCamera();
		Vec3 eye = camera.position();
		double yaw = Math.toRadians(camera.yRot());
		double pitch = Math.toRadians(camera.xRot());
		double cp = Math.cos(pitch);
		Vec3 forward = new Vec3(-Math.sin(yaw) * cp, -Math.sin(pitch), Math.cos(yaw) * cp).normalize();
		Vec3 right = forward.cross(new Vec3(0, 1, 0));
		right = right.lengthSqr() < 1.0e-4 ? new Vec3(1, 0, 0) : right.normalize();
		Vec3 up = right.cross(forward).normalize();
		double tanV = Math.tan(Math.toRadians(client.options.fov().get()) / 2.0);
		double tanH = tanV * graphics.guiWidth() / (double) graphics.guiHeight();
		Font font = client.font;

		for (Map.Entry<Integer, Integer> entry : ClientEchoMarks.all().entrySet()) {
			if (!(client.level.getEntity(entry.getKey()) instanceof LivingEntity marked)
					|| !marked.isAlive() || marked == client.player) {
				continue;
			}
			if (marked.distanceToSqr(eye.x, eye.y, eye.z) > TAG_RANGE * TAG_RANGE) {
				continue;
			}
			double ex = Mth.lerp(partial, marked.xo, marked.getX());
			double ey = Mth.lerp(partial, marked.yo, marked.getY());
			double ez = Mth.lerp(partial, marked.zo, marked.getZ());
			// Above the name-tag line, so both stay readable.
			Vec3 world = new Vec3(ex, ey + marked.getBbHeight() + 0.85, ez);

			Vec3 v = world.subtract(eye);
			double depth = v.dot(forward);
			if (depth < 0.1) {
				continue; // behind the camera
			}
			double ndcX = v.dot(right) / depth / tanH;
			double ndcY = v.dot(up) / depth / tanV;
			if (Math.abs(ndcX) > 1.1 || Math.abs(ndcY) > 1.1) {
				continue;
			}
			int sx = (int) (graphics.guiWidth() * (1.0 + ndcX) / 2.0);
			int sy = (int) (graphics.guiHeight() * (1.0 - ndcY) / 2.0);

			int stacks = Math.min(3, entry.getValue());
			Component tag = Component.literal("◆".repeat(stacks));
			int color = stacks >= 3 ? COL_FULL : COL_MARK;
			graphics.text(font, tag, sx - font.width(tag) / 2, sy - 4, color, true);
		}
	}
}
