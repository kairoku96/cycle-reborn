package kairoku.cycle;

import kairoku.cycle.data.PowerData;
import kairoku.cycle.data.PowerSaves;
import kairoku.cycle.net.CycleNetworking;
import kairoku.cycle.power.FreezeHelper;
import kairoku.cycle.power.PowerManager;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.server.level.ServerPlayer;

/**
 * Per-tick server upkeep: pending world effects (projectiles, lightning, clouds, portals, trails),
 * managed freeze timers, every online player's passive/weakness pass, and the change-driven HUD sync.
 */
public final class CycleServerTick {
	private CycleServerTick() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			kairoku.cycle.power.PowerWorld.tick(server);
			FreezeHelper.tick(server);
			kairoku.cycle.power.EchoMarkHelper.tick(server);

			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				PowerData data = PowerSaves.getData(player);
				PowerManager.ensurePower(player, data);
				PowerManager.tick(player, data);
				CycleNetworking.sync(player);
			}
		});
	}
}
