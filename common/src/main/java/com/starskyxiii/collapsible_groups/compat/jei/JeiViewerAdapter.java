package com.starskyxiii.collapsible_groups.compat.jei;

import com.starskyxiii.collapsible_groups.compat.jei.element.GroupIcon;
import com.starskyxiii.collapsible_groups.compat.jei.element.GroupIconRenderer;
import com.starskyxiii.collapsible_groups.compat.jei.runtime.GenericJeiIngredientView;
import com.starskyxiii.collapsible_groups.compat.jei.runtime.JeiRuntimeHolder;
import com.starskyxiii.collapsible_groups.compat.jei.runtime.PerformanceTrace;
import com.starskyxiii.collapsible_groups.compat.jei.editor.JeiEditorRuntimeAccess;
import com.starskyxiii.collapsible_groups.client.editor.EditorRuntimeAccess;
import com.starskyxiii.collapsible_groups.group.GroupDefinition;
import com.starskyxiii.collapsible_groups.group.GroupRepository;
import com.starskyxiii.collapsible_groups.group.ScriptedGroupStore;
import com.starskyxiii.collapsible_groups.group.GroupIconDefinition;
import com.starskyxiii.collapsible_groups.ingredient.IngredientView;
import com.starskyxiii.collapsible_groups.ingredient.ItemStackIngredientView;
import com.starskyxiii.collapsible_groups.group.GroupChangeEvent;
import com.starskyxiii.collapsible_groups.ingredient.IngredientTypeIds;
import com.starskyxiii.collapsible_groups.platform.Services;
import com.starskyxiii.collapsible_groups.viewer.GroupExpansionState;
import com.starskyxiii.collapsible_groups.viewer.GroupCandidateIndex;
import com.starskyxiii.collapsible_groups.viewer.GroupProjectionEngine;
import com.starskyxiii.collapsible_groups.viewer.ViewerAdapter;
import com.starskyxiii.collapsible_groups.viewer.ViewerLifecycleCoordinator;
import com.starskyxiii.collapsible_groups.viewer.ViewerBookmarkPolicy;
import com.starskyxiii.collapsible_groups.viewer.ViewerBootstrapContext;
import com.starskyxiii.collapsible_groups.viewer.ViewerIngredient;
import com.starskyxiii.collapsible_groups.viewer.ViewerIngredientIdentity;
import com.starskyxiii.collapsible_groups.viewer.ViewerIngredientType;
import com.starskyxiii.collapsible_groups.viewer.ViewerIngredientUniverse;
import com.starskyxiii.collapsible_groups.viewer.ViewerGroupIndex;
import com.starskyxiii.collapsible_groups.viewer.ViewerOverlayHook;
import com.starskyxiii.collapsible_groups.viewer.ViewerPresentation;
import com.starskyxiii.collapsible_groups.viewer.ViewerProjection;
import com.starskyxiii.collapsible_groups.viewer.ViewerRegistration;
import com.starskyxiii.collapsible_groups.viewer.ViewerSearchSnapshot;
import com.starskyxiii.collapsible_groups.viewer.ViewerSearchState;
import com.starskyxiii.collapsible_groups.viewer.ViewerUniverseProvider;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.IIngredientType;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.runtime.IIngredientManager;
import mezz.jei.api.runtime.IJeiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.LinkedHashSet;
import java.util.concurrent.CancellationException;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;

/** JEI implementation of the recipe-viewer contract. */
public final class JeiViewerAdapter implements ViewerAdapter<ITypedIngredient<?>, Component> {
	private static final JeiViewerAdapter INSTANCE = new JeiViewerAdapter();
	private static final ViewerOverlayHook OVERLAY = new StandardOverlayHook();
	private static final ViewerBookmarkPolicy<ITypedIngredient<?>> BOOKMARKS =
		ViewerBookmarkPolicy.headersCannotBeBookmarked();

	@Nullable private static ViewerRegistration runtimeRegistration;

	private final JeiSearchState searchState = new JeiSearchState();
	private final JeiBootstrapContext bootstrapContext = new JeiBootstrapContext();
	private final ViewerPresentation<ITypedIngredient<?>, Component> presentation = new JeiPresentation();
	private final EditorRuntimeAccess editorRuntimeAccess = new JeiEditorRuntimeAccess();

