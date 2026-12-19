package com.starskyxiii.collapsible_groups.client.editor;

import com.starskyxiii.collapsible_groups.client.editor.model.EditorShellMode;
import com.starskyxiii.collapsible_groups.client.widget.ConfirmDialog;
import com.starskyxiii.collapsible_groups.client.widget.EditorChrome;
import com.starskyxiii.collapsible_groups.client.widget.EditorShellLayout;
import com.starskyxiii.collapsible_groups.client.widget.SwitchHoverState;
import com.starskyxiii.collapsible_groups.group.filter.GroupFilterRuleDraft.NodeKind;
import net.minecraft.client.gui.Font;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.lwjgl.glfw.GLFW;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class GroupEditorPressTest {
	private final EditorShellLayout shell = EditorShellLayout.compute(800, 600, false, 0);
	private GroupEditorScreen screen;
	private GroupEditorState state;
	private EditorRulesPanel rules;
	private int ruleChanges;

	@BeforeEach
	void setUp() throws Exception {
		screen = new GroupEditorScreen(null, null, null, false, null);
		screen.width = 800;
		screen.height = 600;
		state = (GroupEditorState) field("state").get(screen);
		Font font = new Font(null) {
			@Override public int width(String text) { return text.length() * 3; }
		};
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
		var field = GroupEditorScreen.class.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}
}
