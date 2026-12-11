package com.starskyxiii.collapsible_groups.compat.jei.runtime;

import com.starskyxiii.collapsible_groups.compat.jei.JeiViewerAdapter;
import com.starskyxiii.collapsible_groups.compat.jei.JeiViewerGroupIndex;
import com.starskyxiii.collapsible_groups.compat.jei.element.GroupChildElement;
import com.starskyxiii.collapsible_groups.compat.jei.element.GroupHeaderElement;
import com.starskyxiii.collapsible_groups.compat.jei.element.GroupIcon;
import com.starskyxiii.collapsible_groups.group.GroupDefinition;
import com.starskyxiii.collapsible_groups.group.GroupRepositoryTestAccess;
import com.starskyxiii.collapsible_groups.group.filter.Filters;
import com.starskyxiii.collapsible_groups.ingredient.ItemStackIngredientView;
import com.starskyxiii.collapsible_groups.persistence.GroupExpandState;
import com.starskyxiii.collapsible_groups.viewer.GroupProjectionEngine;
import com.starskyxiii.collapsible_groups.viewer.ViewerIngredient;
import com.starskyxiii.collapsible_groups.viewer.ViewerIngredientIdentity;
import com.starskyxiii.collapsible_groups.viewer.ViewerIngredientUniverse;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.gui.overlay.elements.IElement;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.item.Items;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JeiIngredientFilterControllerTest {
	@Test
	void configuredBuildRetainsTheSourceAndEvaluatesOnlyChangedGroupsUntilInvalidation() throws Exception {
		IIngredientType<String> type = new IIngredientType<>() {
			public Class<? extends String> getIngredientClass() { return String.class; }
			public String getUid() { return "test:incremental"; }
		};
		var itemProbes = new java.util.concurrent.atomic.AtomicInteger();
        var ingredient = typed(type, "test:one", itemProbes);
		var helper = (IIngredientHelper<?>) java.lang.reflect.Proxy.newProxyInstance(
			IIngredientHelper.class.getClassLoader(), new Class<?>[]{IIngredientHelper.class}, (proxy, method, args) -> {
				return switch (method.getName()) {
					case "getResourceLocation" -> net.minecraft.resources.ResourceLocation.parse((String) args[0]);
					case "getUid", "getUniqueId", "getDisplayName", "getErrorInfo", "copyIngredient" -> args[0];
					case "getIngredientType" -> type;
					case "getTagStream" -> java.util.stream.Stream.empty();
					default -> throw new AssertionError(method.getName());
				};
			});
		var manager = (mezz.jei.api.runtime.IIngredientManager) java.lang.reflect.Proxy.newProxyInstance(
			mezz.jei.api.runtime.IIngredientManager.class.getClassLoader(),
			new Class<?>[]{mezz.jei.api.runtime.IIngredientManager.class}, (proxy, method, args) -> switch (method.getName()) {
				case "getRegisteredIngredientTypes" -> List.of(type);
				case "getIngredientHelper" -> helper;
				default -> throw new AssertionError(method.getName());
			});
		var evaluated = new java.util.ArrayList<String>();
		var hooks = new JeiIngredientFilterController.PlatformHooks() {
			public boolean hasFluidType() { return false; }
			public mezz.jei.gui.overlay.elements.IElement<?> createFluidChild(ITypedIngredient<?> value, String id) { return null; }
			public JeiIngredientFilterController.FluidCachePolicy fluidCachePolicy() {
				return JeiIngredientFilterController.FluidCachePolicy.INDEPENDENT;
			}
			public JeiIngredientFilterController.GenericProbe genericProbe() {
				return (value, source, owners, groups, matches, candidates, failures) -> {
					groups.forEach(group -> evaluated.add(group.id()));
					JeiIngredientFilterController.exactGenericProbe().index(value, source, owners, groups, matches, candidates, failures);
				};
			}
		};
		var enumerations = new java.util.concurrent.atomic.AtomicInteger();
		var controller = new JeiIngredientFilterController(() -> "", text -> {
			enumerations.incrementAndGet();
			return java.util.stream.Stream.of(ingredient);
		}, () -> {}, manager, List::of, ignored -> {}, hooks);
		var build = JeiIngredientFilterController.class.getDeclaredMethod("buildConfiguredIndex");
		build.setAccessible(true);
		var invalidate = JeiIngredientFilterController.class.getDeclaredMethod("invalidateSource");
		invalidate.setAccessible(true);
		var stable = new com.starskyxiii.collapsible_groups.group.GroupDefinition("stable", "stable", true,
			new com.starskyxiii.collapsible_groups.group.filter.GroupFilter.Id(type.getUid(), "test:one"));
		var edited = new com.starskyxiii.collapsible_groups.group.GroupDefinition("edited", "edited", true,
			new com.starskyxiii.collapsible_groups.group.filter.GroupFilter.Id(type.getUid(), "test:two"));
		try {
			com.starskyxiii.collapsible_groups.group.GroupRepositoryTestAccess.replace(List.of(stable, edited));
			var first = (com.starskyxiii.collapsible_groups.compat.jei.JeiViewerGroupIndex.Generation) build.invoke(controller);
			assertEquals(1, enumerations.get());
			assertEquals(2, evaluated.size());
			evaluated.clear();
			edited = edited.withFilter(stable.filter());
			com.starskyxiii.collapsible_groups.group.GroupRepositoryTestAccess.replace(List.of(stable, edited));
			var next = (com.starskyxiii.collapsible_groups.compat.jei.JeiViewerGroupIndex.Generation) build.invoke(controller);
			assertEquals(List.of("edited"), evaluated);
			assertSame(first.projectionContext(), next.projectionContext());
			assertSame(first.fullMatchGeneric().get("stable"), next.fullMatchGeneric().get("stable"));
			assertEquals(1, next.fullMatchGeneric().get("edited").size());
			assertEquals(1, enumerations.get());
			evaluated.clear();
			com.starskyxiii.collapsible_groups.group.GroupRepositoryTestAccess.replace(List.of(stable.withEnabled(false).withPriority(10)));
			itemProbes.set(0);
			var removed = (com.starskyxiii.collapsible_groups.compat.jei.JeiViewerGroupIndex.Generation) build.invoke(controller);
			assertTrue(evaluated.isEmpty());
            assertEquals(0, itemProbes.get());
			assertEquals(java.util.Set.of("stable"), removed.fullMatchGeneric().keySet());
			invalidate.invoke(controller);
			var reloaded = (com.starskyxiii.collapsible_groups.compat.jei.JeiViewerGroupIndex.Generation) build.invoke(controller);
			assertEquals(List.of("stable"), evaluated);
			org.junit.jupiter.api.Assertions.assertNotSame(next.projectionContext(), reloaded.projectionContext());
			assertEquals(2, enumerations.get());
		} finally {
			com.starskyxiii.collapsible_groups.group.GroupRepositoryTestAccess.replace(List.of());
			com.starskyxiii.collapsible_groups.compat.jei.JeiViewerGroupIndex.instance().reset();
			com.starskyxiii.collapsible_groups.compat.jei.JeiViewerAdapter.unregisterRuntime();
		}
	}

	@Test
	void rawFallbackPreservesIngredientOrderAndContainsNoGroupState() {
		IIngredientType<String> type = new IIngredientType<>() {
			@Override public Class<? extends String> getIngredientClass() { return String.class; }
			@Override public String getUid() { return "test:raw_fallback"; }
		};
		ITypedIngredient<String> first = typed(type, "first");
		ITypedIngredient<String> second = typed(type, "second");

		JeiIngredientFilterController.RawStructure raw =
			JeiIngredientFilterController.buildRawStructure(List.of(first, second));

		assertEquals(2, raw.elements().size());
		assertSame(first, raw.elements().get(0).getTypedIngredient());
		assertSame(second, raw.elements().get(1).getTypedIngredient());
		assertEquals(2, raw.groupIds().size());
		assertTrue(raw.groupIds().stream().allMatch(id -> id == null));
		assertTrue(raw.childrenByGroupId().isEmpty());
		assertThrows(UnsupportedOperationException.class, () -> raw.elements().clear());
		assertThrows(UnsupportedOperationException.class, () -> raw.groupIds().clear());
	}

	@Test
	void getElementsShowsChildrenOnlyWhileExpanded() throws ReflectiveOperationException {
		SharedConstants.tryDetectVersion();
		Bootstrap.bootStrap();
		IIngredientManager manager = (IIngredientManager) Proxy.newProxyInstance(
			IIngredientManager.class.getClassLoader(), new Class<?>[]{IIngredientManager.class}, (proxy, method, args) -> {
				if (method.getName().equals("createTypedIngredient") && args[0] == GroupIcon.TYPE) {
					return Optional.of(typedValue(GroupIcon.TYPE, (GroupIcon) args[1]));
				}
				throw new AssertionError(method);
			});
		var group = new GroupDefinition("expand_test", "Expansion", true,
			Filters.any(Filters.itemId("minecraft:stone"), Filters.itemId("minecraft:dirt")));
		List<ViewerIngredient<ITypedIngredient<?>>> entries = List.of(Items.STONE, Items.DIRT).stream()
			.map(item -> {
				var stack = item.getDefaultInstance();
				var view = new ItemStackIngredientView(stack);
				return new ViewerIngredient<ITypedIngredient<?>>(
					new ViewerIngredientIdentity("item", view.resourceLocation().toString()),
					ViewerIngredient.Kind.ITEM, typedValue(VanillaTypes.ITEM_STACK, stack), view);
			}).toList();
		var universe = new ViewerIngredientUniverse<>(entries);
		var context = new JeiViewerAdapter.ProjectionContext(manager, universe,
			Map.of(entries.get(0).entry(), entries.get(0), entries.get(1).entry(), entries.get(1)), List.of());
		var cache = new AtomicReference<List<IElement<?>>>();
		var hooks = new JeiIngredientFilterController.PlatformHooks() {
			public boolean hasFluidType() { return false; }
			public IElement<?> createFluidChild(ITypedIngredient<?> value, String id) { throw new AssertionError(id); }
			public JeiIngredientFilterController.GenericProbe genericProbe() { return JeiIngredientFilterController.exactGenericProbe(); }
			public JeiIngredientFilterController.FluidCachePolicy fluidCachePolicy() {
				return JeiIngredientFilterController.FluidCachePolicy.INDEPENDENT;
			}
		};
		var controller = new JeiIngredientFilterController(() -> "", text -> entries.stream().map(ViewerIngredient::entry),
			() -> {}, manager, cache::get, cache::set, hooks);
		var updateDisplay = JeiIngredientFilterController.class.getDeclaredMethod("toggleAndRebuildDisplay");
		updateDisplay.setAccessible(true);
		var index = JeiViewerGroupIndex.instance();
		index.reset();
		GroupRepositoryTestAccess.replace(List.of(group));
		GroupExpandState.load(Set.of());
		try {
			index.publishGeneration(new JeiViewerGroupIndex.Generation(
				GroupProjectionEngine.buildCandidateIndex(universe, List.of(group)),
				Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), Map.of(), context));
			var collapsed = controller.getElements();
			assertEquals(1, collapsed.size());
			var header = assertInstanceOf(GroupHeaderElement.class, collapsed.get(0));

			GroupExpandState.load(Set.of(group.id()));
			updateDisplay.invoke(controller);
			var expanded = controller.getElements();
			assertEquals(3, expanded.size());
			assertSame(header, expanded.get(0));
			for (int i = 0; i < entries.size(); i++) {
				assertSame(entries.get(i).entry(), assertInstanceOf(GroupChildElement.class, expanded.get(i + 1)).getTypedIngredient());
			}

			GroupExpandState.load(Set.of());
			updateDisplay.invoke(controller);
			assertEquals(List.of(header), controller.getElements());
		} finally {
			GroupExpandState.load(Set.of());
			index.reset();
			GroupRepositoryTestAccess.replace(List.of());
		}
	}

	private static <T> ITypedIngredient<T> typedValue(IIngredientType<T> type, T value) {
		return new ITypedIngredient<>() {
			public IIngredientType<T> getType() { return type; }
			public T getIngredient() { return value; }
			public ITypedIngredient<T> normalize(IIngredientHelper<T> helper) { return this; }
		};
	}

	private static ITypedIngredient<String> typed(IIngredientType<String> type, String value) {
		return typed(type, value, new java.util.concurrent.atomic.AtomicInteger());
	}

    private static ITypedIngredient<String> typed(IIngredientType<String> type, String value, java.util.concurrent.atomic.AtomicInteger probes) {
		return new ITypedIngredient<String>() {
			@Override public IIngredientType<String> getType() { return type; }
			@Override public String getIngredient() { return value; }
            @Override public java.util.Optional<net.minecraft.world.item.ItemStack> getItemStack() { probes.incrementAndGet(); return java.util.Optional.empty(); }
			public ITypedIngredient<String> normalize(IIngredientHelper<String> helper) { return this; }
		};
	}
}
