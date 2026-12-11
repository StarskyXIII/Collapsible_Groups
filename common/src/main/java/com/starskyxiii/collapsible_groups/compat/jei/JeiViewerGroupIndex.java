package com.starskyxiii.collapsible_groups.compat.jei;

import com.starskyxiii.collapsible_groups.Constants;

import com.starskyxiii.collapsible_groups.compat.jei.data.GenericIngredientRef;
import com.starskyxiii.collapsible_groups.compat.jei.preview.PreviewIngredientRenderer;
import com.starskyxiii.collapsible_groups.group.GroupChangeEvent;
import com.starskyxiii.collapsible_groups.group.GroupDefinition;
import com.starskyxiii.collapsible_groups.viewer.GroupCandidateIndex;
import com.starskyxiii.collapsible_groups.viewer.GroupIndexUpdate;
import com.starskyxiii.collapsible_groups.viewer.GroupProjectionEngine;
import com.starskyxiii.collapsible_groups.viewer.ViewerGroupIndex;
import com.starskyxiii.collapsible_groups.viewer.ViewerGroupDisplaySnapshot;
import com.starskyxiii.collapsible_groups.viewer.ViewerGroupPreviewSnapshot;
import com.starskyxiii.collapsible_groups.viewer.ViewerIngredient;
import com.starskyxiii.collapsible_groups.viewer.ViewerIngredientIdentity;
import com.starskyxiii.collapsible_groups.viewer.ViewerIngredientUniverse;
import com.starskyxiii.collapsible_groups.viewer.ViewerPreviewValue;
import mezz.jei.api.constants.VanillaTypes;
import mezz.jei.api.ingredients.IIngredientHelper;
import mezz.jei.api.ingredients.ITypedIngredient;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.function.Supplier;

/** JEI cache/index implementation of the neutral {@link ViewerGroupIndex} seam. */
public final class JeiViewerGroupIndex implements ViewerGroupIndex {
	private static final JeiViewerGroupIndex INSTANCE = new JeiViewerGroupIndex();
	private static final ExecutorService REBUILD_EXECUTOR = Executors.newSingleThreadExecutor(r -> {
		Thread thread = new Thread(r, "CG-IndexRebuild");
		thread.setDaemon(true);
		return thread;
	});

	/** One coherently published ownership/cache generation. */
	public record Generation(
		GroupCandidateIndex candidates,
		@Nullable Map<String, List<ItemStack>> resolvedItems,
		@Nullable Map<String, List<Object>> resolvedFluids,
		@Nullable Map<String, List<ItemStack>> fullMatchItems,
		@Nullable Map<String, List<Object>> fullMatchFluids,
		@Nullable Map<String, List<GenericIngredientRef>> fullMatchGeneric,
		@Nullable Map<String, Set<String>> itemReverseIndex,
		@Nullable Map<String, Set<String>> fluidReverseIndex,
		@Nullable JeiViewerAdapter.ProjectionContext projectionContext
	) {
		public Generation(
			GroupCandidateIndex candidates,
			@Nullable Map<String, List<ItemStack>> resolvedItems,
			@Nullable Map<String, List<Object>> resolvedFluids,
			@Nullable Map<String, List<ItemStack>> fullMatchItems,
			@Nullable Map<String, List<Object>> fullMatchFluids,
			@Nullable Map<String, List<GenericIngredientRef>> fullMatchGeneric,
			@Nullable Map<String, Set<String>> itemReverseIndex,
			@Nullable Map<String, Set<String>> fluidReverseIndex
		) {
			this(candidates, resolvedItems, resolvedFluids, fullMatchItems, fullMatchFluids,
				fullMatchGeneric, itemReverseIndex, fluidReverseIndex, null);
		}

		public Generation {
			if (candidates == null) throw new NullPointerException("candidates");
			resolvedItems = freezeNullableListMap(resolvedItems);
			resolvedFluids = freezeNullableListMap(resolvedFluids);
			fullMatchItems = freezeNullableListMap(fullMatchItems);
			fullMatchFluids = freezeNullableListMap(fullMatchFluids);
			fullMatchGeneric = freezeNullableListMap(fullMatchGeneric);
			itemReverseIndex = freezeNullableSetMap(itemReverseIndex);
			fluidReverseIndex = freezeNullableSetMap(fluidReverseIndex);
		}
	}

