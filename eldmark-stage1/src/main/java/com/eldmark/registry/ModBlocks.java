package com.eldmark.registry;

import com.eldmark.Eldmark;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.eventbus.api.bus.BusGroup;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/** Written by tools/blocks.py: edit the table there, not this file. */
public final class ModBlocks {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(Registries.BLOCK, Eldmark.ID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(Registries.ITEM, Eldmark.ID);
    private static final DeferredRegister<CreativeModeTab> TABS =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Eldmark.ID);
    private static final List<RegistryObject<Item>> ORDER = new ArrayList<>();

    public static final RegistryObject<Block> WHITE_STONE = block("white_stone", name -> new Block(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> WHITE_STONE_STAIRS = block("white_stone_stairs", name -> new StairBlock(WHITE_STONE.get().defaultBlockState(), BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)) {});
    public static final RegistryObject<Block> WHITE_STONE_SLAB = block("white_stone_slab", name -> new SlabBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> WHITE_STONE_WALL = block("white_stone_wall", name -> new WallBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> WHITE_BRICKS = block("white_bricks", name -> new Block(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> WHITE_BRICK_STAIRS = block("white_brick_stairs", name -> new StairBlock(WHITE_BRICKS.get().defaultBlockState(), BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)) {});
    public static final RegistryObject<Block> WHITE_BRICK_SLAB = block("white_brick_slab", name -> new SlabBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> WHITE_BRICK_WALL = block("white_brick_wall", name -> new WallBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> MOSSY_WHITE_BRICKS = block("mossy_white_bricks", name -> new Block(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> MOSSY_WHITE_BRICK_STAIRS = block("mossy_white_brick_stairs", name -> new StairBlock(MOSSY_WHITE_BRICKS.get().defaultBlockState(), BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)) {});
    public static final RegistryObject<Block> MOSSY_WHITE_BRICK_SLAB = block("mossy_white_brick_slab", name -> new SlabBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> MOSSY_WHITE_BRICK_WALL = block("mossy_white_brick_wall", name -> new WallBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> WHITE_PILLAR = block("white_pillar", name -> new RotatedPillarBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> WARM_BRICKS = block("warm_bricks", name -> new Block(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> WARM_BRICK_STAIRS = block("warm_brick_stairs", name -> new StairBlock(WARM_BRICKS.get().defaultBlockState(), BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)) {});
    public static final RegistryObject<Block> WARM_BRICK_SLAB = block("warm_brick_slab", name -> new SlabBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> WARM_BRICK_WALL = block("warm_brick_wall", name -> new WallBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> MOSSY_WARM_BRICKS = block("mossy_warm_bricks", name -> new Block(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> MOSSY_WARM_BRICK_STAIRS = block("mossy_warm_brick_stairs", name -> new StairBlock(MOSSY_WARM_BRICKS.get().defaultBlockState(), BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)) {});
    public static final RegistryObject<Block> MOSSY_WARM_BRICK_SLAB = block("mossy_warm_brick_slab", name -> new SlabBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> MOSSY_WARM_BRICK_WALL = block("mossy_warm_brick_wall", name -> new WallBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> ANCIENT_BRICKS = block("ancient_bricks", name -> new Block(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> ANCIENT_BRICK_STAIRS = block("ancient_brick_stairs", name -> new StairBlock(ANCIENT_BRICKS.get().defaultBlockState(), BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)) {});
    public static final RegistryObject<Block> ANCIENT_BRICK_SLAB = block("ancient_brick_slab", name -> new SlabBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> ANCIENT_BRICK_WALL = block("ancient_brick_wall", name -> new WallBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> MOSSY_ANCIENT_BRICKS = block("mossy_ancient_bricks", name -> new Block(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> MOSSY_ANCIENT_BRICK_STAIRS = block("mossy_ancient_brick_stairs", name -> new StairBlock(MOSSY_ANCIENT_BRICKS.get().defaultBlockState(), BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)) {});
    public static final RegistryObject<Block> MOSSY_ANCIENT_BRICK_SLAB = block("mossy_ancient_brick_slab", name -> new SlabBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> MOSSY_ANCIENT_BRICK_WALL = block("mossy_ancient_brick_wall", name -> new WallBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> CRACKED_ANCIENT_BRICKS = block("cracked_ancient_bricks", name -> new Block(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> CRAG_STONE = block("crag_stone", name -> new Block(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> CRAG_STONE_STAIRS = block("crag_stone_stairs", name -> new StairBlock(CRAG_STONE.get().defaultBlockState(), BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)) {});
    public static final RegistryObject<Block> CRAG_STONE_SLAB = block("crag_stone_slab", name -> new SlabBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> MOSSY_CRAG_STONE = block("mossy_crag_stone", name -> new Block(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> MOSSY_CRAG_STONE_STAIRS = block("mossy_crag_stone_stairs", name -> new StairBlock(MOSSY_CRAG_STONE.get().defaultBlockState(), BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)) {});
    public static final RegistryObject<Block> MOSSY_CRAG_STONE_SLAB = block("mossy_crag_stone_slab", name -> new SlabBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> LICHEN_STONE = block("lichen_stone", name -> new Block(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> LICHEN_STONE_STAIRS = block("lichen_stone_stairs", name -> new StairBlock(LICHEN_STONE.get().defaultBlockState(), BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)) {});
    public static final RegistryObject<Block> LICHEN_STONE_SLAB = block("lichen_stone_slab", name -> new SlabBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> LICHEN_STONE_WALL = block("lichen_stone_wall", name -> new WallBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> RIVER_PEBBLES = block("river_pebbles", name -> new Block(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> RIVER_PEBBLES_SLAB = block("river_pebbles_slab", name -> new SlabBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> RED_TILES = block("red_tiles", name -> new Block(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> RED_TILE_STAIRS = block("red_tile_stairs", name -> new StairBlock(RED_TILES.get().defaultBlockState(), BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)) {});
    public static final RegistryObject<Block> RED_TILE_SLAB = block("red_tile_slab", name -> new SlabBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> BLUE_TILES = block("blue_tiles", name -> new Block(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> BLUE_TILE_STAIRS = block("blue_tile_stairs", name -> new StairBlock(BLUE_TILES.get().defaultBlockState(), BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)) {});
    public static final RegistryObject<Block> BLUE_TILE_SLAB = block("blue_tile_slab", name -> new SlabBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> PLASTER = block("plaster", name -> new Block(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE)));
    public static final RegistryObject<Block> TIMBERED_PLASTER = block("timbered_plaster", name -> new Block(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(2.0F, 3.0F).sound(SoundType.WOOD).ignitedByLava()));
    public static final RegistryObject<Block> DARK_BEAM = block("dark_beam", name -> new RotatedPillarBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(2.0F, 3.0F).sound(SoundType.WOOD).ignitedByLava()));
    public static final RegistryObject<Block> BLOSSOM_LOG = block("blossom_log", name -> new RotatedPillarBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(2.0F, 3.0F).sound(SoundType.WOOD).ignitedByLava()));
    public static final RegistryObject<Block> BLOSSOM_WOOD = block("blossom_wood", name -> new RotatedPillarBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(2.0F, 3.0F).sound(SoundType.WOOD).ignitedByLava()));
    public static final RegistryObject<Block> BLOSSOM_PLANKS = block("blossom_planks", name -> new Block(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(2.0F, 3.0F).sound(SoundType.WOOD).ignitedByLava()));
    public static final RegistryObject<Block> BLOSSOM_STAIRS = block("blossom_stairs", name -> new StairBlock(BLOSSOM_PLANKS.get().defaultBlockState(), BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(2.0F, 3.0F).sound(SoundType.WOOD).ignitedByLava()) {});
    public static final RegistryObject<Block> BLOSSOM_SLAB = block("blossom_slab", name -> new SlabBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(2.0F, 3.0F).sound(SoundType.WOOD).ignitedByLava()));
    public static final RegistryObject<Block> BLOSSOM_FENCE = block("blossom_fence", name -> new FenceBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(2.0F, 3.0F).sound(SoundType.WOOD).ignitedByLava()));
    public static final RegistryObject<Block> GOLDWOOD_LOG = block("goldwood_log", name -> new RotatedPillarBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(2.0F, 3.0F).sound(SoundType.WOOD).ignitedByLava()));
    public static final RegistryObject<Block> GOLDWOOD_WOOD = block("goldwood_wood", name -> new RotatedPillarBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(2.0F, 3.0F).sound(SoundType.WOOD).ignitedByLava()));
    public static final RegistryObject<Block> GOLDWOOD_PLANKS = block("goldwood_planks", name -> new Block(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(2.0F, 3.0F).sound(SoundType.WOOD).ignitedByLava()));
    public static final RegistryObject<Block> GOLDWOOD_STAIRS = block("goldwood_stairs", name -> new StairBlock(GOLDWOOD_PLANKS.get().defaultBlockState(), BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(2.0F, 3.0F).sound(SoundType.WOOD).ignitedByLava()) {});
    public static final RegistryObject<Block> GOLDWOOD_SLAB = block("goldwood_slab", name -> new SlabBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(2.0F, 3.0F).sound(SoundType.WOOD).ignitedByLava()));
    public static final RegistryObject<Block> GOLDWOOD_FENCE = block("goldwood_fence", name -> new FenceBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(2.0F, 3.0F).sound(SoundType.WOOD).ignitedByLava()));
    public static final RegistryObject<Block> BLOSSOM_LEAVES = block("blossom_leaves", name -> new TintedParticleLeavesBlock(0.0F, BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(0.2F).sound(SoundType.GRASS).noOcclusion().ignitedByLava().pushReaction(PushReaction.DESTROY).isSuffocating((s, l, q) -> false).isViewBlocking((s, l, q) -> false).isRedstoneConductor((s, l, q) -> false)));
    public static final RegistryObject<Block> GOLDEN_LEAVES = block("golden_leaves", name -> new TintedParticleLeavesBlock(0.0F, BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(0.2F).sound(SoundType.GRASS).noOcclusion().ignitedByLava().pushReaction(PushReaction.DESTROY).isSuffocating((s, l, q) -> false).isViewBlocking((s, l, q) -> false).isRedstoneConductor((s, l, q) -> false).lightLevel(s -> 4)));
    public static final RegistryObject<Block> BLOSSOM_FALL = block("blossom_fall", name -> new HangingMossBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).noCollision().instabreak().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY)) {});
    public static final RegistryObject<Block> GOLDEN_FALL = block("golden_fall", name -> new HangingMossBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).noCollision().instabreak().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY).lightLevel(s -> 5)) {});
    public static final RegistryObject<Block> MOSS_DRAPE = block("moss_drape", name -> new HangingMossBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).noCollision().instabreak().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY)) {});
    public static final RegistryObject<Block> RIVER_GRASS = block("river_grass", name -> new TallGrassBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).noCollision().instabreak().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY).replaceable().offsetType(BlockBehaviour.OffsetType.XZ)) {});
    public static final RegistryObject<Block> GOLDEN_GRASS = block("golden_grass", name -> new TallGrassBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).noCollision().instabreak().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY).replaceable().offsetType(BlockBehaviour.OffsetType.XZ)) {});
    public static final RegistryObject<Block> REEDS = block("reeds", name -> new DoublePlantBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).noCollision().instabreak().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY)));
    public static final RegistryObject<Block> GIANT_FERN = block("giant_fern", name -> new TallGrassBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).noCollision().instabreak().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY).replaceable()) {});
    public static final RegistryObject<Block> STARFLOWER = block("starflower", name -> new FlowerBlock(MobEffects.REGENERATION, 6.0F, BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).noCollision().instabreak().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY).offsetType(BlockBehaviour.OffsetType.XZ)));
    public static final RegistryObject<Block> SUNBELL = block("sunbell", name -> new FlowerBlock(MobEffects.REGENERATION, 6.0F, BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).noCollision().instabreak().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY).offsetType(BlockBehaviour.OffsetType.XZ)));
    public static final RegistryObject<Block> MOONBELL = block("moonbell", name -> new FlowerBlock(MobEffects.REGENERATION, 6.0F, BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).noCollision().instabreak().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY).offsetType(BlockBehaviour.OffsetType.XZ)));
    public static final RegistryObject<Block> REDCROWN = block("redcrown", name -> new FlowerBlock(MobEffects.REGENERATION, 6.0F, BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).noCollision().instabreak().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY).offsetType(BlockBehaviour.OffsetType.XZ)));
    public static final RegistryObject<Block> GLOWCAP = block("glowcap", name -> new TallGrassBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).noCollision().instabreak().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY).replaceable().offsetType(BlockBehaviour.OffsetType.XZ).lightLevel(s -> 7)) {});
    public static final RegistryObject<Block> FALLEN_PETALS = block("fallen_petals", name -> new CarpetBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(0.1F).sound(SoundType.GRASS).noCollision().pushReaction(PushReaction.DESTROY)) {});
    public static final RegistryObject<Block> GOLDEN_LITTER = block("golden_litter", name -> new CarpetBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(0.1F).sound(SoundType.GRASS).noCollision().pushReaction(PushReaction.DESTROY)) {});
    public static final RegistryObject<Block> ELVEN_LANTERN = block("elven_lantern", name -> new LanternBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(3.5F).sound(SoundType.LANTERN).noOcclusion().pushReaction(PushReaction.DESTROY).lightLevel(s -> 15)));
    public static final RegistryObject<Block> RED_BANNER = block("red_banner", name -> new LadderBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(0.6F).sound(SoundType.WOOD).noOcclusion().noCollision().pushReaction(PushReaction.DESTROY)) {});
    public static final RegistryObject<Block> ROUND_DOOR = block("round_door", name -> new LadderBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(0.6F).sound(SoundType.WOOD).noOcclusion().noCollision().pushReaction(PushReaction.DESTROY)) {});
    public static final RegistryObject<Block> ROUND_WINDOW = block("round_window", name -> new LadderBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(0.6F).sound(SoundType.WOOD).noOcclusion().noCollision().pushReaction(PushReaction.DESTROY).lightLevel(s -> 10)) {});
    public static final RegistryObject<Block> BOULDER = block("boulder", name -> new Block(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE).noOcclusion()));
    public static final RegistryObject<Block> MOSSY_BOULDER = block("mossy_boulder", name -> new Block(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(1.8F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE).noOcclusion()));
    public static final RegistryObject<Block> SMALL_STONES = block("small_stones", name -> new CarpetBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).instabreak().noCollision().sound(SoundType.STONE).pushReaction(PushReaction.DESTROY)) {});
    public static final RegistryObject<Block> WATER_LILY = floating("water_lily", name -> new WaterlilyBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).instabreak().noOcclusion().sound(SoundType.LILY_PAD).pushReaction(PushReaction.DESTROY)) {});
    public static final RegistryObject<Block> FLOWERING_BUSH = block("flowering_bush", name -> new BushBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).noCollision().instabreak().noOcclusion().sound(SoundType.GRASS).pushReaction(PushReaction.DESTROY)) {});
    public static final RegistryObject<Block> WALL_IVY = block("wall_ivy", name -> new LadderBlock(BlockBehaviour.Properties.of().setId(BLOCKS.key(name)).strength(0.6F).sound(SoundType.WOOD).noOcclusion().noCollision().pushReaction(PushReaction.DESTROY)) {});

    static {
        TABS.register("eldmark", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.eldmark"))
                .icon(() -> new ItemStack(ORDER.get(0).get()))
                .displayItems((parameters, output) -> ORDER.forEach(item -> output.accept(item.get())))
                .build());
    }

    private static RegistryObject<Block> block(String name, Function<String, Block> factory) {
        RegistryObject<Block> block = BLOCKS.register(name, () -> factory.apply(name));
        ORDER.add(ITEMS.register(name, () -> new BlockItem(block.get(),
                new Item.Properties().setId(ITEMS.key(name)).useBlockDescriptionPrefix())));
        return block;
    }

    /** Placed by using it on water, like a lily pad. */
    private static RegistryObject<Block> floating(String name, Function<String, Block> factory) {
        RegistryObject<Block> block = BLOCKS.register(name, () -> factory.apply(name));
        ORDER.add(ITEMS.register(name, () -> new PlaceOnWaterBlockItem(block.get(),
                new Item.Properties().setId(ITEMS.key(name)).useBlockDescriptionPrefix())));
        return block;
    }

    public static void register(BusGroup bus) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        TABS.register(bus);
    }
}
