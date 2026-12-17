package com.starskyxiii.collapsible_groups.compat.jei.editor;

import com.starskyxiii.collapsible_groups.client.editor.EditorFluidIngredientView;
import com.starskyxiii.collapsible_groups.client.editor.EditorGenericIngredientView;
import com.starskyxiii.collapsible_groups.client.editor.EditorRuntimeAccess;
import com.starskyxiii.collapsible_groups.client.editor.EditorIngredientTypes;
import com.starskyxiii.collapsible_groups.client.editor.EditorIngredientTags;
import com.starskyxiii.collapsible_groups.client.editor.EditorTagCatalog;
import com.starskyxiii.collapsible_groups.client.editor.EditorIngredientIds;
import com.starskyxiii.collapsible_groups.client.editor.EditorIdCatalog;
import com.starskyxiii.collapsible_groups.client.editor.model.AppearanceDraft;
import com.starskyxiii.collapsible_groups.client.preview.GroupPreviewEntry;
import com.starskyxiii.collapsible_groups.compat.jei.preview.JeiGroupPreviewEntries;
import com.starskyxiii.collapsible_groups.client.preview.GroupPreviewTooltip;
import com.starskyxiii.collapsible_groups.compat.jei.JeiViewerGroupIndex;
import com.starskyxiii.collapsible_groups.compat.jei.runtime.EditorItemIndex;
import com.starskyxiii.collapsible_groups.compat.jei.runtime.EditorItemUniverseProvider;
import com.starskyxiii.collapsible_groups.compat.jei.runtime.GroupRegistry;
import com.starskyxiii.collapsible_groups.compat.jei.runtime.PerformanceTrace;
import com.starskyxiii.collapsible_groups.client.preview.GroupSampleRenderer;
import com.starskyxiii.collapsible_groups.group.GroupDefinition;
import com.starskyxiii.collapsible_groups.group.GroupIconDefinition;
import com.starskyxiii.collapsible_groups.group.filter.GroupFilterEditorDraft;
import com.starskyxiii.collapsible_groups.ingredient.IngredientSearchQuery;
import com.starskyxiii.collapsible_groups.viewer.ViewerIngredientIdentity;
import com.starskyxiii.collapsible_groups.platform.Services;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/** JEI implementation of the neutral editor runtime boundary. */
public class JeiEditorRuntimeAccess implements EditorRuntimeAccess {
	private final com.starskyxiii.collapsible_groups.client.preview.PreviewRenderCache renderCache =
		new com.starskyxiii.collapsible_groups.client.preview.PreviewRenderCache();

	private final EditorIngredientTypes.Cache typeCache = new EditorIngredientTypes.Cache();
	private final EditorTagCatalog tagCatalog = new EditorTagCatalog();
	private final EditorIdCatalog idCatalog = new EditorIdCatalog(16);

	@Override public void updateIngredientIds(String requested) {
		long started = beginTrace();
		var context = JeiViewerGroupIndex.instance().readyGenerationSnapshot()
			.map(JeiViewerGroupIndex.Generation::projectionContext).orElse(null);
		var type = EditorIngredientIds.findType(context == null ? null : context.types(), requested);
		idCatalog.update(context, type == null ? requested : type.canonicalId(),
			context == null ? EditorIngredientIds.Status.PENDING
				: type == null ? EditorIngredientIds.Status.TYPE_MISSING : EditorIngredientIds.Status.READY,
			() -> EditorIngredientIds.sources(type),
			() -> JeiViewerGroupIndex.instance().readyGenerationSnapshot()
				.map(value -> value.projectionContext() == context).orElse(false));
		logIfSlow("editor.ids", started, 50, requested);
	}

	@Override public EditorIngredientIds ingredientIds(String requested) {
		var context = JeiViewerGroupIndex.instance().readyGenerationSnapshot()
			.map(JeiViewerGroupIndex.Generation::projectionContext).orElse(null);
		if (context == null) return EditorIngredientIds.PENDING;
		var type = EditorIngredientIds.findType(context == null ? null : context.types(), requested);
		return idCatalog.snapshot(context, type == null ? requested : type.canonicalId());
	}

	@Override public void cancelIngredientIds() { idCatalog.cancel(); }

