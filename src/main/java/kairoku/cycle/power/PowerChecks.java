package kairoku.cycle.power;

import kairoku.cycle.data.PowerSaves;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;

import java.util.function.Predicate;

/**
 * Side-agnostic power queries for the mixins that run in shared entity code (powder-snow footing).
 * The server answers from {@link PowerSaves}; the client initializer registers delegates backed by
 * its synced HUD state so local prediction agrees with the server.
 */
public final class PowerChecks {
	/** Client-side delegate: is this (client-world) player an Ice user? Registered by the client. */
	public static Predicate<Player> clientIce = player -> false;

	private PowerChecks() {
	}

	/** True for Ice players — they never sink into powder snow. */
	public static boolean isIce(Entity entity) {
		if (entity instanceof ServerPlayer player) {
			return PowerSaves.getData(player).getPower() == PowerType.ICE;
		}
		if (entity instanceof Player player && entity.level().isClientSide()) {
			return clientIce.test(player);
		}
		return false;
	}
}
