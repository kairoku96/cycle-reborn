package kairoku.cycle.client;

import com.mojang.blaze3d.platform.InputConstants;
import kairoku.cycle.client.net.ClientNet;
import kairoku.cycle.net.CycleNetworking;
import kairoku.cycle.power.PowerType;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import org.lwjgl.glfw.GLFW;

/**
 * Client keybinds: R fires the archetype's activated ability (shift+R picks the alternate mode where
 * one exists — e.g. the Rift Stalker discard, or the Prowler's kinetic spear), H opens the
 * ability-details menu (rerolls are spent from its confirm-gated Reroll button, not a key). Storm's
 * Lightning Call is hold-to-cast: the key must be
 * held for a full second before the bolt is called. Also streams the Adjudication trigger state
 * (attack held) while the Full Auto weapon is out.
 */
public final class CycleKeybinds {
	/** Ticks the ability key must be held before Lightning Call casts. */
	private static final int STORM_CHARGE_TICKS = 20;
	/** The Pulse Talons double-jump cooldown (ticks). Runs down on its own — landing does not reset it. */
	private static final int DOUBLE_JUMP_COOLDOWN = 100; // 5 s

	private static KeyMapping ability;
	private static KeyMapping info;
	private static boolean sentFiring = false;
	private static int stormHeldTicks = 0;
	private static boolean jumpWasDown = false;
	/** Ticks left before the double jump can fire again. Ticks down every client tick regardless of
	 *  whether the player is on the ground — a landing never hands the second jump straight back. */
	private static int doubleJumpCooldown = 0;
	/** Armed only after the jump key is released in mid-air — stops the ground jump's own press from
	 *  also firing the second jump (by END_CLIENT_TICK vanilla has already left the ground). */
	private static boolean doubleJumpArmed = false;
	/** Ticks left on the predicted lunge's fixed track (mirrors the server's, for zero latency). */
	private static int lungeTicks = 0;
	private static net.minecraft.world.phys.Vec3 lungeDir = net.minecraft.world.phys.Vec3.ZERO;

	private CycleKeybinds() {
	}

	/** True while Adjudication is out and the trigger is held — drives the client-side heavy-weapon locks. */
	public static boolean isFiring() {
		return sentFiring;
	}

	public static void register() {
		KeyMapping.Category category = KeyMapping.Category.register(
				Identifier.fromNamespaceAndPath("cycle-reborn", "cycle"));
		ability = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.cycle-reborn.ability", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_R, category));
		info = KeyMappingHelper.registerKeyMapping(new KeyMapping(
				"key.cycle-reborn.info", InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, category));

		ClientTickEvents.END_CLIENT_TICK.register(CycleKeybinds::onEndTick);
	}

	private static void onEndTick(Minecraft client) {
		if (client.player == null) {
			return;
		}
		if (ClientPowerData.power() == PowerType.STORM) {
			// Lightning Call is hold-to-cast: taps are swallowed; a full second held fires once.
			while (ability.consumeClick()) {
			}
			if (ability.isDown() && client.gui.screen() == null) {
				if (++stormHeldTicks == STORM_CHARGE_TICKS) {
					ClientNet.sendActivate(client.player.isShiftKeyDown());
				}
			} else {
				stormHeldTicks = 0;
			}
		} else {
			stormHeldTicks = 0;
			while (ability.consumeClick()) {
				boolean shift = client.player.isShiftKeyDown();
				ClientNet.sendActivate(shift);
				// R lunges (predicted for zero latency); shift+R hurls the spear instead — no lunge there.
				if (!shift) {
					predictProwlerLunge(client);
				}
			}
		}
		while (info.consumeClick()) {
			client.gui.setScreen(new kairoku.cycle.client.screen.PowerInfoScreen());
		}

		tickProwler(client);

		// Adjudication trigger: stream attack-key state changes while the weapon is drawn.
		boolean gunOut = ClientPowerData.hasFlag(CycleNetworking.FLAG_GUN_OUT);
		boolean firing = gunOut && client.options.keyAttack.isDown() && client.gui.screen() == null;
		if (firing != sentFiring) {
			sentFiring = firing;
			ClientNet.sendFiring(firing);
		}
	}

