package kairoku.cycle.client;

import kairoku.cycle.net.CycleNetworking.WispPayload;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Client cache of every visible Void player's Wisp Form state, keyed by entity id, fed by the
 * server's {@code WispPayload}. A wisp's body is not rendered at all ({@code WispBodyHideMixin});
 * the Shift+R veil additionally hides their name tag ({@code VoidNameTagMixin}).
 */
public final class ClientWisps {
	private static final Map<Integer, Integer> STATES = new ConcurrentHashMap<>();

	private ClientWisps() {
	}

	public static void put(int entityId, int state) {
		if (state == 0) {
			STATES.remove(entityId);
		} else {
			STATES.put(entityId, state);
		}
	}

	/** True while this entity's body is smoke — the avatar model (and its gear) is not drawn. */
	public static boolean isWisp(int entityId) {
		return (state(entityId) & WispPayload.STATE_WISP) != 0;
	}

	/** True while the wisp has veiled its name tag (Shift+R). */
	public static boolean hidesName(int entityId) {
		return (state(entityId) & WispPayload.STATE_HIDE_NAME) != 0;
	}

	private static int state(int entityId) {
		Integer state = STATES.get(entityId);
		return state == null ? 0 : state;
	}

	public static void clear() {
		STATES.clear();
	}
}
