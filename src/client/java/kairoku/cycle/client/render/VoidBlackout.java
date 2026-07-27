package kairoku.cycle.client.render;

import kairoku.cycle.client.ClientFx;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.world.phys.Vec3;

/**
 * The Void Cloud blackout (world half): while the local player is swallowed by a Void Cloud, a black
 * quad pinned to the camera blots out the entire world — terrain, entities, sky, weather — in first
 * and third person alike. It is not a potion effect: only standing in strong light (level 13+, which
 * thins the server-sent peak opacity) can brighten it, and only the HUD/GUI
 * layers drawn afterwards (inventory, hotbar, and {@link kairoku.cycle.client.hud.BlackoutHud}'s
 * re-projected name tags + held item) remain visible. Fades back out over the last half second.
 */
public final class VoidBlackout {
	private VoidBlackout() {
	}

	public static void register() {
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> render());
	}

	private static void render() {
		if (!ClientFx.blackoutActive()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			return;
		}
		int ticks = ClientFx.blackoutTicks();
		// Snap to the peak, ease back out. The peak is 255 (pure black) unless the player stands in
		// strong light (13+) inside the domain — then the server sends a thinner overlay and the
		// world stays dimly visible.
		int peak = ClientFx.blackoutAlpha();
		int alpha = ticks >= 10 ? peak : Math.min(peak, ticks * 25);
		if (alpha <= 0) {
			return;
		}
		blackout(client.gameRenderer.mainCamera(), alpha << 24);
	}

	/**
	 * A black quad pinned just in front of the camera, always-on-top so it covers everything the level
	 * renders. Built from the camera (not the player) so it fills the view in every camera mode.
	 */
	private static void blackout(Camera camera, int color) {
		Vec3 eye = camera.position();
		double yaw = Math.toRadians(camera.yRot());
		double pitch = Math.toRadians(camera.xRot());
		double cp = Math.cos(pitch);
		Vec3 forward = new Vec3(-Math.sin(yaw) * cp, -Math.sin(pitch), Math.cos(yaw) * cp).normalize();
		Vec3 right = forward.cross(new Vec3(0, 1, 0));
		right = right.lengthSqr() < 1.0e-4 ? new Vec3(1, 0, 0) : right.normalize();
		Vec3 up = right.cross(forward).normalize();

		Vec3 center = eye.add(forward.scale(0.3));
		double s = 1.6;
		Vec3 a = center.add(right.scale(-s)).add(up.scale(-s));
		Vec3 b = center.add(right.scale(s)).add(up.scale(-s));
		Vec3 c = center.add(right.scale(s)).add(up.scale(s));
		Vec3 d = center.add(right.scale(-s)).add(up.scale(s));

		GizmoStyle fill = GizmoStyle.fill(color);
		Gizmos.rect(a, b, c, d, fill).setAlwaysOnTop();
		Gizmos.rect(d, c, b, a, fill).setAlwaysOnTop(); // both windings, regardless of face culling
	}
}
