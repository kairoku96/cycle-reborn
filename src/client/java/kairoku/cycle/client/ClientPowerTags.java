package kairoku.cycle.client;

import kairoku.cycle.power.PowerType;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client cache of every visible player's current power, keyed by entity id, fed by the server's
 * {@code PowerTagPayload}. Read by {@link kairoku.cycle.client.mixin.PowerNameTagMixin} to append the
 * archetype to each player's name tag.
 */
public final class ClientPowerTags {
	private static final Map<Integer, PowerType> POWERS = new ConcurrentHashMap<>();

	private ClientPowerTags() {
	}

	public static void put(int entityId, String powerKey) {
		PowerType power = PowerType.byKey(powerKey);
		if (power == null) {
			POWERS.remove(entityId);
		} else {
			POWERS.put(entityId, power);
		}
	}

	public static PowerType get(int entityId) {
		return POWERS.get(entityId);
	}

	public static void clear() {
		POWERS.clear();
	}
}