	// Immutable, coherent view of all three manager preview caches from one generation.
	public record FullMatchCacheSnapshot(
		@Nullable Map<String, List<ItemStack>> items,
		@Nullable Map<String, List<Object>> fluids,
		@Nullable Map<String, List<GenericIngredientRef>> generic
	) {
		public boolean complete() {
			return items != null && fluids != null && generic != null;
		}

		public @Nullable FullMatchEntry entry(String groupId) {
			if (!complete() || !items.containsKey(groupId)
				|| !fluids.containsKey(groupId) || !generic.containsKey(groupId)) {
				return null;
			}
			return new FullMatchEntry(items.get(groupId), fluids.get(groupId), generic.get(groupId));
		}
	}

	// One group's three preview kinds, observed or published atomically.
	public record FullMatchEntry(
		List<ItemStack> items,
		List<Object> fluids,
		List<GenericIngredientRef> generic
	) {
		public FullMatchEntry {
			items = List.copyOf(items);
			fluids = List.copyOf(fluids);
			generic = List.copyOf(generic);
		}
	}

    /**
     * Holds the ingredients and ownership for one projectable generation.
     *
     * @param sourceSequence the ingredient source revision
     * @param groups the group definitions for this snapshot
     * @param candidates the matching group candidates
     * @param projectionContext the ingredient lookup context
     * @param ownership the winning group ID for each owned ingredient
     * @param owners the active owning group for each owned ingredient
     */
    public record ProjectableSnapshot(long sourceSequence, List<GroupDefinition> groups,
        GroupCandidateIndex candidates, JeiViewerAdapter.ProjectionContext projectionContext,
        Map<ViewerIngredientIdentity, String> ownership, Map<ViewerIngredientIdentity, GroupDefinition> owners) {}

    private volatile @Nullable ProjectableSnapshot projectable;
    private long sourceSequence;
    private long publishedSourceSequence = -1;
    private final Executor rebuildExecutor;
	private volatile @Nullable Generation published;
	private volatile ViewerIngredientUniverse<ITypedIngredient<?>> universe =
		new ViewerIngredientUniverse<>(List.of());
	private volatile CompletableFuture<Void> readyFuture = CompletableFuture.completedFuture(null);
	private volatile @Nullable Supplier<Generation> rebuildSource;
	private volatile Executor completionExecutor = Runnable::run;
	private volatile Runnable rebuildListener = () -> {};
	private Runnable sourceReload = () -> {};
	private Runnable sourceReset = () -> {};
	private volatile List<GroupDefinition> currentGroups = List.of();
	private long resetSequence;
	private long desiredRevision;

	private JeiViewerGroupIndex() { this(null); }

    JeiViewerGroupIndex(Executor executor) { rebuildExecutor = executor; }

	public static JeiViewerGroupIndex instance() { return INSTANCE; }

	public void configureRebuild(Supplier<Generation> source, Executor completionExecutor,
		Runnable rebuildListener) {
		this.rebuildSource = source;
		this.completionExecutor = completionExecutor;
		this.rebuildListener = rebuildListener;
	}

	public synchronized void configureSourceInvalidation(Runnable onReload, Runnable onReset) {
		sourceReload = onReload;
		sourceReset = onReset;
	}

	public void updateUniverse(ViewerIngredientUniverse<ITypedIngredient<?>> universe) {
		this.universe = universe;
	}

