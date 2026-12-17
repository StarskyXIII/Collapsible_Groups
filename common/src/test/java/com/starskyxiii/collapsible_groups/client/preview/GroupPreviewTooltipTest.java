package com.starskyxiii.collapsible_groups.client.preview;

import com.starskyxiii.collapsible_groups.config.TooltipPreviewMode;
import com.starskyxiii.collapsible_groups.i18n.ModTranslationKeys;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.network.chat.TextColor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GroupPreviewTooltipTest {

	@Test
	void nameLineUsesGivenNameColor() {
		GroupPreviewTooltip.Result result = GroupPreviewTooltip.build(
			"My Group", 0x112233, 3, 0, 0, false, List.of());

		Component name = result.lines().get(0);
		TextColor color = name.getStyle().getColor();
		assertNotNull(color);
		assertEquals(0x112233, color.getValue());
		assertEquals("My Group", name.getString());
	}

	@Test
	void collapsedIncludesPreviewVisualWithExpandHint() {
		GroupPreviewTooltip.Result result = GroupPreviewTooltip.build(
			"G", 0xFFFFFF, 1, 0, 0, false,
			List.of(GroupPreviewEntry.ofRenderer((graphics, x, y) -> {})));

		// name + count + action hint.
		assertEquals(3, result.lines().size());
		assertTrue(result.visual().isPresent(), "collapsed header shows the preview grid");
		assertTrue(result.visual().orElseThrow() instanceof PreviewTooltipComponent);
	}

	@Test
	void expandedOmitsPreviewVisual() {
		GroupPreviewTooltip.Result result = GroupPreviewTooltip.build(
			"G", 0xFFFFFF, 1, 2, 3, true, List.of());

		assertFalse(result.visual().isPresent(), "expanded header has no preview grid");
	}

	@ParameterizedTest
	@CsvSource({
		"ALWAYS, false, false, true, false",
		"SHIFT, false, true, true, false",
		"SHIFT, false, false, false, true",
		"NEVER, false, true, false, false",
		"SHIFT, true, false, false, false",
		"ALWAYS, true, true, false, false"
	})
	void onlyVisibleGridsFetchEntries(TooltipPreviewMode mode, boolean expanded, boolean shiftDown,
	                                  boolean grid, boolean hint) {
		var result = GroupPreviewTooltip.build("Group", 0xFFFFFF, 1, 0, 0, expanded,
			GroupPreviewTooltip.Visibility.resolve(expanded, mode, shiftDown), () -> {
				assertTrue(grid, "hidden tooltip must not fetch preview entries");
				return List.of();
			});

		assertEquals(grid, result.visual().isPresent());
		assertEquals(hint ? 4 : 3, result.lines().size());
		var action = (TranslatableContents) result.lines().get(2).getContents();
		assertEquals(expanded ? ModTranslationKeys.TOOLTIP_COLLAPSE : ModTranslationKeys.TOOLTIP_EXPAND, action.getKey());
		if (hint) {
			Component line = result.lines().get(3);
			assertEquals(ModTranslationKeys.TOOLTIP_PREVIEW_SHIFT, ((TranslatableContents) line.getContents()).getKey());
			assertEquals(TextColor.fromLegacyFormat(ChatFormatting.GRAY), line.getStyle().getColor());
			assertTrue(line.getStyle().isItalic());
		}
	}

	@Test
	void countLabelEmptyWhenAllZero() {
		Component label = GroupPreviewTooltip.buildCountLabel(0, 0, 0);
		assertEquals("", label.getString());
	}
}
