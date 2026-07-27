package kairoku.cycle.client;

import kairoku.cycle.CycleReborn;
import kairoku.cycle.power.PowerType;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;

/**
 * Shared textured-UI plumbing: the per-archetype icon identifiers (the 16x16 cycle-* menu art and the
 * 8x8 ability indicator + greyscale pairs), and the furnace-style partial fill used for cooldowns and
 * meters — the greyscale version sits behind, and the full-color version fills bottom-to-top.
 */
public final class CycleUi {
	/** The old Heart Sigil art, reborn as the HUD's banked-reroll counter icon. */
	public static final Identifier REROLL_SIGIL = CycleReborn.id("textures/item/heart_sigil.png");
	public static final Identifier BLOOD_CHARGE = ui("blood-charge");
	public static final Identifier BLOOD_CHARGE_GREY = ui("blood-charge-greyscale");

	private CycleUi() {
	}

	private static Identifier ui(String name) {
		return CycleReborn.id("textures/ui/" + name + ".png");
	}

	/** The 16x16 archetype emblem shown on the ability-details menu. */
	public static Identifier menuIcon(PowerType power) {
		return ui("cycle-" + switch (power) {
			case ICE -> "iceologer";
			case STORM -> "stormcloud";
			case WINDRIDER -> "windrider";
			case VOID -> "voidheart";
			case SPEEDSTER -> "speedster";
			case RIFT_STALKER -> "warper"; // placeholder: reuses the old Warper art
			case FULL_AUTO -> "unloader";
			case BLAZE -> "blaze";
			case ADAPTATION -> "adaptation";
			case BLOOD_HUNTER -> "bloodhunter";
			case TRANSCENDENCE -> "transcendent";
			case PROWLER -> "prowler";
			case HEALER -> "healer";
		});
	}

	/** The 8x8 R-move indicator (full color). */
	public static Identifier indicator(PowerType power) {
		return ui(indicatorName(power) + "-indicator");
	}

	/** The 8x8 R-move indicator (greyscale, drawn behind the color fill). */
	public static Identifier indicatorGrey(PowerType power) {
		return ui(indicatorName(power) + "-greyscale");
	}

	private static String indicatorName(PowerType power) {
		return switch (power) {
			case ICE -> "ice";
			case STORM -> "storm";
			case WINDRIDER -> "windrider";
			case VOID -> "void";
			case SPEEDSTER -> "speedster";
			case RIFT_STALKER -> "warper"; // placeholder: reuses the old Warper art
			case FULL_AUTO -> "bullet";
			case BLAZE -> "blaze";
			case ADAPTATION -> "adaptation";
			case BLOOD_HUNTER -> "blood";
			case TRANSCENDENCE -> "transcendence";
			case PROWLER -> "prowler";
			case HEALER -> "healer";
		};
	}

	/** Draws the whole texture scaled to {@code w}x{@code h}. */
	public static void draw(GuiGraphicsExtractor graphics, Identifier texture, int x, int y,
							int w, int h, int texW, int texH) {
		graphics.blit(RenderPipelines.GUI_TEXTURED, texture, x, y, 0.0F, 0.0F, w, h, texW, texH, texW, texH);
	}

	/**
	 * The furnace fill, reversed: greyscale base, then the color version scissored to the bottom
	 * {@code fraction} of the icon — so the color climbs from the bottom up as the ability recharges.
	 */
	public static void fillVertical(GuiGraphicsExtractor graphics, Identifier grey, Identifier color,
									int x, int y, int w, int h, int texW, int texH, float fraction) {
		draw(graphics, grey, x, y, w, h, texW, texH);
		if (fraction <= 0.0F) {
			return;
		}
		if (fraction >= 1.0F) {
			draw(graphics, color, x, y, w, h, texW, texH);
			return;
		}
		int filled = Math.max(1, Math.round(h * fraction));
		graphics.enableScissor(x, y + h - filled, x + w, y + h);
		draw(graphics, color, x, y, w, h, texW, texH);
		graphics.disableScissor();
	}
}
