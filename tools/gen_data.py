"""Writes every worldgen and build resource. Run from the repository root."""
import json, os

R = "src/main/resources/"

def put(path, data):
    path = R + path
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        f.write(data if isinstance(data, str) else json.dumps(data, indent=2, ensure_ascii=False) + "\n")

# Same order as Geography.Region:
# id, ru name, temperature, downfall, grass, foliage, water, sky, fog
BIOMES = [
    ("quiet_hills", "Тихие холмы", 0.7, 0.8, "#7fa83c", "#5f8f2e", "#4a86c8", "#8fb0e8", "#e8c9a8"),
    ("blossom_slopes", "Цветущие склоны", 0.6, 0.8, "#8fb04a", "#6f9a38", "#5a96d0", "#a9aee6", "#f0c4c4"),
    ("meadows", "Луга", 0.75, 0.6, "#97ad45", "#73942f", "#4a86c8", "#8db4ee", "#d8d2c0"),
    ("elder_forest", "Древний лес", 0.6, 0.9, "#4f7f35", "#356b2a", "#3f7fa8", "#86a8d8", "#a8bca8"),
    ("pine_highlands", "Сосновые нагорья", 0.3, 0.8, "#5f8450", "#3d6648", "#3f72b0", "#88a8e0", "#b8c4d4"),
    ("white_plateau", "Белое плато", 0.55, 0.5, "#8aa65a", "#6d8c48", "#5ca0d8", "#97b6f0", "#eadccc"),
    ("golden_vale", "Золотая долина", 0.8, 0.6, "#c2a83a", "#d0a52c", "#5a9ab8", "#c0b0d8", "#f4cf8a"),
    ("stone_crags", "Каменные кручи", 0.25, 0.4, "#7d8a5c", "#5f7048", "#456a98", "#86a0cc", "#b4bccc"),
    ("snow_peaks", "Снежные пики", -0.5, 0.6, "#80b497", "#60a17b", "#3d57b0", "#8aa4e4", "#ccd8ee"),
    ("river_vale", "Речная долина", 0.65, 0.9, "#72a83e", "#528c30", "#3f8fb8", "#90b4ea", "#d0ccc4"),
    ("mirror_lake", "Зеркальное озеро", 0.6, 0.8, "#72a848", "#528c38", "#2f78b0", "#90b4ea", "#c8d0e0"),
    ("ancient_moor", "Древние пустоши", 0.45, 0.5, "#9a9058", "#7d7440", "#4a6a80", "#9aa4bc", "#b8b0a4"),
    ("hidden_valley", "Скрытая долина", 0.85, 0.9, "#59b84c", "#3da23c", "#32b0b8", "#8cc0f0", "#cce4d0"),
    ("shore", "Побережье", 0.6, 0.6, "#8fb056", "#6f9240", "#3f86c0", "#8db0ea", "#d4d4cc"),
    ("ocean", "Открытое море", 0.5, 0.5, "#8eb971", "#71a74d", "#2f66a8", "#84a8ea", "#c0d0e8"),
]

# Identical underground steps in every biome, so feature order can never form a cycle.
UNDERGROUND = [
    ["eldmark:finish"],
    ["minecraft:lake_lava_underground"],
    ["minecraft:amethyst_geode"],
    ["minecraft:monster_room", "minecraft:monster_room_deep"],
    [], [],
    ["minecraft:ore_" + n for n in (
        "dirt gravel granite_upper granite_lower diorite_upper diorite_lower andesite_upper andesite_lower tuff "
        "coal_upper coal_lower iron_upper iron_middle iron_small gold gold_lower redstone redstone_lower diamond "
        "diamond_medium diamond_large diamond_buried lapis lapis_buried copper").split()],
    [], [],
    [],
    ["minecraft:freeze_top_layer"],
]

lang_en, lang_ru = {"generator.eldmark.eldmark": "Eldmark"}, {"generator.eldmark.eldmark": "Эльдмарк"}
entries = []
climate_zero = dict(humidity=0, continentalness=0, erosion=0, weirdness=0, depth=0, offset=0)
for i, (bid, ru, temp, down, grass, foliage, water, sky, fog) in enumerate(BIOMES):
    put(f"data/eldmark/worldgen/biome/{bid}.json", {
        "temperature": temp, "downfall": down, "has_precipitation": True,
        "attributes": {"minecraft:visual/sky_color": sky, "minecraft:visual/fog_color": fog},
        "effects": {"water_color": water, "grass_color": grass, "foliage_color": foliage},
        "carvers": [] if bid in ("river_vale", "mirror_lake", "ocean", "shore", "white_plateau")
                   else ["minecraft:cave", "minecraft:cave_extra_underground", "minecraft:canyon"],
        "features": UNDERGROUND,
        "spawn_costs": {},
        "spawners": {k: [] for k in ("ambient", "axolotls", "creature", "misc", "monster",
                                      "underground_water_creature", "water_ambient", "water_creature")},
    })
    value = round(-0.9 + i * 0.12, 4)
    entries.append({"biome": f"eldmark:{bid}", "parameters": dict(climate_zero, temperature=value)})
    lang_en[f"biome.eldmark.{bid}"] = bid.replace("_", " ").title()
    lang_ru[f"biome.eldmark.{bid}"] = ru

put("data/eldmark/worldgen/configured_feature/finish.json", {"type": "eldmark:finish", "config": {}})
put("data/eldmark/worldgen/placed_feature/finish.json", {"feature": "eldmark:finish", "placement": []})