	public void reset() {
		Runnable onReset;
		synchronized (this) {
			resetSequence++;
			sourceSequence++;
			publishedSourceSequence = -1;
			projectable = null;
			desiredRevision = 0L;
			published = null;
			universe = new ViewerIngredientUniverse<>(List.of());
			readyFuture = CompletableFuture.completedFuture(null);
			rebuildSource = null;
			completionExecutor = Runnable::run;
			rebuildListener = () -> {};
			onReset = sourceReset;
			sourceReload = () -> {};
			sourceReset = () -> {};
			currentGroups = List.of();
		}
		onReset.run();
	}

	/** Compatibility hook for viewer bootstrap resets. Prefer {@link #requestRebuild(List)}. */
	public synchronized void invalidateCandidates() {
		desiredRevision++;
        sourceSequence++;
        projectable = null;
		published = null;
	}

	public synchronized void publishGeneration(Generation generation) {
		desiredRevision++;
		published = generation;
        publishedSourceSequence = sourceSequence;
        currentGroups = List.copyOf(generation.candidates().groupSnapshot().values());
        if (generation.projectionContext() != null) universe = generation.projectionContext().universe();
        refreshProjectable();
	}



	@Override public Optional<GroupCandidateIndex> candidates() {
		Generation current = published;
		return current == null ? Optional.empty() : Optional.of(current.candidates());
	}

	@Override public boolean ready() {
		Generation current = published;
		return readyFuture.isDone() && !readyFuture.isCompletedExceptionally() && current != null
			&& current.resolvedItems() != null && current.resolvedFluids() != null;
	}

	/** Returns a complete, same-generation projection input for the overlay render path. */
	public synchronized Optional<Generation> readyGenerationSnapshot() {
		Generation current = published;
		if (!readyFuture.isDone() || readyFuture.isCompletedExceptionally() || readyFuture.isCancelled()
			|| current == null || current.projectionContext() == null
			|| current.resolvedItems() == null || current.resolvedFluids() == null) {
			return Optional.empty();
		}
		return Optional.of(current);
	}

    public synchronized Optional<ProjectableSnapshot> projectableSnapshot() {
        return projectable != null && projectable.sourceSequence() == sourceSequence
            && projectable.projectionContext().universe().sourceToken() == universe.sourceToken()
            ? Optional.of(projectable) : Optional.empty();
    }

    private void refreshProjectable() {
        Generation current = published;
        if (current == null || current.projectionContext() == null || publishedSourceSequence != sourceSequence
            || current.projectionContext().universe().sourceToken() != universe.sourceToken()) {
            projectable = null;
            return;
        }
        var candidates = GroupIndexUpdate.between(current.candidates(), currentGroups).projectableCandidates(current.candidates());
        List<GroupDefinition> groups = List.copyOf(candidates.groupSnapshot().values());
        Map<ViewerIngredientIdentity, String> ownership = GroupProjectionEngine.resolveOwnership(candidates, groups);
        Map<ViewerIngredientIdentity, GroupDefinition> owners = GroupProjectionEngine.owners(ownership, groups);
        projectable = new ProjectableSnapshot(sourceSequence, groups, candidates, current.projectionContext(),
            ownership, owners);
    }

	@Override public CompletableFuture<Void> whenReady() { return readyFuture; }

	@Override public synchronized ViewerGroupDisplaySnapshot displaySnapshot() {
		Generation captured = published;
		var readiness = readyFuture;
		boolean readable = captured != null && captured.fullMatchItems() != null
			&& captured.fullMatchFluids() != null && captured.fullMatchGeneric() != null;
		return new ViewerGroupDisplaySnapshot(readable ? captured.candidates() : null, group -> {
			if (!readable) return Optional.empty();
			FullMatchEntry entry = new FullMatchCacheSnapshot(captured.fullMatchItems(),
				captured.fullMatchFluids(), captured.fullMatchGeneric()).entry(group.id());
			return entry == null ? Optional.empty() : Optional.of(preview(entry, group, captured.projectionContext()));
		}, readiness, !readiness.isDone(), readiness.isCompletedExceptionally());
	}

