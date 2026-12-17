package com.starskyxiii.collapsible_groups.client.editor;

import com.starskyxiii.collapsible_groups.client.editor.EditorRuntimeAccess.PreviewEntry;
import com.starskyxiii.collapsible_groups.client.editor.EditorRuntimeAccess.PreviewFallbacks;
import com.starskyxiii.collapsible_groups.client.editor.EditorRuntimeAccess.PreviewLayout;
import com.starskyxiii.collapsible_groups.client.editor.EditorRuntimeAccess.PreviewRect;
import com.starskyxiii.collapsible_groups.client.editor.EditorRuntimeAccess.PreviewTooltip;
import com.starskyxiii.collapsible_groups.client.editor.model.AppearanceDraft;
import com.starskyxiii.collapsible_groups.group.GroupIconDefinition;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.function.Supplier;

interface EditorPresentationAccess {
	default void closeEditor() {}
	default Object previewGeneration() { return this; }
	void renderFluid(GuiGraphicsExtractor graphics, EditorFluidIngredientView entry, int x, int y);
	void renderGeneric(GuiGraphicsExtractor graphics, EditorGenericIngredientView entry, int x, int y);
	List<Component> fluidTooltip(EditorFluidIngredientView entry);
	List<Component> genericTooltip(EditorGenericIngredientView entry);
	List<PreviewEntry> resolveHeaderIcons(List<GroupIconDefinition> iconIds, List<PreviewEntry> fallbackEntries);
	PreviewLayout renderPreview(GuiGraphicsExtractor graphics, PreviewRect area, boolean expanded, int page,
		AppearanceDraft appearance, List<PreviewEntry> headerIcons, List<PreviewEntry> entries, Font font,
		PreviewFallbacks fallbacks, int mouseX, int mouseY, int heldPageDirection);
	PreviewLayout layoutPreview(PreviewRect area, boolean expanded, int itemCount, int page);
	default PreviewTooltip previewTooltip(String displayName, int nameColorRgb, int itemCount, int fluidCount,
		int genericCount, boolean expanded, Supplier<List<PreviewEntry>> entries) {
		return previewTooltip(displayName, nameColorRgb, itemCount, fluidCount, genericCount, expanded, entries.get());
	}

	PreviewTooltip previewTooltip(String displayName, int nameColorRgb, int itemCount, int fluidCount,
		int genericCount, boolean expanded, List<PreviewEntry> entries);
}
