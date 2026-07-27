package kairoku.cycle.client;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Client cache of live technique shockwaves, fed by {@code ShockwavePayload}: each is an expanding
 * translucent sphere that grows from zero to its full radius, then fades. Fire-and-forget — the
 * server never updates or closes one; the client just plays it out on wall-clock time. Read by
 * {@link kairoku.cycle.client.render.ShockwaveRenderer}.
 */
public final class ClientShockwaves {
	/** One wave: where, how big it gets, its grow/fade timing, and its base ARGB. */
	public record Wave(Vec3 center, float maxRadius, long growNanos, long fadeNanos, int color,
					   long startNanos) {
	}

	private static final List<Wave> WAVES = new ArrayList<>();

	private ClientShockwaves() {
	}

	public static synchronized void add(double x, double y, double z, float maxRadius,
									   int growTicks, int fadeTicks, int color) {
		WAVES.add(new Wave(new Vec3(x, y, z), maxRadius, growTicks * 50_000_000L,
				fadeTicks * 50_000_000L, color, System.nanoTime()));
	}

	/** Every wave still playing (finished ones are pruned in place). */
	public static synchronized List<Wave> active() {
		long now = System.nanoTime();
		Iterator<Wave> it = WAVES.iterator();
		List<Wave> alive = new ArrayList<>();
		while (it.hasNext()) {
			Wave wave = it.next();
			if (now - wave.startNanos() > wave.growNanos() + wave.fadeNanos()) {
				it.remove();
			} else {
				alive.add(wave);
			}
		}
		return alive;
	}

	public static synchronized void clear() {
		WAVES.clear();
	}
}
