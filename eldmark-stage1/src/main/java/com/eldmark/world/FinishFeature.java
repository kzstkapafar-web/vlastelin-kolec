package com.eldmark.world;

import com.eldmark.geo.Geography;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.Fluids;

/** Runs once per chunk: fills rivers and lakes, lays beds and banks, bares cliffs. Never leaves its chunk. */
public class FinishFeature extends Feature<NoneFeatureConfiguration> {
    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};

    public FinishFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        int startX = context.origin().getX() & ~15, startZ = context.origin().getZ() & ~15;
        var pos = new BlockPos.MutableBlockPos();
        for (int x = startX; x < startX + 16; x++) {
            for (int z = startZ; z < startZ + 16; z++) {
                var c = WorldGeography.column(x, z);
                int slope = 0, lowestWater = c.water();
                for (int[] s : SIDES) {
                    var n = WorldGeography.column(x + s[0], z + s[1]);
                    slope = Math.max(slope, c.ground() - n.ground());
                    if (n.water() != Geography.DRY) lowestWater = Math.min(lowestWater, n.water());
                }
                if (c.water() != Geography.DRY) {
                    BlockState bed = (Math.floorMod(x * 31 + z * 17, 7) < 3 ? Blocks.GRAVEL : Blocks.SAND).defaultBlockState();
                    level.setBlock(pos.set(x, c.ground(), z), bed, 2);
                    for (int y = c.ground() + 1; y <= c.water(); y++) {
                        level.setBlock(pos.set(x, y, z), Blocks.WATER.defaultBlockState(), 2);
                    }
                    // the edge of a fall gets a fluid tick so the water actually pours over
                    if (lowestWater < c.water()) {
                        for (int y = lowestWater + 1; y <= c.water(); y++) {
                            if (y > c.ground()) level.scheduleTick(pos.set(x, y, z).immutable(), Fluids.WATER, 0);
                        }
                    }
                } else if (slope >= 3) {
                    int depth = Math.min(slope + 1, 12);
                    for (int y = c.ground(); y > c.ground() - depth; y--) {
                        level.setBlock(pos.set(x, y, z), rock(c.region(), y).defaultBlockState(), 2);
                    }
                }
            }
        }
        return true;
    }

    private static net.minecraft.world.level.block.Block rock(Geography.Region region, int y) {
        if (region == Geography.Region.WHITE_PLATEAU) return y % 7 == 0 ? Blocks.CALCITE : Blocks.DIORITE;
        int band = Math.floorMod(y, 11);
        return band < 2 ? Blocks.ANDESITE : band == 6 ? Blocks.TUFF : Blocks.STONE;
    }
}
