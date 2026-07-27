package kairoku.cycle.client.render;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import kairoku.cycle.CycleReborn;
import kairoku.cycle.client.model.DharmaWheel;
import kairoku.cycle.net.CycleNetworking.WheelPayload;
import kairoku.cycle.sound.ModSounds;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.level.LevelRenderEvents;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Mahoraga's Dharma Wheel, hanging over the head of every Adaptation bearer in view. It is pure
 * decoration — a hand-submitted model with no entity and therefore no hitbox, no collision, and no
 * effect on anything. The wheel manifests while its bearer is in combat or carrying any adaptation
 * state, spins one hard revolution as the wheel turns, and swells for Divergent Sila.
 *
 * <p>Deliberately <b>not</b> gated on invisibility: the wheel is the bearer's aura, not their body,
 * so it keeps spinning in plain view even while they themselves cannot be seen. It is likewise drawn
 * for every watcher (server-broadcast state), not just the owner.
 */
public final class DharmaWheelRenderer {
	private static final Identifier TEXTURE = CycleReborn.id("textures/entity/dharma_wheel.png");
	/** Model scale (the mesh is built at 16 units = 1 block, so the ring is ~1 block across). */
	private static final float SCALE = 1.0F;
	/** How far the wheel floats above the crown of the head. */
	private static final double HEIGHT_ABOVE_HEAD = 0.45;

	// Animation lengths in milliseconds, mirroring DharmaWheelAnimation.
	private static final long SPAWN_MS = 1500L;
	private static final long TURN45_MS = 250L;
	private static final long TURN90_MS = 333L;
	private static final long ULT_MS = 2000L;
	private static final long VANISH_MS = 1250L;
	private static final long SHOW_TURN_LEAVE45_MS = 750L;
	private static final long SHOW_TURN_LEAVE90_MS = 833L;
	/** Degrees a completed turn leaves the wheel rotated: melee 45°, ranged/magic 90° (both clockwise,
	 *  matching the animations' negative Y sweep). Committed as the turn ends so it never snaps back. */
	private static final double TURN45_OFFSET = -45.0;
	private static final double TURN90_OFFSET = -90.0;
	/**
	 * How long into a demanifested cameo the wheel actually begins to rotate (it flashes in first).
	 * The turn sound is fired at the turn's start, so it waits this long for the cameos and plays at
	 * once for the manifested turns — the same audible moment either way, which the animation timelines
	 * alone would not give (the cameo lead-in would otherwise start the sound early).
	 */
	private static final long CAMEO_TURN_START_MS = 208L;
	/**
	 * The final (fully-adapted) turn's audio creaks for 1.51 s before its impact, so the louder final
	 * sound plays at once and the wheel's rotation is held back to land on that 1.51 s mark — along with
	 * the celebratory particle burst. (The heal itself is server-side and immediate; only the flourish
	 * waits.)
	 */
	private static final long FINAL_ROTATION_MARK_MS = 1510L;
	/** The final sound is much louder than the per-turn one, so it plays quieter still. */
	private static final float FINAL_SOUND_VOLUME = 0.125F;
	/** The per-turn (non-final) sound's volume. */
	private static final float TURN_SOUND_VOLUME = 0.5F;
	/**
	 * The idle loop is 6 s; wall-clock time is wrapped at an exact multiple of it before reaching
	 * {@code apply}, which casts the millis to a float — a raw {@code currentTimeMillis} (~1.7e12)
	 * quantizes badly and freezes the loop (the same trap the warp dot hit).
	 */
	private static final long IDLE_WRAP_MS = 6_000_000L;

	/** Live wheels by entity id. */
	private static final Map<Integer, Wheel> WHEELS = new HashMap<>();
	private static DharmaWheel model;

	private DharmaWheelRenderer() {
	}

