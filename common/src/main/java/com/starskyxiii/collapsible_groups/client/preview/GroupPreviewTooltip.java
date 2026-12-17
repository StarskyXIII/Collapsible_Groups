package com.starskyxiii.collapsible_groups.client.preview;

import com.starskyxiii.collapsible_groups.config.TooltipPreviewMode;
import com.starskyxiii.collapsible_groups.i18n.ModTranslationKeys;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.TextColor;
import net.minecraft.world.inventory.tooltip.TooltipComponent;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

/**
 * Builds the group-header hover tooltip (name, count label, optional preview grid,
 * and expand/collapse action hint) shared by live viewer elements and the editor's
 * settings-mode preview.
 */
public final class GroupPreviewTooltip {

	/** Text lines plus an optional visual preview component (collapsed only). */
	public record Result(List<Component> lines, Optional<TooltipComponent> visual) {
		public Result {
			lines = List.copyOf(lines);
		}
	}

	private GroupPreviewTooltip() {}

	/**
	 * @param displayName group display name (already resolved to a fallback)
	 * @param nameColorRgb 0xRRGGBB name color (draft-resolved for the preview)
	 * @param expanded    whether the previewed header is currently expanded
	 * @param previewEntries supplies entries only when the preview grid is visible
	 */
	public static Result build(String displayName, int nameColorRgb, int itemCount, int fluidCount,
	                           int genericCount, boolean expanded, TooltipPreviewMode mode, boolean shiftDown,
	                           Supplier<List<GroupPreviewEntry>> previewEntries) {
		List<Component> lines = new ArrayList<>();
		lines.add(Component.literal(displayName)
			.withStyle(style -> style.withColor(TextColor.fromRgb(nameColorRgb))));
		lines.add(buildCountLabel(itemCount, fluidCount, genericCount));
		lines.add(actionHint(expanded));
		if (showsShiftHint(expanded, mode, shiftDown)) lines.add(shiftHint());
		Optional<TooltipComponent> visual = mode.showsPreview(expanded, shiftDown)
			? Optional.of(new PreviewTooltipComponent(previewEntries.get()))
			: Optional.empty();
		return new Result(lines, visual);
	}

	public static boolean isPreviewShiftHeld(boolean expanded, TooltipPreviewMode mode) {
		return !expanded && mode == TooltipPreviewMode.SHIFT && Screen.hasShiftDown();
	}

	public static boolean showsShiftHint(boolean expanded, TooltipPreviewMode mode, boolean shiftDown) {
		return !expanded && mode == TooltipPreviewMode.SHIFT && !shiftDown;
	}

	public static Component actionHint(boolean expanded) {
		String key = expanded ? ModTranslationKeys.TOOLTIP_COLLAPSE : ModTranslationKeys.TOOLTIP_EXPAND;
		return Component.translatable(key).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
	}

	public static Component shiftHint() {
		return Component.translatable(ModTranslationKeys.TOOLTIP_PREVIEW_SHIFT)
			.withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
	}

	/** Mirrors {@code MixinIngredientFilter#cg$buildCountLabel}. */
	public static Component buildCountLabel(int itemCount, int fluidCount, int genericCount) {
		MutableComponent result = null;
		if (itemCount > 0) {
			result = Component.translatable(ModTranslationKeys.COUNT_ITEMS, itemCount);
		}
		if (fluidCount > 0) {
			MutableComponent part = Component.translatable(ModTranslationKeys.COUNT_FLUIDS, fluidCount);
			result = result == null ? part : result.append(", ").append(part);
		}
		if (genericCount > 0) {
			MutableComponent part = Component.translatable(ModTranslationKeys.COUNT_ENTRIES, genericCount);
			result = result == null ? part : result.append(", ").append(part);
		}
		return (result != null ? result : Component.empty()).withStyle(ChatFormatting.GRAY);
	}
}
