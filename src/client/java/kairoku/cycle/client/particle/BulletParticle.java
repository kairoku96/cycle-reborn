package kairoku.cycle.client.particle;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.SingleQuadParticle;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import org.joml.Quaternionf;

/**
 * One bead of an Adjudication tracer: the shot itself is instant hitscan, so the visible round is a
 * line of these stationary bullet sprites laid down the whole ray at once (see {@code PowerManager}),
 * flashing for a few ticks. The passed direction is used only to orient the sprite, not to move it.
 *
 * <p>Unlike a normal billboard particle, the quad holds a fixed world orientation so the bullet
 * <em>points forward</em> along the shot: the sprite's up-axis (the bullet's tip) is aligned with the
 * flight direction, and the flat textured face looks out to the left and right — never toward the
 * camera.
 */
public class BulletParticle extends SingleQuadParticle {
	private final Quaternionf orientation;
	private final FacingCameraMode facing;

	public BulletParticle(ClientLevel level, double x, double y, double z,
						  double dirX, double dirY, double dirZ, TextureAtlasSprite sprite) {
		super(level, x, y, z, sprite);
		this.xd = 0.0;
		this.yd = 0.0;
		this.zd = 0.0; // hitscan: the bead is pinned in place, the line is drawn all at once
		this.lifetime = 3;
		this.gravity = 0.0F;
		this.friction = 1.0F;
		this.hasPhysics = false;
		this.quadSize = 0.14F;

		this.orientation = orientationFor(dirX, dirZ);
		this.facing = (q, camera, partialTick) -> q.set(this.orientation);
	}

	/**
	 * A fixed quaternion that maps the local quad's axes to world space so that:
	 * local +Y (the sprite's up / the bullet's tip) → the horizontal travel direction,
	 * local +Z (the flat face normal)               → the left/right side,
	 * local +X (the sprite's right)                  → world up.
	 */
	private static Quaternionf orientationFor(double vx, double vz) {
		double h = Math.sqrt(vx * vx + vz * vz);
		double fx = h < 1.0e-4 ? 0.0 : vx / h;
		double fz = h < 1.0e-4 ? 1.0 : vz / h;
		float yaw = (float) Math.atan2(fx, fz);
		// q0 cyclically maps X->Y, Y->Z, Z->X (120 deg about the (1,1,1) diagonal); the yaw then
		// swings the resulting forward/side pair to match the shot's heading (up stays up).
		Quaternionf q0 = new Quaternionf().rotationAxis((float) Math.toRadians(120.0),
				0.57735f, 0.57735f, 0.57735f);
		return new Quaternionf().rotationY(yaw).mul(q0);
	}

	@Override
	public FacingCameraMode getFacingCameraMode() {
		return facing;
	}

	@Override
	protected int getLightCoords(float partialTick) {
		return 0xF000F0; // full-bright: a glinting round reads in dark corridors
	}

	@Override
	protected Layer getLayer() {
		return Layer.OPAQUE;
	}
}
