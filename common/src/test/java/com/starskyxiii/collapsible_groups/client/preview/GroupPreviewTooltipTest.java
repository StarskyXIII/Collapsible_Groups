package com.starskyxiii.collapsible_groups.client.preview;

import com.starskyxiii.collapsible_groups.config.TooltipPreviewMode;
import com.starskyxiii.collapsible_groups.i18n.ModTranslationKeys;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.TextColor;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

class GroupPreviewTooltipTest {

	@Test
	void nameLineUsesGivenNameColor() {
		GroupPreviewTooltip.Result result = GroupPreviewTooltip.build(
			"My Group", 0x112233, 3, 0, 0, false, TooltipPreviewMode.ALWAYS, false, List::of);

		Component name = result.lines().get(0);
		TextColor color = name.getStyle().getColor();
		assertNotNull(color);
		assertEquals(0x112233, color.getValue());
		assertEquals("My Group", name.getString());
	}

	@Test
	void collapsedIncludesPreviewVisualWithExpandHint() {
		GroupPreviewTooltip.Result result = GroupPreviewTooltip.build(
			"G", 0xFFFFFF, 1, 0, 0, false, TooltipPreviewMode.ALWAYS, false,
			() -> List.of(GroupPreviewEntry.ofRenderer((graphics, x, y) -> {})));

		// name + count + action hint.
		assertEquals(3, result.lines().size());
		assertTrue(result.visual().isPresent(), "collapsed header shows the preview grid");
		assertTrue(result.visual().orElseThrow() instanceof PreviewTooltipComponent);
	}

	@Test
	void expandedOmitsPreviewVisual() {
		GroupPreviewTooltip.Result result = GroupPreviewTooltip.build(
			"G", 0xFFFFFF, 1, 2, 3, true, TooltipPreviewMode.SHIFT, false, () -> fail("Expanded grid fetched"));

		assertFalse(result.visual().isPresent(), "expanded header has no preview grid");
		assertEquals(3, result.lines().size());
	}

	@Test
	void shiftModeDefersEntriesAndAddsAStyledHintUntilShiftIsHeld() {
		var unheld = GroupPreviewTooltip.build("G", 0xFFFFFF, 1, 0, 0, false, TooltipPreviewMode.SHIFT,
			false, () -> fail("Unheld Shift fetched preview entries"));
		assertTrue(unheld.visual().isEmpty());
		assertEquals(4, unheld.lines().size());
		Component hint = unheld.lines().getLast();
		assertEquals(ModTranslationKeys.TOOLTIP_PREVIEW_SHIFT, ((TranslatableContents) hint.getContents()).getKey());
		assertEquals(TextColor.fromLegacyFormat(ChatFormatting.GRAY), hint.getStyle().getColor());
		assertTrue(hint.getStyle().isItalic());

		var held = GroupPreviewTooltip.build("G", 0xFFFFFF, 1, 0, 0, false, TooltipPreviewMode.SHIFT, true, List::of);
		assertTrue(held.visual().isPresent());
		assertEquals(3, held.lines().size());
	}

	@Test
	void neverModeOmitsGridAndShiftHintEvenWhileShiftIsHeld() {
		var result = GroupPreviewTooltip.build("G", 0xFFFFFF, 1, 0, 0, false, TooltipPreviewMode.NEVER,
			true, () -> fail("Never fetched preview entries"));
		assertTrue(result.visual().isEmpty());
		assertEquals(3, result.lines().size());
	}

	@Test
	void countLabelEmptyWhenAllZero() {
		Component label = GroupPreviewTooltip.buildCountLabel(0, 0, 0);
		assertEquals("", label.getString());
	}
}
