package kairoku.cycle.client.screen;

import kairoku.cycle.client.PatchNotes;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;

/**
 * The "what changed since you last played" popup, shown once after the mod's version number changes
 * (see {@link PatchNotes}). Every release since the last-seen version is listed newest-first; long
 * change lines word-wrap inside the panel, and content taller than the panel scrolls (mouse wheel,
 * arrow keys, or Page Up/Down) behind a scissor with a slim scrollbar.
 */
public class PatchNotesScreen extends Screen {
	private static final int PANEL_WIDTH = 360;
	private static final int LINE_HEIGHT = 10;
	private static final int SCROLL_STEP = LINE_HEIGHT * 2;
	private static final int COL_VERSION = 0xFFFFD24F;
	private static final int COL_BODY = 0xFFCCCCCC;
	private static final int COL_BULLET = 0xFF7FD98A;

	/** One pre-wrapped visual row: text at an indent, in a color, advancing y by its gap. */
	private record Line(String text, int indent, int color, int gapAfter) {
	}

	private final List<PatchNotes.Entry> entries;
	private final List<Line> lines = new ArrayList<>();
	private int contentHeight;
	private double scroll;

	public PatchNotesScreen(List<PatchNotes.Entry> entries) {
		super(Component.literal("Cycle: Reborn — Patch Notes"));
		this.entries = entries;
	}

	@Override
	protected void init() {
		this.addRenderableWidget(Button.builder(Component.literal("Close"), b -> onClose())
				.bounds(this.width / 2 - 50, this.height - 28, 100, 20).build());
		buildLines();
		scroll = 0;
	}

	/** Flattens the entries into wrapped rows once per (re)layout, so rendering is a plain loop. */
	private void buildLines() {
		lines.clear();
		int bulletIndent = this.font.width("• ");
		for (PatchNotes.Entry entry : entries) {
			lines.add(new Line("Version " + entry.version()
					+ (entry.date().isEmpty() ? "" : "  ·  " + entry.date()), 0, COL_VERSION, 4));
			for (String change : entry.changes()) {
				List<String> wrapped = wrap(change, PANEL_WIDTH - bulletIndent - 8);
				for (int i = 0; i < wrapped.size(); i++) {
					boolean first = i == 0;
					boolean last = i == wrapped.size() - 1;
					// The bullet sits on the first row; continuation rows hang at the bullet indent.
					lines.add(new Line((first ? "• " : "") + wrapped.get(i),
							first ? 0 : bulletIndent, first ? COL_BULLET : COL_BODY, last ? 2 : 0));
				}
			}
			lines.add(new Line("", 0, COL_BODY, 6)); // breathing room between releases
		}
		contentHeight = lines.stream().mapToInt(l -> LINE_HEIGHT + l.gapAfter()).sum();
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		int left = this.width / 2 - PANEL_WIDTH / 2;
		int top = panelTop();
		int bottom = panelBottom();

		graphics.centeredText(this.font, this.title, this.width / 2, 12, 0xFFFFFFFF);
		graphics.fill(left - 8, top - 6, left + PANEL_WIDTH + 8, bottom + 6, 0x90000000);

		graphics.enableScissor(left - 8, top, left + PANEL_WIDTH + 8, bottom);
		int y = top + 2 - (int) scroll;
		for (Line line : lines) {
			// Rows outside the scissor window still cost layout, so skip them outright.
			if (y > -LINE_HEIGHT + top && y < bottom && !line.text().isEmpty()) {
				graphics.text(this.font, Component.literal(line.text()),
						left + line.indent(), y, line.color(), true);
			}
			y += LINE_HEIGHT + line.gapAfter();
		}
		graphics.disableScissor();

		int viewHeight = bottom - top;
		if (contentHeight > viewHeight) {
			// Slim scrollbar hugging the panel's right edge.
			int barX = left + PANEL_WIDTH + 4;
			int barHeight = Math.max(12, viewHeight * viewHeight / contentHeight);
			int barY = top + (int) ((viewHeight - barHeight) * scroll / maxScroll());
			graphics.fill(barX, top, barX + 2, bottom, 0x40FFFFFF);
			graphics.fill(barX, barY, barX + 2, barY + barHeight, 0xC0FFFFFF);
		}
	}

	private int panelTop() {
		return 30;
	}

	private int panelBottom() {
		return this.height - 38;
	}

	private double maxScroll() {
		return Math.max(0, contentHeight - (panelBottom() - panelTop()));
	}

	private void scrollBy(double amount) {
		scroll = Math.clamp(scroll + amount, 0, maxScroll());
	}

	@Override
	public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		scrollBy(-scrollY * SCROLL_STEP);
		return true;
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		int page = panelBottom() - panelTop() - LINE_HEIGHT;
		switch (event.key()) {
			case GLFW.GLFW_KEY_UP -> scrollBy(-SCROLL_STEP);
			case GLFW.GLFW_KEY_DOWN -> scrollBy(SCROLL_STEP);
			case GLFW.GLFW_KEY_PAGE_UP -> scrollBy(-page);
			case GLFW.GLFW_KEY_PAGE_DOWN -> scrollBy(page);
			case GLFW.GLFW_KEY_HOME -> scroll = 0;
			case GLFW.GLFW_KEY_END -> scroll = maxScroll();
			default -> {
				return super.keyPressed(event);
			}
		}
		return true;
	}

	/** Greedy word wrap against the real font metrics; an explicit {@code \n} forces a hard break. */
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
			lines.add(line.toString());
		}
		return lines;
	}

	@Override
	public void onClose() {
		PatchNotes.markSeen();
		super.onClose();
	}

	@Override
	public void removed() {
		// Also covers the screen being replaced (death screen, disconnect) rather than closed.
		PatchNotes.markSeen();
		super.removed();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
