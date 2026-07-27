package kairoku.cycle.client;

import kairoku.cycle.net.CycleNetworking.SyncPowerPayload;
import kairoku.cycle.power.PowerType;

/** Client-side cache of the last synced HUD state. */
public final class ClientPowerData {
	private static SyncPowerPayload state;

	private ClientPowerData() {
	}

	public static void update(SyncPowerPayload payload) {
		state = payload;
	}

	public static void clear() {
		state = null;
	}

	public static SyncPowerPayload get() {
		return state;
	}

	public static PowerType power() {
		return state == null ? null : PowerType.byKey(state.power());
	}

	public static boolean hasFlag(int flag) {
		return state != null && (state.flags() & flag) != 0;
	}
}