	@Override public void updateIngredientTags(String requested) {
		long started = beginTrace();
		var context = JeiViewerGroupIndex.instance().readyGenerationSnapshot()
			.map(JeiViewerGroupIndex.Generation::projectionContext).orElse(null);
		var type = context == null ? null : context.types().stream()
			.filter(value -> value.matchesId(requested)).findFirst().orElse(null);
		tagCatalog.update(context, type == null ? requested : type.canonicalId(),
			context == null ? EditorIngredientTags.Status.PENDING
				: type == null ? EditorIngredientTags.Status.TYPE_MISSING : EditorIngredientTags.Status.READY,
			EditorIngredientTags.Coverage.OBSERVED_ONLY,
			() -> type.ingredients().stream().map(ingredient -> new EditorTagCatalog.Source(null,
				() -> ingredient.kind() == com.starskyxiii.collapsible_groups.viewer.ViewerIngredient.Kind.GENERIC
					? ingredientTagStream(context.manager(), ingredient.entry()) : null)).iterator(),
			() -> JeiViewerGroupIndex.instance().readyGenerationSnapshot()
				.map(value -> value.projectionContext() == context).orElse(false));
		logIfSlow("editor.tags", started, 50, requested);
	}

	private static <T> java.util.stream.Stream<String> ingredientTagStream(
		mezz.jei.api.runtime.IIngredientManager manager, mezz.jei.api.ingredients.ITypedIngredient<T> ingredient) {
		var stream = manager.getIngredientHelper(ingredient.getType()).getTagStream(ingredient.getIngredient());
		return stream == null ? null : stream.map(value -> value == null ? null : value.toString());
	}

	@Override public EditorIngredientTags ingredientTags(String requested) {
		var context = JeiViewerGroupIndex.instance().readyGenerationSnapshot()
			.map(JeiViewerGroupIndex.Generation::projectionContext).orElse(null);
		String canonical = context == null ? requested : context.types().stream()
			.filter(value -> value.matchesId(requested)).map(value -> value.canonicalId()).findFirst().orElse(requested);
		return tagCatalog.snapshot(context, canonical);
	}

	@Override public void cancelIngredientTags() { tagCatalog.cancel(); }

	@Override public EditorIngredientTypes ingredientTypes() {
		var context = JeiViewerGroupIndex.instance().readyGenerationSnapshot()
			.map(JeiViewerGroupIndex.Generation::projectionContext);
		return typeCache.get(context.map(value -> (Object) value.universe()).orElse(null),
			() -> EditorIngredientTypes.from(context.orElseThrow().types()));
	}

	@Override public Object previewGeneration() {
		return JeiViewerGroupIndex.instance().readyGenerationSnapshot()
			.map(JeiViewerGroupIndex.Generation::projectionContext)
			.map(context -> (Object) context.universe()).orElse(null);
	}

	@Override public void closeEditor() {
		renderCache.clear();
		typeCache.clear();
		var client = net.minecraft.client.Minecraft.getInstance();
		Runnable clearCatalogs = () -> { tagCatalog.clear(); idCatalog.clear(); };
		if (client == null || client.isSameThread()) clearCatalogs.run(); else client.execute(clearCatalogs);
	}
	@Override
	public List<ItemStack> allItems() {
		return List.copyOf(EditorItemUniverseProvider.INSTANCE.allStacks());
	}

	@Override
	public List<EditorFluidIngredientView> allFluids(String traceName) {
		GroupRegistry.populateJeiCachesIfEmpty();
		return EditorFluidIngredientHelper.buildViews(GroupRegistry.getJeiAllFluids(), traceName);
	}

	@Override
	public List<EditorGenericIngredientView> allGenericIngredients(String traceName) {
		GroupRegistry.populateJeiCachesIfEmpty();
		return EditorGenericIngredientHelper.buildViews(GroupRegistry.getJeiAllGenericIngredients(), traceName);
	}

	@Override public List<GroupDefinition> allGroups() { return GroupRegistry.getAllIncludingKubeJs(); }
	@Override public Map<String, Set<String>> fluidReverseIndex() { return GroupRegistry.getFluidIdToGroupIds(); }

	@Override
	public Map<ItemStack, List<String>> itemOwnership(List<ItemStack> entries, List<GroupDefinition> groups) {
		Map<String, GroupDefinition> byId = new java.util.LinkedHashMap<>();
		groups.forEach(group -> byId.put(group.id(), group));
		Map<ItemStack, String> resolved = JeiViewerGroupIndex.instance().resolveItemOwnership(entries, groups);
		Map<ItemStack, List<String>> ownership = new java.util.IdentityHashMap<>();
		for (Map.Entry<ItemStack, String> entry : resolved.entrySet()) {
			GroupDefinition owner = byId.get(entry.getValue());
			if (owner != null) ownership.put(entry.getKey(),
				List.of(com.starskyxiii.collapsible_groups.client.editor.EditorGroupOwnershipHelper.displayName(owner)));
		}
		return ownership;
	}

