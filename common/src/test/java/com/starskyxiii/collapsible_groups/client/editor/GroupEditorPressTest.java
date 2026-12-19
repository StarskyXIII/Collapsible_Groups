package com.starskyxiii.collapsible_groups.client.editor;

import com.starskyxiii.collapsible_groups.client.editor.model.EditorShellMode;
import com.starskyxiii.collapsible_groups.client.widget.ConfirmDialog;
import com.starskyxiii.collapsible_groups.client.widget.EditorChrome;
import com.starskyxiii.collapsible_groups.client.widget.EditorShellLayout;
import com.starskyxiii.collapsible_groups.client.widget.SwitchHoverState;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.lwjgl.glfw.GLFW.*;

class GroupEditorPressTest {
	private GroupEditorScreen screen;
	private EditorShellLayout shell;
	private EditorRulesPanel rules;

	@BeforeAll static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@BeforeEach void setUp() throws Exception {
		// Initialize the input surfaces without constructing a Minecraft client.
		screen = new GroupEditorScreen(null, null);
		screen.width = 800;
		screen.height = 480;
		shell = EditorShellLayout.compute(screen.width, screen.height);
		var state = (GroupEditorState) field("state").get(screen);
		var search = new EditorItemSearchSession();
		var font = new Font(id -> { throw new AssertionError("Unexpected glyph lookup"); }, false) {
			@Override public int width(String text) { return text.length() * 6; }
		};
		rules = new EditorRulesPanel(state, font, () -> {}, List::of, search);
		field("shell").set(screen, shell);
		field("layout").set(screen, shell.panelLayout());
		field("leftPanel").set(screen, new EditorLeftPanel(state, () -> {}, search));
		field("rightPanel").set(screen, new EditorRightPanel(state, () -> {}));
		field("settingsPanel").set(screen,
			new EditorSettingsPanel(state, font, () -> {}, List::of, new SwitchHoverState<>()));
		field("rulesPanel").set(screen, rules);
		field("dirty").setBoolean(screen, true);
		var initRules = GroupEditorScreen.class.getDeclaredMethod("initRulesPanel");
		initRules.setAccessible(true);
		initRules.invoke(screen);
	}

	@Test void editorAndConfirmationButtonsSurviveRepeatedKeysAndScroll() throws Exception {
		var cancel = shell.cancelButton();
		screen.mouseClicked(cancel.x() + 1, cancel.y() + 1, 0);
		unrelatedInput(cancel.x() + 1, cancel.y() + 1);
		release(cancel.x() + 1, cancel.y() + 1);
		assertTrue(dialogOpen());

		var stay = ConfirmDialog.secondaryButton(screen.width, screen.height);
		screen.mouseClicked(stay.x() + 1, stay.y() + 1, 0);
		unrelatedInput(stay.x() + 1, stay.y() + 1);
		assertTrue(release(stay.x() + 1, stay.y() + 1));
		assertFalse(dialogOpen());
		assertFalse(release(stay.x() + 1, stay.y() + 1));
		assertFalse(dialogOpen());
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void dialogDragOutAndEscapeCancelTheHeldButton(boolean escape) throws Exception {
		screen.keyPressed(GLFW_KEY_ESCAPE, 0, 0);
		assertTrue(dialogOpen());
		var stay = ConfirmDialog.secondaryButton(screen.width, screen.height);
		double x = stay.x() + 1, y = stay.y() + 1;
		screen.mouseClicked(x, y, 0);
		if (escape) {
			screen.keyPressed(GLFW_KEY_ESCAPE, 0, 0);
			assertFalse(dialogOpen());
			screen.keyPressed(GLFW_KEY_ESCAPE, 0, 0);
		} else {
			screen.mouseDragged(x, y - 30, 0, 0, -30);
		}
		release(x, y);
		assertTrue(dialogOpen());
	}

	@Test void rulesButtonSurvivesUnrelatedInputAndDragOutCancels() throws Exception {
		field("activeMode").set(screen, EditorShellMode.RULES);
		var button = EditorRulesPanel.class.getDeclaredMethod("addConditionRect");
		button.setAccessible(true);
		var rect = (EditorChrome.Rect) button.invoke(rules);
		double x = rect.x() + 1, y = rect.y() + 1;

		screen.mouseClicked(x, y, 0);
		screen.mouseDragged(x, y - 30, 0, 0, -30);
		release(x, y);
		assertFalse(rules.isModalOpen());

		screen.mouseClicked(x, y, 0);
		unrelatedInput(x, y);
		assertTrue(release(x, y));
		assertTrue(rules.isModalOpen());
		assertTrue(release(x, y));
		assertTrue(rules.isModalOpen());
		screen.keyPressed(GLFW_KEY_ESCAPE, 0, 0);
		assertFalse(rules.isModalOpen());
		assertFalse(dialogOpen());
	}

	private void unrelatedInput(double x, double y) {
		for (int i = 0; i < 3; i++) screen.keyPressed(GLFW_KEY_A, 0, 0);
		screen.mouseScrolled(x, y, 1);
	}

	private boolean dialogOpen() throws Exception {
		return field("discardDialogOpen").getBoolean(screen);
	}

	private boolean release(double x, double y) throws Exception {
		// The public wrapper records the client screen in its performance trace.
		var method = GroupEditorScreen.class.getDeclaredMethod("handleEditorRelease",
			double.class, double.class, int.class);
		method.setAccessible(true);
		return (boolean) method.invoke(screen, x, y, 0);
	}

	private static java.lang.reflect.Field field(String name) throws Exception {
		var field = GroupEditorScreen.class.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}
}