	private JeiViewerAdapter() {}

	public static JeiViewerAdapter instance() {
		return INSTANCE;
	}

	public static synchronized void registerRuntime() {
		INSTANCE.editorRuntimeAccess.closeEditor();
		if (runtimeRegistration != null) runtimeRegistration.close();
		runtimeRegistration = ViewerLifecycleCoordinator.global().register(INSTANCE);
	}

	public static synchronized void unregisterRuntime() {
		com.starskyxiii.collapsible_groups.compat.jei.runtime.JeiIngredientSourceState.deactivate();
		INSTANCE.editorRuntimeAccess.closeEditor();
        JeiViewerGroupIndex.instance().reset();
		if (runtimeRegistration != null) {
			runtimeRegistration.close();
			runtimeRegistration = null;
		}
		INSTANCE.bootstrapContext.clear();
		ScriptedGroupStore.invalidate();
		JeiIngredientTypeDiscovery.clearRuntimeTypes();
		JeiHeaderIconResolver.clearWarnings();
	}

	@Override
	public String id() {
		return "jei";
	}

	@Override
	public ViewerUniverseProvider<ITypedIngredient<?>> universeProvider() {
		return () -> {
			IJeiRuntime runtime = JeiRuntimeHolder.get();
			if (runtime == null) return bootstrapContext.universe();
			return createUniverse(enumerate(runtime.getIngredientManager()), runtime.getIngredientManager());
		};
	}

	@Override
	public ViewerSearchState<ITypedIngredient<?>> searchState() {
		return searchState;
	}

	/**
	 * Publishes search state when reusing an existing projection.
	 *
	 * @param snapshot the cached search snapshot
	 */
	public void publishSearchSnapshot(ViewerSearchSnapshot<ITypedIngredient<?>> snapshot) {
		searchState.update(snapshot);
	}

	@Override
	public ViewerBootstrapContext<ITypedIngredient<?>> bootstrapContext() {
		return bootstrapContext;
	}

	@Override
	public ViewerPresentation<ITypedIngredient<?>, Component> presentation() {
		return presentation;
	}

	@Override
	public ViewerBookmarkPolicy<ITypedIngredient<?>> bookmarkPolicy() {
		return BOOKMARKS;
	}

	@Override
	public ViewerOverlayHook overlayHook() {
		return OVERLAY;
	}

	@Override public ViewerGroupIndex groupIndex() { return JeiViewerGroupIndex.instance(); }
	@Override public EditorRuntimeAccess editorRuntimeAccess() { return editorRuntimeAccess; }

	@Override
	public void onGroupChange(GroupChangeEvent.Kind kind) {
		JeiViewerGroupIndex.instance().onGroupChange(kind, GroupRepository.getAllIncludingScripted());
		searchState.publishCurrent();
	}

	public ProjectionContext updateBootstrap(
		List<ITypedIngredient<?>> ingredients,
		IIngredientManager manager
	) {
		return updateBootstrap(new IngredientSourceSnapshot(ingredients), manager);
	}

	/** Reuses only an owned, immutable source snapshot, never an arbitrary caller's list. */
	public ProjectionContext updateBootstrap(IngredientSourceSnapshot source, IIngredientManager manager) {
		return updateBootstrap(source, manager, () -> false);
	}

	public ProjectionContext updateBootstrap(IngredientSourceSnapshot source, IIngredientManager manager,
		BooleanSupplier retired) {
		ProjectionContext context = bootstrapContext.update(source, manager, retired);
		JeiIngredientTypeDiscovery.warnUnresolvedTypesAfterBootstrap(GroupRepository.getAllIncludingScripted());
		JeiHeaderIconResolver.warnUnresolvedAfterBootstrap(
			GroupRepository.getAllIncludingScripted(), context.universe());
		return context;
	}

	/** Publishes the JEI universe, then lets the global lifecycle apply scripted groups once. */
	public boolean universeReady(List<ITypedIngredient<?>> ingredients, IIngredientManager manager) {
		return universeReady(new IngredientSourceSnapshot(ingredients), manager);
	}

	public boolean universeReady(IngredientSourceSnapshot source, IIngredientManager manager) {
		updateBootstrap(source, manager);
		return ViewerLifecycleCoordinator.global().activeUniverseReady(id(), bootstrapContext);
	}