	/**
	 * The Pulse Talons double jump = a genuine second jump in mid-air, gated by its own cooldown: it
	 * arms only once the jump key is released while airborne (so the ground jump's own held press can't
	 * fire it — by END_CLIENT_TICK vanilla has already left the ground), then a fresh press jumps again.
	 * The cooldown runs down every tick and landing never resets it, so a fresh airtime doesn't hand the
	 * second jump straight back — you must wait it out.
	 */
	private static void tickProwler(Minecraft client) {
		if (ClientPowerData.power() != PowerType.PROWLER) {
			jumpWasDown = false;
			doubleJumpArmed = false;
			doubleJumpCooldown = 0;
			lungeTicks = 0;
			return;
		}
		var player = client.player;
		boolean noScreen = client.gui.screen() == null;

		// The predicted lunge rides its fixed track: velocity SET to the same step every tick (so the
		// distance is set, not momentum-dependent), a wall ends it early, and the last tick stops dead
		// — exactly what the server is doing one round-trip behind us.
		if (lungeTicks > 0) {
			lungeTicks--;
			player.fallDistance = 0.0;
			if (lungeTicks == 0 || player.horizontalCollision) {
				lungeTicks = 0;
				player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
			} else {
				player.setDeltaMovement(lungeDir.scale(kairoku.cycle.power.PowerManager.LUNGE_STEP));
			}
		}

		if (doubleJumpCooldown > 0) {
			doubleJumpCooldown--; // ticks regardless of grounded state — a landing never refunds it
		}

		boolean grounded = player.onGround() || player.isInWater() || player.isInLava()
				|| player.onClimbable() || player.getAbilities().flying
				|| player.isFallFlying() || player.isPassenger();
		if (grounded) {
			doubleJumpArmed = false; // must re-arm (release the key in the air) each airtime
		}
		boolean jumpDown = client.options.keyJump.isDown() && noScreen;
		if (!grounded && !jumpDown) {
			doubleJumpArmed = true; // released in the air — the next press is the second jump
		}
		if (jumpDown && !jumpWasDown && doubleJumpArmed && doubleJumpCooldown <= 0 && !grounded) {
			doubleJumpArmed = false;
			doubleJumpCooldown = DOUBLE_JUMP_COOLDOWN;
			var v = player.getDeltaMovement();
			// The second leap keeps the momentum already carried and springs off the air itself.
			player.setDeltaMovement(v.x * 1.15, 0.55, v.z * 1.15);
			player.fallDistance = 0.0;
			ClientNet.sendProwlerAction(CycleNetworking.ProwlerActionPayload.DOUBLE_JUMP);
		}
		jumpWasDown = jumpDown;
	}

	/**
	 * Zero-latency lunge: when the R press will fire the Prowler's dash (ready, not ruptured), the
	 * client runs the exact fixed track the server is about to — the rush starts the tick the key
	 * lands, and the server's own identical per-tick velocity then simply confirms it.
	 */
	private static void predictProwlerLunge(Minecraft client) {
		if (ClientPowerData.power() != PowerType.PROWLER
				|| ClientPowerData.get() == null || ClientPowerData.get().cooldown() > 0
				|| ClientPowerData.hasFlag(CycleNetworking.FLAG_RUPTURED)) {
			return;
		}
		var player = client.player;
		var look = player.getLookAngle().normalize();
		var dash = new net.minecraft.world.phys.Vec3(look.x,
				Math.max(-0.35, Math.min(0.35, look.y)), look.z).normalize();
		lungeDir = dash;
		lungeTicks = kairoku.cycle.power.PowerManager.LUNGE_TICKS;
		player.setDeltaMovement(dash.scale(kairoku.cycle.power.PowerManager.LUNGE_STEP));
		player.fallDistance = 0.0;
	}
}
