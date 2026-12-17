package com.starskyxiii.collapsible_groups.client.preview;

import com.starskyxiii.collapsible_groups.config.TooltipPreviewMode;
import com.starskyxiii.collapsible_groups.i18n.ModTranslationKeys;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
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
 *
 * The editor and JEI use the same visibility rules and Shift hint.
 */
public final class GroupPreviewTooltip {

	/** Text lines plus an optional visual preview component (collapsed only). */
	public record Result(List<Component> lines, Optional<TooltipComponent> visual) {
		public Result {
			lines = List.copyOf(lines);
		}
	}

	public enum Visibility {
		GRID, SHIFT_HINT, HIDDEN;

		public static Visibility resolve(boolean expanded, TooltipPreviewMode mode) {
			return resolve(expanded, mode,
				!expanded && mode == TooltipPreviewMode.SHIFT && Minecraft.getInstance().hasShiftDown());
		}

		public static Visibility resolve(boolean expanded, TooltipPreviewMode mode, boolean shiftDown) {
			if (expanded) return HIDDEN;
			return switch (mode) {
				case ALWAYS -> GRID;
				case SHIFT -> shiftDown ? GRID : SHIFT_HINT;
				case NEVER -> HIDDEN;
			};
		}
	}

	private GroupPreviewTooltip() {}

	public static Component shiftHint() {
		return Component.translatable(ModTranslationKeys.TOOLTIP_PREVIEW_SHIFT)
			.withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC);
	}

	/**
	 * @param displayName group display name (already resolved to a fallback)
	 * @param nameColorRgb 0xRRGGBB name color (draft-resolved for the preview)
	 * @param expanded    whether the previewed header is currently expanded
	 * @param previewEntries entries for the collapsed preview grid
	 */
	public static Result build(String displayName, int nameColorRgb, int itemCount, int fluidCount,
	                           int genericCount, boolean expanded, List<GroupPreviewEntry> previewEntries) {
		return build(displayName, nameColorRgb, itemCount, fluidCount, genericCount, expanded,
			expanded ? Visibility.HIDDEN : Visibility.GRID, () -> previewEntries);
	}

	public static Result build(String displayName, int nameColorRgb, int itemCount, int fluidCount,
	                           int genericCount, boolean expanded, Visibility visibility,
	                           Supplier<List<GroupPreviewEntry>> previewEntries) {
		List<Component> lines = new ArrayList<>();
		lines.add(Component.literal(displayName)
			.withStyle(style -> style.withColor(TextColor.fromRgb(nameColorRgb))));
		lines.add(buildCountLabel(itemCount, fluidCount, genericCount));
		String actionKey = expanded ? ModTranslationKeys.TOOLTIP_COLLAPSE : ModTranslationKeys.TOOLTIP_EXPAND;
		lines.add(Component.translatable(actionKey).withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC));
		if (visibility == Visibility.SHIFT_HINT) lines.add(shiftHint());
		Optional<TooltipComponent> visual = visibility == Visibility.GRID
			? Optional.of(new PreviewTooltipComponent(previewEntries.get()))
			: Optional.empty();
		return new Result(lines, visual);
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
