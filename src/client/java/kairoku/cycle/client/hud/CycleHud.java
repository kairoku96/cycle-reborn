package kairoku.cycle.client.hud;

import kairoku.cycle.client.ClientPowerData;
import kairoku.cycle.client.CycleUi;
import kairoku.cycle.net.CycleNetworking;
import kairoku.cycle.net.CycleNetworking.SyncPowerPayload;
import kairoku.cycle.power.PowerType;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElement;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/**
 * Bottom-left HUD: lives, the archetype's R-move indicator (the greyscale icon refills bottom-to-top
 * with its full-color art as the cooldown recharges — a furnace flame in reverse, with the recharge
 * seconds beside it), and the per-archetype meters: Adjudication ammo, textured blood-charge pips, and
 * the vertical Focus bar. The power's name and full breakdown are announced in chat on each reroll (and
 * still readable via the H menu); Transcendence's Vulnerable State keeps its center-screen indicator.
 */
public final class CycleHud implements HudElement {
	private static final int LINE = 11;
	private static final int ICON = 16;
	/** Vanilla parks the chat's bottom line this far above the screen edge (ChatComponent.BOTTOM_MARGIN). */
	private static final int CHAT_BOTTOM_MARGIN = 40;
	/** Breathing room between the top of the lives row and the chat's lowest line. */
	private static final int CHAT_GAP = 2;

	/**
	 * Height of the whole bottom-left block, measured up from {@code guiHeight() - 6}. The lives row is
	 * its top line, so this doubles as the reach the chat has to clear.
	 */
	private static int blockHeight(SyncPowerPayload state, PowerType power) {
		boolean hasOverlay = !state.overlay().isEmpty();
		boolean hasMeter = power == PowerType.FULL_AUTO || power == PowerType.BLOOD_HUNTER
				|| power == PowerType.PROWLER;
		// The trailing 13 is the reroll counter line.
		return LINE + (power != null ? ICON + 1 : LINE) + (hasMeter ? LINE : 0) + (hasOverlay ? LINE : 0) + 13;
	}

