package com.starskyxiii.collapsible_groups.client.editor;

import com.starskyxiii.collapsible_groups.client.editor.model.EditorShellMode;
import com.starskyxiii.collapsible_groups.client.widget.CommandPress;
import com.starskyxiii.collapsible_groups.client.widget.ConfirmDialog;
import com.starskyxiii.collapsible_groups.client.widget.EditorChrome;
import com.starskyxiii.collapsible_groups.client.widget.EditorShellLayout;
import net.minecraft.SharedConstants;
import net.minecraft.client.gui.Font;
import net.minecraft.server.Bootstrap;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.lwjgl.glfw.GLFW;

import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GroupEditorScreenPressTest {
	private GroupEditorScreen screen;
	private EditorShellLayout shell;
	private EditorRulesPanel rules;
	private Method release;

	@BeforeAll
	static void bootstrap() {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
	}

	@BeforeEach
	void createHeadlessEditor() throws Exception {
		screen = new GroupEditorScreen(null, null);
		screen.width = 800;
		screen.height = 600;
		shell = EditorShellLayout.compute(screen.width, screen.height, false, 0);
		field("shell").set(screen, shell);
		field("layout").set(screen, shell.panelLayout());
		field("dirty").setBoolean(screen, true);
		var state = (GroupEditorState) field("state").get(screen);
		field("leftPanel").set(screen, new EditorLeftPanel(state, () -> {}, null));
		field("rightPanel").set(screen, new EditorRightPanel(state, () -> {}));
		field("settingsPanel").set(screen, new EditorSettingsPanel(state, null, () -> {}, List::of, null));
		var font = new Font(id -> null, false) {
			@Override
			public int width(String text) {
				return text.length() * 6;
			}
		};
		rules = new EditorRulesPanel(state, font, () -> {}, List::of, null);
		rules.init(100, 100, 500, 350);
		field("rulesPanel").set(screen, rules);
		// Exercise the release dispatch without the live Minecraft performance trace.
		release = GroupEditorScreen.class.getDeclaredMethod("handleEditorRelease", double.class, double.class, int.class);
		release.setAccessible(true);
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void dialogButtonSurvivesInterveningInput(boolean scroll) throws Exception {
		screen.onClose();
		var button = ConfirmDialog.secondaryButton(screen.width, screen.height);
		assertTrue(screen.mouseClicked(button.x(), button.y(), 0));
		if (scroll) {
			assertTrue(screen.mouseScrolled(button.x(), button.y(), 0, 1));
		} else {
			assertTrue(screen.keyPressed(GLFW.GLFW_KEY_A, 0, 0));
			assertTrue(screen.keyPressed(GLFW.GLFW_KEY_A, 0, 0));
		}
		release(button.x(), button.y());
		assertFalse(dialogOpen());
	}

	@Test
	void mainEditorCancelSurvivesKeyRepeat() throws Exception {
		var button = shell.cancelButton();
		assertTrue(screen.mouseClicked(button.x(), button.y(), 0));
		repeatA();
		release(button.x(), button.y());
		assertTrue(dialogOpen());
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void rulesAddConditionSurvivesInterveningInput(boolean scroll) throws Exception {
		field("activeMode").set(screen, EditorShellMode.RULES);
		var button = rulesRect("addConditionRect");
		assertTrue(screen.mouseClicked(button.x(), button.y(), 0));
		if (scroll) {
			var emptyList = rulesRect("listRect");
			assertTrue(screen.mouseScrolled(emptyList.x(), emptyList.y(), 0, -1));
		} else {
			repeatA();
		}
		release(button.x(), button.y());
		assertTrue(rules.isModalOpen());
	}

	@Test
	void draggingOutsideCancelsDialogClick() throws Exception {
		screen.onClose();
		var button = ConfirmDialog.secondaryButton(screen.width, screen.height);
		assertTrue(screen.mouseClicked(button.x(), button.y(), 0));
		assertTrue(screen.mouseDragged(0, 0, 0, -button.x(), -button.y()));
		release(button.x(), button.y());
		assertTrue(dialogOpen());
	}

	@Test
	void escapeClearsDialogPressAndConsumesItsRelease() throws Exception {
		screen.onClose();
		var button = ConfirmDialog.secondaryButton(screen.width, screen.height);
		assertTrue(screen.mouseClicked(button.x(), button.y(), 0));
		assertTrue(screen.keyPressed(GLFW.GLFW_KEY_ESCAPE, 0, 0));
		assertFalse(dialogOpen());
		assertNull(((CommandPress<?>) field("dialogPress").get(screen)).target());
		assertTrue(release(button.x(), button.y()));
	}

	@Test
	void duplicateReleaseCannotExecuteDialogButtonAgain() throws Exception {
		screen.onClose();
		var button = ConfirmDialog.secondaryButton(screen.width, screen.height);
		assertTrue(screen.mouseClicked(button.x(), button.y(), 0));
		release(button.x(), button.y());
		assertFalse(dialogOpen());
		assertNull(((CommandPress<?>) field("dialogPress").get(screen)).target());
		release(button.x(), button.y());
		assertFalse(dialogOpen());
	}

	private void repeatA() {
		screen.keyPressed(GLFW.GLFW_KEY_A, 0, 0);
		screen.keyPressed(GLFW.GLFW_KEY_A, 0, 0);
	}

	private EditorChrome.Rect rulesRect(String name) throws Exception {
		var method = EditorRulesPanel.class.getDeclaredMethod(name);
		method.setAccessible(true);
		return (EditorChrome.Rect) method.invoke(rules);
	}

	private boolean release(double x, double y) throws Exception {
		return (boolean) release.invoke(screen, x, y, 0);
	}

	private boolean dialogOpen() throws Exception {
		return field("discardDialogOpen").getBoolean(screen);
	}

	private static Field field(String name) throws Exception {
		var field = GroupEditorScreen.class.getDeclaredField(name);
		field.setAccessible(true);
		return field;
	}
}