	@Override
	public List<EditorFluidIngredientView> filterFluids(List<EditorFluidIngredientView> entries,
		Map<EditorFluidIngredientView, List<String>> ownership, boolean hideUsed, IngredientSearchQuery query) {
		return EditorFluidIngredientHelper.filterViews(entries, ownership, hideUsed, query);
	}

	@Override
	public List<EditorGenericIngredientView> filterGeneric(List<EditorGenericIngredientView> entries,
		Map<EditorGenericIngredientView, List<String>> ownership, boolean hideUsed, IngredientSearchQuery query) {
		return EditorGenericIngredientHelper.filterViews(entries, ownership, hideUsed, query);
	}

	@Override
	public Map<EditorFluidIngredientView, List<String>> fluidOwnership(List<EditorFluidIngredientView> entries,
		Map<String, String> names, List<GroupDefinition> groups, Map<String, Set<String>> reverseIndex) {
		return EditorFluidIngredientHelper.buildOwnership(entries, names, groups, reverseIndex);
	}

	@Override
	public Map<EditorGenericIngredientView, List<String>> genericOwnership(List<EditorGenericIngredientView> entries,
		List<GroupDefinition> groups) {
		Map<String, GroupDefinition> byId = new java.util.LinkedHashMap<>();
		groups.forEach(group -> byId.put(group.id(), group));
		Map<ViewerIngredientIdentity, String> resolved = JeiViewerGroupIndex.instance().resolveOwnership(groups);
		Map<EditorGenericIngredientView, List<String>> ownership = new java.util.IdentityHashMap<>();
		for (EditorGenericIngredientView entry : entries) {
			String groupId = resolved.get(
				new ViewerIngredientIdentity(entry.typeId(),
					EditorGenericIngredientHelper.identityValueId(entry),
					EditorGenericIngredientHelper.identityKey(entry)));
			GroupDefinition owner = byId.get(groupId);
			if (owner != null) ownership.put(entry,
				List.of(com.starskyxiii.collapsible_groups.client.editor.EditorGroupOwnershipHelper.displayName(owner)));
		}
		return ownership;
	}

	@Override public void renderFluid(GuiGraphicsExtractor g, EditorFluidIngredientView entry, int x, int y) {
		EditorFluidIngredientHelper.render(g, entry, x, y);
	}
	@Override public void renderGeneric(GuiGraphicsExtractor g, EditorGenericIngredientView entry, int x, int y) {
		EditorGenericIngredientHelper.render(g, entry, x, y);
	}
	@Override public List<Component> fluidTooltip(EditorFluidIngredientView entry) {
		return EditorFluidIngredientHelper.tooltipLines(entry);
	}
	@Override public List<Component> genericTooltip(EditorGenericIngredientView entry) {
		return EditorGenericIngredientHelper.tooltipLines(entry);
	}