	/**
	 * How far the chat has to be lifted so its lowest line stops colliding with the lives row. Zero
	 * whenever the block is short enough that vanilla's 40px bottom margin already clears it.
	 */
	public static int chatClearance() {
		SyncPowerPayload state = ClientPowerData.get();
		if (state == null) {
			return 0;
		}
		int top = 6 + blockHeight(state, ClientPowerData.power());
		return Math.max(0, top + CHAT_GAP - CHAT_BOTTOM_MARGIN);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft client = Minecraft.getInstance();
		SyncPowerPayload state = ClientPowerData.get();
		if (client.player == null || state == null) {
			return;
		}
		PowerType power = ClientPowerData.power();
		Font font = client.font;
		int bottom = graphics.guiHeight() - 6;

		int x = 6;

		// Measure the block so it hugs the bottom-left corner.
		String overlay = state.overlay();
		boolean hasOverlay = !overlay.isEmpty();
		int y = bottom - blockHeight(state, power);

		// Lives. Regained (Undying Skull) lives lead the row as gold absorption-style hearts and are
		// burned first on death; the red base lives follow, then the hollow slots up to the 12 base.
		int lives = state.lives();
		int regained = Math.min(state.synthesized(), lives);
		StringBuilder goldHearts = new StringBuilder();
		for (int i = 0; i < regained; i++) {
			goldHearts.append('❤');
		}
		StringBuilder redHearts = new StringBuilder();
		for (int i = regained; i < lives; i++) {
			redHearts.append('❤');
		}
		for (int i = lives; i < kairoku.cycle.data.PowerData.BASE_LIVES; i++) {
			redHearts.append('♡');
		}
		int heartX = x;
		if (!goldHearts.isEmpty()) {
			graphics.text(font, Component.literal(goldHearts.toString()), heartX, y, 0xFFFFD75A, true);
			heartX += font.width(goldHearts.toString());
		}
		graphics.text(font, Component.literal(redHearts.toString()), heartX, y, 0xFFFF5555, true);
		y += LINE;

		// The R-move indicator icon (the greyscale/color cooldown fill), with recharge seconds beside it.
		// No name or key hint — the power is announced in chat on reroll and readable in the H menu.
		if (power != null) {
			float ready = state.cooldownMax() > 0
					? 1.0F - state.cooldown() / (float) state.cooldownMax() : 1.0F;
			if (power == PowerType.FULL_AUTO) {
				// Adjudication is a toggle, not a cooldown: color while drawn, greyscale while stowed.
				ready = ClientPowerData.hasFlag(CycleNetworking.FLAG_GUN_OUT) ? 1.0F : 0.0F;
			}
			CycleUi.fillVertical(graphics, CycleUi.indicatorGrey(power), CycleUi.indicator(power),
					x, y, ICON, ICON, 8, 8, ready);
			if (state.cooldownMax() > 0) {
				graphics.text(font, Component.literal((state.cooldown() / 20 + 1) + "s"),
						x + ICON + 4, y + (ICON - 8) / 2, 0xFFFFAA33, true);
			}
			y += ICON + 1;
		} else {
			y += LINE;
		}

		// Per-archetype meter line.
		if (power == PowerType.FULL_AUTO) {
			String gun = !ClientPowerData.hasFlag(CycleNetworking.FLAG_GUN_OUT) ? "Adjudication stowed"
					: ClientPowerData.hasFlag(CycleNetworking.FLAG_RELOADING)
					? "Reloading… " + (int) state.meter() + "%"
					: "Ammo " + state.ammo() + "/40";
			graphics.text(font, Component.literal(gun), x, y, 0xFFDDDDDD, true);
			y += LINE;
		} else if (power == PowerType.PROWLER) {
			// Spear charges (the icon's cooldown fill belongs to the lunge); red while ruptured.
			boolean ruptured = ClientPowerData.hasFlag(CycleNetworking.FLAG_RUPTURED);
			String line = (ruptured ? "RUPTURED · " : "") + "Spears " + state.stacks() + "/2";
			graphics.text(font, Component.literal(line), x, y,
					ruptured ? 0xFFFF5555 : 0xFF4DE8FF, true);
			y += LINE;
		} else if (power == PowerType.BLOOD_HUNTER) {
			// Ten textured blood-charge pips: greyscale sockets, full-color for every held stack.
			for (int i = 0; i < 10; i++) {
				CycleUi.draw(graphics, i < state.stacks() ? CycleUi.BLOOD_CHARGE : CycleUi.BLOOD_CHARGE_GREY,
						x + i * 11, y, 10, 10, 10, 10);
			}
			y += LINE;
		}

		// Overlay line (warp coords / tag / vows).
		if (hasOverlay) {
			graphics.text(font, Component.literal(overlay), x, y, 0xFFCC99FF, true);
			y += LINE;
		}

		// Banked rerolls, counted beside the old Heart Sigil art at the very bottom of the corner block.
		CycleUi.draw(graphics, CycleUi.REROLL_SIGIL, x, y, 12, 12, 16, 16);
		graphics.text(font, Component.literal("× " + state.rerolls()), x + 15, y + 2, 0xFFFFFFFF, true);

		// Vulnerable / exhausted indicator, centered above the hotbar.
		if (power == PowerType.TRANSCENDENCE) {
			Component warn = null;
			int color = 0xFFFF4444;
			if (ClientPowerData.hasFlag(CycleNetworking.FLAG_EXHAUSTED)) {
				warn = Component.literal("✦ EXHAUSTED — no dodge ✦");
			} else if (ClientPowerData.hasFlag(CycleNetworking.FLAG_VULNERABLE)) {
				warn = Component.literal("✦ VULNERABLE ✦");
			} else if (ClientPowerData.hasFlag(CycleNetworking.FLAG_TRANSCENDENT)) {
				warn = Component.literal("— transcendent —");
				color = 0xFFFFFFFF;
			}
			if (warn != null) {
				int cx = graphics.guiWidth() / 2 - client.font.width(warn) / 2;
				graphics.text(font, warn, cx, graphics.guiHeight() - 68, color, true);
			}
		}
	}
}
