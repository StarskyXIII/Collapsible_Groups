package com.starskyxiii.collapsible_groups.mixin;

import com.starskyxiii.collapsible_groups.compat.emi.EmiIndexSearch;
import com.starskyxiii.collapsible_groups.viewer.ViewerLifecycleCoordinator;
import dev.emi.emi.config.SidebarType;
import dev.emi.emi.screen.EmiScreenManager;
import dev.emi.emi.search.EmiSearch;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

@Mixin(value = EmiSearch.class, remap = false)
public abstract class MixinEmiSearch {
	@ModifyArg(method = "search", at = @At(value = "INVOKE",
		target = "Ldev/emi/emi/search/EmiSearch$SearchWorker;<init>(Ljava/lang/String;Ljava/util/List;)V"),
		index = 0, require = 1)
	private static String cg$prepareIndexQuery(String query) {
		if (!ViewerLifecycleCoordinator.isEmiSelected()) return query;
		return EmiIndexSearch.INSTANCE.prepare(query, () -> {
			var panel = EmiScreenManager.getSearchPanel();
			return panel != null && panel.getType() == SidebarType.INDEX;
		});
	}
}