	public synchronized Optional<FullMatchEntry> cachedFullMatchEntry(GroupDefinition group) {
		Generation captured = published;
		if (!ready() || !matches(captured, group)) return Optional.empty();
		return Optional.ofNullable(new FullMatchCacheSnapshot(captured.fullMatchItems(), captured.fullMatchFluids(),
			captured.fullMatchGeneric()).entry(group.id()));
	}

	private static boolean matches(Generation generation, GroupDefinition group) {
		GroupDefinition indexed = generation == null ? null : generation.candidates().groupSnapshot().get(group.id());
		return indexed != null && indexed.filter().equals(group.filter()) && indexed.documentFormat() == group.documentFormat();
	}

	private static ViewerGroupPreviewSnapshot preview(FullMatchEntry entry, GroupDefinition group,
		@Nullable JeiViewerAdapter.ProjectionContext context) {
		List<ItemStack> items = entry.items();
		List<Object> fluids = entry.fluids();
		List<GenericIngredientRef> generic = entry.generic();
		List<ViewerPreviewValue> itemValues = items.stream().map(ViewerPreviewValue::item).toList();
		List<ViewerPreviewValue> fluidValues = fluids.stream().map(fluid -> ViewerPreviewValue.rendered(
			(graphics, x, y) -> PreviewIngredientRenderer.renderFluid(graphics, fluid, x, y))).toList();
		List<ViewerPreviewValue> genericValues = generic.stream().map(ref -> ViewerPreviewValue.rendered(
			(graphics, x, y) -> renderGeneric(graphics, ref, x, y))).toList();
		List<ViewerPreviewValue> headers = context == null ? List.of()
			: JeiHeaderIconResolver.resolve(group.iconIds(), context.universe()).stream()
				.map(JeiViewerGroupIndex::previewIcon).toList();
		if (headers.isEmpty()) {
			headers = java.util.stream.Stream.of(itemValues, fluidValues, genericValues)
				.flatMap(List::stream).limit(2).toList();
		}
		return new ViewerGroupPreviewSnapshot(itemValues, fluidValues, genericValues, headers);
	}

	@SuppressWarnings("unchecked")
	private static ViewerPreviewValue previewIcon(ITypedIngredient<?> ingredient) {
		return ingredient.getItemStack().map(ViewerPreviewValue::item).orElseGet(() ->
			ViewerPreviewValue.rendered((graphics, x, y) -> PreviewIngredientRenderer.renderGeneric(graphics,
				(mezz.jei.api.ingredients.IIngredientType<Object>) ingredient.getType(), ingredient.getIngredient(), x, y)));
	}

	@SuppressWarnings("unchecked")
	private static void renderGeneric(net.minecraft.client.gui.GuiGraphicsExtractor graphics,
		GenericIngredientRef ref, int x, int y) {
		PreviewIngredientRenderer.renderGeneric(graphics,
			(mezz.jei.api.ingredients.IIngredientType<Object>) ref.type(), ref.ingredient(), x, y);
	}

	@Override public Optional<String> resolveOwner(ViewerIngredientIdentity identity,
		List<GroupDefinition> groups) {
		return Optional.ofNullable(resolveOwnership(groups).get(identity));
	}

	@Override public Map<ViewerIngredientIdentity, String> resolveOwnership(List<GroupDefinition> groups) {
		Generation current = published;
		return current == null ? Map.of()
			: GroupProjectionEngine.resolveOwnership(current.candidates(), groups);
	}

