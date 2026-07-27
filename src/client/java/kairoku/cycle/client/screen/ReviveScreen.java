package kairoku.cycle.client.screen;

import kairoku.cycle.client.net.ClientNet;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.List;

/**
 * The Undying Skull revive menu: one button per restorable player (name + current lives). Picking one
 * spends the skull to restore a life to them — the only way to reach a fallen ally stuck in spectator,
 * who can't be clicked in the world.
 */
public class ReviveScreen extends Screen {
	private final List<String> entries;

	public ReviveScreen(List<String> entries) {
		super(Component.literal("Undying Skull — Revive"));
		this.entries = entries;
	}

	@Override
	protected void init() {
		int centerX = this.width / 2;
		int y = 52;
		for (String entry : entries) {
			String[] parts = entry.split("\\|", 3);
			if (parts.length < 3) {
				continue;
			}
			final String uuid = parts[0];
			String name = parts[1];
			String lives = parts[2];
			this.addRenderableWidget(Button.builder(
					Component.literal("Revive " + name + "  (" + lives + "/"
							+ kairoku.cycle.data.PowerData.BASE_LIVES + " lives)"),
					b -> {
						ClientNet.sendReviveAction(uuid);
						onClose();
					}).bounds(centerX - 130, y, 260, 20).build());
			y += 24;
		}
		this.addRenderableWidget(Button.builder(Component.literal("Close"), b -> onClose())
				.bounds(centerX - 50, y + 14, 100, 20).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		centered(graphics, this.title, 18, 0xFFFFC24F);
		if (entries.isEmpty()) {
			centered(graphics, Component.literal("Every other cycle is already whole."), 38, 0xFFAAAAAA);
		} else {
			centered(graphics, Component.literal("Spend the skull to restore a life to a chosen player."),
					38, 0xFF888888);
		}
	}

	private void centered(GuiGraphicsExtractor graphics, Component text, int y, int color) {
		graphics.text(this.font, text, this.width / 2 - this.font.width(text) / 2, y, color, true);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
