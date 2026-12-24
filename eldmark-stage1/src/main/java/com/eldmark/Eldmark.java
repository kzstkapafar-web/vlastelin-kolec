package com.eldmark;

import com.eldmark.registry.ModBlocks;
import com.eldmark.world.FinishFeature;
import com.eldmark.world.GeoDensity;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;

@Mod(Eldmark.ID)
public final class Eldmark {
    public static final String ID = "eldmark";

    private static final DeferredRegister<MapCodec<? extends DensityFunction>> DENSITY =
            DeferredRegister.create(Registries.DENSITY_FUNCTION_TYPE, ID);
    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, ID);

    static {
        DENSITY.register("geo", () -> GeoDensity.CODEC);
        FEATURES.register("finish", FinishFeature::new);
    }

    public Eldmark(FMLJavaModLoadingContext context) {
        var bus = context.getModBusGroup();
        DENSITY.register(bus);
        FEATURES.register(bus);
        ModBlocks.register(bus);
    }
}
