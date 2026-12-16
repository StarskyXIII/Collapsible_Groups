package com.starskyxiii.cgbridgeprobe;
import net.minecraftforge.fluids.FluidStack;
import net.minecraft.core.registries.BuiltInRegistries;
final class Platform {
 static String ingredient(Object i) {return i instanceof FluidStack f?"fluid:"+BuiltInRegistries.FLUID.getKey(f.getFluid()):Observation.ingredient(i);}
}
