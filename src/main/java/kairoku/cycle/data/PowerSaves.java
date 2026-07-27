package kairoku.cycle.data;

import com.mojang.serialization.Codec;
import kairoku.cycle.CycleReborn;
import net.minecraft.core.UUIDUtil;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.datafix.DataFixTypes;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * World-level persistent store mapping each player's UUID to their {@link PowerData}. Stored once on
 * the overworld's data storage so lives and powers are shared across dimensions and survive relogs.
 */
public final class PowerSaves extends SavedData {
	private final Map<UUID, PowerData> players = new HashMap<>();

	public PowerSaves() {
	}

	public static final Codec<PowerSaves> CODEC = Codec
			.unboundedMap(UUIDUtil.STRING_CODEC, PowerData.CODEC)
			.xmap(PowerSaves::fromMap, saves -> saves.players);

	public static final SavedDataType<PowerSaves> TYPE = new SavedDataType<>(
			CycleReborn.id("player_data"),
			PowerSaves::new,
			CODEC,
			DataFixTypes.LEVEL
	);

	private static PowerSaves fromMap(Map<UUID, PowerData> map) {
		PowerSaves saves = new PowerSaves();
		saves.players.putAll(map);
		return saves;
	}

	public PowerData getOrCreate(UUID uuid) {
		return players.computeIfAbsent(uuid, u -> new PowerData());
	}

	/** @return the global store, creating it if absent. */
	public static PowerSaves get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(TYPE);
	}

	/** Convenience: the data for the given player. */
	public static PowerData getData(ServerPlayer player) {
		return get(player.level().getServer()).getOrCreate(player.getUUID());
	}

	/** Marks the store dirty so the player's data is written to disk. */
	public static void markDirty(ServerPlayer player) {
		get(player.level().getServer()).setDirty();
	}
}