	public List<ITypedIngredient<?>> assembleHeaderIcons(
		List<GroupIconDefinition> iconIds,
		List<ViewerIngredient<ITypedIngredient<?>>> fallback
	) {
		return JeiHeaderIconResolver.assemble(iconIds, fallback, bootstrapContext.universe());
	}

	public List<ITypedIngredient<?>> assembleHeaderIcons(
		List<GroupIconDefinition> iconIds,
		List<ViewerIngredient<ITypedIngredient<?>>> fallback,
		ProjectionContext context
	) {
		return JeiHeaderIconResolver.assemble(iconIds, fallback, context.universe());
	}

	public List<ITypedIngredient<?>> resolveHeaderIconIngredients(List<GroupIconDefinition> iconIds) {
		return JeiHeaderIconResolver.resolve(iconIds, bootstrapContext.universe());
	}

	public void discoverRuntimeTypes(IIngredientManager manager) {
		JeiIngredientTypeDiscovery.discover(manager);
		JeiIngredientTypeDiscovery.warnUnresolvedTypesAfterBootstrap(GroupRepository.getAllIncludingScripted());
	}

	public GroupCandidateIndex buildOwnershipIndex(
		List<ITypedIngredient<?>> ingredients,
		IIngredientManager manager,
		List<GroupDefinition> groups
	) {
		long start = PerformanceTrace.begin();
		ProjectionContext context = updateBootstrap(ingredients, manager);
		ViewerIngredientUniverse<ITypedIngredient<?>> universe = context.universe();
		JeiHeaderIconResolver.warnUnresolvedAfterBootstrap(groups, universe);
		JeiViewerGroupIndex.instance().updateUniverse(universe);
		GroupCandidateIndex result = GroupProjectionEngine.buildCandidateIndex(universe, groups);
		PerformanceTrace.logIfSlow("JeiViewerAdapter.buildOwnershipIndex", start, 0,
			"candidateEdges=" + result.candidateEdges()
				+ " avgCandidates=" + String.format(java.util.Locale.ROOT, "%.2f", result.averageCandidates())
				+ " maxCandidates=" + result.maxCandidates()
				+ " indexedIngredients=" + result.indexedIngredients()
				+ " buildMillis=" + PerformanceTrace.elapsedMillis(start));
		return result;
	}

	/** Builds candidates from matches already collected by the optimized per-kind indexers. */
	public PreparedOwnershipBuild buildOwnershipIndexFromMatches(
		List<ITypedIngredient<?>> ingredients,
		IIngredientManager manager,
		List<GroupDefinition> groups,
		Map<ITypedIngredient<?>, List<String>> matches
	) {
		return buildOwnershipIndexFromMatches(ingredients, manager, groups, matches, Map.of());
	}

	public PreparedOwnershipBuild buildOwnershipIndexFromMatches(List<ITypedIngredient<?>> ingredients,
		IIngredientManager manager, List<GroupDefinition> groups, Map<ITypedIngredient<?>, List<String>> matches,
		Map<String, String> failures) {
		ProjectionContext context = updateBootstrap(ingredients, manager);
		return buildOwnershipIndexFromMatches(context, groups, matches, failures);
	}

	public PreparedOwnershipBuild buildOwnershipIndexFromMatches(ProjectionContext context,
		List<GroupDefinition> groups, Map<ITypedIngredient<?>, List<String>> matches, Map<String, String> failures) {
		ViewerIngredientUniverse<ITypedIngredient<?>> universe = context.universe();
		JeiViewerGroupIndex.instance().updateUniverse(universe);
		Map<ViewerIngredientIdentity, List<String>> candidates = new LinkedHashMap<>();
		long edges = 0;
		int maxCandidates = 0;
		for (ViewerIngredient<ITypedIngredient<?>> ingredient : universe.ordered()) {
			List<String> groupIds = matches.get(ingredient.entry());
			if (groupIds == null || groupIds.isEmpty()) continue;
			List<String> frozen = List.copyOf(groupIds);
			candidates.put(ingredient.identity(), frozen);
			edges += frozen.size();
			maxCandidates = Math.max(maxCandidates, frozen.size());
		}
		Map<String, GroupDefinition> snapshot = new LinkedHashMap<>();
		for (GroupDefinition group : groups) snapshot.put(group.id(), group);
		return new PreparedOwnershipBuild(context,
			GroupCandidateIndex.completed(candidates, snapshot, edges, universe.ordered().size(), maxCandidates, universe, failures));
	}

