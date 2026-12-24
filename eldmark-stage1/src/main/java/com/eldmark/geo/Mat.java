package com.eldmark.geo;

/** Every material the painter can place, with its preview colour (top, side). */
public enum Mat {
    AIR(0, 0), GRASS(0x6f9438, 0x76603f), DIRT(0x866043), COARSE_DIRT(0x77553b), ROOTED_DIRT(0x90694c),
    PODZOL(0x5b3f22, 0x6e5030), MOSS(0x5d742f), MUD(0x3c3a3d), CLAY(0x9fa4b1), SAND(0xd6cc9f), GRAVEL(0x817f7d),
    STONE(0x7d7d7d), ANDESITE(0x88888a), TUFF(0x6c6e66), COBBLE(0x787776), MOSSY_COBBLE(0x6b7659), CALCITE(0xdfe0db),
    DIORITE(0xbdbdbf), WHITE_STONE(0xdedcd2), CRAG_STONE(0xa6a79f), MOSSY_CRAG_STONE(0x87935f), LICHEN_STONE(0x7f807a),
    RIVER_PEBBLES(0x7a7266), SNOW(0xf4fbfb), SNOW_LAYER(0xeef6f6), WATER(0x3f6fb8), WATER_FALL(0xbfdcf2),
    OAK_LOG(0x6b5434), OAK_WOOD(0x6b5434), SPRUCE_LOG(0x3b2a18), BIRCH_LOG(0xd8d5cc),
    BLOSSOM_LOG(0x66444a), BLOSSOM_WOOD(0x66444a), GOLDWOOD_LOG(0xae9a70), GOLDWOOD_WOOD(0xae9a70),
    OAK_LEAVES(0x4c7a27), SPRUCE_LEAVES(0x33533a), BIRCH_LEAVES(0x6a8c45), AZALEA_LEAVES(0x5a7a2c),
    BLOSSOM_LEAVES(0xe7a5c0), GOLDEN_LEAVES(0xdcae34),
    BOULDER(0x7f807a), MOSSY_BOULDER(0x87935f),
    // everything from here on leans on something else: see support()
    SHORT_GRASS(0x74983c), TALL_GRASS(0x74983c), FERN(0x4f7d35), LARGE_FERN(0x4f7d35), BUSH(0x4d7730), AZALEA(0x60852f),
    MOSS_CARPET(0x5d742f), POPPY(0xc43529), DANDELION(0xf0d43a), OXEYE(0xe8ecea), CORNFLOWER(0x4d6fd6), ALLIUM(0xb57ce0),
    AZURE(0xdfe8e4), LILAC(0xb88ac0), PETALS(0xeeb4cc), DEAD_BUSH(0x8a6a35), BERRY(0x3f6a3a),
    RIVER_GRASS(0x6a9a38), GOLDEN_GRASS(0xd0ae42), REEDS(0x6c8a34), GIANT_FERN(0x44782e), STARFLOWER(0xf2f2e6),
    SUNBELL(0xf4c42e), MOONBELL(0x809ced), REDCROWN(0xce3434), GLOWCAP(0x56d6c4), FLOWERING_BUSH(0x5f8234),
    FALLEN_PETALS(0xf0b4cc), GOLDEN_LITTER(0xd29c2c), SMALL_STONES(0x8a8478),
    BLOSSOM_FALL(0xf0a8c4), GOLDEN_FALL(0xecc040), MOSS_DRAPE(0x6a8440), WATER_LILY(0x3f7a34),
    IVY_NORTH(0x466e28), IVY_SOUTH(0x466e28), IVY_WEST(0x466e28), IVY_EAST(0x466e28);

    /** What a leaning block needs in order to stay put. */
    public enum Support { NONE, SOIL, SOLID, CEILING, WATER, WALL }

    public final int top, side;

    Mat(int c) { this(c, c); }
    Mat(int top, int side) { this.top = top; this.side = side; }

    public boolean plant() { return ordinal() >= SHORT_GRASS.ordinal(); }
    /** A real block: it pushes a plant out of its place. */
    public boolean body() { return this != AIR && !plant() && this != WATER && this != WATER_FALL && this != SNOW_LAYER; }
    public boolean leaves() { return ordinal() >= OAK_LEAVES.ordinal() && ordinal() <= GOLDEN_LEAVES.ordinal(); }
    public boolean wood() { return ordinal() >= OAK_LOG.ordinal() && ordinal() <= GOLDWOOD_WOOD.ordinal(); }
    /** Fills its whole cube, so things can lean on it. */
    public boolean full() { return body() && this != BOULDER && this != MOSSY_BOULDER; }
    public boolean tall() { return this == TALL_GRASS || this == LARGE_FERN || this == LILAC || this == REEDS; }
    /** Natural ground, repainted only where the game has not carved it away. */
    public boolean ground() { return ordinal() >= GRASS.ordinal() && ordinal() <= SNOW.ordinal(); }
    public boolean soil() { return this == GRASS || this == DIRT || this == COARSE_DIRT || this == ROOTED_DIRT || this == PODZOL || this == MOSS || this == MUD; }

    public Support support() {
        return switch (this) {
            case BLOSSOM_FALL, GOLDEN_FALL, MOSS_DRAPE -> Support.CEILING;
            case IVY_NORTH, IVY_SOUTH, IVY_WEST, IVY_EAST -> Support.WALL;
            case WATER_LILY -> Support.WATER;
            case FALLEN_PETALS, GOLDEN_LITTER, SMALL_STONES -> Support.SOLID;
            default -> plant() ? Support.SOIL : Support.NONE;
        };
    }

    /** For a wall hanging: the step from its own block to the wall that holds it. */
    public int wallX() { return this == IVY_WEST ? 1 : this == IVY_EAST ? -1 : 0; }
    public int wallZ() { return this == IVY_NORTH ? 1 : this == IVY_SOUTH ? -1 : 0; }
}
