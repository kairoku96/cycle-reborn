package kairoku.cycle.net;

import kairoku.cycle.CycleReborn;
import kairoku.cycle.data.PowerData;
import kairoku.cycle.data.PowerSaves;
import kairoku.cycle.event.LifeCycle;
import kairoku.cycle.power.PowerManager;
import kairoku.cycle.power.PowerType;
import net.fabricmc.fabric.api.networking.v1.EntityTrackingEvents;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Payload definitions, server receivers, and the change-driven HUD state sync. */
public final class CycleNetworking {
	// HUD state flags.
	public static final int FLAG_GUN_OUT = 1;
	public static final int FLAG_RELOADING = 2;
	public static final int FLAG_VULNERABLE = 4;
	public static final int FLAG_TRANSCENDENT = 8;
	public static final int FLAG_WARP_SET = 32;
	public static final int FLAG_EXHAUSTED = 64;
	public static final int FLAG_RUPTURED = 512;

	private CycleNetworking() {
	}

	// ---- S2C: full HUD state for the owning client ----
	// warpX/Y/Z carry the Rift Stalker's planted recall matrix (valid while FLAG_WARP_SET), and
	// tagEntityId the live tag target's entity id (-1 when none) — both feed the owner-only
	// warp-dot/beam world marker (client render.WarpMarker).
	public record SyncPowerPayload(String power, int lives, int rerolls, int synthesized, int cooldown,
								   int cooldownMax, float meter, int stacks, int ammo, int flags,
								   String overlay, double warpX, double warpY, double warpZ,
								   int tagEntityId) implements CustomPacketPayload {
		public static final Type<SyncPowerPayload> TYPE = new Type<>(CycleReborn.id("sync_power"));
		public static final StreamCodec<RegistryFriendlyByteBuf, SyncPowerPayload> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeUtf(p.power);
					buf.writeVarInt(p.lives);
					buf.writeVarInt(p.rerolls);
					buf.writeVarInt(p.synthesized);
					buf.writeVarInt(p.cooldown);
					buf.writeVarInt(p.cooldownMax);
					buf.writeFloat(p.meter);
					buf.writeVarInt(p.stacks);
					buf.writeVarInt(p.ammo);
					buf.writeVarInt(p.flags);
					buf.writeUtf(p.overlay);
					buf.writeDouble(p.warpX);
					buf.writeDouble(p.warpY);
					buf.writeDouble(p.warpZ);
					buf.writeVarInt(p.tagEntityId);
				},
				buf -> new SyncPowerPayload(buf.readUtf(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(),
						buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readVarInt(), buf.readVarInt(),
						buf.readVarInt(), buf.readUtf(), buf.readDouble(), buf.readDouble(), buf.readDouble(),
						buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	// ---- S2C: a player autododged — every watching client plays the ultra-instinct tumble ----
	/** {@code maneuver} is one of {@link #ROLL}/{@link #BACKFLIP}/{@link #FLIP_BEHIND}; (dirX, dirZ) is
	 * the normalized horizontal travel direction of the maneuver, which the body tumbles toward. */
	public record DodgeFxPayload(int entityId, int maneuver, float dirX, float dirZ) implements CustomPacketPayload {
		public static final int ROLL = 0;
		public static final int BACKFLIP = 1;
		public static final int FLIP_BEHIND = 2;

		public static final Type<DodgeFxPayload> TYPE = new Type<>(CycleReborn.id("dodge_fx"));
		public static final StreamCodec<RegistryFriendlyByteBuf, DodgeFxPayload> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeVarInt(p.entityId);
					buf.writeByte(p.maneuver);
					buf.writeFloat(p.dirX);
					buf.writeFloat(p.dirZ);
				},
				buf -> new DodgeFxPayload(buf.readVarInt(), buf.readByte(), buf.readFloat(), buf.readFloat()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	// ---- S2C: another player's current power, for their name tag (entity id -> power key, "" = none) ----
	public record PowerTagPayload(int entityId, String power) implements CustomPacketPayload {
		public static final Type<PowerTagPayload> TYPE = new Type<>(CycleReborn.id("power_tag"));
		public static final StreamCodec<RegistryFriendlyByteBuf, PowerTagPayload> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeVarInt(p.entityId);
					buf.writeUtf(p.power);
				},
				buf -> new PowerTagPayload(buf.readVarInt(), buf.readUtf()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	// ---- S2C: Void Cloud blackout — the receiving client's screen darkens for {@code ticks}; ----
	// ---- {@code alpha} is the overlay's peak opacity (255 = pure black, less when strong light thins it) ----
	public record BlackoutPayload(int ticks, int alpha) implements CustomPacketPayload {
		public static final Type<BlackoutPayload> TYPE = new Type<>(CycleReborn.id("blackout"));
		public static final StreamCodec<RegistryFriendlyByteBuf, BlackoutPayload> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeVarInt(p.ticks);
					buf.writeVarInt(p.alpha);
				},
				buf -> new BlackoutPayload(buf.readVarInt(), buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	// ---- S2C: opens the Undying Skull revive menu (each entry is "uuid|name|lives") ----
	public record ReviveMenuPayload(List<String> entries) implements CustomPacketPayload {
		public static final Type<ReviveMenuPayload> TYPE = new Type<>(CycleReborn.id("revive_menu"));
		public static final StreamCodec<RegistryFriendlyByteBuf, ReviveMenuPayload> CODEC = StreamCodec.of(
				(buf, p) -> buf.writeCollection(p.entries, FriendlyByteBuf::writeUtf),
				buf -> new ReviveMenuPayload(buf.readCollection(ArrayList::new, FriendlyByteBuf::readUtf)));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	// ---- C2S: spend a held Undying Skull to restore a life to the chosen player (by UUID string) ----
	public record ReviveActionPayload(String targetUuid) implements CustomPacketPayload {
		public static final Type<ReviveActionPayload> TYPE = new Type<>(CycleReborn.id("revive_action"));
		public static final StreamCodec<RegistryFriendlyByteBuf, ReviveActionPayload> CODEC = StreamCodec.of(
				(buf, p) -> buf.writeUtf(p.targetUuid),
				buf -> new ReviveActionPayload(buf.readUtf()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	// ---- S2C: a Void player's Wisp Form changed — clients hide/show their body and name tag ----
	/** {@code state} bits: {@link #STATE_WISP} = body is smoke (don't render the avatar),
	 *  {@link #STATE_HIDE_NAME} = the wisp's Shift+R name-tag veil is on. 0 clears. */
	public record WispPayload(int entityId, int state) implements CustomPacketPayload {
		public static final int STATE_WISP = 1;
		public static final int STATE_HIDE_NAME = 2;

		public static final Type<WispPayload> TYPE = new Type<>(CycleReborn.id("wisp"));
		public static final StreamCodec<RegistryFriendlyByteBuf, WispPayload> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeVarInt(p.entityId);
					buf.writeVarInt(p.state);
				},
				buf -> new WispPayload(buf.readVarInt(), buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	// ---- S2C: a Void Domain sphere appeared/updated (ticks left) or closed (ticks == 0) ----
	public record VoidDomainPayload(int id, double x, double y, double z, int ticks)
			implements CustomPacketPayload {
		public static final Type<VoidDomainPayload> TYPE = new Type<>(CycleReborn.id("void_domain"));
		public static final StreamCodec<RegistryFriendlyByteBuf, VoidDomainPayload> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeVarInt(p.id);
					buf.writeDouble(p.x);
					buf.writeDouble(p.y);
					buf.writeDouble(p.z);
					buf.writeVarInt(p.ticks);
				},
				buf -> new VoidDomainPayload(buf.readVarInt(), buf.readDouble(), buf.readDouble(),
						buf.readDouble(), buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	// ---- S2C: a technique shockwave — clients render an expanding translucent sphere ----
	/** {@code color} is the shell's base ARGB (alpha = peak opacity); the sphere grows from zero to
	 *  {@code maxRadius} over {@code growTicks}, then fades out over {@code fadeTicks}. */
	public record ShockwavePayload(double x, double y, double z, float maxRadius, int growTicks,
								   int fadeTicks, int color) implements CustomPacketPayload {
		public static final Type<ShockwavePayload> TYPE = new Type<>(CycleReborn.id("shockwave"));
		public static final StreamCodec<RegistryFriendlyByteBuf, ShockwavePayload> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeDouble(p.x);
					buf.writeDouble(p.y);
					buf.writeDouble(p.z);
					buf.writeFloat(p.maxRadius);
					buf.writeVarInt(p.growTicks);
					buf.writeVarInt(p.fadeTicks);
					buf.writeInt(p.color);
				},
				buf -> new ShockwavePayload(buf.readDouble(), buf.readDouble(), buf.readDouble(),
						buf.readFloat(), buf.readVarInt(), buf.readVarInt(), buf.readInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	// ---- S2C: an entity's Echo Mark count changed — clients draw the floating mark tag above it ----
	public record EchoMarkPayload(int entityId, int stacks) implements CustomPacketPayload {
		public static final Type<EchoMarkPayload> TYPE = new Type<>(CycleReborn.id("echo_mark"));
		public static final StreamCodec<RegistryFriendlyByteBuf, EchoMarkPayload> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeVarInt(p.entityId);
					buf.writeVarInt(p.stacks);
				},
				buf -> new EchoMarkPayload(buf.readVarInt(), buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	// ---- C2S: a Prowler input — the passive double jump (FX mirror), or a right-click kinetic spear ----
	public record ProwlerActionPayload(int kind) implements CustomPacketPayload {
		public static final int DOUBLE_JUMP = 0;
		public static final int SPEAR = 1;

		public static final Type<ProwlerActionPayload> TYPE = new Type<>(CycleReborn.id("prowler_action"));
		public static final StreamCodec<RegistryFriendlyByteBuf, ProwlerActionPayload> CODEC = StreamCodec.of(
				(buf, p) -> buf.writeVarInt(p.kind),
				buf -> new ProwlerActionPayload(buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	// ---- C2S: fire the activated ability (shift picks the alternate mode where one exists) ----
	public record ActivatePayload(boolean shift) implements CustomPacketPayload {
		public static final Type<ActivatePayload> TYPE = new Type<>(CycleReborn.id("activate"));
		public static final StreamCodec<RegistryFriendlyByteBuf, ActivatePayload> CODEC = StreamCodec.of(
				(buf, p) -> buf.writeBoolean(p.shift),
				buf -> new ActivatePayload(buf.readBoolean()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	// ---- C2S: Adjudication trigger state (attack key held while the weapon is out) ----
	public record FiringPayload(boolean firing) implements CustomPacketPayload {
		public static final Type<FiringPayload> TYPE = new Type<>(CycleReborn.id("firing"));
		public static final StreamCodec<RegistryFriendlyByteBuf, FiringPayload> CODEC = StreamCodec.of(
				(buf, p) -> buf.writeBoolean(p.firing),
				buf -> new FiringPayload(buf.readBoolean()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	// ---- C2S: spend one banked reroll on a fresh random power ----
	public record RerollPayload(int marker) implements CustomPacketPayload {
		public static final Type<RerollPayload> TYPE = new Type<>(CycleReborn.id("reroll"));
		public static final StreamCodec<RegistryFriendlyByteBuf, RerollPayload> CODEC = StreamCodec.of(
				(buf, p) -> buf.writeVarInt(p.marker),
				buf -> new RerollPayload(buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	// ---- S2C: an Adaptation bearer's Dharma Wheel changed state (everyone tracking them sees it) ----
	/** {@code state} is one of the constants below; the wheel is pure decoration with no hitbox. */
	public record WheelPayload(int entityId, int state) implements CustomPacketPayload {
		/** The wheel winds down and disappears. */
		public static final int HIDDEN = 0;
		/** The wheel whirls into being (or, if already up, simply stays up). */
		public static final int MANIFEST = 1;
		/** A 45° turn: a melee counter landing. */
		public static final int TURN45 = 2;
		/** The Sword of Extermination: the wheel swells and spins hard. */
		public static final int ULT = 3;
		/** Deliberately put away (shift + ability): held at zero scale until called back. */
		public static final int DEMANIFEST = 4;
		/** A 90° turn: a ranged or magic counter landing. */
		public static final int TURN90 = 5;
		/** A 45° turn that fully adapts melee: the louder final sound plays, the turn is delayed to it. */
		public static final int TURN45_FINAL = 6;
		/** A 90° turn that fully adapts ranged/magic: same delayed-final treatment. */
		public static final int TURN90_FINAL = 7;

		public static final Type<WheelPayload> TYPE = new Type<>(CycleReborn.id("dharma_wheel"));
		public static final StreamCodec<RegistryFriendlyByteBuf, WheelPayload> CODEC = StreamCodec.of(
				(buf, p) -> {
					buf.writeVarInt(p.entityId);
					buf.writeVarInt(p.state);
				},
				buf -> new WheelPayload(buf.readVarInt(), buf.readVarInt()));

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public static void registerPayloads() {
		PayloadTypeRegistry.clientboundPlay().register(SyncPowerPayload.TYPE, SyncPowerPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(DodgeFxPayload.TYPE, DodgeFxPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(BlackoutPayload.TYPE, BlackoutPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(PowerTagPayload.TYPE, PowerTagPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ReviveMenuPayload.TYPE, ReviveMenuPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(EchoMarkPayload.TYPE, EchoMarkPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(WispPayload.TYPE, WispPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(VoidDomainPayload.TYPE, VoidDomainPayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(ShockwavePayload.TYPE, ShockwavePayload.CODEC);
		PayloadTypeRegistry.clientboundPlay().register(WheelPayload.TYPE, WheelPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ActivatePayload.TYPE, ActivatePayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ProwlerActionPayload.TYPE, ProwlerActionPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(ReviveActionPayload.TYPE, ReviveActionPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(FiringPayload.TYPE, FiringPayload.CODEC);
		PayloadTypeRegistry.serverboundPlay().register(RerollPayload.TYPE, RerollPayload.CODEC);
	}

	public static void registerServer() {
		ServerPlayNetworking.registerGlobalReceiver(ActivatePayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() ->
					PowerManager.activate(player, PowerSaves.getData(player), payload.shift()));
		});

		ServerPlayNetworking.registerGlobalReceiver(FiringPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> {
				PowerData data = PowerSaves.getData(player);
				data.firing = payload.firing() && data.gunOut && data.getPower() == PowerType.FULL_AUTO;
			});
		});

		ServerPlayNetworking.registerGlobalReceiver(ProwlerActionPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> {
				PowerData data = PowerSaves.getData(player);
				switch (payload.kind()) {
					case ProwlerActionPayload.DOUBLE_JUMP -> PowerManager.prowlerDoubleJump(player, data);
					case ProwlerActionPayload.SPEAR -> PowerManager.prowlerSpear(player, data);
					default -> {
					}
				}
			});
		});

		ServerPlayNetworking.registerGlobalReceiver(RerollPayload.TYPE, (payload, context) -> {
			ServerPlayer player = context.player();
			context.server().execute(() -> LifeCycle.useReroll(player));
		});

		ServerPlayNetworking.registerGlobalReceiver(ReviveActionPayload.TYPE, (payload, context) -> {
			ServerPlayer donor = context.player();
			context.server().execute(() -> LifeCycle.reviveByUuid(donor, payload.targetUuid()));
		});

		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
				server.execute(() -> {
					ServerPlayer player = handler.player;
					PowerData data = PowerSaves.getData(player);
					PowerManager.ensurePower(player, data);
					sync(player);
					broadcastPowerTag(player); // tell watchers (and self) which power to show on the tag
				}));

		// When a client begins tracking a player, hand it that player's power for the name tag —
		// and their current Wisp Form state, so a wisp doesn't pop into view for late watchers.
		EntityTrackingEvents.START_TRACKING.register((tracked, viewer) -> {
			if (tracked instanceof ServerPlayer trackedPlayer) {
				ServerPlayNetworking.send(viewer, powerTagOf(trackedPlayer));
				int wispState = wispStateOf(trackedPlayer);
				if (wispState != 0) {
					ServerPlayNetworking.send(viewer, new WispPayload(trackedPlayer.getId(), wispState));
				}
				// ...and any resting Dharma Wheel state, so it doesn't stay wrong for late watchers.
				int wheel = wheelState(trackedPlayer);
				if (wheel != WheelPayload.HIDDEN) {
					ServerPlayNetworking.send(viewer, new WheelPayload(trackedPlayer.getId(), wheel));
				}
			}
		});

		ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
			LAST_SYNC.remove(handler.player.getUUID());
			WHEEL_STATE.remove(handler.player.getUUID());
		});
	}

	private static PowerTagPayload powerTagOf(ServerPlayer player) {
		PowerType power = PowerSaves.getData(player).getPower();
		return new PowerTagPayload(player.getId(), power == null ? "" : power.key());
	}

	/** The player's current Wisp Form bits (0 when fully material or not a Void user). */
	public static int wispStateOf(ServerPlayer player) {
		PowerData data = PowerSaves.getData(player);
		if (data.getPower() != PowerType.VOID || !data.wisp) {
			return 0;
		}
		return WispPayload.STATE_WISP | (data.wispHideName ? WispPayload.STATE_HIDE_NAME : 0);
	}

	/** Tells everyone who can see {@code player} (and the player) their new Wisp Form state. */
	public static void broadcastWisp(ServerPlayer player) {
		WispPayload payload = new WispPayload(player.getId(), wispStateOf(player));
		for (ServerPlayer viewer : PlayerLookup.tracking(player)) {
			ServerPlayNetworking.send(viewer, payload);
		}
		ServerPlayNetworking.send(player, payload);
	}

	/** Sends a player's current power to everyone tracking them (and themselves) for the name-tag line. */
	public static void broadcastPowerTag(ServerPlayer player) {
		PowerTagPayload payload = powerTagOf(player);
		for (ServerPlayer viewer : PlayerLookup.tracking(player)) {
			ServerPlayNetworking.send(viewer, payload);
		}
		ServerPlayNetworking.send(player, payload);
	}

	/**
	 * Each player's resting Dharma Wheel state (HIDDEN / MANIFEST / DEMANIFEST), so the transitions
	 * are only sent on an actual change — the wheel is evaluated every tick, and re-sending MANIFEST
	 * would restart the spawn whirl forever. One-shot TURN/ULT pulses are not resting states and are
	 * never stored here.
	 */
	private static final java.util.Map<UUID, Integer> WHEEL_STATE = new java.util.HashMap<>();

	/** {@code player}'s resting wheel state as clients currently believe it. */
	public static int wheelState(ServerPlayer player) {
		return WHEEL_STATE.getOrDefault(player.getUUID(), WheelPayload.HIDDEN);
	}

	/** Moves a player's wheel to a resting state (HIDDEN / MANIFEST / DEMANIFEST) on change only. */
	public static void setWheelState(ServerPlayer player, int state) {
		if (wheelState(player) == state) {
			return;
		}
		WHEEL_STATE.put(player.getUUID(), state);
		broadcastWheel(player, state);
	}

	/** Convenience for the combat-driven raise/lower (never touches a deliberately put-away wheel). */
	public static void setWheel(ServerPlayer player, boolean manifest) {
		setWheelState(player, manifest ? WheelPayload.MANIFEST : WheelPayload.HIDDEN);
	}

	/**
	 * Fires a one-shot wheel animation (TURN / ULT). A pulse needs a wheel to play on, so a wheel
	 * that is merely down is raised first — but one that has been deliberately put away is left
	 * alone, and the client gives it the brief show-turn-leave cameo instead.
	 */
	public static void pulseWheel(ServerPlayer player, int state) {
		if (wheelState(player) == WheelPayload.HIDDEN) {
			setWheelState(player, WheelPayload.MANIFEST);
		}
		broadcastWheel(player, state);
	}

	/** Sends one raw wheel state to everyone tracking {@code player}, and to the bearer themselves. */
	private static void broadcastWheel(ServerPlayer player, int state) {
		WheelPayload payload = new WheelPayload(player.getId(), state);
		for (ServerPlayer viewer : PlayerLookup.tracking(player)) {
			ServerPlayNetworking.send(viewer, payload);
		}
		ServerPlayNetworking.send(player, payload);
	}

	/** Shows an expanding technique shockwave to every player in {@code level}. */
	public static void broadcastShockwave(net.minecraft.server.level.ServerLevel level, double x, double y,
										  double z, float maxRadius, int growTicks, int fadeTicks, int color) {
		ShockwavePayload payload = new ShockwavePayload(x, y, z, maxRadius, growTicks, fadeTicks, color);
		for (ServerPlayer viewer : PlayerLookup.level(level)) {
			ServerPlayNetworking.send(viewer, payload);
		}
	}

	/** Tells only the marking prowler how many of their Echo Marks {@code victim} carries (0 clears).
	 *  Marks are private: no other client — the victim included — is ever told. */
	public static void sendEchoMarks(ServerPlayer owner, LivingEntity victim, int stacks) {
		ServerPlayNetworking.send(owner, new EchoMarkPayload(victim.getId(), stacks));
	}

	/** Plays the ultra-instinct dodge tumble on every client that can see {@code dodger} (including their own). */
	public static void broadcastDodge(ServerPlayer dodger, int maneuver, float dirX, float dirZ) {
		DodgeFxPayload payload = new DodgeFxPayload(dodger.getId(), maneuver, dirX, dirZ);
		ServerPlayNetworking.send(dodger, payload);
		for (ServerPlayer viewer : PlayerLookup.tracking(dodger)) {
			ServerPlayNetworking.send(viewer, payload);
		}
	}

	/** Opens the Undying Skull revive menu on the donor's client, listing every restorable player. */
	public static void sendReviveMenu(ServerPlayer donor) {
		List<String> entries = new ArrayList<>();
		for (ServerPlayer other : donor.level().getServer().getPlayerList().getPlayers()) {
			if (other == donor) {
				continue; // your own cycle is topped up with a normal (non-sneak) use
			}
			int lives = PowerSaves.getData(other).getLives();
			if (lives < PowerData.MAX_LIVES) {
				entries.add(other.getUUID() + "|" + other.getName().getString() + "|" + lives);
			}
		}
		ServerPlayNetworking.send(donor, new ReviveMenuPayload(entries));
	}

	private static final Map<UUID, SyncPowerPayload> LAST_SYNC = new HashMap<>();

	/** Composes the HUD payload and sends it when anything visible changed. */
	public static void sync(ServerPlayer player) {
		PowerData data = PowerSaves.getData(player);
		PowerType power = data.getPower();
		int flags = 0;
		float meter = 0.0F;
		if (power == PowerType.FULL_AUTO) {
			if (data.gunOut) {
				flags |= FLAG_GUN_OUT;
			}
			if (data.reloadTicks > 0) {
				flags |= FLAG_RELOADING;
				meter = (PowerManager.RELOAD_TICKS - data.reloadTicks) / (float) PowerManager.RELOAD_TICKS * 100.0F;
			}
		}
		if (power == PowerType.TRANSCENDENCE) {
			if (data.transcendTimer > 0) {
				flags |= FLAG_TRANSCENDENT;
			}
			if (data.exhaustionTimer > 0) {
				flags |= FLAG_EXHAUSTED;
			}
			if (PowerManager.isVulnerable(player, data)) {
				flags |= FLAG_VULNERABLE;
			}
		}
		double warpX = 0.0;
		double warpY = 0.0;
		double warpZ = 0.0;
		int tagEntityId = -1;
		if (power == PowerType.RIFT_STALKER) {
			if (data.hasWarpPoint()) {
				flags |= FLAG_WARP_SET;
				warpX = data.warpX();
				warpY = data.warpY();
				warpZ = data.warpZ();
			}
			if (data.tagTarget != null) {
				LivingEntity target = PowerManager.findByUuid(player.level(), data.tagTarget);
				// The marker only renders in the owner's own level, so a cross-dimension id is useless.
				if (target != null && target.level() == player.level()) {
					tagEntityId = target.getId();
				}
			}
		}
		if (power == PowerType.PROWLER && data.ruptureLockTicks > 0) {
			flags |= FLAG_RUPTURED;
		}

		int stacks = data.bloodStacks;
		if (power == PowerType.PROWLER) {
			stacks = data.spearCharges;
		}
		SyncPowerPayload payload = new SyncPowerPayload(
				power == null ? "" : power.key(),
				data.getLives(), data.getRerolls(), data.getSynthesized(),
				data.getCooldown(), data.getCooldownMax(),
				meter, stacks,
				data.ammo, flags, overlay(player, data),
				warpX, warpY, warpZ, tagEntityId);
		if (!payload.equals(LAST_SYNC.get(player.getUUID()))) {
			LAST_SYNC.put(player.getUUID(), payload);
			ServerPlayNetworking.send(player, payload);
		}
	}

	private static String overlay(ServerPlayer player, PowerData data) {
		PowerType power = data.getPower();
		if (power == null) {
			return "";
		}
		switch (power) {
			case RIFT_STALKER -> {
				if (data.tagTarget != null) {
					LivingEntity target = PowerManager.findByUuid(player.level(), data.tagTarget);
					String name = target != null ? target.getDisplayName().getString() : "target";
					return "Tag: " + name + " " + (data.tagTimer / 20 + 1) + "s";
				}
				if (data.hasWarpPoint()) {
					return String.format("Matrix: %.0f %.0f %.0f", data.warpX(), data.warpY(), data.warpZ());
				}
				return "";
			}
			case PROWLER -> {
				return data.ruptureLockTicks > 0 ? "RUPTURED " + (data.ruptureLockTicks / 20 + 1) + "s" : "";
			}
			case VOID -> {
				if (data.wispRevealTicks > 0) {
					return "Materialized"; // struck out of the smoke — hittable until the body unravels again
				}
				return data.wisp ? (data.wispHideName ? "Wisp (unseen)" : "Wisp") : "";
			}
			case ADAPTATION -> {
				return kairoku.cycle.power.Adaptation.overlay(data);
			}
			default -> {
				return "";
			}
		}
	}
}