	public record PreparedOwnershipBuild(
		ProjectionContext projectionContext,
		GroupCandidateIndex candidates
	) {
		public PreparedOwnershipBuild {
			Objects.requireNonNull(projectionContext, "projectionContext");
			Objects.requireNonNull(candidates, "candidates");
		}
	}

	public ViewerProjection<ITypedIngredient<?>> project(
		List<ITypedIngredient<?>> filtered,
		String searchText,
		boolean ungroupSmallGroups,
		int ungroupThreshold,
		List<GroupDefinition> groups,
		GroupExpansionState expansionState,
		GroupCandidateIndex ownershipIndex
	) {
		ProjectionContext context = Objects.requireNonNull(
			bootstrapContext.current(), "JEI bootstrap context is not available");
		return project(filtered, searchText, ungroupSmallGroups, ungroupThreshold, groups,
			expansionState, context, ownershipIndex);
	}

	public ViewerProjection<ITypedIngredient<?>> project(
		List<ITypedIngredient<?>> filtered,
		String searchText,
		boolean ungroupSmallGroups,
		int ungroupThreshold,
		List<GroupDefinition> groups,
		GroupExpansionState expansionState,
		ProjectionContext context,
		GroupCandidateIndex ownershipIndex
	) {
		CanonicalizedFiltered canonical = context.canonicalizeFiltered(filtered);
		ViewerSearchSnapshot<ITypedIngredient<?>> snapshot = new ViewerSearchSnapshot<>(
			searchText,
			canonical.entries(),
			ungroupSmallGroups,
			ungroupThreshold
		);
		searchState.update(snapshot);
		Map<String, GroupDefinition> indexedGroups = ownershipIndex.groupSnapshot();
		List<GroupDefinition> projectionGroups = groups.stream()
			.map(group -> indexedGroups.getOrDefault(group.id(), group).withEnabled(group.enabled()))
			.toList();
		return GroupProjectionEngine.project(
			canonical.universe(), snapshot, projectionGroups, expansionState, ownershipIndex
		);
	}

	/**
	 * Publishes and projects JEI search results with cached ownership.
	 *
	 * @param filtered matching JEI ingredients
	 * @param searchText current search text
	 * @param ungroupSmallGroups whether search can ungroup small groups
	 * @param ungroupThreshold the size threshold for ungrouping
	 * @param expansionState current group expansion state
	 * @param projectable the generation supplying ingredient identities and ownership
	 * @return grouped JEI search results
	 */
	public ViewerProjection<ITypedIngredient<?>> project(
		List<ITypedIngredient<?>> filtered,
		String searchText,
		boolean ungroupSmallGroups,
		int ungroupThreshold,
		GroupExpansionState expansionState,
		JeiViewerGroupIndex.ProjectableSnapshot projectable
	) {
		CanonicalizedFiltered canonical = projectable.projectionContext().canonicalizeFiltered(filtered);
		ViewerSearchSnapshot<ITypedIngredient<?>> snapshot = new ViewerSearchSnapshot<>(
			searchText,
			canonical.entries(),
			ungroupSmallGroups,
			ungroupThreshold
		);
		searchState.update(snapshot);
		return GroupProjectionEngine.project(snapshot, expansionState, projectable.owners(), projectable.ownership());
	}

	private ViewerIngredientUniverse<ITypedIngredient<?>> createUniverse(
		List<ITypedIngredient<?>> ingredients,
		IIngredientManager manager
	) {
		List<ViewerIngredient<ITypedIngredient<?>>> entries = new ArrayList<>(ingredients.size());
		for (ITypedIngredient<?> ingredient : ingredients) entries.add(createIngredient(ingredient, manager));
		Set<String> types = new LinkedHashSet<>();
		for (IIngredientType<?> type : manager.getRegisteredIngredientTypes()) {
			if (type == VanillaTypes.ITEM_STACK) types.add("item");
			else if (type == JeiIngredientTypes.getFluidType()) types.add("fluid");
			else {
				String id = JeiIngredientTypes.getCanonicalId(type);
				if (id != null) types.add(id);
			}
		}
		entries.forEach(ingredient -> types.add(ingredient.view().ingredientType()));
		return new ViewerIngredientUniverse<>(entries, null,
			com.starskyxiii.collapsible_groups.viewer.GroupEvaluationContext.minecraft(types, Map.of()));
	}

