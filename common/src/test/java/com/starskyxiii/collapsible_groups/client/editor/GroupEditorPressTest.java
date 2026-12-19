package com.starskyxiii.collapsible_groups.client.editor;

import com.starskyxiii.collapsible_groups.client.editor.model.EditorShellMode;
import com.starskyxiii.collapsible_groups.client.widget.ColorPicker;
import com.starskyxiii.collapsible_groups.client.widget.CompatEditBox;
import com.starskyxiii.collapsible_groups.client.widget.ConfirmDialog;
import com.starskyxiii.collapsible_groups.client.widget.EditorChrome;
import com.starskyxiii.collapsible_groups.client.widget.EditorShellLayout;
import com.starskyxiii.collapsible_groups.client.widget.InputEvents;
import com.starskyxiii.collapsible_groups.client.widget.SwitchHoverState;
import com.starskyxiii.collapsible_groups.group.filter.GroupFilterRuleDraft.NodeKind;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.input.CharacterEvent;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.ArrayList;

import static org.junit.jupiter.api.Assertions.*;

class GroupEditorPressTest {
	private final EditorShellLayout shell = EditorShellLayout.compute(800, 600, false, 0);
	private GroupEditorScreen screen;
	private GroupEditorState state;
	private EditorRulesPanel rules;
	private int ruleChanges;
	private final Font font = new Font(null) {
		@Override public int width(String text) { return text.length() * 3; }

		@Override public String plainSubstrByWidth(String text, int width) {
			return plainSubstrByWidth(text, width, false);
		}

		@Override public String plainSubstrByWidth(String text, int width, boolean reverse) {
			int length = Math.min(text.length(), Math.max(0, width / 3));
			return reverse ? text.substring(text.length() - length) : text.substring(0, length);
		}
	};

	@BeforeEach
	void setUp() throws Exception {
		screen = new GroupEditorScreen(null, null, null, false, null);
		screen.width = 800;
		screen.height = 600;
		state = (GroupEditorState) field("state").get(screen);
		rules = new EditorRulesPanel(state, font, () -> ruleChanges++, null, null);
		field("shell").set(screen, shell);
		field("activeMode").set(screen, EditorShellMode.RULES);
		field("rulesPanel").set(screen, rules);
		field("rightPanel").set(screen, new EditorRightPanel(state, () -> {}));
		field("settingsPanel").set(screen, new EditorSettingsPanel(state, font, () -> {}, List::of, new SwitchHoverState<>()));
		field("dirty").setBoolean(screen, true);
	}

	@Test
	void editorAndDialogButtonsSurviveKeyRepeatsAndWheel() throws Exception {
		var cancel = shell.cancelButton();
		double x = cancel.x() + 1, y = cancel.y() + 1;
		assertTrue(screen.mouseClicked(mouse(x, y), false));
		unrelatedKeys();
		screen.mouseScrolled(x, y, 0, 1);
		screen.mouseReleased(mouse(x, y));
		assertTrue(dialogOpen());

		var keepEditing = ConfirmDialog.secondaryButton(screen.width, screen.height);
		x = keepEditing.x() + 1;
		y = keepEditing.y() + 1;
		assertTrue(screen.mouseClicked(mouse(x, y), false));
		assertTrue(unrelatedKeys());
		assertTrue(screen.mouseScrolled(x, y, 0, 1));
		screen.mouseReleased(mouse(x, y));
		assertFalse(dialogOpen());
	}

