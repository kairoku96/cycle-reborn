package kairoku.cycle.client;

import java.util.HashMap;
import java.util.Map;

/** Client-side cache of Echo Mark counts by entity id (fed by {@code EchoMarkPayload}). */
public final class ClientEchoMarks {
	private static final Map<Integer, Integer> MARKS = new HashMap<>();

	private ClientEchoMarks() {
	}

	public static void put(int entityId, int stacks) {
		if (stacks <= 0) {
			MARKS.remove(entityId);
		} else {
			MARKS.put(entityId, stacks);
		}
	}

	public static Map<Integer, Integer> all() {
		return MARKS;
	}

	public static void clear() {
		MARKS.clear();
	}
}
