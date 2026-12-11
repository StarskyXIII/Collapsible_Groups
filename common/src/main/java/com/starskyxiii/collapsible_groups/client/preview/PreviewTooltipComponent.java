package com.starskyxiii.collapsible_groups.client.preview;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.world.inventory.tooltip.TooltipComponent;

import java.util.List;

/**
 * Displays a limited grid of item, fluid, and generic previews with a remaining-entry count.
 *
 * @param entries the entries available for display
 * @param totalEntries the entry count before limiting the preview
 */
public record PreviewTooltipComponent(List<GroupPreviewEntry> entries, int totalEntries) implements TooltipComponent, ClientTooltipComponent {
	public PreviewTooltipComponent {
		entries = List.copyOf(entries);
	}

	/**
	 * Creates a preview from the full list of entries.
	 *
	 * @param entries the entries to preview
	 */
	public PreviewTooltipComponent(List<GroupPreviewEntry> entries) {
		this(entries, entries.size());
	}

	public ClientTooltipComponent createRenderer() {
		return this;
	}

	private static final int INGREDIENT_SIZE = 18;
	private static final int INGREDIENT_PADDING = 1;
	private static final int MAX_PER_LINE = 10;
	private static final int MAX_LINES = 3;
	/** Maximum number of entries shown in the preview grid. */
	public static final int MAX_ENTRIES = MAX_PER_LINE * MAX_LINES;

	@Override
	public int getHeight(Font font) {
		return layout().height(INGREDIENT_SIZE, INGREDIENT_PADDING);
	}

	@Override
	public int getWidth(Font font) {
		return layout().width(INGREDIENT_SIZE, INGREDIENT_PADDING);
	}

	@Override
	public void extractImage(Font font, int x, int y, int width, int height, GuiGraphicsExtractor guiGraphics) {
		PreviewTooltipLayout layout = layout();
		drawEntries(guiGraphics, x, y, layout);
		if (!layout.hasOverflow()) return;

		String countString = "+" + layout.overflowDisplayCount();
		int textHeight = font.lineHeight - 1;
		int textWidth = font.width(countString);
		int textCenterX = x + (MAX_PER_LINE - 1) * INGREDIENT_SIZE + ((INGREDIENT_SIZE - textWidth) / 2);
		int textCenterY = y + (MAX_LINES - 1) * INGREDIENT_SIZE + ((INGREDIENT_SIZE - textHeight) / 2);
		guiGraphics.text(font, countString, textCenterX, textCenterY, 0xFFAAAAAA, false);
	}

	private void drawEntries(GuiGraphicsExtractor guiGraphics, int x, int y, PreviewTooltipLayout layout) {
		for (int i = 0; i < entries.size() && i < layout.drawCount(); i++) {
			entries.get(i).render(guiGraphics,
				x + layout.column(i) * INGREDIENT_SIZE + INGREDIENT_PADDING,
				y + layout.row(i) * INGREDIENT_SIZE + INGREDIENT_PADDING);
		}
	}

	PreviewTooltipLayout layout() {
		return PreviewTooltipLayout.compute(totalEntries, MAX_PER_LINE, MAX_LINES);
	}
}