	@Override public List<ItemStack> resolveEditorDraftItems(GroupFilterEditorDraft draft, boolean enabled) {
		return GroupRegistry.resolveEditorDraftItems(draft, enabled);
	}
	@Override public List<ItemStack> resolveHybridEditorDraftItems(GroupFilterEditorDraft draft, boolean enabled) {
		return GroupRegistry.resolveHybridEditorDraftItems(draft, enabled);
	}
	@Override public List<ItemStack> resolveItems(GroupDefinition definition) { return GroupRegistry.resolveItems(definition); }
	@Override public List<EditorFluidIngredientView> resolveFluids(GroupDefinition definition, String traceName) {
		return EditorFluidIngredientHelper.buildViews(GroupRegistry.resolveFluids(definition), traceName);
	}
	@Override public List<EditorGenericIngredientView> resolveGenericIngredients(GroupDefinition definition, String traceName) {
		return EditorGenericIngredientHelper.buildViews(GroupRegistry.resolveGenericIngredients(definition), traceName);
	}
	@Override
	public CompletableFuture<Void> prepareEditorEntry(GroupDefinition definition) {
		long startedAt = PerformanceTrace.begin();
		return JeiViewerGroupIndex.instance().prepareEditorAsync(GroupRegistry.getAllIncludingKubeJs(), () -> {
			GroupRegistry.warmEditorItemIndex();
		}).whenComplete((ignored, error) -> PerformanceTrace.logIfSlow("GroupEditorScreen.entry", startedAt, 0,
			"group=" + definition.id() + " ready=" + (error == null)
				+ " elapsedMillis=" + PerformanceTrace.elapsedMillis(startedAt)));
	}
	@Override public List<ItemStack> cachedFullMatchItems(GroupDefinition definition) {
		return JeiViewerGroupIndex.instance().cachedFullMatchEntry(definition).map(JeiViewerGroupIndex.FullMatchEntry::items).orElse(null);
	}
	@Override public List<EditorFluidIngredientView> cachedFullMatchFluids(GroupDefinition definition, String traceName) {
		List<Object> values = JeiViewerGroupIndex.instance().cachedFullMatchEntry(definition).map(JeiViewerGroupIndex.FullMatchEntry::fluids).orElse(null);
		return values == null ? null : EditorFluidIngredientHelper.buildViews(values, traceName);
	}
	@Override public List<EditorGenericIngredientView> cachedFullMatchGeneric(GroupDefinition definition, String traceName) {
		List<com.starskyxiii.collapsible_groups.compat.jei.data.GenericIngredientRef> values =
			JeiViewerGroupIndex.instance().cachedFullMatchEntry(definition).map(JeiViewerGroupIndex.FullMatchEntry::generic).orElse(null);
		return values == null ? null : EditorGenericIngredientHelper.buildViews(values, traceName);
	}
	@Override public boolean verifyItemIndex() { return EditorItemIndex.isVerifyEnabled(); }
	@Override public long beginTrace() { return PerformanceTrace.begin(); }
	@Override public void logIfSlow(String name, long startedAt, long thresholdMillis, String details) {
		PerformanceTrace.logIfSlow(name, startedAt, thresholdMillis, details);
	}

	@Override public Optional<GroupDefinition> findGroup(String id) { return GroupRegistry.findById(id); }
	@Override public void saveQuietly(GroupDefinition definition) { GroupRegistry.saveQuietly(definition); }
    @Override public boolean saveChecked(GroupDefinition definition) { return GroupRegistry.saveQuietlyChecked(definition); }
	@Override public String sanitizeGeneratedIdBase(String name) { return GroupRegistry.sanitizeGeneratedIdBase(name); }
	@Override public String generateUniqueId(String name) { return GroupRegistry.generateUniqueId(name); }
	@Override public String generateUniqueIdIncludingKubeJs(String name) {
		return GroupRegistry.generateUniqueIdIncludingKubeJs(name);
	}
	@Override public void notifyViewer() { GroupRegistry.notifyJei(); }
	@Override public boolean setEnabledQuietlyWithoutEvent(String id, boolean enabled) {
		return GroupRegistry.setEnabledQuietlyWithoutEvent(id, enabled);
	}

	@Override
	public List<PreviewEntry> resolveHeaderIcons(List<GroupIconDefinition> iconIds, List<PreviewEntry> fallbackEntries) {
		List<mezz.jei.api.ingredients.ITypedIngredient<?>> resolved =
			com.starskyxiii.collapsible_groups.compat.jei.JeiViewerAdapter.instance()
				.resolveHeaderIconIngredients(iconIds);
		if (resolved.isEmpty()) return fallbackEntries.stream().limit(2).toList();
		List<PreviewEntry> entries = new ArrayList<>(resolved.size());
		for (mezz.jei.api.ingredients.ITypedIngredient<?> typed : resolved) {
			typed.getItemStack().ifPresentOrElse(stack -> entries.add(PreviewEntry.item(stack)), () -> {
				Object fluid = com.starskyxiii.collapsible_groups.compat.jei.preview.PreviewIngredientRenderer
					.getFluidIngredient(typed);
				if (fluid != null) {
					List<EditorFluidIngredientView> views = EditorFluidIngredientHelper.buildViews(
						List.of(fluid), "EditorHeaderIcon.fluid");
					if (!views.isEmpty()) entries.add(PreviewEntry.fluid(views.get(0)));
				} else {
					@SuppressWarnings("unchecked")
					mezz.jei.api.ingredients.IIngredientType<Object> type =
						(mezz.jei.api.ingredients.IIngredientType<Object>) typed.getType();
					String typeId = com.starskyxiii.collapsible_groups.compat.jei.JeiIngredientTypes
						.getCanonicalId(type);
					if (typeId == null || typeId.isBlank()) {
						String uid = type.getUid();
						typeId = uid == null || uid.isBlank()
							? "jei:" + type.getIngredientClass().getName()
							: uid;
					}
					List<EditorGenericIngredientView> views = EditorGenericIngredientHelper.buildViews(
						List.of(new com.starskyxiii.collapsible_groups.compat.jei.data.GenericIngredientRef(
							typeId, type, typed.getIngredient())), "EditorHeaderIcon.generic");
					if (!views.isEmpty()) entries.add(PreviewEntry.generic(views.get(0)));
				}
			});
		}
		return List.copyOf(entries);
	}