	@Test
	void dialogDragOutAndEscapeCancelWithoutClickThrough() throws Exception {
		var keepEditing = ConfirmDialog.secondaryButton(screen.width, screen.height);
		double x = keepEditing.x() + 1, y = keepEditing.y() + 1;
		assertTrue(screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE, 0, 0)));
		assertTrue(screen.mouseClicked(mouse(x, y), false));
		assertTrue(screen.mouseDragged(mouse(0, 0), -x, -y));
		screen.mouseReleased(mouse(x, y));
		assertTrue(dialogOpen());

		assertTrue(screen.mouseClicked(mouse(x, y), false));
		assertTrue(screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE, 0, 0)));
		assertTrue(screen.mouseReleased(mouse(x, y)));
		assertFalse(dialogOpen());
	}

	@Test
	void rulesDeleteSurvivesUnrelatedInputAndExecutesOnce() throws Exception {
		state.insertRuleRelative(NodeKind.ID);
		initRules(200);
		var list = rulesList();
		double x = deleteX(list), y = list.y() + 12;
		assertTrue(screen.mouseClicked(mouse(x, y), false));
		unrelatedKeys();
		assertTrue(screen.mouseScrolled(x, y, 0, 1));
		assertTrue(screen.mouseReleased(mouse(x, y)));
		assertEquals(1, ruleChanges);
		screen.mouseReleased(mouse(x, y));
		assertEquals(1, ruleChanges);
	}

	@Test
	void scrollingRulesAwayAndBackCancelsHeldRowButton() throws Exception {
		state.insertRuleRelative(NodeKind.ALL);
		for (int i = 0; i < 5; i++) state.insertRuleRelative(NodeKind.ID);
		initRules(65);
		var list = rulesList();
		double x = deleteX(list), y = list.y() + 12;
		assertTrue(screen.mouseClicked(mouse(x, y), false));
		assertTrue(screen.mouseScrolled(x, y, 0, -1));
		assertTrue(screen.mouseScrolled(x, y, 0, 1));
		screen.mouseReleased(mouse(x, y));
		assertEquals(0, ruleChanges);
	}

	@Test
	void colorConfirmPressIsInvalidatedWhenHexChangesThroughAnInvalidValue() throws Exception {
		var changes = new ArrayList<Integer>();
		var picker = new ColorPicker(font, Component.empty(), 0x80123456, false, changes::add,
			() -> fail("Unexpected color cancellation"), new EditorChrome.Rect(0, 0, 282, 212));
		var hex = (CompatEditBox) field(ColorPicker.class, "hex").get(picker);
		focusTextField(hex);
		var bounds = (EditorChrome.Rect) field(ColorPicker.class, "bounds").get(picker);
		double x = bounds.right() - 126, y = bounds.bottom() - 27;

		assertTrue(picker.mouseClicked(x, y, 0));
		assertTrue(picker.keyPressed(GLFW.GLFW_KEY_BACKSPACE, 0, 0));
		assertEquals("#8012345", hex.getValue());
		assertTrue(changes.isEmpty());
		assertTrue(picker.keyPressed(GLFW.GLFW_KEY_BACKSPACE, 0, 0));
		assertEquals(List.of(0x80801234), changes);
		assertTrue(picker.mouseReleased(x, y, 0));
		assertTrue(picker.isOpen());

		picker.mouseClicked(x, y, 0);
		picker.mouseReleased(x, y, 0);
		assertFalse(picker.isOpen());
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void itemNamespaceCancelSurvivesTypingOrDeferredRefilter(boolean refilter) throws Exception {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		initRules(300);
		var node = state.insertRuleRelative(NodeKind.NAMESPACE);
		node.setIngredientType("item");
		node.setPrimaryValue("minecraft");
		assertTrue(state.beginRuleEdit(node));
		var begin = EditorRulesPanel.class.getDeclaredMethod("beginEditor", node.getClass(), boolean.class);
		begin.setAccessible(true);
		begin.invoke(rules, node, false);

		var search = (CompatEditBox) field(EditorRulesPanel.class, "pickerSearch").get(rules);
		focusTextField(search);
		var modalRect = EditorRulesPanel.class.getDeclaredMethod("pickerModalRect");
		modalRect.setAccessible(true);
		var cancelRect = EditorRulesPanel.class.getDeclaredMethod("pickerCancelRect", EditorChrome.Rect.class);
		cancelRect.setAccessible(true);
		var cancel = (EditorChrome.Rect) cancelRect.invoke(rules, modalRect.invoke(rules));
		var button = mouse(cancel.x() + 1, cancel.y() + 1);

		if (refilter) typeRepeatedA();
		assertTrue(screen.mouseClicked(button, false));
		if (refilter) {
			// Run the deferred filter body without relying on a render frame or a clock delay.
			var applyFilter = EditorRulesPanel.class.getDeclaredMethod("refilterPicker");
			applyFilter.setAccessible(true);
			applyFilter.invoke(rules);
		} else {
			typeRepeatedA();
		}
		assertEquals("aa", search.getValue());
		assertTrue(screen.mouseReleased(button));
		assertFalse(rules.isModalOpen());
		assertFalse(state.hasRuleEditTransaction());
	}

	private void typeRepeatedA() {
		for (int i = 0; i < 2; i++) {
			assertTrue(screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_A, 0, 0)));
			assertTrue(InputEvents.withModifiers(0, () -> screen.charTyped(new CharacterEvent('a'))));
		}
	}

	private static void focusTextField(CompatEditBox field) throws Exception {
		// Editable widgets notify the client IME in setFocused. Exercise their input path headlessly.
		field(AbstractWidget.class, "focused").setBoolean(field, true);
	}

	private void initRules(int height) {
		rules.init(30, shell.contentTitle().bottom() + 8, 300, height);
	}

	private boolean unrelatedKeys() {
		var key = new KeyEvent(GLFW.GLFW_KEY_A, 0, 0);
		screen.keyPressed(key);
		return screen.keyPressed(key);
	}

	private boolean dialogOpen() throws Exception {
		return field("discardDialogOpen").getBoolean(screen);
	}

	private static MouseButtonEvent mouse(double x, double y) {
		return new MouseButtonEvent(x, y, new MouseButtonInfo(0, 0));
	}

	private EditorChrome.Rect rulesList() throws Exception {
		var method = EditorRulesPanel.class.getDeclaredMethod("listRect");
		method.setAccessible(true);
		return (EditorChrome.Rect) method.invoke(rules);
	}

	private int deleteX(EditorChrome.Rect list) throws Exception {
		var method = EditorRulesPanel.class.getDeclaredMethod("deleteButtonX", EditorChrome.Rect.class);
		method.setAccessible(true);
		return (int) method.invoke(rules, list) + 1;
	}

	private static java.lang.reflect.Field field(String name) throws Exception {
		return field(GroupEditorScreen.class, name);
	}

	private static java.lang.reflect.Field field(Class<?> owner, String name) throws Exception {
		var field = owner.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}
}
