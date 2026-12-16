package com.starskyxiii.cgbridgeprobe;
import mezz.jei.api.fabric.ingredients.fluids.IJeiFluidIngredient;
import net.minecraft.core.registries.BuiltInRegistries;
final class Platform {
 static String ingredient(Object i) {return i instanceof IJeiFluidIngredient f?"fluid:"+BuiltInRegistries.FLUID.getKey(f.getFluidVariant().getFluid()):Observation.ingredient(i);}
}