	@Override
	public PreviewLayout renderPreview(GuiGraphicsExtractor graphics, PreviewRect area, boolean expanded, int page,
		AppearanceDraft appearance, List<PreviewEntry> headerIcons, List<PreviewEntry> items, Font font,
		PreviewFallbacks fallbacks, int mouseX, int mouseY, int heldPageDirection) {
		List<GroupPreviewEntry> convertedHeaders = convertPreviewEntries(headerIcons);
		List<GroupPreviewEntry> convertedItems = convertPreviewEntries(items);
		GroupSampleRenderer.Layout layout = GroupSampleRenderer.render(graphics, rect(area), expanded, page,
			appearance.toTheme(), convertedHeaders, convertedItems, font, new GroupSampleRenderer.Fallbacks(
				fallbacks.nameRgb(), fallbacks.collapsedHeaderArgb(), fallbacks.expandedHeaderArgb(),
				fallbacks.expandedGroupArgb(), fallbacks.expandedBorderArgb()), mouseX, mouseY, heldPageDirection);
		return layout(layout);
	}

	private List<GroupPreviewEntry> convertPreviewEntries(List<PreviewEntry> entries) {
		return renderCache.resolve(previewGeneration(), entries, entry -> switch (entry.kind()) {
				case ITEM -> GroupPreviewEntry.ofItem((ItemStack) entry.value());
				case FLUID -> JeiGroupPreviewEntries.ofFluid(((EditorFluidIngredientView) entry.value()).ingredient());
				case GENERIC -> {
					EditorGenericIngredientView generic = (EditorGenericIngredientView) entry.value();
					yield JeiGroupPreviewEntries.ofGeneric(EditorGenericIngredientHelper.type(generic), generic.ingredient());
				}
		});
	}

	@Override
	public PreviewLayout layoutPreview(PreviewRect area, boolean expanded, int itemCount, int page) {
		return layout(GroupSampleRenderer.layout(rect(area), expanded, itemCount, page));
	}

	@Override
	public PreviewTooltip previewTooltip(String displayName, int nameColorRgb, int itemCount, int fluidCount,
		int genericCount, boolean expanded, List<PreviewEntry> entries) {
		return previewTooltip(displayName, nameColorRgb, itemCount, fluidCount, genericCount, expanded, () -> entries);
	}

	@Override
	public PreviewTooltip previewTooltip(String displayName, int nameColorRgb, int itemCount, int fluidCount,
		int genericCount, boolean expanded, Supplier<List<PreviewEntry>> entries) {
		var visibility = GroupPreviewTooltip.Visibility.resolve(expanded, Services.CONFIG.tooltipPreviewMode());
		GroupPreviewTooltip.Result result = GroupPreviewTooltip.build(displayName, nameColorRgb, itemCount,
			fluidCount, genericCount, expanded, visibility, () -> convertPreviewEntries(entries.get()));
		return new PreviewTooltip(result.lines(), result.visual());
	}

	private static GroupSampleRenderer.Rect rect(PreviewRect rect) {
		return new GroupSampleRenderer.Rect(rect.x(), rect.y(), rect.width(), rect.height());
	}

	private static PreviewLayout layout(GroupSampleRenderer.Layout layout) {
		List<PreviewCell> cells = layout.cells().stream()
			.map(cell -> new PreviewCell(rect(cell.rect()), cell.itemIndex(), cell.header()))
			.toList();
		return new PreviewLayout(rect(layout.area()), rect(layout.headerCell()), rect(layout.previousPageButton()),
			rect(layout.nextPageButton()), cells, layout.page(), layout.pageCount(), layout.childCapacity(), layout.itemCount());
	}

	private static PreviewRect rect(GroupSampleRenderer.Rect rect) {
		return rect == null ? null : new PreviewRect(rect.x(), rect.y(), rect.width(), rect.height());
	}
}
