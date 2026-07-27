package kairoku.cycle.client.screen;

import kairoku.cycle.client.ClientPowerData;
import kairoku.cycle.client.net.ClientNet;
import kairoku.cycle.net.CycleNetworking.SyncPowerPayload;
import kairoku.cycle.power.PowerType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * The confirm popup behind the ability menu's Reroll button: spending a banked reroll trades the
 * current archetype for a fresh random one, so the choice gets an explicit yes/no before the packet
 * is sent. Cancel (or Esc) returns to the ability menu untouched.
 */
public class RerollConfirmScreen extends Screen {
	private final Screen parent;

	public RerollConfirmScreen(Screen parent) {
		super(Component.literal("Use Reroll?"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		int centerX = this.width / 2;
		int y = this.height / 2 + 10;
		this.addRenderableWidget(Button.builder(Component.literal("Reroll"), b -> {
			ClientNet.sendReroll();
			onClose(); // back to the ability menu — it re-reads the sync, so the new power shows there
		}).bounds(centerX - 104, y, 100, 20).build());
		this.addRenderableWidget(Button.builder(Component.literal("Cancel"), b -> onClose())
				.bounds(centerX + 4, y, 100, 20).build());
	}

	@Override
	public void onClose() {
		Minecraft.getInstance().gui.setScreen(parent);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		int y = this.height / 2 - 40;
		centered(graphics, this.title, y, 0xFFFFC24F);

		PowerType power = ClientPowerData.power();
		SyncPowerPayload state = ClientPowerData.get();
		String current = power == null ? "your empty hand" : power.displayName();
		centered(graphics, Component.literal("This trades " + current + " for a fresh random power."),
				y + 18, 0xFFCCCCCC);
		int banked = state == null ? 0 : state.rerolls();
		centered(graphics, Component.literal(banked + (banked == 1 ? " reroll" : " rerolls")
				+ " banked — 1 will be spent."), y + 30, 0xFF888888);
	}

	private void centered(GuiGraphicsExtractor graphics, Component text, int y, int color) {
		graphics.text(this.font, text, this.width / 2 - this.font.width(text) / 2, y, color, true);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
