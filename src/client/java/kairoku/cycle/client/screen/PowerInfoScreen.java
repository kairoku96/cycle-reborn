package kairoku.cycle.client.screen;

import kairoku.cycle.client.ClientPowerData;
import kairoku.cycle.client.CycleUi;
import kairoku.cycle.net.CycleNetworking.SyncPowerPayload;
import kairoku.cycle.power.PowerType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * The ability-details menu (default key H): the current archetype's three-part identity — passive,
 * activated ability, and weakness — each with its full description, plus the life/reroll ledger.
 * Replaces the old always-on identity line in the corner HUD.
 */
public class PowerInfoScreen extends Screen {
	private static final int PANEL_WIDTH = 340;
	private static final int COL_PASSIVE = 0xFF7FD98A;
	private static final int COL_ACTIVE = 0xFFFFD24F;
	private static final int COL_WEAKNESS = 0xFFFF7A7A;
	private static final int COL_BODY = 0xFFCCCCCC;

	private Button rerollButton;

	public PowerInfoScreen() {
		super(Component.literal("Your Power"));
	}

	@Override
	protected void init() {
		// Reroll lives here now (no keybind): the button hands off to a confirm popup before spending.
		rerollButton = this.addRenderableWidget(Button.builder(Component.literal("Reroll"),
						b -> Minecraft.getInstance().gui.setScreen(new RerollConfirmScreen(this)))
				.bounds(this.width / 2 - 104, this.height - 28, 100, 20).build());
		this.addRenderableWidget(Button.builder(Component.literal("Close"), b -> onClose())
				.bounds(this.width / 2 + 4, this.height - 28, 100, 20).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		int left = this.width / 2 - PANEL_WIDTH / 2;
		int y = 20;

		PowerType power = ClientPowerData.power();
		SyncPowerPayload state = ClientPowerData.get();

		// Refreshed every frame so the count is right the moment the post-reroll sync lands.
		int banked = state == null ? 0 : state.rerolls();
		rerollButton.setMessage(Component.literal(banked > 0 ? "Reroll (×" + banked + ")" : "Reroll"));
		rerollButton.active = banked > 0;

		if (power == null) {
			centered(graphics, Component.literal("Powerless"), y, 0xFF999999);
			centered(graphics, Component.literal("The cycle has granted you nothing... yet."), y + 16, COL_BODY);
			return;
		}

		// The archetype emblem (crisp 2x of the 16x16 cycle-* art) beside the header.
		int headerWidth = 38 + Math.max(this.font.width(power.displayName()), 90);
		int headerLeft = this.width / 2 - headerWidth / 2;
		CycleUi.draw(graphics, CycleUi.menuIcon(power), headerLeft, y - 4, 32, 32, 16, 16);
		graphics.text(this.font, Component.literal(power.displayName()), headerLeft + 38, y + 2, 0xFFFFFFFF, true);
		if (state != null) {
			graphics.text(this.font, Component.literal(state.lives() + "/"
							+ kairoku.cycle.data.PowerData.BASE_LIVES + " lives  ·  " + state.rerolls()
							+ (state.rerolls() == 1 ? " reroll" : " rerolls") + " banked"),
					headerLeft + 38, y + 14, 0xFF888888, true);
		}
		y += 34;

		y = section(graphics, left, y, "Passive — " + power.passiveName(), power.passiveDescription(), COL_PASSIVE);
		y = section(graphics, left, y, "Ability — " + power.activeName(), power.activeDescription(), COL_ACTIVE);
		section(graphics, left, y, "Weakness — " + power.weaknessName(), power.weaknessDescription(), COL_WEAKNESS);
	}

	/** One titled block: colored heading, then the word-wrapped description. Returns the next y. */
	private int section(GuiGraphicsExtractor graphics, int left, int y, String title, String body, int color) {
		graphics.text(this.font, Component.literal(title), left, y, color, true);
		y += 12;
		for (String line : wrap(body, PANEL_WIDTH)) {
			graphics.text(this.font, Component.literal(line), left, y, COL_BODY, true);
			y += 10;
		}
		return y + 8;
	}

	/** Greedy word wrap against the real font metrics; an explicit {@code \n} forces a hard line break. */
	private List<String> wrap(String text, int maxWidth) {
		List<String> lines = new ArrayList<>();
		for (String paragraph : text.split("\n", -1)) {
			StringBuilder line = new StringBuilder();
			for (String word : paragraph.split(" ")) {
				String candidate = line.isEmpty() ? word : line + " " + word;
				if (this.font.width(candidate) > maxWidth && !line.isEmpty()) {
					lines.add(line.toString());
					line = new StringBuilder(word);
				} else {
					line = new StringBuilder(candidate);
				}
			}
			lines.add(line.toString()); // keep the paragraph's own line break, per the two-branch layout
		}
		return lines;
	}

	private void centered(GuiGraphicsExtractor graphics, Component text, int y, int color) {
		graphics.text(this.font, text, this.width / 2 - this.font.width(text) / 2, y, color, true);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
