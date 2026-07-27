package kairoku.cycle.client;

import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client cache of the live Void Domain spheres, keyed by the server's domain id and fed by
 * {@code VoidDomainPayload} (re-broadcast every second; ticks 0 closes). Each entry keeps the
 * wall-clock moment it was first seen so the sphere can play its unfolding "domain expansion"
 * grow-in. Read by {@link kairoku.cycle.client.render.VoidDomainRenderer}.
 */
public final class ClientVoidDomains {
	/** One live domain: its center, when it expires, and when this client first saw it. */
	public record Domain(Vec3 center, long expireNanos, long firstSeenNanos) {
	}

	private static final Map<Integer, Domain> DOMAINS = new ConcurrentHashMap<>();

	private ClientVoidDomains() {
	}

	public static void update(int id, double x, double y, double z, int ticks) {
		if (ticks <= 0) {
			DOMAINS.remove(id);
			return;
		}
		long now = System.nanoTime();
		Domain known = DOMAINS.get(id);
		DOMAINS.put(id, new Domain(new Vec3(x, y, z), now + ticks * 50_000_000L,
				known != null ? known.firstSeenNanos() : now));
	}

	/** Every domain still open (expired entries are pruned as a safety net behind the close payload). */
	public static List<Domain> active() {
		long now = System.nanoTime();
		DOMAINS.values().removeIf(domain -> now > domain.expireNanos());
		return new ArrayList<>(DOMAINS.values());
	}

	public static void clear() {
		DOMAINS.clear();
	}
}
