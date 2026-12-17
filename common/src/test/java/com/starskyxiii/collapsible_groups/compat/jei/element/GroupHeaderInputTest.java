package com.starskyxiii.collapsible_groups.compat.jei.element;

import com.starskyxiii.collapsible_groups.client.preview.PreviewTooltipComponent;
import com.starskyxiii.collapsible_groups.config.TooltipPreviewMode;
import com.starskyxiii.collapsible_groups.i18n.ModTranslationKeys;
import mezz.jei.common.gui.JeiTooltip;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.runtime.IJeiKeyMapping;
import mezz.jei.common.input.IInternalKeyMappings;
import mezz.jei.common.input.UserInput;
import mezz.jei.common.input.InputPhase;
import com.starskyxiii.collapsible_groups.persistence.GroupExpandState;
import com.starskyxiii.collapsible_groups.compat.jei.runtime.GroupRegistry;
import net.minecraft.network.chat.Component;
import org.junit.jupiter.api.Test;
import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import static org.junit.jupiter.api.Assertions.*;

class GroupHeaderInputTest {
	@Test
	void leftClickTogglesOnlyOnCompletionAndCancellationKeepsState() {
		String id = "input_regression";
		var changes = new AtomicInteger();
		var icon = new GroupIcon(id, "test.input", "Input", List.of());
		@SuppressWarnings("unchecked")
		ITypedIngredient<GroupIcon> typed = (ITypedIngredient<GroupIcon>) Proxy.newProxyInstance(
			ITypedIngredient.class.getClassLoader(), new Class<?>[]{ITypedIngredient.class}, (p, m, a) -> switch (m.getName()) {
				case "getType" -> GroupIcon.TYPE;
				case "getIngredient" -> icon;
				default -> throw new AssertionError(m);
			});
		IJeiKeyMapping left = (IJeiKeyMapping) Proxy.newProxyInstance(IJeiKeyMapping.class.getClassLoader(),
			new Class<?>[]{IJeiKeyMapping.class}, (p, m, a) -> ((com.mojang.blaze3d.platform.InputConstants.Key) a[0]).getValue() == 0);
		IInternalKeyMappings keys = (IInternalKeyMappings) Proxy.newProxyInstance(IInternalKeyMappings.class.getClassLoader(),
			new Class<?>[]{IInternalKeyMappings.class}, (p, m, a) -> left);
		UserInput press = UserInput.fromVanilla(1, 1, 0, InputPhase.PRESS).orElseThrow();
		UserInput release = UserInput.fromVanilla(1, 1, 0, InputPhase.RELEASE).orElseThrow();
		var header = new GroupHeaderElement(typed, Component.empty(), () -> new PreviewTooltipComponent(List.of()), changes::incrementAndGet);
		GroupExpandState.load(Set.of());
		try {
			var action = header.prepareAction(press, keys).orElseThrow();
			assertFalse(GroupRegistry.isExpandedById(id));
			assertEquals(0, changes.get());
			action.within((x, y) -> false).complete(release);
			action.when(() -> false).complete(release);
			assertFalse(GroupRegistry.isExpandedById(id));
			assertEquals(0, changes.get());
			action.complete(release);
			assertTrue(GroupRegistry.isExpandedById(id));
			assertEquals(1, changes.get());
			header.prepareAction(press, keys).orElseThrow().complete(release);
			assertFalse(GroupRegistry.isExpandedById(id));
			assertEquals(2, changes.get());
			UserInput other = UserInput.fromVanilla(1, 1, 1, InputPhase.PRESS).orElseThrow();
			assertTrue(header.prepareAction(other, keys).isEmpty());
		} finally { GroupExpandState.load(Set.of()); }
	}

	@Test
	void tooltipOnlyBuildsTheGridWhenShownAndReusesItAcrossModeChanges() {
		var icon = new GroupIcon("tooltip_regression", "test.tooltip", "Group", List.of());
		@SuppressWarnings("unchecked")
		ITypedIngredient<GroupIcon> typed = (ITypedIngredient<GroupIcon>) Proxy.newProxyInstance(
			ITypedIngredient.class.getClassLoader(), new Class<?>[]{ITypedIngredient.class}, (p, m, a) -> icon);
		var builds = new AtomicInteger();
		var header = new GroupHeaderElement(typed, Component.empty(), () -> {
			builds.incrementAndGet();
			return new PreviewTooltipComponent(List.of());
		}, () -> {});

		checkTooltip(header, false, TooltipPreviewMode.NEVER, true, false, false);
		checkTooltip(header, false, TooltipPreviewMode.SHIFT, false, false, true);
		checkTooltip(header, true, TooltipPreviewMode.SHIFT, false, false, false);
		assertEquals(0, builds.get());
		checkTooltip(header, false, TooltipPreviewMode.ALWAYS, false, true, false);
		checkTooltip(header, false, TooltipPreviewMode.SHIFT, true, true, false);
		checkTooltip(header, false, TooltipPreviewMode.NEVER, false, false, false);
		assertEquals(1, builds.get());
	}

	private static void checkTooltip(GroupHeaderElement header, boolean expanded, TooltipPreviewMode mode,
	                                 boolean shiftDown, boolean grid, boolean hint) {
		var tooltip = new JeiTooltip();
		header.addTooltip(tooltip, expanded, mode, shiftDown);
		var lines = tooltip.getLines();
		assertEquals(3 + (grid || hint ? 1 : 0), lines.size());
		assertEquals(grid, lines.stream().anyMatch(line -> line.right().orElse(null) instanceof PreviewTooltipComponent));
		assertEquals(hint, lines.getLast().left().orElseThrow().getString().equals(ModTranslationKeys.TOOLTIP_PREVIEW_SHIFT));
	}
}
