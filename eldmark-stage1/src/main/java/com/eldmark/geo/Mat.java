package com.eldmark.geo;

/** Every material the painter can place, with its preview colour (top, side). */
public enum Mat {
    AIR(0, 0), GRASS(0x6f9438, 0x76603f), DIRT(0x866043), COARSE_DIRT(0x77553b), ROOTED_DIRT(0x90694c),
    PODZOL(0x5b3f22, 0x6e5030), MOSS(0x5d742f), MUD(0x3c3a3d), CLAY(0x9fa4b1), SAND(0xd6cc9f), GRAVEL(0x817f7d),
    STONE(0x7d7d7d), ANDESITE(0x88888a), TUFF(0x6c6e66), COBBLE(0x787776), MOSSY_COBBLE(0x6b7659), CALCITE(0xdfe0db),
    DIORITE(0xbdbdbf), SNOW(0xf4fbfb), SNOW_LAYER(0xeef6f6), WATER(0x3f6fb8), WATER_FALL(0xbfdcf2),
    OAK_LOG(0x6b5434), OAK_WOOD(0x6b5434), SPRUCE_LOG(0x3b2a18), BIRCH_LOG(0xd8d5cc), CHERRY_LOG(0x35202a),
    OAK_LEAVES(0x4c7a27), SPRUCE_LEAVES(0x33533a), BIRCH_LEAVES(0x6a8c45), CHERRY_LEAVES(0xe7a5c0), AZALEA_LEAVES(0x5a7a2c),
    SHORT_GRASS(0x74983c), TALL_GRASS(0x74983c), FERN(0x4f7d35), LARGE_FERN(0x4f7d35), BUSH(0x4d7730), AZALEA(0x60852f),
    MOSS_CARPET(0x5d742f), POPPY(0xc43529), DANDELION(0xf0d43a), OXEYE(0xe8ecea), CORNFLOWER(0x4d6fd6), ALLIUM(0xb57ce0),
    AZURE(0xdfe8e4), LILAC(0xb88ac0), PETALS(0xeeb4cc), DEAD_BUSH(0x8a6a35), BERRY(0x3f6a3a);

    public final int top, side;

    Mat(int c) { this(c, c); }
    Mat(int top, int side) { this.top = top; this.side = side; }

    public boolean plant() { return ordinal() >= SHORT_GRASS.ordinal(); }
    public boolean leaves() { return this == OAK_LEAVES || this == SPRUCE_LEAVES || this == BIRCH_LEAVES || this == CHERRY_LEAVES || this == AZALEA_LEAVES; }
}