	private static List<ITypedIngredient<?>> enumerate(IIngredientManager manager) {
		List<ITypedIngredient<?>> result = new ArrayList<>();
		for (IIngredientType<?> type : manager.getRegisteredIngredientTypes()) appendTyped(manager, type, result);
		return List.copyOf(result);
	}

	private static <T> void appendTyped(
		IIngredientManager manager,
		IIngredientType<T> type,
		List<ITypedIngredient<?>> output
	) {
		output.addAll(manager.getAllTypedIngredients(type));
	}

	private static ViewerIngredient<ITypedIngredient<?>> createIngredient(
		ITypedIngredient<?> typed,
		IIngredientManager manager
	) {
		return createIngredientUnchecked(typed, manager);
	}

	private static <T> ViewerIngredient<ITypedIngredient<?>> createIngredientUnchecked(
		ITypedIngredient<T> typed,
		IIngredientManager manager
	) {
		IIngredientHelper<T> helper = manager.getIngredientHelper(typed.getType());
		T value = typed.getIngredient();
		String typeId;
		ViewerIngredient.Kind kind;
		IngredientView view;
		if (typed.getType().equals(VanillaTypes.ITEM_STACK) && value instanceof ItemStack stack) {
			typeId = "item";
			kind = ViewerIngredient.Kind.ITEM;
			view = new ItemStackIngredientView(stack);
		} else if (typed.getType().equals(JeiIngredientTypes.getFluidType())) {
			typeId = "fluid";
			kind = ViewerIngredient.Kind.FLUID;
			JeiFluidIngredient fluid = JeiIngredientTypes.fluidIngredient(typed);
			if (fluid == null) throw new IllegalArgumentException("JEI fluid type could not be converted");
			view = fluid.fluid().view();
		} else {
			String registeredId = JeiIngredientTypes.getCanonicalId(typed.getType());
			typeId = registeredId != null ? registeredId : fallbackTypeId(typed.getType());
			kind = ViewerIngredient.Kind.GENERIC;
			view = new GenericJeiIngredientView<>(typeId, value, helper);
		}
		JeiIngredientIdentityResolver.ResolvedUid uid = JeiIngredientIdentityResolver.resolve(helper, typed);
		return new ViewerIngredient<>(
			uid.identity(typeId), kind, typed, view
		);
	}

	private static String fallbackTypeId(IIngredientType<?> type) {
		return "jei:" + type.getIngredientClass().getName().replaceAll("[^a-zA-Z0-9_.-]", "_");
	}

	private record CanonicalizedFiltered(
		ViewerIngredientUniverse<ITypedIngredient<?>> universe,
		List<ViewerIngredient<ITypedIngredient<?>>> entries
	) {}

	public record ProjectionContext(
		IIngredientManager manager,
		ViewerIngredientUniverse<ITypedIngredient<?>> universe,
		Map<ITypedIngredient<?>, ViewerIngredient<ITypedIngredient<?>>> byEntry,
		List<ViewerIngredientType<ITypedIngredient<?>>> types
	) {
		public ProjectionContext {
			Objects.requireNonNull(manager, "manager");
			Objects.requireNonNull(universe, "universe");
			Objects.requireNonNull(byEntry, "byEntry");
			Objects.requireNonNull(types, "types");
		}

		private CanonicalizedFiltered canonicalizeFiltered(List<ITypedIngredient<?>> filtered) {
			Map<ViewerIngredientIdentity, ViewerIngredient<ITypedIngredient<?>>> canonical =
				new LinkedHashMap<>((int) (filtered.size() / 0.75f) + 1);
			for (ITypedIngredient<?> ingredient : filtered) {
				ViewerIngredient<ITypedIngredient<?>> resolved = byEntry.get(ingredient);
				if (resolved == null) {
					ViewerIngredient<ITypedIngredient<?>> created = createIngredient(ingredient, manager);
					resolved = universe.byIdentity().getOrDefault(created.identity(), created);
				}
				canonical.putIfAbsent(resolved.identity(), resolved);
			}
			return new CanonicalizedFiltered(universe, List.copyOf(canonical.values()));
		}
	}

