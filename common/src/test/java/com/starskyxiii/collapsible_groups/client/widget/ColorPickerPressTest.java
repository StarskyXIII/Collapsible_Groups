package com.starskyxiii.collapsible_groups.client.widget;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ColorPickerPressTest {
	private static final int CONFIRM_X = 160;
	private static final int CONFIRM_Y = 185;
	private final AtomicInteger changedColor = new AtomicInteger();
	private final ColorPicker picker = new ColorPicker(new Font(id -> null, false) {
		@Override
		public String plainSubstrByWidth(String text, int width) {
			return text;
		}

		@Override
		public String plainSubstrByWidth(String text, int width, boolean backwards) {
			return text;
		}
	}, Component.empty(), 0xFF112233, false, changedColor::set, () -> {},
		new EditorChrome.Rect(0, 0, 282, 212));

	@Test
	void deletingTwoHexDigitsInvalidatesHeldConfirmEvenWhenValueBecomesValidAgain() throws Exception {
		var hex = hexField();
		assertTrue(hex.isFocused());
		assertEquals("#FF112233", hex.getValue());
		picker.mouseClicked(CONFIRM_X, CONFIRM_Y, 0);
		// EditBox Backspace delegates here when Control is up. This avoids polling GLFW in a headless test.
		hex.deleteChars(-1);
		assertEquals("#FF11223", hex.getValue());
		hex.deleteChars(-1);
		assertEquals("#FF1122", hex.getValue());
		assertEquals(0xFFFF1122, changedColor.get());
		picker.mouseReleased(CONFIRM_X, CONFIRM_Y, 0);
		assertTrue(picker.isOpen());

		picker.mouseClicked(CONFIRM_X, CONFIRM_Y, 0);
		picker.mouseReleased(CONFIRM_X, CONFIRM_Y, 0);
		assertFalse(picker.isOpen());
	}

	@Test
	void movingHexCursorWithoutEditingPreservesHeldConfirm() throws Exception {
		picker.mouseClicked(CONFIRM_X, CONFIRM_Y, 0);
		hexField().moveCursorToStart(false);
		picker.mouseReleased(CONFIRM_X, CONFIRM_Y, 0);
		assertFalse(picker.isOpen());
	}

	private EditBox hexField() throws Exception {
		var field = ColorPicker.class.getDeclaredField("hex");
		field.setAccessible(true);
		return (EditBox) field.get(picker);
	}
}