	/**
	 * Resolves editor ItemStack ownership using JEI's component-aware ingredient UID.
	 * Every input used here comes from one ready generation, so a rebuild can never
	 * combine candidates, ingredient helpers, and universe entries from different snapshots.
	 */
	public Map<ItemStack, String> resolveItemOwnership(
		List<ItemStack> entries,
		List<GroupDefinition> groups
	) {
		Generation generation = readyGenerationSnapshot().orElse(null);
		if (generation == null) return Map.of();
		JeiViewerAdapter.ProjectionContext context = generation.projectionContext();
		if (context == null) return Map.of();

		IIngredientHelper<ItemStack> helper;
		try {
			helper = context.manager().getIngredientHelper(VanillaTypes.ITEM_STACK);
		} catch (RuntimeException | LinkageError ignored) {
			return Map.of();
		}

		Map<ViewerIngredientIdentity, String> ownership =
			GroupProjectionEngine.resolveOwnership(generation.candidates(), groups);
		Map<ItemStack, ViewerIngredientIdentity> canonical = new IdentityHashMap<>();
		for (ViewerIngredient<ITypedIngredient<?>> ingredient : context.universe().items()) {
			try {
				ingredient.entry().getItemStack().ifPresent(stack ->
					canonical.putIfAbsent(stack, ingredient.identity()));
			} catch (RuntimeException | LinkageError ignored) {
				// A broken third-party ingredient must not make the editor unusable.
			}
		}

		return resolveExactOwnership(entries, ownership, canonical, stack -> {
			try {
				return context.manager().createTypedIngredient(VanillaTypes.ITEM_STACK, stack, false)
					.flatMap(typed -> JeiIngredientIdentityResolver.resolveStrict(helper, typed))
					.map(uid -> uid.identity("item"));
			} catch (RuntimeException | LinkageError ignored) {
				return Optional.empty();
			}
		});
	}

	static <T> Map<T, String> resolveExactOwnership(
		List<T> entries,
		Map<ViewerIngredientIdentity, String> ownership,
		Map<T, ViewerIngredientIdentity> canonicalIdentities,
		Function<T, Optional<ViewerIngredientIdentity>> copiedIdentity
	) {
		Map<T, String> result = new IdentityHashMap<>();
		for (T entry : entries) {
			ViewerIngredientIdentity identity = canonicalIdentities.get(entry);
			if (identity == null) identity = copiedIdentity.apply(entry).orElse(null);
			if (identity == null) continue;
			String groupId = ownership.get(identity);
			if (groupId != null) result.put(entry, groupId);
		}
		return Collections.unmodifiableMap(result);
	}

	@Override public synchronized void onGroupChange(GroupChangeEvent.Kind kind,
		List<GroupDefinition> groups) {
		currentGroups = List.copyOf(groups);
		switch (kind) {
			case ENABLED -> {
				Generation current = published;
				if (current != null) {
					Resolved resolved = resolve(current.candidates(), groups);
					published = new Generation(current.candidates(), resolved.items(), resolved.fluids(),
						current.fullMatchItems(), current.fullMatchFluids(), current.fullMatchGeneric(),
						resolved.itemIds(), resolved.fluidIds(), current.projectionContext());
				}
			}
			case STRUCTURE -> { }
			case FULL -> {
				Generation current = published;
				if (current != null) {
					published = new Generation(current.candidates(), null, null,
						current.fullMatchItems(), current.fullMatchFluids(), current.fullMatchGeneric(),
						null, null, current.projectionContext());
				}
				desiredRevision++;
				startConfiguredRebuild();
			}
			case SOURCE_RELOAD, KUBEJS_REPLACE -> {
				sourceSequence++;
                projectable = null;
				sourceReload.run();
				Generation current = published;
				if (current != null) {
					published = new Generation(current.candidates(), null, null,
						null, null, null, null, null, current.projectionContext());
				}
				desiredRevision++;
				startConfiguredRebuild();
			}
		}
        refreshProjectable();
	}

	public synchronized CompletableFuture<Void> requestRebuild(List<GroupDefinition> groups) {
		currentGroups = List.copyOf(groups);
        refreshProjectable();
		desiredRevision++;
		startConfiguredRebuild();
		return readyFuture;
	}

