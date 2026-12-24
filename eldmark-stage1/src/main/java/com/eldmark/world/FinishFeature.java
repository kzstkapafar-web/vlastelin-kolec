package com.eldmark.world;

import com.eldmark.geo.Mat;
import com.eldmark.registry.ModBlocks;
import net.minecraft.core.Direction;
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
            BlockState old = level.getBlockState(pos);
            boolean air = old.isAir();
            // boulders and leaves push plants aside, anything else soft only fills air
            if (soft && !air && !(m.body() && (plant(old) || old.is(Blocks.SNOW)))) return;
            // the ground is repainted only where it still exists: caves stay open
            if (!soft && m.ground() && air) return;
            BlockState state = state(m);
            if (!air && old.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
                var other = old.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? pos.above() : pos.below();
                if (plant(level.getBlockState(other))) level.setBlock(other, Blocks.AIR.defaultBlockState(), 2);
            }
            if (m.tall()) {
                if (!state.canSurvive(level, pos) || !level.getBlockState(pos.above()).isAir()) return;
                level.setBlock(pos, state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER), 2);
                level.setBlock(pos.above(), state.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), 2);
                return;
            }
            if (m.plant() && !state.canSurvive(level, pos)) return;
            level.setBlock(pos, state, 2);
            if (m == Mat.SNOW_LAYER) {
                BlockState under = level.getBlockState(pos.below());
                if (under.hasProperty(BlockStateProperties.SNOWY))
                    level.setBlock(pos.below(), under.setValue(BlockStateProperties.SNOWY, true), 2);
            }
            // a root or trunk that takes the soil removes what grew on it
            if (!m.plant() && !soil(m)) {
                var above = pos.above();
                BlockState growth = level.getBlockState(above);
                if (plant(growth)) {
                    if (growth.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF))
                        level.setBlock(above.above(), Blocks.AIR.defaultBlockState(), 2);
                    level.setBlock(above, Blocks.AIR.defaultBlockState(), 2);
                }
            }
        });
        return true;
    }

    private static boolean soil(Mat m) {
        return m == Mat.GRASS || m == Mat.DIRT || m == Mat.COARSE_DIRT || m == Mat.ROOTED_DIRT || m == Mat.PODZOL || m == Mat.MOSS || m == Mat.MUD;
    }

    private static boolean plant(BlockState state) {
        for (Mat m : Mat.values()) if (m.plant() && state.is(state(m).getBlock())) return true;
        return false;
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
            case WHITE_STONE -> ModBlocks.WHITE_STONE.get();
            case CRAG_STONE -> ModBlocks.CRAG_STONE.get();
            case MOSSY_CRAG_STONE -> ModBlocks.MOSSY_CRAG_STONE.get();
            case LICHEN_STONE -> ModBlocks.LICHEN_STONE.get();
            case RIVER_PEBBLES -> ModBlocks.RIVER_PEBBLES.get();
            case SNOW -> Blocks.SNOW_BLOCK;
            case SNOW_LAYER -> Blocks.SNOW;
            case WATER, WATER_FALL -> Blocks.WATER;
            case OAK_LOG -> Blocks.OAK_LOG;
            case OAK_WOOD -> Blocks.OAK_WOOD;
            case SPRUCE_LOG -> Blocks.SPRUCE_LOG;
            case BIRCH_LOG -> Blocks.BIRCH_LOG;
            case BLOSSOM_LOG -> ModBlocks.BLOSSOM_LOG.get();
            case BLOSSOM_WOOD -> ModBlocks.BLOSSOM_WOOD.get();
            case GOLDWOOD_LOG -> ModBlocks.GOLDWOOD_LOG.get();
            case GOLDWOOD_WOOD -> ModBlocks.GOLDWOOD_WOOD.get();
            case OAK_LEAVES -> Blocks.OAK_LEAVES;
            case SPRUCE_LEAVES -> Blocks.SPRUCE_LEAVES;
            case BIRCH_LEAVES -> Blocks.BIRCH_LEAVES;
            case BLOSSOM_LEAVES -> ModBlocks.BLOSSOM_LEAVES.get();
            case GOLDEN_LEAVES -> ModBlocks.GOLDEN_LEAVES.get();
            case BOULDER -> ModBlocks.BOULDER.get();
            case MOSSY_BOULDER -> ModBlocks.MOSSY_BOULDER.get();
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
            case RIVER_GRASS -> ModBlocks.RIVER_GRASS.get();
            case GOLDEN_GRASS -> ModBlocks.GOLDEN_GRASS.get();
            case REEDS -> ModBlocks.REEDS.get();
            case GIANT_FERN -> ModBlocks.GIANT_FERN.get();
            case STARFLOWER -> ModBlocks.STARFLOWER.get();
            case SUNBELL -> ModBlocks.SUNBELL.get();
            case MOONBELL -> ModBlocks.MOONBELL.get();
            case REDCROWN -> ModBlocks.REDCROWN.get();
            case GLOWCAP -> ModBlocks.GLOWCAP.get();
            case FLOWERING_BUSH -> ModBlocks.FLOWERING_BUSH.get();
            case FALLEN_PETALS -> ModBlocks.FALLEN_PETALS.get();
            case GOLDEN_LITTER -> ModBlocks.GOLDEN_LITTER.get();
            case SMALL_STONES -> ModBlocks.SMALL_STONES.get();
            case BLOSSOM_FALL -> ModBlocks.BLOSSOM_FALL.get();
            case GOLDEN_FALL -> ModBlocks.GOLDEN_FALL.get();
            case MOSS_DRAPE -> ModBlocks.MOSS_DRAPE.get();
            case WATER_LILY -> ModBlocks.WATER_LILY.get();
            case IVY_NORTH, IVY_SOUTH, IVY_WEST, IVY_EAST -> ModBlocks.WALL_IVY.get();
        };
        BlockState state = block.defaultBlockState();
        if (m.leaves()) state = state.setValue(BlockStateProperties.PERSISTENT, true);
        if (m == Mat.BERRY) state = state.setValue(BlockStateProperties.AGE_3, 2);
        if (m.support() == Mat.Support.WALL) state = state.setValue(BlockStateProperties.HORIZONTAL_FACING,
                m == Mat.IVY_NORTH ? Direction.NORTH : m == Mat.IVY_SOUTH ? Direction.SOUTH : m == Mat.IVY_WEST ? Direction.WEST : Direction.EAST);
        return state;
    }
}