	/** One bearer's wheel: the phase it is playing, when that phase started, and the persistent yaw the
	 *  finished turns have left it at (so a 45°/90° turn resumes idle from its new resting orientation
	 *  instead of snapping back). */
	private static final class Wheel {
		private DharmaWheel.Phase phase;
		private long phaseStart;
		private double rotationOffsetDeg;
		/** Wall-clock ms at which the pending turn sound fires ({@code MAX_VALUE} = none), and which. */
		private long soundAtMs = Long.MAX_VALUE;
		private SoundEvent pendingSound = ModSounds.WHEEL_TURN;
		private float pendingSoundVolume = TURN_SOUND_VOLUME;
		/** A final turn creaks first: the rotation is held until this time, then this phase is entered. */
		private long turnStartAtMs = Long.MAX_VALUE;
		private DharmaWheel.Phase pendingTurn;
		/** The final turn's particle burst fires here ({@code MAX_VALUE} = none). */
		private long particleAtMs = Long.MAX_VALUE;

		private Wheel(DharmaWheel.Phase phase, long now) {
			this.phase = phase;
			this.phaseStart = now;
		}

		private void enter(DharmaWheel.Phase next, long now) {
			this.phase = next;
			this.phaseStart = now;
		}
	}

	public static void register() {
		LevelRenderEvents.COLLECT_SUBMITS.register(DharmaWheelRenderer::render);
	}

	/** Applies one server wheel state ({@link WheelPayload}) to the given bearer. */
	public static void accept(int entityId, int state) {
		long now = System.currentTimeMillis();
		Wheel wheel = WHEELS.get(entityId);
		switch (state) {
			case WheelPayload.MANIFEST -> {
				// Already up (or on its way up): let the current phase finish rather than restarting.
				if (wheel == null || wheel.phase == DharmaWheel.Phase.VANISH
						|| wheel.phase == DharmaWheel.Phase.DEMANIFESTED) {
					WHEELS.put(entityId, new Wheel(DharmaWheel.Phase.SPAWN, now));
				}
			}
			case WheelPayload.TURN45 -> startPulse(entityId, wheel,
					DharmaWheel.Phase.TURN45, DharmaWheel.Phase.SHOW_TURN_LEAVE45, now);
			case WheelPayload.TURN90 -> startPulse(entityId, wheel,
					DharmaWheel.Phase.TURN90, DharmaWheel.Phase.SHOW_TURN_LEAVE90, now);
			case WheelPayload.ULT -> startPulse(entityId, wheel,
					DharmaWheel.Phase.ULT, DharmaWheel.Phase.SHOW_TURN_LEAVE45, now);
			case WheelPayload.TURN45_FINAL -> startFinalTurn(entityId, wheel,
					DharmaWheel.Phase.TURN45, DharmaWheel.Phase.SHOW_TURN_LEAVE45, now);
			case WheelPayload.TURN90_FINAL -> startFinalTurn(entityId, wheel,
					DharmaWheel.Phase.TURN90, DharmaWheel.Phase.SHOW_TURN_LEAVE90, now);
			case WheelPayload.HIDDEN -> {
				if (wheel != null && wheel.phase != DharmaWheel.Phase.VANISH) {
					wheel.enter(DharmaWheel.Phase.VANISH, now);
				}
			}
			case WheelPayload.DEMANIFEST -> {
				// Put away by hand: drop straight to the resting state, no wind-down.
				if (wheel == null) {
					WHEELS.put(entityId, new Wheel(DharmaWheel.Phase.DEMANIFESTED, now));
				} else {
					commitTurn(wheel); // don't lose an in-progress turn's yaw when it's put away mid-turn
					wheel.enter(DharmaWheel.Phase.DEMANIFESTED, now);
				}
			}
			default -> {
			}
		}
	}