	private void startConfiguredRebuild() {
		if (!readyFuture.isDone()) return;
		Supplier<Generation> source = rebuildSource;
		if (source == null) return;
		long sequence = resetSequence;
		CompletableFuture<Void> loop = new CompletableFuture<>();
		readyFuture = loop;
		scheduleRebuild(sequence, loop);
	}

	private void scheduleRebuild(long sequence, CompletableFuture<Void> loop) {
		Supplier<Generation> source;
		long capturedRevision;
		synchronized (this) {
			if (sequence != resetSequence) {
				loop.complete(null);
				return;
			}
			source = rebuildSource;
			if (source == null) {
				loop.complete(null);
				return;
			}
			capturedRevision = desiredRevision;
		}

		CompletableFuture.supplyAsync(source, rebuildExecutor == null ? REBUILD_EXECUTOR : rebuildExecutor).whenComplete((generation, failure) -> {
			boolean trailing;
			synchronized (this) {
				if (sequence != resetSequence) {
					loop.complete(null);
					return;
				}
				trailing = capturedRevision != desiredRevision;
				if (failure != null && !trailing) {
					Constants.LOG.error("JEI group index rebuild failed", failure);
					loop.completeExceptionally(failure);
					return;
				}
				if (!trailing) {
					published = withCurrentEnabledState(generation);
                    publishedSourceSequence = sourceSequence;
                    refreshProjectable();
					loop.complete(null);
				}
			}
			if (trailing) {
				scheduleRebuild(sequence, loop);
				return;
			}
			completionExecutor.execute(() -> {
				synchronized (this) {
					if (sequence != resetSequence || readyFuture != loop) return;
				}
				rebuildListener.run();
			});
		});
	}

	/** Starts the configured rebuild for a cold editor without running it on the render thread. */
	public synchronized CompletableFuture<Void> ensureReadyAsync(List<GroupDefinition> groups) {
		currentGroups = List.copyOf(groups);
		if (published != null && readyFuture.isDone()) return CompletableFuture.completedFuture(null);
		startConfiguredRebuild();
		return readyFuture;
	}

	public CompletableFuture<Void> prepareEditorAsync(List<GroupDefinition> groups, Runnable warmCaches) {
		return ensureReadyAsync(groups).thenRunAsync(warmCaches, REBUILD_EXECUTOR);
	}

	private Generation withCurrentEnabledState(Generation generation) {
		Map<String, GroupDefinition> snapshot = generation.candidates().groupSnapshot();
		boolean unchanged = snapshot.size() == currentGroups.size();
		if (unchanged) {
			for (GroupDefinition group : currentGroups) {
				GroupDefinition built = snapshot.get(group.id());
				if (built == null || built.enabled() != group.enabled()) {
					unchanged = false;
					break;
				}
			}
		}
		if (unchanged) return generation;
		Resolved resolved = resolve(generation.candidates(), currentGroups);
		return new Generation(generation.candidates(), resolved.items(), resolved.fluids(),
			generation.fullMatchItems(), generation.fullMatchFluids(), generation.fullMatchGeneric(),
			resolved.itemIds(), resolved.fluidIds(), generation.projectionContext());
	}

	private Resolved resolve(GroupCandidateIndex index, List<GroupDefinition> groups) {
		return resolve(universe, index, groups);
	}

	public static Generation completeGeneration(GroupCandidateIndex candidates,
		Map<String, List<ItemStack>> items, Map<String, List<Object>> fluids,
		Map<String, List<GenericIngredientRef>> generic, JeiViewerAdapter.ProjectionContext context,
		List<GroupDefinition> groups) {
		Resolved resolved = resolve(context.universe(), candidates, groups);
		return new Generation(candidates, resolved.items(), resolved.fluids(), items, fluids, generic,
			resolved.itemIds(), resolved.fluidIds(), context);
	}