def geo(channel):
    return {"type": "eldmark:geo", "channel": channel, "noise": "minecraft:continentalness"}

def block(name, **props):
    state = {"Name": "minecraft:" + name}
    if props: state["Properties"] = props
    return {"type": "minecraft:block", "result_state": state}

def when(cond, then):
    return {"type": "minecraft:condition", "if_true": cond, "then_run": then}

def seq(*rules):
    return {"type": "minecraft:sequence", "sequence": list(rules)}

def depth(offset, add_surface):
    return {"type": "minecraft:stone_depth", "offset": offset, "surface_type": "floor",
            "add_surface_depth": add_surface, "secondary_depth_range": 0}

def above(y):
    return {"type": "minecraft:y_above", "anchor": {"absolute": y}, "surface_depth_multiplier": 1,
            "add_stone_depth": False}

def gradient(name, low, high):
    return {"type": "minecraft:vertical_gradient", "random_name": "minecraft:" + name,
            "true_at_and_below": low, "false_at_and_above": high}

surface = seq(
    when(gradient("bedrock_floor", {"above_bottom": 0}, {"above_bottom": 5}), block("bedrock")),
    when({"type": "minecraft:above_preliminary_surface"}, seq(
        when(depth(0, False), seq(
            when({"type": "minecraft:biome", "biome_is": ["eldmark:snow_peaks"]}, block("snow_block")),
            when(above(215), block("snow_block")),
            when({"type": "minecraft:biome", "biome_is": ["eldmark:stone_crags"]}, block("stone")),
            when({"type": "minecraft:biome", "biome_is": ["eldmark:shore", "eldmark:ocean"]}, block("sand")),
            when({"type": "minecraft:biome", "biome_is": ["eldmark:ancient_moor"]},
                 when({"type": "minecraft:noise_threshold", "noise": "minecraft:surface",
                       "min_threshold": 0.12, "max_threshold": 10}, block("coarse_dirt"))),
            block("grass_block", snowy="false"))),
        when(depth(0, True), when({"type": "minecraft:not", "invert": {
            "type": "minecraft:biome", "biome_is": ["eldmark:stone_crags", "eldmark:snow_peaks"]}}, block("dirt"))))),
    when(gradient("deepslate", {"absolute": 0}, {"absolute": 8}), block("deepslate", axis="y")),
)

router = {k: 0 for k in ("barrier", "continents", "depth", "erosion", "fluid_level_floodedness",
                         "fluid_level_spread", "lava", "ridges", "vegetation", "vein_gap", "vein_ridged",
                         "vein_toggle")}
router.update(temperature=geo("region"), preliminary_surface_level=geo("surface"), final_density=geo("terrain"))

spawn = {k: [0, 0] for k in ("humidity", "continentalness", "erosion", "weirdness")}
spawn.update(temperature=[-0.9, -0.9], depth=0, offset=0)

put("data/eldmark/worldgen/noise_settings/eldmark.json", {
    "sea_level": 63, "disable_mob_generation": False, "aquifers_enabled": False, "ore_veins_enabled": False,
    "legacy_random_source": False,
    "default_block": {"Name": "minecraft:stone"},
    "default_fluid": {"Name": "minecraft:water", "Properties": {"level": "0"}},
    "noise": {"min_y": -64, "height": 384, "size_horizontal": 1, "size_vertical": 2},
    "noise_router": router, "spawn_target": [spawn], "surface_rule": surface,
})

put("data/eldmark/worldgen/world_preset/eldmark.json", {"dimensions": {
    "minecraft:overworld": {"type": "minecraft:overworld", "generator": {
        "type": "minecraft:noise", "settings": "eldmark:eldmark",
        "biome_source": {"type": "minecraft:multi_noise", "biomes": entries}}},
    "minecraft:the_nether": {"type": "minecraft:the_nether", "generator": {
        "type": "minecraft:noise", "settings": "minecraft:nether",
        "biome_source": {"type": "minecraft:multi_noise", "preset": "minecraft:nether"}}},
    "minecraft:the_end": {"type": "minecraft:the_end", "generator": {
        "type": "minecraft:noise", "settings": "minecraft:end", "biome_source": {"type": "minecraft:the_end"}}},
}})
put("data/minecraft/tags/worldgen/world_preset/normal.json", {"replace": False, "values": ["eldmark:eldmark"]})
put("data/minecraft/tags/worldgen/biome/is_overworld.json",
    {"replace": False, "values": ["eldmark:" + b[0] for b in BIOMES]})
put("assets/eldmark/lang/en_us.json", lang_en)
put("assets/eldmark/lang/ru_ru.json", lang_ru)
put("pack.mcmeta", {"pack": {"description": "Eldmark", "min_format": 75, "max_format": 94}})
put("META-INF/mods.toml", '''modLoader="javafml"
loaderVersion="[61,)"
license="All Rights Reserved"

[[mods]]
modId="eldmark"
version="0.1.0"
displayName="Eldmark"
description="Fantasy world: geography and biomes (stage 1)."

[[dependencies.eldmark]]
    modId="forge"
    mandatory=true
    versionRange="[61,)"
    ordering="NONE"
    side="BOTH"

[[dependencies.eldmark]]
    modId="minecraft"
    mandatory=true
    versionRange="[1.21.11,1.22)"
    ordering="NONE"
    side="BOTH"
''')
