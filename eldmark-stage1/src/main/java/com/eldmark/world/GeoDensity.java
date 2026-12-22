package com.eldmark.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.world.level.levelgen.DensityFunction;

/**
 * eldmark:geo. Channels: "terrain" (solid above 0), "surface" (ground Y), "region" (biome id as climate value).
 * The noise argument is only used to derive a world-dependent seed.
 */
public record GeoDensity(String channel, DensityFunction.NoiseHolder noise) implements DensityFunction {
    public static final MapCodec<GeoDensity> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("channel").forGetter(GeoDensity::channel),
            DensityFunction.NoiseHolder.CODEC.fieldOf("noise").forGetter(GeoDensity::noise)
    ).apply(i, GeoDensity::new));

    @Override
    public double compute(FunctionContext context) {
        var column = WorldGeography.column(context.blockX(), context.blockZ());
        return switch (channel) {
            case "terrain" -> Math.max(-1, Math.min(1, WorldGeography.world().geo()
                    .density(column, context.blockX(), context.blockY(), context.blockZ()) / 8.0));
            case "surface" -> column.ground();
            default -> -0.9 + column.region().ordinal() * 0.12;
        };
    }

    @Override
    public void fillArray(double[] values, ContextProvider provider) {
        provider.fillAllDirectly(values, this);
    }

    @Override
    public DensityFunction mapAll(Visitor visitor) {
        var seeded = visitor.visitNoise(noise);
        if (seeded.noise() != null) {
            long a = Double.doubleToLongBits(seeded.getValue(1013.7, 0, 377.3));
            long b = Double.doubleToLongBits(seeded.getValue(-2741.1, 0, 5119.9));
            WorldGeography.seed(a * 31 + b);
        }
        return visitor.apply(new GeoDensity(channel, seeded));
    }

    @Override
    public double minValue() {
        return -64;
    }

    @Override
    public double maxValue() {
        return 320;
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return KeyDispatchDataCodec.of(CODEC);
    }
}
