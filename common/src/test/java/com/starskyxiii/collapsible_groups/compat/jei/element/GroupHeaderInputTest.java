package com.starskyxiii.collapsible_groups.compat.jei.element;

import com.starskyxiii.collapsible_groups.client.preview.GroupPreviewTooltip;
import com.starskyxiii.collapsible_groups.client.preview.PreviewTooltipComponent;
import com.starskyxiii.collapsible_groups.config.TooltipPreviewMode;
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
		var typed = typedIcon(id);
		IJeiKeyMapping left = (IJeiKeyMapping) Proxy.newProxyInstance(IJeiKeyMapping.class.getClassLoader(),
			new Class<?>[]{IJeiKeyMapping.class}, (p, m, a) -> ((com.mojang.blaze3d.platform.InputConstants.Key) a[0]).getValue() == 0);
		IInternalKeyMappings keys = (IInternalKeyMappings) Proxy.newProxyInstance(IInternalKeyMappings.class.getClassLoader(),
			new Class<?>[]{IInternalKeyMappings.class}, (p, m, a) -> left);
		UserInput press = UserInput.fromVanilla(new net.minecraft.client.input.MouseButtonEvent(1, 1, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false, InputPhase.PRESS).orElseThrow();
		UserInput release = UserInput.fromVanilla(new net.minecraft.client.input.MouseButtonEvent(1, 1, new net.minecraft.client.input.MouseButtonInfo(0, 0)), false, InputPhase.RELEASE).orElseThrow();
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
			UserInput other = UserInput.fromVanilla(new net.minecraft.client.input.MouseButtonEvent(1, 1, new net.minecraft.client.input.MouseButtonInfo(1, 0)), false, InputPhase.PRESS).orElseThrow();
			assertTrue(header.prepareAction(other, keys).isEmpty());
		} finally { GroupExpandState.load(Set.of()); }
	}
	@Test
	void tooltipChangesWithModeAndShiftWithoutBuildingHiddenPreviews() {
		var builds = new AtomicInteger();
		var header = new GroupHeaderElement(typedIcon("tooltip_preview"), Component.empty(), () -> {
			builds.incrementAndGet();
			return new PreviewTooltipComponent(List.of());
		}, () -> {});
		assertTooltip(header, TooltipPreviewMode.NEVER, false, true, false, false);
		assertTooltip(header, TooltipPreviewMode.SHIFT, true, true, false, false);
		assertTooltip(header, TooltipPreviewMode.SHIFT, false, false, false, true);
		assertEquals(0, builds.get());

		assertTooltip(header, TooltipPreviewMode.SHIFT, false, true, true, false);
		assertTooltip(header, TooltipPreviewMode.ALWAYS, false, false, true, false);
		assertTooltip(header, TooltipPreviewMode.SHIFT, false, false, false, true);
		assertTooltip(header, TooltipPreviewMode.NEVER, false, true, false, false);
		assertEquals(1, builds.get());
	}

	private static void assertTooltip(GroupHeaderElement header, TooltipPreviewMode mode, boolean expanded,
	                                  boolean shiftDown, boolean grid, boolean hint) {
		var tooltip = new JeiTooltip();
		header.appendTooltip(tooltip, expanded, GroupPreviewTooltip.Visibility.resolve(expanded, mode, shiftDown));
		assertEquals(grid ? 1 : 0, tooltip.getLines().stream().filter(line -> line.right().isPresent()).count());
		assertEquals(3 + (grid || hint ? 1 : 0), tooltip.getLines().size());
		if (hint) assertEquals(GroupPreviewTooltip.shiftHint(), tooltip.getLines().getLast().left().orElseThrow());
	}

	@SuppressWarnings("unchecked")
	private static ITypedIngredient<GroupIcon> typedIcon(String id) {
		var icon = new GroupIcon(id, "test.input", "Input", List.of());
		return (ITypedIngredient<GroupIcon>) Proxy.newProxyInstance(
			ITypedIngredient.class.getClassLoader(), new Class<?>[]{ITypedIngredient.class}, (p, m, a) -> switch (m.getName()) {
				case "getType" -> GroupIcon.TYPE;
				case "getIngredient" -> icon;
				default -> throw new AssertionError(m);
			});
	}
}