	private static Resolved resolve(ViewerIngredientUniverse<ITypedIngredient<?>> universe,
		GroupCandidateIndex index, List<GroupDefinition> groups) {
		Map<ViewerIngredientIdentity, String> ownership = GroupProjectionEngine.resolveOwnership(index, groups);
		Map<String, List<ItemStack>> items = new LinkedHashMap<>();
		Map<String, List<Object>> fluids = new LinkedHashMap<>();
		Map<String, Set<String>> itemIds = new LinkedHashMap<>();
		Map<String, Set<String>> fluidIds = new LinkedHashMap<>();
		for (GroupDefinition group : groups) {
			items.put(group.id(), new ArrayList<>());
			fluids.put(group.id(), new ArrayList<>());
		}
		for (ViewerIngredient<ITypedIngredient<?>> ingredient : universe.ordered()) {
			String groupId = ownership.get(ingredient.identity());
			if (groupId == null) continue;
			switch (ingredient.kind()) {
				case ITEM -> ingredient.entry().getItemStack().ifPresent(stack -> {
					items.computeIfAbsent(groupId, ignored -> new ArrayList<>()).add(stack);
					String id = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
					itemIds.computeIfAbsent(id, ignored -> new LinkedHashSet<>()).add(groupId);
				});
				case FLUID -> {
					Object viewerValue = ingredient.entry().getIngredient();
					fluids.computeIfAbsent(groupId, ignored -> new ArrayList<>()).add(viewerValue);
					var fluidId = ingredient.view().resourceLocation();
					if (fluidId != null) fluidIds.computeIfAbsent(fluidId.toString(), ignored -> new LinkedHashSet<>())
						.add(groupId);
				}
				case GENERIC -> { }
			}
		}
		return new Resolved(items, fluids, itemIds, fluidIds);
	}

	private record Resolved(Map<String, List<ItemStack>> items, Map<String, List<Object>> fluids,
		Map<String, Set<String>> itemIds, Map<String, Set<String>> fluidIds) {}

	public @Nullable List<ItemStack> resolvedItems(String groupId) {
		Map<String, List<ItemStack>> cache = resolvedItemsCache();
		return cache == null ? null : cache.get(groupId);
	}
	public @Nullable Map<String, List<ItemStack>> resolvedItemsCache() {
		Generation current = published; return current == null ? null : current.resolvedItems();
	}
	public @Nullable Map<String, List<Object>> resolvedFluidsCache() {
		Generation current = published; return current == null ? null : current.resolvedFluids();
	}
	public @Nullable List<Object> resolvedFluids(String groupId) {
		Map<String, List<Object>> cache = resolvedFluidsCache(); return cache == null ? null : cache.get(groupId);
	}
	public @Nullable Map<String, Set<String>> itemReverseIndex() {
		Generation current = published; return current == null ? null : current.itemReverseIndex();
	}
	public @Nullable Map<String, Set<String>> fluidReverseIndex() {
		Generation current = published; return current == null ? null : current.fluidReverseIndex();
	}


	public synchronized void setResolvedItemsByGroup(Map<String, List<ItemStack>> values) {
		Generation g = baseGeneration(); published = new Generation(g.candidates(), values, g.resolvedFluids(),
			g.fullMatchItems(), g.fullMatchFluids(), g.fullMatchGeneric(), g.itemReverseIndex(), g.fluidReverseIndex(),
			g.projectionContext());
	}
	public synchronized void setResolvedFluidsByGroup(Map<String, List<Object>> values) {
		Generation g = baseGeneration(); published = new Generation(g.candidates(), g.resolvedItems(), values,
			g.fullMatchItems(), g.fullMatchFluids(), g.fullMatchGeneric(), g.itemReverseIndex(), g.fluidReverseIndex(),
			g.projectionContext());
	}
	public synchronized void setItemCaches(Map<String, List<ItemStack>> resolvedItems,
		Map<String, List<ItemStack>> fullMatchItems, Map<String, Set<String>> itemReverseIndex) {
		Generation g = baseGeneration();
		desiredRevision++;
		published = new Generation(g.candidates(), resolvedItems, g.resolvedFluids(),
			fullMatchItems, g.fullMatchFluids(), g.fullMatchGeneric(),
			itemReverseIndex, g.fluidReverseIndex(), g.projectionContext());
	}
	public synchronized void setItemReverseIndex(Map<String, Set<String>> values) {
		Generation g = baseGeneration(); published = new Generation(g.candidates(), g.resolvedItems(), g.resolvedFluids(),
			g.fullMatchItems(), g.fullMatchFluids(), g.fullMatchGeneric(), values, g.fluidReverseIndex(),
			g.projectionContext());
	}
	public synchronized void setFluidReverseIndex(Map<String, Set<String>> values) {
		Generation g = baseGeneration(); published = new Generation(g.candidates(), g.resolvedItems(), g.resolvedFluids(),
			g.fullMatchItems(), g.fullMatchFluids(), g.fullMatchGeneric(), g.itemReverseIndex(), values,
			g.projectionContext());
	}

