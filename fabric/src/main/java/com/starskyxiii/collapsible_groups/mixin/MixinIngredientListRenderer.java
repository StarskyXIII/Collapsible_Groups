package com.starskyxiii.collapsible_groups.mixin;

import com.starskyxiii.collapsible_groups.compat.jei.element.PreRenderIngredientGridElement;
import com.starskyxiii.collapsible_groups.compat.jei.ui.GroupBorderRenderer;
import mezz.jei.gui.overlay.ingredients.IngredientListRenderer;
import mezz.jei.gui.overlay.ingredients.IngredientListSlot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import java.util.List;

@Mixin(value = IngredientListRenderer.class, remap = false)
public abstract class MixinIngredientListRenderer {
	@Shadow
	@Final
	private List<IngredientListSlot> slots;

	// Fabric production jars use intermediary names for Minecraft types. Because this JEI
	// target is remap=false, a selector containing the named GuiGraphicsExtractor descriptor would
	// not be remapped and would fail to match render(class_332) at runtime.
	@Inject(
		method = "render",
		at = @At("HEAD"),
		require = 1
	)
	private void cg$drawPreRenderBackgrounds(GuiGraphicsExtractor guiGraphics, CallbackInfo ci) {
		GroupBorderRenderer.clear();
		for (IngredientListSlot slot : this.slots) {
			slot.getOptionalElement().ifPresent(element -> {
				if (element instanceof PreRenderIngredientGridElement preRenderElement) {
					var renderArea = slot.getRenderArea();
					preRenderElement.drawPreRender(guiGraphics, renderArea.getX(), renderArea.getY());
				}
			});
		}
	}

	// JEI still has its grid scissor active here in scrolling mode.
	// Use a static handler because JEI 29.53 can reuse local slot 0 before returning.
	@Inject(method = "render", at = @At("TAIL"), require = 1)
	private static void cg$drawConnectedBorders(GuiGraphicsExtractor guiGraphics, CallbackInfo ci) {
		GroupBorderRenderer.renderAndClear(guiGraphics);
	}
}
