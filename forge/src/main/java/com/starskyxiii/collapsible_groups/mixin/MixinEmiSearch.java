package com.starskyxiii.collapsible_groups.mixin;

import com.starskyxiii.collapsible_groups.compat.emi.EmiViewerAdapter;
import com.starskyxiii.collapsible_groups.viewer.ViewerLifecycleCoordinator;
import dev.emi.emi.search.EmiSearch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

@Mixin(value = EmiSearch.class, remap = false)
public abstract class MixinEmiSearch {
	@ModifyVariable(method = "search(Ljava/lang/String;)V", at = @At("HEAD"),
		argsOnly = true, ordinal = 0, require = 1, allow = 1)
	private static String cg$stripGroupsOnlyModifier(String query) {
		return ViewerLifecycleCoordinator.isEmiSelected() ? EmiViewerAdapter.instance().prepareSearch(query) : query;
	}
}
