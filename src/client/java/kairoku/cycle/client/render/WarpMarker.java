package kairoku.cycle.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import kairoku.cycle.CycleReborn;
import kairoku.cycle.client.ClientPowerData;
import kairoku.cycle.client.model.WarpDotModel;
import kairoku.cycle.net.CycleNetworking;
import kairoku.cycle.net.CycleNetworking.SyncPowerPayload;
import kairoku.cycle.power.PowerType;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * The Rift Stalker's private warp marker: a small spinning textured dot-and-ring model, only its owner
 * can see, floating on the planted recall matrix — or hovering over the head of the currently tagged
 * creature — with a semitransparent magenta locator beam of the same colour climbing into the sky.
 * Rendered entirely on the owning client from the synced HUD state, so no other player ever sees it.
 * The beam is a through-terrain Gizmo (the point of a tracker); the model itself is depth-tested.
 */
public final class WarpMarker {
	/** Dark pink / magenta (MediumVioletRed) — the locator beam. */
	private static final int COLOR = 0xC71585;
	private static final GizmoStyle BEAM = GizmoStyle.fill(0x46000000 | COLOR);
	private static final double BEAM_HEIGHT = 256.0;
	private static final double BEAM_HALF_WIDTH = 0.16;

	private static final Identifier TEXTURE = CycleReborn.id("textures/entity/warp_dot.png");
	private static final int FULL_BRIGHT = 0xF000F0;
	/** Marker size (the model is built at 16 units = 1 block). Tune to taste. */
	private static final float SCALE = 1.3F;

	private static WarpDotModel model;

	private WarpMarker() {
	}

	public static void register() {
		LevelRenderEvents.BEFORE_GIZMOS.register(context -> beams());
		LevelRenderEvents.COLLECT_SUBMITS.register(WarpMarker::models);
	}

	/** The active warp-marker world positions (recall matrix and/or tagged creature), or null when none. */
	private static Vec3[] markers() {
		Minecraft client = Minecraft.getInstance();
		SyncPowerPayload state = ClientPowerData.get();
		if (client.level == null || client.player == null || state == null
				|| ClientPowerData.power() != PowerType.RIFT_STALKER) {
			return null;
		}
		Vec3 matrix = null;
		Vec3 tag = null;
		if (ClientPowerData.hasFlag(CycleNetworking.FLAG_WARP_SET)) {
			matrix = new Vec3(state.warpX(), state.warpY() + 0.35, state.warpZ());
		}
		if (state.tagEntityId() >= 0) {
			Entity tagged = client.level.getEntity(state.tagEntityId());
			if (tagged instanceof LivingEntity living && living.isAlive()) {
				float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
				tag = living.getPosition(partial).add(0.0, living.getBbHeight() + 0.6, 0.0);
			}
		}
		if (matrix == null && tag == null) {
			return null;
		}
		if (matrix == null) {
			return new Vec3[]{tag};
		}
		if (tag == null) {
			return new Vec3[]{matrix};
		}
		return new Vec3[]{matrix, tag};
	}

	/** The through-terrain locator beam, drawn as a Gizmo so the owner can find the marker anywhere. */
	private static void beams() {
		Vec3[] at = markers();
		if (at == null) {
			return;
		}
		for (Vec3 p : at) {
			Gizmos.cuboid(new AABB(p.x - BEAM_HALF_WIDTH, p.y, p.z - BEAM_HALF_WIDTH,
					p.x + BEAM_HALF_WIDTH, p.y + BEAM_HEIGHT, p.z + BEAM_HALF_WIDTH), BEAM);
		}
	}

	/** The spinning textured dot-and-ring model at each marker. */
	private static void models(LevelRenderContext ctx) {
		Vec3[] at = markers();
		if (at == null) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (model == null) {
			model = new WarpDotModel(client.getEntityModels().bakeLayer(WarpDotModel.LAYER));
		}
		Vec3 cam = client.gameRenderer.mainCamera().position();
		// Wrap the wall-clock time before it reaches the animation: apply(long,float) casts the ms to a
		// float before dividing, and a raw currentTimeMillis (~1.7e12) quantizes to ~130 s steps, freezing
		// the loop. 1_000_000 ms = 250 exact 4 s loops, so the spin stays smooth across the wrap.
		// The pose is applied by WarpDotModel.setupAnim at draw time, not here — see that method.
		WarpDotModel.State state = new WarpDotModel.State(System.currentTimeMillis() % 1_000_000L);
		PoseStack pose = ctx.poseStack();
		SubmitNodeCollector collector = ctx.submitNodeCollector();
		for (Vec3 p : at) {
			pose.pushPose();
			pose.translate(p.x - cam.x, p.y - cam.y, p.z - cam.z);
			pose.scale(SCALE, -SCALE, SCALE); // entity models are built Y-down
			collector.submitModel(model, state, pose, TEXTURE,
					FULL_BRIGHT, OverlayTexture.NO_OVERLAY, -1, null);
			pose.popPose();
		}
	}
}
