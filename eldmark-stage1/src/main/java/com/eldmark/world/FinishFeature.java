package com.eldmark.world;

import com.eldmark.geo.Mat;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/** Runs once per chunk and turns the painter's materials into blocks. */
public class FinishFeature extends Feature<NoneFeatureConfiguration> {
    public FinishFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        var level = context.level();
        int startX = context.origin().getX() & ~15, startZ = context.origin().getZ() & ~15;
        var pos = new BlockPos.MutableBlockPos();
        WorldGeography.world().land().chunk(startX, startZ, (x, y, z, m, soft) -> {
            if (y <= level.getMinY() || y >= level.getMaxY()) return;
            pos.set(x, y, z);
            boolean air = level.getBlockState(pos).isAir();
            if (soft && !air) return;
            // the ground is repainted only where it still exists: caves stay open
            boolean ground = m.ordinal() >= Mat.GRASS.ordinal() && m.ordinal() <= Mat.SNOW.ordinal();
            if (!soft && ground && air) return;
            BlockState state = state(m);
            if (m == Mat.TALL_GRASS || m == Mat.LARGE_FERN || m == Mat.LILAC) {
                if (!state.canSurvive(level, pos) || !level.getBlockState(pos.above()).isAir()) return;
                level.setBlock(pos, state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER), 2);
                level.setBlock(pos.above(), state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), 2);
                return;
            }
            if (m.plant() && !state.canSurvive(level, pos)) return;
            level.setBlock(pos, state, 2);
        });
        return true;
    }

    private static BlockState state(Mat m) {
        if (m == Mat.WATER_FALL) return Blocks.WATER.defaultBlockState().setValue(BlockStateProperties.LEVEL, 8);
        Block block = switch (m) {
            case AIR -> Blocks.AIR;
            case GRASS -> Blocks.GRASS_BLOCK;
            case DIRT -> Blocks.DIRT;
            case COARSE_DIRT -> Blocks.COARSE_DIRT;
            case ROOTED_DIRT -> Blocks.ROOTED_DIRT;
            case PODZOL -> Blocks.PODZOL;
            case MOSS -> Blocks.MOSS_BLOCK;
            case MUD -> Blocks.MUD;
            case CLAY -> Blocks.CLAY;
            case SAND -> Blocks.SAND;
            case GRAVEL -> Blocks.GRAVEL;
            case STONE -> Blocks.STONE;
            case ANDESITE -> Blocks.ANDESITE;
            case TUFF -> Blocks.TUFF;
            case COBBLE -> Blocks.COBBLESTONE;
            case MOSSY_COBBLE -> Blocks.MOSSY_COBBLESTONE;
            case CALCITE -> Blocks.CALCITE;
            case DIORITE -> Blocks.DIORITE;
            case SNOW -> Blocks.SNOW_BLOCK;
            case SNOW_LAYER -> Blocks.SNOW;
            case WATER, WATER_FALL -> Blocks.WATER;
            case OAK_LOG -> Blocks.OAK_LOG;
            case OAK_WOOD -> Blocks.OAK_WOOD;
            case SPRUCE_LOG -> Blocks.SPRUCE_LOG;
            case BIRCH_LOG -> Blocks.BIRCH_LOG;
            case CHERRY_LOG -> Blocks.CHERRY_LOG;
            case OAK_LEAVES -> Blocks.OAK_LEAVES;
            case SPRUCE_LEAVES -> Blocks.SPRUCE_LEAVES;
            case BIRCH_LEAVES -> Blocks.BIRCH_LEAVES;
            case CHERRY_LEAVES -> Blocks.CHERRY_LEAVES;
            case AZALEA_LEAVES -> Blocks.AZALEA_LEAVES;
            case SHORT_GRASS -> Blocks.SHORT_GRASS;
            case TALL_GRASS -> Blocks.TALL_GRASS;
            case FERN -> Blocks.FERN;
            case LARGE_FERN -> Blocks.LARGE_FERN;
            case BUSH -> Blocks.BUSH;
            case AZALEA -> Blocks.AZALEA;
            case MOSS_CARPET -> Blocks.MOSS_CARPET;
            case POPPY -> Blocks.POPPY;
            case DANDELION -> Blocks.DANDELION;
            case OXEYE -> Blocks.OXEYE_DAISY;
            case CORNFLOWER -> Blocks.CORNFLOWER;
            case ALLIUM -> Blocks.ALLIUM;
            case AZURE -> Blocks.AZURE_BLUET;
            case LILAC -> Blocks.LILAC;
            case PETALS -> Blocks.PINK_PETALS;
            case DEAD_BUSH -> Blocks.DEAD_BUSH;
            case BERRY -> Blocks.SWEET_BERRY_BUSH;
        };
        BlockState state = block.defaultBlockState();
        if (m.leaves()) state = state.setValue(BlockStateProperties.PERSISTENT, true);
        if (m == Mat.BERRY) state = state.setValue(BlockStateProperties.AGE_3, 2);
        return state;
    }
}