	/**
	 * Plays a one-shot flourish, choosing the {@code manifested} animation when the wheel is up and the
	 * {@code demanifested} cameo when it has been put away (the cameo shows, turns, and leaves without
	 * calling the wheel fully back). A pulse arriving mid-spawn is dropped (the entrance whirl is
	 * already the flourish and shouldn't be cut). Any turn already in progress has its rotation
	 * committed first, so replacing it never loses the yaw it had built.
	 */
	private static void startPulse(int entityId, Wheel wheel, DharmaWheel.Phase manifested,
								   DharmaWheel.Phase demanifested, long now) {
		if (wheel == null) {
			Wheel fresh = new Wheel(manifested, now);
			scheduleTurnSound(fresh, manifested, now);
			WHEELS.put(entityId, fresh);
			return;
		}
		commitTurn(wheel);
		DharmaWheel.Phase next;
		if (wheel.phase == DharmaWheel.Phase.DEMANIFESTED || isCameo(wheel.phase)) {
			next = demanifested;
		} else if (wheel.phase != DharmaWheel.Phase.SPAWN) {
			next = manifested;
		} else {
			return; // mid-spawn: the entrance whirl is the flourish and shouldn't be cut
		}
		wheel.enter(next, now);
		scheduleTurnSound(wheel, next, now);
	}

	private static boolean isCameo(DharmaWheel.Phase phase) {
		return phase == DharmaWheel.Phase.SHOW_TURN_LEAVE45
				|| phase == DharmaWheel.Phase.SHOW_TURN_LEAVE90;
	}

	/**
	 * Arms the turn sound to fire when the rotation actually begins: at once for a manifested turn,
	 * after the flash-in for a demanifested cameo, and never for any non-turn phase. The renderer plays
	 * it (positioned on the bearer) once wall-clock passes the armed time.
	 */
	private static void scheduleTurnSound(Wheel wheel, DharmaWheel.Phase phase, long now) {
		long at = switch (phase) {
			case TURN45, TURN90 -> now;
			case SHOW_TURN_LEAVE45, SHOW_TURN_LEAVE90 -> now + CAMEO_TURN_START_MS;
			default -> Long.MAX_VALUE;
		};
		if (at != Long.MAX_VALUE) {
			wheel.pendingSound = ModSounds.WHEEL_TURN;
			wheel.pendingSoundVolume = TURN_SOUND_VOLUME;
			wheel.soundAtMs = at;
		}
	}

	/**
	 * The final (fully-adapting) turn. The louder final sound plays at once (quarter volume) while the
	 * audio creaks, and the wheel's rotation is held back so it lands on the {@value #FINAL_ROTATION_MARK_MS}
	 * ms impact mark — with a particle burst there too. A manifested wheel plays the manifested turn, a
	 * put-away one the cameo (arriving so its rotation, not its flash-in, hits the mark).
	 */
	private static void startFinalTurn(int entityId, Wheel wheel, DharmaWheel.Phase manifestedTurn,
									   DharmaWheel.Phase cameoTurn, long now) {
		if (wheel == null) {
			wheel = new Wheel(DharmaWheel.Phase.SPAWN, now);
			WHEELS.put(entityId, wheel);
		}
		commitTurn(wheel); // fold in any turn already spinning before we hold the wheel for the final
		boolean away = wheel.phase == DharmaWheel.Phase.DEMANIFESTED || isCameo(wheel.phase);
		wheel.pendingTurn = away ? cameoTurn : manifestedTurn;
		// Enter the animation early enough that its rotation (not a cameo's flash-in) lands on the mark.
		long lead = away ? CAMEO_TURN_START_MS : 0L;
		wheel.turnStartAtMs = now + Math.max(0L, FINAL_ROTATION_MARK_MS - lead);
		wheel.particleAtMs = now + FINAL_ROTATION_MARK_MS;
		wheel.pendingSound = ModSounds.WHEEL_TURN_FINAL;
		wheel.pendingSoundVolume = FINAL_SOUND_VOLUME;
		wheel.soundAtMs = now; // the creak starts now; the impact is 1.51 s in
	}

