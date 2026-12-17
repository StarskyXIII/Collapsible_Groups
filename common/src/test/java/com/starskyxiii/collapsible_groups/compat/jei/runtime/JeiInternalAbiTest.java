package com.starskyxiii.collapsible_groups.compat.jei.runtime;

import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.common.input.IInternalKeyMappings;
import mezz.jei.gui.bookmarks.BookmarkList;
import mezz.jei.gui.elements.IconButton;
import mezz.jei.gui.input.GuiTextFieldFilter;
import mezz.jei.gui.ingredients.IListElementInfo;
import mezz.jei.common.input.IInputTarget;
import mezz.jei.common.input.UserInput;
import mezz.jei.gui.overlay.IngredientListOverlay;
import mezz.jei.gui.overlay.bookmarks.BookmarkOverlay;
import mezz.jei.gui.overlay.elements.IElement;
import mezz.jei.gui.overlay.ingredients.IngredientListRenderer;
import mezz.jei.gui.overlay.ingredients.IngredientListSlot;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import org.junit.jupiter.api.Test;

import java.util.Collection;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class JeiInternalAbiTest {
	@Test
	void ingredientFilterRetainsEveryPrivateMemberUsedByMixins() throws ReflectiveOperationException {
		Class<?> filter = Class.forName("mezz.jei.gui.ingredients.IngredientFilter");

		assertEquals(List.class, filter.getDeclaredField("ingredientListCached").getType());
		assertEquals(
			Class.forName("mezz.jei.gui.filter.IFilterTextSource"),
			filter.getDeclaredField("filterTextSource").getType()
		);
		assertEquals(
			Class.forName("mezz.jei.api.runtime.IIngredientManager"),
			filter.getDeclaredField("ingredientManager").getType()
		);
		assertEquals(
			Stream.class,
			filter.getDeclaredMethod("getIngredientListUncached", String.class).getReturnType()
		);
		assertEquals(void.class, filter.getDeclaredMethod("notifyListenersOfChange").getReturnType());
		assertEquals(void.class, filter.getDeclaredMethod("updateDirtyState").getReturnType());
		assertEquals(List.class, filter.getDeclaredMethod("getElements").getReturnType());
	}

	@Test
	void ingredientFilterRetainsSourceChangeHooksAtTheMinimumJeiVersion() throws ReflectiveOperationException {
		Class<?> filter = Class.forName("mezz.jei.gui.ingredients.IngredientFilter");
		for (String method : List.of("updateHidden", "markSortIndexesDirty", "rebuildItemFilter")) {
			assertEquals(void.class, filter.getDeclaredMethod(method).getReturnType());
		}
		for (String method : List.of("onIngredientsAdded", "onIngredientsRemoved")) {
			assertEquals(void.class, filter.getDeclaredMethod(method, IIngredientHelper.class, Collection.class)
				.getReturnType());
		}
		assertEquals(void.class, filter.getDeclaredMethod("addIngredient", IListElementInfo.class).getReturnType());
		assertEquals(void.class, filter.getDeclaredMethod("onIngredientVisibilityChanged", ITypedIngredient.class,
			boolean.class).getReturnType());
		assertEquals(void.class, filter.getDeclaredMethod("onIngredientsVisibilityChanged", Collection.class,
			boolean.class).getReturnType());
		// The onIngredientsUpdated hook is optional because JEI added it after the minimum version.
	}

	@Test
	void ingredientOverlayRetainsShadowAndHookContracts() throws ReflectiveOperationException {
		assertEquals(IconButton.class, IngredientListOverlay.class.getDeclaredField("configButton").getType());
		assertEquals(GuiTextFieldFilter.class, IngredientListOverlay.class.getDeclaredField("searchField").getType());
		assertNotNull(IngredientListOverlay.class.getDeclaredMethod("isListDisplayed"));
		assertNotNull(IngredientListOverlay.class.getDeclaredMethod(
			"getIngredientUnderMouse", double.class, double.class));
		assertNotNull(IngredientListOverlay.class.getDeclaredMethod(
			"drawBackground", GuiGraphicsExtractor.class));
		assertNotNull(IngredientListOverlay.class.getDeclaredMethod(
			"drawForeground", Minecraft.class, GuiGraphicsExtractor.class,
			int.class, int.class, float.class));
		assertNotNull(IngredientListOverlay.class.getDeclaredMethod(
			"drawTooltips", Minecraft.class, GuiGraphicsExtractor.class, int.class, int.class));
		assertNotNull(IngredientListOverlay.class.getDeclaredMethod("createInputArea", mezz.jei.common.input.IInternalKeyMappings.class));
	}

	@Test
	void rendererAndSlotRetainPreRenderHookContracts() throws ReflectiveOperationException {
		assertEquals(List.class, IngredientListRenderer.class.getDeclaredField("slots").getType());
		assertNotNull(IngredientListRenderer.class.getDeclaredMethod(
			"render", GuiGraphicsExtractor.class));
		assertNotNull(IngredientListSlot.class.getDeclaredMethod("getOptionalElement"));
		assertNotNull(IngredientListSlot.class.getDeclaredMethod("getRenderArea"));
	}

	@Test
	void bookmarkTextFieldAndInputContractsRemainAvailable() throws ReflectiveOperationException {
		assertNotNull(BookmarkList.class.getDeclaredMethod(
			"onElementBookmarked", IElement.class, UserInput.class, BookmarkOverlay.class));
		assertNotNull(GuiTextFieldFilter.class.getDeclaredMethod("getArea"));
		assertNotNull(UserInput.class.getDeclaredMethod(
			"ifMouseEvent", UserInput.IMouseClickable.class));
		assertNotNull(IInputTarget.class.getDeclaredMethod(
			"beginInput", Screen.class,
			UserInput.class, IInternalKeyMappings.class));
	}
}
