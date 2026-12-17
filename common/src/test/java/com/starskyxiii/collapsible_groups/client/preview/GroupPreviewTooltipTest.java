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
import java.util.concurrent.atomic.AtomicInteger;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GroupPreviewTooltipTest {

	@Test
	void nameLineUsesGivenNameColor() {
		GroupPreviewTooltip.Result result = GroupPreviewTooltip.build(
			"My Group", 0x112233, 3, 0, 0, false, GroupPreviewTooltip.Preview.GRID, List::of);

		Component name = result.lines().get(0);
		TextColor color = name.getStyle().getColor();
		assertNotNull(color);
		assertEquals(0x112233, color.getValue());
		assertEquals("My Group", name.getString());
	}

	@ParameterizedTest
	@CsvSource({
		"ALWAYS, false, false, true, false",
		"SHIFT, true, false, true, false",
		"SHIFT, false, false, false, true",
		"NEVER, true, false, false, false",
		"ALWAYS, false, true, false, false",
		"SHIFT, false, true, false, false",
		"SHIFT, true, true, false, false"
	})
	void gridAndHintFollowMode(TooltipPreviewMode mode, boolean shiftDown, boolean expanded,
	                           boolean grid, boolean hint) {
		var preview = GroupPreviewTooltip.Preview.resolve(expanded, mode, shiftDown);
		var fetches = new AtomicInteger();
		var result = GroupPreviewTooltip.build("G", 0xFFFFFF, 1, 0, 0, expanded, preview, () -> {
			fetches.incrementAndGet();
			return List.of(GroupPreviewEntry.ofRenderer((graphics, x, y) -> {}));
		});
		assertEquals(grid, result.visual().isPresent());
		assertEquals(grid ? 1 : 0, fetches.get());
		assertEquals(hint ? 4 : 3, result.lines().size());
		String actionKey = expanded ? ModTranslationKeys.TOOLTIP_COLLAPSE : ModTranslationKeys.TOOLTIP_EXPAND;
		assertEquals(actionKey, assertInstanceOf(TranslatableContents.class, result.lines().get(2).getContents()).getKey());
		if (hint) {
			var line = result.lines().get(3);
			assertEquals(ModTranslationKeys.TOOLTIP_PREVIEW_SHIFT,
				assertInstanceOf(TranslatableContents.class, line.getContents()).getKey());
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