	/**
	 * Bakes a finished (or interrupted) turn into the wheel's persistent yaw so the following idle
	 * resumes from the new orientation instead of snapping back. Called exactly once per turn — either
	 * when it completes ({@link #advance}) or when a fresh pulse replaces it ({@link #startPulse}) —
	 * and a no-op for every non-turn phase.
	 */
	private static void commitTurn(Wheel wheel) {
		double amount = switch (wheel.phase) {
			case TURN45, SHOW_TURN_LEAVE45 -> TURN45_OFFSET;
			case TURN90, SHOW_TURN_LEAVE90 -> TURN90_OFFSET;
			default -> 0.0;
		};
		if (amount != 0.0) {
			wheel.rotationOffsetDeg = (wheel.rotationOffsetDeg + amount) % 360.0;
		}
	}

	/** Drops every tracked wheel (level change / disconnect). */
	public static void clear() {
		WHEELS.clear();
	}

	/** The fully-adapted flourish: a ring of pale flecks around the wheel, on the final turn's impact. */
	private static void spawnFinalBurst(Minecraft client, LivingEntity bearer) {
		if (client.level == null) {
			return;
		}
		double x = bearer.getX();
		double y = bearer.getY() + bearer.getBbHeight() + HEIGHT_ABOVE_HEAD;
		double z = bearer.getZ();
		RandomSource random = bearer.getRandom();
		for (int i = 0; i < 24; i++) {
			client.level.addParticle(ParticleTypes.WAX_OFF,
					x + (random.nextDouble() - 0.5) * 0.9,
					y + (random.nextDouble() - 0.5) * 1.0,
					z + (random.nextDouble() - 0.5) * 0.9,
					(random.nextDouble() - 0.5) * 0.12,
					(random.nextDouble() - 0.5) * 0.12,
					(random.nextDouble() - 0.5) * 0.12);
		}
	}

	private static void render(LevelRenderContext ctx) {
		if (WHEELS.isEmpty()) {
			return;
		}
		Minecraft client = Minecraft.getInstance();
		if (client.level == null) {
			WHEELS.clear();
			return;
		}
		if (model == null) {
			model = new DharmaWheel(client.getEntityModels().bakeLayer(DharmaWheel.LAYER));
		}
		long now = System.currentTimeMillis();
		float partial = client.getDeltaTracker().getGameTimeDeltaPartialTick(false);
		Vec3 cam = client.gameRenderer.mainCamera().position();
		PoseStack pose = ctx.poseStack();
		SubmitNodeCollector collector = ctx.submitNodeCollector();

		Iterator<Map.Entry<Integer, Wheel>> it = WHEELS.entrySet().iterator();
		while (it.hasNext()) {
			Map.Entry<Integer, Wheel> entry = it.next();
			Entity entity = client.level.getEntity(entry.getKey());
			if (!(entity instanceof LivingEntity bearer) || !bearer.isAlive()) {
				it.remove(); // the bearer left, died, or fell out of tracking range
				continue;
			}
			Wheel wheel = entry.getValue();
			if (now >= wheel.soundAtMs) {
				// The turn's start: play the turn sound on the bearer (every viewer's client does this
				// from the same broadcast pulse, so everyone nearby hears it once). A final turn plays
				// its louder sound now and lands its rotation 1.51 s later.
				wheel.soundAtMs = Long.MAX_VALUE;
				client.level.playLocalSound(bearer.getX(), bearer.getY() + bearer.getBbHeight(),
						bearer.getZ(), wheel.pendingSound, SoundSource.PLAYERS,
						wheel.pendingSoundVolume, 1.0F, false);
			}
			if (now >= wheel.turnStartAtMs) {
				// A held final turn's rotation begins now (on the audio's impact mark).
				wheel.turnStartAtMs = Long.MAX_VALUE;
				commitTurn(wheel);
				wheel.enter(wheel.pendingTurn, now);
				wheel.pendingTurn = null;
			}
			if (now >= wheel.particleAtMs) {
				wheel.particleAtMs = Long.MAX_VALUE;
				spawnFinalBurst(client, bearer);
			}
			long elapsed = now - wheel.phaseStart;
			if (advance(wheel, elapsed, now)) {
				it.remove(); // the vanish finished
				continue;
			}
			if (wheel.phase == DharmaWheel.Phase.DEMANIFESTED) {
				continue; // resting at zero scale — kept tracked, but there is nothing to draw
			}
			// The idle loop runs off wrapped wall-clock so every wheel breathes independently of
			// when it spawned; the one-shots run off their own elapsed time. The pose itself is
			// applied by DharmaWheel.setupAnim at draw time — posing here would simply be reset.
			long animTime = wheel.phase == DharmaWheel.Phase.IDLE ? now % IDLE_WRAP_MS : now - wheel.phaseStart;
			DharmaWheel.State state = new DharmaWheel.State(wheel.phase, animTime);

			Vec3 at = bearer.getPosition(partial)
					.add(0.0, bearer.getBbHeight() + HEIGHT_ABOVE_HEAD, 0.0);
			pose.pushPose();
			pose.translate(at.x - cam.x, at.y - cam.y, at.z - cam.z);
			pose.scale(SCALE, -SCALE, SCALE); // entity models are built Y-down
			if (wheel.rotationOffsetDeg != 0.0) {
				// The persistent yaw the finished turns left it at — the live animation rotates on top.
				pose.mulPose(Axis.YP.rotationDegrees((float) wheel.rotationOffsetDeg));
			}
			// Lit by the world like any other model — no self-illumination, so the wheel goes dark
			// with its bearer instead of glowing in a night-time cave.
			int light = client.getEntityRenderDispatcher().getPackedLightCoords(bearer, partial);
			// The 7th arg is the OUTLINE colour, not a tint: -1 (opaque white) drew the glowing
			// potion-style outline around the wheel. 0 = no outline.
			collector.submitModel(model, state, pose, TEXTURE,
					light, OverlayTexture.NO_OVERLAY, 0, null);
			pose.popPose();
		}
	}

