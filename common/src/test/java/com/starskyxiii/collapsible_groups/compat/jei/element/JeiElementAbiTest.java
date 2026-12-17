package com.starskyxiii.collapsible_groups.compat.jei.element;

import com.starskyxiii.collapsible_groups.client.preview.GroupPreviewEntry;
import com.starskyxiii.collapsible_groups.client.preview.GroupPreviewTooltip.Preview;
import com.starskyxiii.collapsible_groups.config.TooltipPreviewMode;
import com.starskyxiii.collapsible_groups.client.preview.PreviewTooltipComponent;
import com.starskyxiii.collapsible_groups.i18n.ModTranslationKeys;
import com.starskyxiii.collapsible_groups.persistence.GroupExpandState;
import com.starskyxiii.collapsible_groups.platform.Services;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.common.gui.JeiTooltip;
import mezz.jei.gui.overlay.elements.IElement;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.junit.jupiter.params.provider.CsvSource;

import java.lang.reflect.Modifier;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class JeiElementAbiTest {
	private static final String GROUP_ID = "jei_abi_test";
	private static final List<Class<?>> ELEMENT_TYPES = List.of(
		AbstractFluidChildElement.class,
		GenericChildElement.class,
		GroupChildElement.class,
		GroupHeaderElement.class
	);

	@AfterEach
	void clearExpansion() {
		GroupExpandState.load(Set.of());
	}

	@Test
	void customElementsImplementEveryRuntimeInterfaceMethod() throws ReflectiveOperationException {
		for (var contract : IElement.class.getMethods()) {
			if (!Modifier.isAbstract(contract.getModifiers())) continue;
			for (Class<?> elementType : ELEMENT_TYPES) {
				var implementation = elementType.getMethod(contract.getName(), contract.getParameterTypes());
				assertFalse(Modifier.isAbstract(implementation.getModifiers()),
					elementType.getName() + " must implement " + contract);
			}
		}
	}

	@ParameterizedTest
	@ValueSource(booleans = {false, true})
	void headerTooltipPreservesNameCountPreviewAndAction(boolean expanded) {
		GroupExpandState.load(expanded ? Set.of(GROUP_ID) : Set.of());
		var preview = GroupPreviewEntry.ofRenderer((graphics, x, y) -> {});
		var count = Component.literal("3 entries");
		var header = new GroupHeaderElement(icon(), count, () -> new PreviewTooltipComponent(List.of(preview)), () -> {});
		var tooltip = new JeiTooltip();

		header.getTooltip(tooltip, null, null, null);

		var lines = tooltip.getLines();
		assertEquals(expanded ? 3 : 4, lines.size());
		var name = (Component) lines.get(0).left().orElseThrow();
		assertEquals("ABI group", name.getString());
		assertEquals(Services.CONFIG.groupNameColor(), name.getStyle().getColor().getValue());
		assertSame(count, lines.get(1).left().orElseThrow());
		if (!expanded) {
			var visual = assertInstanceOf(PreviewTooltipComponent.class, lines.get(2).right().orElseThrow());
			assertEquals(List.of(preview), visual.entries());
		}
		var action = (Component) lines.get(lines.size() - 1).left().orElseThrow();
		var text = assertInstanceOf(TranslatableContents.class, action.getContents());
		assertEquals(expanded ? ModTranslationKeys.TOOLTIP_COLLAPSE : ModTranslationKeys.TOOLTIP_EXPAND, text.getKey());
		assertTrue(action.getStyle().isItalic());
	}

	@ParameterizedTest
	@CsvSource({"ALWAYS,false,true,false", "SHIFT,true,true,false", "SHIFT,false,false,true", "NEVER,true,false,false"})
	void collapsedTooltipFetchesGridOnlyWhenVisible(TooltipPreviewMode mode, boolean shiftDown,
	                                              boolean grid, boolean hint) {
		var fetches = new AtomicInteger();
		var header = new GroupHeaderElement(icon(), Component.empty(), () -> {
			fetches.incrementAndGet();
			return new PreviewTooltipComponent(List.of());
		}, () -> {});
		var display = Preview.resolve(false, mode, shiftDown);
		var tooltip = new JeiTooltip();
		header.appendTooltip(tooltip, false, display);
		header.appendTooltip(new JeiTooltip(), false, display);

		assertEquals(grid ? 1 : 0, fetches.get());
		var lines = tooltip.getLines();
		assertEquals(grid || hint ? 4 : 3, lines.size());
		assertEquals(grid, lines.get(2).right().isPresent());
		if (hint) {
			var line = assertInstanceOf(Component.class, lines.get(3).left().orElseThrow());
			assertEquals(ModTranslationKeys.TOOLTIP_PREVIEW_SHIFT,
				assertInstanceOf(TranslatableContents.class, line.getContents()).getKey());
		}
	}

	@Test
	void headerRetainsIngredientAndDoesNotOpenRecipes() {
		var ingredient = icon();
		IElement<GroupIcon> header = new GroupHeaderElement(ingredient, Component.empty(), () -> new PreviewTooltipComponent(List.of()), () -> {});
		assertSame(ingredient, header.getTypedIngredient());
		assertDoesNotThrow(() -> header.show(null, null, List.of()));
	}

	@SuppressWarnings("unchecked")
	private static ITypedIngredient<GroupIcon> icon() {
		var icon = new GroupIcon(GROUP_ID, "test.jei_abi", "ABI group", List.of());
		return (ITypedIngredient<GroupIcon>) java.lang.reflect.Proxy.newProxyInstance(
			ITypedIngredient.class.getClassLoader(), new Class<?>[]{ITypedIngredient.class},
			(proxy, method, args) -> switch (method.getName()) {
				case "getType" -> GroupIcon.TYPE;
				case "getIngredient" -> icon;
				default -> throw new AssertionError(method);
			});
	}
}