	public synchronized void clearResolvedCaches() {
		if (published == null) return; Generation g = published;
		published = new Generation(g.candidates(), null, null, g.fullMatchItems(), g.fullMatchFluids(),
			g.fullMatchGeneric(), null, null, g.projectionContext());
	}
	public synchronized void clearPreviewCaches() {
		if (published == null) return; Generation g = published;
		desiredRevision++;
		published = new Generation(g.candidates(), g.resolvedItems(), g.resolvedFluids(), null, null, null,
			g.itemReverseIndex(), g.fluidReverseIndex(), g.projectionContext());
	}
	public synchronized void invalidateFirstMatch(String groupId) {
		if (published == null) return;
		Generation g = published;
		Map<String, List<ItemStack>> items = copyWithout(g.resolvedItems(), groupId);
		Map<String, List<Object>> fluids = copyWithout(g.resolvedFluids(), groupId);
		desiredRevision++;
		published = new Generation(g.candidates(), items, fluids, g.fullMatchItems(),
			g.fullMatchFluids(), g.fullMatchGeneric(), g.itemReverseIndex(), g.fluidReverseIndex(),
			g.projectionContext());
	}
	public synchronized void invalidateFullMatch(String groupId) {
		if (published == null) return;
		Generation g = published;
		desiredRevision++;
		published = new Generation(g.candidates(), g.resolvedItems(), g.resolvedFluids(),
			copyWithout(g.fullMatchItems(), groupId), copyWithout(g.fullMatchFluids(), groupId),
			copyWithout(g.fullMatchGeneric(), groupId), g.itemReverseIndex(), g.fluidReverseIndex(),
			g.projectionContext());
	}

	private Generation baseGeneration() {
		Generation current = published;
		if (current != null) return current;
		return new Generation(new GroupCandidateIndex(Map.of(), Map.of(), 0, 0, 0),
			null, null, null, null, null, null, null);
	}

	private static <T> @Nullable Map<String, List<T>> freezeNullableListMap(
		@Nullable Map<String, List<T>> values) {
		if (values == null) return null;
		Map<String, List<T>> copy = new LinkedHashMap<>(Math.max(16, values.size() * 2));
		values.forEach((key, value) -> copy.put(key, List.copyOf(value)));
		return Map.copyOf(copy);
	}
	private static @Nullable Map<String, Set<String>> freezeNullableSetMap(
		@Nullable Map<String, Set<String>> values) {
		if (values == null) return null;
		Map<String, Set<String>> copy = new LinkedHashMap<>(Math.max(16, values.size() * 2));
		values.forEach((key, value) -> copy.put(key, Set.copyOf(value)));
		return Map.copyOf(copy);
	}

	private static <T> @Nullable Map<String, List<T>> copyWithout(
		@Nullable Map<String, List<T>> source, String groupId) {
		if (source == null) return null;
		Map<String, List<T>> copy = new LinkedHashMap<>(source);
		copy.remove(groupId);
		return copy;
	}

}