	/**
	 * Runs the phase clock. Finished one-shots fall back to the idle loop; a finished vanish reports
	 * true so the caller drops the wheel entirely.
	 */
	private static boolean advance(Wheel wheel, long elapsed, long now) {
		switch (wheel.phase) {
			case SPAWN -> {
				if (elapsed >= SPAWN_MS) {
					wheel.enter(DharmaWheel.Phase.IDLE, now);
				}
			}
			case TURN45 -> {
				if (elapsed >= TURN45_MS) {
					commitTurn(wheel); // bake the 45° in so idle resumes from it, no snap-back
					wheel.enter(DharmaWheel.Phase.IDLE, now);
				}
			}
			case TURN90 -> {
				if (elapsed >= TURN90_MS) {
					commitTurn(wheel); // bake the 90° in so idle resumes from it, no snap-back
					wheel.enter(DharmaWheel.Phase.IDLE, now);
				}
			}
			case ULT -> {
				if (elapsed >= ULT_MS) {
					wheel.enter(DharmaWheel.Phase.IDLE, now);
				}
			}
			case SHOW_TURN_LEAVE45 -> {
				// The cameo always falls back to resting, never to idle — the wheel is still away.
				if (elapsed >= SHOW_TURN_LEAVE45_MS) {
					commitTurn(wheel);
					wheel.enter(DharmaWheel.Phase.DEMANIFESTED, now);
				}
			}
			case SHOW_TURN_LEAVE90 -> {
				if (elapsed >= SHOW_TURN_LEAVE90_MS) {
					commitTurn(wheel);
					wheel.enter(DharmaWheel.Phase.DEMANIFESTED, now);
				}
			}
			case VANISH -> {
				return elapsed >= VANISH_MS;
			}
			case IDLE, DEMANIFESTED -> {
			}
		}
		return false;
	}
}