	private final class JeiPresentation implements ViewerPresentation<ITypedIngredient<?>, Component> {
		private final GroupIconRenderer groupIconRenderer = new GroupIconRenderer();

		@Override
		public void renderIngredient(ViewerIngredient<ITypedIngredient<?>> ingredient, RenderContext context) {
			if (!(context.drawingContext() instanceof GuiGraphicsExtractor graphics)) return;
			renderTyped(graphics, ingredient.entry(), context.x(), context.y());
		}

		@Override
		public void renderHeader(ViewerProjection.GroupHeader<ITypedIngredient<?>> header, RenderContext context) {
			if (!(context.drawingContext() instanceof GuiGraphicsExtractor graphics)) return;
			groupIconRenderer.render(graphics, createGroupIcon(header), context.x(), context.y());
		}

		@Override
		public List<Component> ingredientTooltip(
			ViewerIngredient<ITypedIngredient<?>> ingredient,
			TooltipContext context
		) {
			return getTooltip(ingredient.entry());
		}

		@Override
		public List<Component> headerTooltip(
			ViewerProjection.GroupHeader<ITypedIngredient<?>> header,
			TooltipContext context
		) {
			return List.of(header.group().displayName().toComponent());
		}

		private GroupIcon createGroupIcon(ViewerProjection.GroupHeader<ITypedIngredient<?>> header) {
			List<ITypedIngredient<?>> display = assembleHeaderIcons(
				header.iconIds(), header.fallbackIconIngredients());
			return new GroupIcon(
				header.group().id(),
				header.group().displayName().key(),
				header.group().displayName().fallback(),
				display
			);
		}

		private <T> void renderTyped(GuiGraphicsExtractor graphics, ITypedIngredient<T> typed, int x, int y) {
			IJeiRuntime runtime = JeiRuntimeHolder.get();
			if (runtime == null) return;
			IIngredientRenderer<T> renderer = runtime.getIngredientManager().getIngredientRenderer(typed.getType());
			JeiIngredientRenderBridge.render(graphics, renderer, typed.getIngredient(), x, y);
		}

		private <T> List<Component> getTooltip(ITypedIngredient<T> typed) {
			IJeiRuntime runtime = JeiRuntimeHolder.get();
			if (runtime == null) return List.of();
			Minecraft minecraft = Minecraft.getInstance();
			Item.TooltipContext context = minecraft.level == null
				? Item.TooltipContext.EMPTY
				: Item.TooltipContext.of(minecraft.level);
			return runtime.getIngredientManager().getIngredientRenderer(typed.getType())
				.getTooltip(typed.getIngredient(), context, minecraft.player, TooltipFlag.NORMAL);
		}
	}

	private static final class StandardOverlayHook implements ViewerOverlayHook {
		@Override
		public boolean shouldShowButton(boolean configuredVisible, boolean ingredientListVisible) {
			return configuredVisible && ingredientListVisible;
		}

		@Override
		public Bounds placeButton(Bounds configButton, int gap) {
			return new Bounds(
				configButton.x() - configButton.width() - gap,
				configButton.y(),
				configButton.width(),
				configButton.height()
			);
		}

		@Override
		public int adjustSearchFieldWidth(Bounds searchField, Bounds button, int gap) {
			return Math.max(0, button.x() - gap - searchField.x());
		}

		@Override
		public boolean handleInput(Input input) {
			return false;
		}
	}

	/** One immutable JEI source generation shared by bootstrap, indexing, and search projections. */
	public static final class IngredientSourceSnapshot {
		private final List<ITypedIngredient<?>> ingredients;
		private @Nullable ProjectionContext context;
		private long contextEpoch = -1;

		public IngredientSourceSnapshot(List<ITypedIngredient<?>> ingredients) {
			this.ingredients = List.copyOf(ingredients);
		}

		public List<ITypedIngredient<?>> ingredients() { return ingredients; }

