package kairoku.cycle.client;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;

/**
 * Client-side transient effect state: the Void Cloud screen blackout countdown for the local player,
 * and the per-entity ultra-instinct dodge leans currently playing. Fed by {@link
 * kairoku.cycle.client.net.ClientNet}, read by the blackout renderer/HUD and the dodge render mixin.
 */
public final class ClientFx {
	/**
	 * One ultra-instinct maneuver: wall-clock start, the maneuver kind (a
	 * {@link kairoku.cycle.net.CycleNetworking.DodgeFxPayload} ROLL/BACKFLIP/FLIP_BEHIND constant), and
	 * the normalized horizontal travel direction the body tumbles toward.
	 */
	public record Dodge(long startNanos, int maneuver, float dirX, float dirZ) {
		/** 0..1 progress through the maneuver, or >1 once finished. */
		public float progress() {
			return (System.nanoTime() - startNanos) / (float) DODGE_NANOS;
		}
	}

	public static final float DODGE_SECONDS = 0.5F;
	private static final long DODGE_NANOS = (long) (DODGE_SECONDS * 1.0E9);

	private static final Map<Integer, Dodge> DODGES = new HashMap<>();
	private static int blackoutTicks = 0;
	private static int blackoutAlpha = 255;

	private ClientFx() {
	}

	public static void register() {
		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			if (client.level == null) {
				DODGES.clear();
				ClientPowerTags.clear();
				ClientEchoMarks.clear();
				ClientWisps.clear();
				ClientVoidDomains.clear();
				kairoku.cycle.client.render.DharmaWheelRenderer.clear();
				blackoutTicks = 0;
				blackoutAlpha = 255;
				return;
			}
			if (blackoutTicks > 0) {
				blackoutTicks--;
			}
			Iterator<Dodge> it = DODGES.values().iterator();
			while (it.hasNext()) {
				if (it.next().progress() > 1.0F) {
					it.remove();
				}
			}
		});
	}

	public static void startDodge(int entityId, int maneuver, float dirX, float dirZ) {
		DODGES.put(entityId, new Dodge(System.nanoTime(), maneuver, dirX, dirZ));
	}

	/** The dodge maneuver playing on this entity, or null. */
	public static Dodge dodge(int entityId) {
		return DODGES.get(entityId);
	}

	public static void setBlackout(int ticks, int alpha) {
		blackoutTicks = Math.max(blackoutTicks, ticks);
		blackoutAlpha = Math.max(0, Math.min(255, alpha));
	}

	public static int blackoutTicks() {
		return blackoutTicks;
	}

	/** The overlay's peak opacity: 255 = pure black; strong light (level 13+) thins it below that. */
	public static int blackoutAlpha() {
		return blackoutAlpha;
	}

	public static boolean blackoutActive() {
		return blackoutTicks > 0;
	}
}
