package com.starskyxiii.collapsible_groups.client.widget;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;

import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class ColorPickerPressTest {
    @Test void hexEditCancelsHeldConfirmEvenWhenReplacementRestoresValidity() throws Exception {
        var font = new Font(id -> { throw new AssertionError("Unexpected glyph lookup"); }, false) {
            @Override public String plainSubstrByWidth(String text, int width) { return text; }
            @Override public String plainSubstrByWidth(String text, int width, boolean backwards) { return text; }
        };
        var color = new AtomicInteger();
        var picker = new ColorPicker(font, Component.empty(), 0xFF123456, true,
            color::set, () -> fail("Unexpected cancel"), new EditorChrome.Rect(0, 0, 282, 212));
        var hexField = ColorPicker.class.getDeclaredField("hex");
        hexField.setAccessible(true);
        var hex = (EditBox) hexField.get(picker);
        // The picker has bounds (8, 8) to (274, 204) in this available area.
        double confirmX = 148, confirmY = 177;

        picker.mouseClicked(confirmX, confirmY, 0);
        assertTrue(hex.isFocused());
        // Backspace calls this edit operation after reading the live keyboard modifiers.
        hex.deleteChars(-1);
        assertEquals("#12345", hex.getValue());
        picker.charTyped('7', 0);
        assertEquals(0xFF123457, color.get());
        picker.mouseReleased(confirmX, confirmY, 0);
        assertTrue(picker.isOpen(), "The old press must not confirm the edited color");

        picker.mouseClicked(confirmX, confirmY, 0);
        hex.moveCursorToStart();
        picker.mouseReleased(confirmX, confirmY, 0);
        assertFalse(picker.isOpen(), "Moving the caret must preserve a fresh Confirm press");
    }
}