		private synchronized ProjectionContext context(IIngredientManager manager, long epoch,
			java.util.function.Supplier<ProjectionContext> build) {
			if (context == null || context.manager() != manager || contextEpoch != epoch) {
				context = build.get();
				contextEpoch = epoch;
			}
			return context;
		}
	}

	private final class JeiBootstrapContext implements ViewerBootstrapContext<ITypedIngredient<?>> {
		private volatile @Nullable ProjectionContext snapshot;
		private long epoch;

		private synchronized ProjectionContext update(IngredientSourceSnapshot source, IIngredientManager manager,
			BooleanSupplier retired) {
			Objects.requireNonNull(manager, "manager");
			if (retired.getAsBoolean()) throw new CancellationException();
			ProjectionContext next = source.context(manager, epoch, () -> build(source.ingredients(), manager));
			this.snapshot = next;
			return next;
		}

		private ProjectionContext build(List<ITypedIngredient<?>> ingredients, IIngredientManager manager) {
			JeiIngredientTypeDiscovery.discover(manager);
			ViewerIngredientUniverse<ITypedIngredient<?>> universe = createUniverse(ingredients, manager);
			IdentityHashMap<ITypedIngredient<?>, ViewerIngredient<ITypedIngredient<?>>> indexed =
				new IdentityHashMap<>();
			for (ViewerIngredient<ITypedIngredient<?>> ingredient : universe.ordered()) {
				indexed.put(ingredient.entry(), ingredient);
			}
			List<ViewerIngredientType<ITypedIngredient<?>>> types = buildTypes(universe);
			return new ProjectionContext(manager, universe, Collections.unmodifiableMap(indexed), types);
		}

		private synchronized void clear() {
			epoch++;
			snapshot = null;
		}

		private @Nullable ProjectionContext current() {
			return snapshot;
		}

		@Override
		public List<ViewerIngredientType<ITypedIngredient<?>>> ingredientTypes() {
			ProjectionContext current = snapshot;
			return current == null ? List.of() : current.types();
		}

		@Override
		public ViewerIngredientUniverse<ITypedIngredient<?>> universe() {
			ProjectionContext current = snapshot;
			return current == null ? new ViewerIngredientUniverse<>(List.of()) : current.universe();
		}

		private List<ViewerIngredientType<ITypedIngredient<?>>> buildTypes(
			ViewerIngredientUniverse<ITypedIngredient<?>> universe
		) {
			List<ViewerIngredientType<ITypedIngredient<?>>> result = new ArrayList<>();
			for (String canonicalId : IngredientTypeIds.getCanonicalIds()) {
				List<String> aliases = IngredientTypeIds.getAliases().entrySet().stream()
					.filter(entry -> entry.getValue().equals(canonicalId))
					.map(Map.Entry::getKey)
					.toList();
				List<ViewerIngredient<ITypedIngredient<?>>> ingredients = universe.ordered().stream()
					.filter(ingredient -> ingredient.identity().typeId().equals(canonicalId))
					.toList();
				result.add(new ViewerIngredientType<>(canonicalId, aliases, ingredients));
			}
			return List.copyOf(result);
		}
	}

	private static final class JeiSearchState implements ViewerSearchState<ITypedIngredient<?>> {
		private final CopyOnWriteArrayList<Consumer<ViewerSearchSnapshot<ITypedIngredient<?>>>> observers =
			new CopyOnWriteArrayList<>();
		private volatile ViewerSearchSnapshot<ITypedIngredient<?>> snapshot =
			new ViewerSearchSnapshot<>("", List.of(), false, 0);

		private void update(ViewerSearchSnapshot<ITypedIngredient<?>> snapshot) {
			this.snapshot = snapshot;
			publishCurrent();
		}

		private void publishCurrent() {
			for (Consumer<ViewerSearchSnapshot<ITypedIngredient<?>>> observer : observers) observer.accept(snapshot);
		}

		@Override
		public ViewerSearchSnapshot<ITypedIngredient<?>> snapshot() {
			return snapshot;
		}

		@Override
		public ViewerRegistration observe(Consumer<ViewerSearchSnapshot<ITypedIngredient<?>>> observer) {
			observers.add(observer);
			return () -> observers.remove(observer);
		}
	}
}
