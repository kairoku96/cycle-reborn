package kairoku.cycle.client.hud;

import kairoku.cycle.client.ClientFx;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * The Void Cloud blackout (HUD half): the things a blinded player is still allowed to see. Name tags
 * of every nearby player and named mob are re-projected from world space onto the black screen, and a
 * large ghost of the held item floats above the hotbar (the real first-person hand is swallowed by the
 * blackout quad). The hotbar, chat, and inventory screens live in later layers and stay visible on
 * their own.
 */
public final class BlackoutHud implements HudElement {
	private static final double TAG_RANGE = 48.0;

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft client = Minecraft.getInstance();
		if (!ClientFx.blackoutActive() || client.level == null || client.player == null) {
			return;
		}
		float partial = delta.getGameTimeDeltaPartialTick(false);
		drawNameTags(graphics, client, partial);
		drawHeldItem(graphics, client);
	}

	// ---- name tags ----

	private void drawNameTags(GuiGraphicsExtractor graphics, Minecraft client, float partial) {
		Camera camera = client.gameRenderer.mainCamera();
		Vec3 eye = camera.position();
		double yaw = Math.toRadians(camera.yRot());
		double pitch = Math.toRadians(camera.xRot());
		double cp = Math.cos(pitch);
		Vec3 forward = new Vec3(-Math.sin(yaw) * cp, -Math.sin(pitch), Math.cos(yaw) * cp).normalize();
		Vec3 right = forward.cross(new Vec3(0, 1, 0));
		right = right.lengthSqr() < 1.0e-4 ? new Vec3(1, 0, 0) : right.normalize();
		Vec3 up = right.cross(forward).normalize();

		// Vertical half-tangent from the FOV option; the horizontal one follows the aspect ratio.
		double tanV = Math.tan(Math.toRadians(client.options.fov().get()) / 2.0);
		double tanH = tanV * graphics.guiWidth() / (double) graphics.guiHeight();
		Font font = client.font;

		for (Entity entity : client.level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity living) || living == client.player || !living.isAlive()) {
				continue;
			}
			if (!(living instanceof Player) && !living.hasCustomName()) {
				continue;
			}
			if (living.isInvisible()) {
				continue; // the cloud's own invisible Void caster stays unbetrayed by their tag
			}
			if (living.distanceToSqr(eye.x, eye.y, eye.z) > TAG_RANGE * TAG_RANGE) {
				continue;
			}
			double ex = Mth.lerp(partial, living.xo, living.getX());
			double ey = Mth.lerp(partial, living.yo, living.getY());
			double ez = Mth.lerp(partial, living.zo, living.getZ());
			Vec3 world = new Vec3(ex, ey + living.getBbHeight() + 0.5, ez);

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

			Component name = living.getDisplayName();
			graphics.text(font, name, sx - font.width(name) / 2, sy - 4, 0xFFFFFFFF, true);
		}
	}

	// ---- held item ghost ----

	private void drawHeldItem(GuiGraphicsExtractor graphics, Minecraft client) {
		ItemStack held = client.player.getMainHandItem();
		if (held.isEmpty()) {
			return;
		}
		// A big 3x ghost of the hand, bottom-right of center — where the first-person arm would be.
		int x = graphics.guiWidth() / 2 + 60;
		int y = graphics.guiHeight() - 90;
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(3.0F);
		graphics.item(held, 0, 0);
		graphics.pose().popMatrix();
	}
}
