package com.starskyxiii.collapsible_groups.compat.jei.element;

import com.starskyxiii.collapsible_groups.compat.jei.JeiIngredientRenderBridge;
import com.starskyxiii.collapsible_groups.compat.jei.runtime.JeiRuntimeHolder;
import mezz.jei.api.ingredients.IIngredientRenderer;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.ingredients.rendering.BatchRenderElement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Renders the stacked-icon visual for collapsible group headers.
 *
 * <p>Rendering approach based on REI's CollapsedEntriesBorderRenderer:
 * <ul>
 *   <li>All ingredients are scaled to 90% and centred within the 16?16 slot</li>
 *   <li>Up to 2 ingredients are offset diagonally to create a stacked appearance</li>
 *   <li>Z-depth separation (+10 per layer) prevents z-fighting</li>
 *   <li>A +/- indicator in the bottom-right corner shows the expand/collapse state</li>
 * </ul>
 *
 * <p>Item batches follow vanilla rendering without flushing between compatible models.
 * Custom item renderers retain the vanilla {@code GuiGraphics.renderItem()} boundary.
 * Non-item ingredients (fluids, generics) fall back to JEI's own renderer via {@link JeiRuntimeHolder}.
 */
public final class GroupIconRenderer implements IIngredientRenderer<GroupIcon> {
	static final float INGREDIENT_SCALE = 0.9f;

	@Override
	public void render(GuiGraphics g, GroupIcon icon) {
		render(g, icon, 0, 0);
	}

	@Override
	public void render(GuiGraphics g, GroupIcon icon, int posX, int posY) {
		List<ITypedIngredient<?>> items = icon.displayIngredients();
		if (items.isEmpty()) return;

		for (Layer layer : layers(posX, posY, items.size())) {
			ITypedIngredient<?> typed = items.get(layer.ingredientIndex());
			draw(g, typed, typed.getItemStack().orElse(null), layer, null, null);
		}

		g.pose().pushPose();
		try {
			g.pose().translate(0, 0, 200);
			g.drawString(Minecraft.getInstance().font, icon.isExpanded() ? "-" : "+",
				posX + 10, posY + 9, 0xFFFFFFFF, true);
		} finally {
			g.pose().popPose();
		}
	}

	@Override
	public void renderBatch(GuiGraphics g, List<BatchRenderElement<GroupIcon>> elements) {
		if (elements.isEmpty()) return;
		try (GroupIconItemBatch batch = new GroupIconItemBatch(g)) {
			List<Pending> pending = new ArrayList<>(elements.size() * 2);
			for (BatchRenderElement<GroupIcon> element : elements) {
				List<ITypedIngredient<?>> items = element.ingredient().displayIngredients();
				for (Layer layer : layers(element.x(), element.y(), items.size())) {
					ITypedIngredient<?> typed = items.get(layer.ingredientIndex());
					ItemStack stack = typed.getItemStack().orElse(null);
					if (stack != null && stack.isEmpty()) continue;
					BakedModel model = stack == null ? null : batch.batchModel(stack);
					int order = (layer.z() > 0 ? 3 : 0) + (model == null ? 2 : model.usesBlockLight() ? 1 : 0);
					pending.add(new Pending(typed, stack, layer, model, order));
				}
			}
			pending.sort(Comparator.comparingInt(Pending::order));
			for (Pending p : pending) {
				draw(g, p, batch);
			}

			g.pose().pushPose();
			try {
				g.pose().translate(0, 0, 200);
				for (BatchRenderElement<GroupIcon> element : elements) {
					GroupIcon icon = element.ingredient();
					if (icon.displayIngredients().isEmpty()) continue;
					batch.renderIndicator(icon.isExpanded() ? "-" : "+", element.x() + 10, element.y() + 9);
				}
			} finally {
				g.pose().popPose();
			}
		}
	}

	@Override
	public List<Component> getTooltip(GroupIcon ingredient, TooltipFlag tooltipFlag) {
		// Tooltip is handled by GroupHeaderElement.getTooltip(), not here.
		return List.of();
	}

	private static void draw(GuiGraphics g, Pending pending, GroupIconItemBatch batch) {
		draw(g, pending.typed(), pending.stack(), pending.layer(), pending.model(), batch);
	}

	/**
	 * Renders a single ingredient at the given pixel offset.
	 * Items join the current batch when supported; non-items delegate to JEI's renderer.
	 */
	@SuppressWarnings("unchecked")
	private static void draw(GuiGraphics g, ITypedIngredient<?> typed, @Nullable ItemStack stack, Layer layer,
		@Nullable BakedModel model, @Nullable GroupIconItemBatch batch) {
		g.pose().pushPose();
		try {
			// Scale around the layer's absolute top-left. JEI still receives absolute
			// coordinates, so renderer-owned scissors contain the scaled sprite.
			g.pose().translate(layer.x(), layer.y(), layer.z());
			g.pose().scale(layer.scale(), layer.scale(), layer.scale());
			g.pose().translate(-layer.x(), -layer.y(), 0);

			// Custom item renderers keep their original immediate rendering boundary.
			if (stack != null) {
				if (model != null) {
					batch.renderItem(stack, model, layer.x(), layer.y());
				} else {
					if (batch != null) batch.beforeFallback();
					g.renderItem(stack, layer.x(), layer.y());
				}
				return;
			}

			// Fallback: non-items use JEI's registered renderer
			var runtime = JeiRuntimeHolder.get();
			if (runtime != null) {
				if (batch != null) batch.beforeFallback();
				renderViaJei(g, (ITypedIngredient<Object>) typed, runtime, layer.x(), layer.y());
			}
		} finally {
			g.pose().popPose();
		}
	}

	private static void renderViaJei(
		GuiGraphics g, ITypedIngredient<Object> typed,
		mezz.jei.api.runtime.IJeiRuntime runtime, int x, int y
	) {
		var renderer = runtime.getIngredientManager().getIngredientRenderer(typed.getType());
		JeiIngredientRenderBridge.render(g, renderer, typed.getIngredient(), x, y);
	}

	static List<Layer> layers(int posX, int posY, int ingredientCount) {
		if (ingredientCount <= 0) return List.of();
		if (ingredientCount == 1) {
			return List.of(new Layer(0, posX + 1, posY + 1, 0, INGREDIENT_SCALE));
		}
		return List.of(
			new Layer(1, posX + 2, posY, 0, INGREDIENT_SCALE),
			new Layer(0, posX, posY + 2, 10, INGREDIENT_SCALE)
		);
	}

	record Layer(int ingredientIndex, int x, int y, int z, float scale) {}

	private record Pending(ITypedIngredient<?> typed, @Nullable ItemStack stack, Layer layer,
		@Nullable BakedModel model, int order) {}
}
