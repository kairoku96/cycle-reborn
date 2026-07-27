package kairoku.cycle.client.net;

import kairoku.cycle.client.ClientFx;
import kairoku.cycle.client.ClientPowerData;
import kairoku.cycle.client.ClientPowerTags;
import kairoku.cycle.client.screen.ReviveScreen;
import kairoku.cycle.net.CycleNetworking.ActivatePayload;
import kairoku.cycle.net.CycleNetworking.BlackoutPayload;
import kairoku.cycle.net.CycleNetworking.DodgeFxPayload;
import kairoku.cycle.net.CycleNetworking.PowerTagPayload;
import kairoku.cycle.net.CycleNetworking.FiringPayload;
import kairoku.cycle.net.CycleNetworking.RerollPayload;
import kairoku.cycle.net.CycleNetworking.ReviveActionPayload;
import kairoku.cycle.net.CycleNetworking.ReviveMenuPayload;
import kairoku.cycle.net.CycleNetworking.SyncPowerPayload;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;

/** Client network wiring: receive HUD syncs and menus, send inputs. */
public final class ClientNet {
	private ClientNet() {
	}

	public static void register() {
		ClientPlayNetworking.registerGlobalReceiver(SyncPowerPayload.TYPE, (payload, context) ->
				context.client().execute(() -> ClientPowerData.update(payload)));

		ClientPlayNetworking.registerGlobalReceiver(DodgeFxPayload.TYPE, (payload, context) ->
				context.client().execute(() -> ClientFx.startDodge(
						payload.entityId(), payload.maneuver(), payload.dirX(), payload.dirZ())));

		ClientPlayNetworking.registerGlobalReceiver(BlackoutPayload.TYPE, (payload, context) ->
				context.client().execute(() -> ClientFx.setBlackout(payload.ticks(), payload.alpha())));

		ClientPlayNetworking.registerGlobalReceiver(PowerTagPayload.TYPE, (payload, context) ->
				context.client().execute(() -> ClientPowerTags.put(payload.entityId(), payload.power())));

		ClientPlayNetworking.registerGlobalReceiver(
				kairoku.cycle.net.CycleNetworking.EchoMarkPayload.TYPE, (payload, context) ->
						context.client().execute(() ->
								kairoku.cycle.client.ClientEchoMarks.put(payload.entityId(), payload.stacks())));

		ClientPlayNetworking.registerGlobalReceiver(ReviveMenuPayload.TYPE, (payload, context) ->
				context.client().execute(() -> Minecraft.getInstance().gui
						.setScreen(new ReviveScreen(payload.entries()))));

		ClientPlayNetworking.registerGlobalReceiver(
				kairoku.cycle.net.CycleNetworking.WispPayload.TYPE, (payload, context) ->
						context.client().execute(() ->
								kairoku.cycle.client.ClientWisps.put(payload.entityId(), payload.state())));

		ClientPlayNetworking.registerGlobalReceiver(
				kairoku.cycle.net.CycleNetworking.ShockwavePayload.TYPE, (payload, context) ->
						context.client().execute(() -> kairoku.cycle.client.ClientShockwaves.add(
								payload.x(), payload.y(), payload.z(), payload.maxRadius(),
								payload.growTicks(), payload.fadeTicks(), payload.color())));

		ClientPlayNetworking.registerGlobalReceiver(
				kairoku.cycle.net.CycleNetworking.WheelPayload.TYPE, (payload, context) ->
						context.client().execute(() ->
								kairoku.cycle.client.render.DharmaWheelRenderer.accept(
										payload.entityId(), payload.state())));

		ClientPlayNetworking.registerGlobalReceiver(
				kairoku.cycle.net.CycleNetworking.VoidDomainPayload.TYPE, (payload, context) ->
						context.client().execute(() -> kairoku.cycle.client.ClientVoidDomains.update(
								payload.id(), payload.x(), payload.y(), payload.z(), payload.ticks())));
	}

	public static void sendActivate(boolean shift) {
		ClientPlayNetworking.send(new ActivatePayload(shift));
	}

	public static void sendFiring(boolean firing) {
		ClientPlayNetworking.send(new FiringPayload(firing));
	}

	public static void sendReroll() {
		ClientPlayNetworking.send(new RerollPayload(0));
	}

	public static void sendProwlerAction(int kind) {
		ClientPlayNetworking.send(new kairoku.cycle.net.CycleNetworking.ProwlerActionPayload(kind));
	}

	public static void sendReviveAction(String targetUuid) {
		ClientPlayNetworking.send(new ReviveActionPayload(targetUuid));
	}
}
