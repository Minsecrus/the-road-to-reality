"""World module (docs/021 sections 1, 2, 6, 7; ADR-008): civilisation level, relic loot, banned loot tags,
spawn bans, the wild-world data pack (structure sets), the disabled vanilla metal recipes, translations."""
import json

from trtr_gen import ROOT, item_model, lang, tag, write

MC = 'minecraft:'
TOOLS = ['sword', 'pickaxe', 'axe', 'shovel', 'hoe']
ARMOUR = ['helmet', 'chestplate', 'leggings', 'boots']


def mc(names):
    return [MC + name for name in names]


def gear(material, kinds):
    return [f'{material}_{kind}' for kind in kinds]


# ---- relic items
for name in ['stone_bead', 'potsherd', 'ochre']:
    item_model(name)

# ---- milestone criteria: holding any of these proves the milestone (docs/021 table 1)
MOLDS = ['ingot', 'pickaxe', 'axe', 'shovel', 'hoe', 'knife']
COPPER_TOOLS = ['pickaxe', 'axe', 'shovel', 'hoe', 'knife']
copper_items = [f'trtr:copper_{kind}_head' for kind in COPPER_TOOLS] + [f'trtr:copper_{kind}' for kind in COPPER_TOOLS]
tag('item', 'civ/fired_pottery', [MC + 'brick', 'trtr:crucible', 'trtr:jar'] + [f'trtr:{kind}_mold' for kind in MOLDS])
tag('item', 'civ/copper_tools', copper_items)
tag('item', 'civ/bronze_castings', ['trtr:bronze_ingot'] + copper_items)  # counted only when Sn >= 5 at%

# ---- banned loot: what the world may not hand out (filtered from every non-block loot table)
BUCKETS = ['bucket', 'water_bucket', 'lava_bucket', 'milk_bucket', 'powder_snow_bucket', 'cod_bucket', 'salmon_bucket',
           'pufferfish_bucket', 'tropical_fish_bucket', 'axolotl_bucket', 'tadpole_bucket']
tag('item', 'banned_loot/copper', mc(['copper_ingot', 'copper_block', 'brush', 'spyglass', 'lightning_rod']))
tag('item', 'banned_loot/iron', mc(
    ['iron_ingot', 'iron_nugget', 'iron_block'] + gear('iron', TOOLS) + gear('iron', ARMOUR) + gear('chainmail', ARMOUR)
    + ['iron_horse_armor'] + BUCKETS
    + ['shears', 'flint_and_steel', 'shield', 'crossbow', 'compass', 'chain', 'iron_bars', 'iron_door', 'iron_trapdoor',
       'tripwire_hook', 'heavy_weighted_pressure_plate', 'lantern', 'soul_lantern', 'cauldron', 'hopper',
       'anvil', 'chipped_anvil', 'damaged_anvil', 'rail', 'detector_rail', 'activator_rail',
       'minecart', 'chest_minecart', 'hopper_minecart', 'furnace_minecart', 'tnt_minecart']))
tag('item', 'banned_loot/gold', mc(
    ['gold_ingot', 'gold_nugget', 'gold_block'] + gear('golden', TOOLS) + gear('golden', ARMOUR)
    + ['golden_horse_armor', 'clock', 'light_weighted_pressure_plate', 'powered_rail', 'bell']))
tag('item', 'banned_loot/diamond_netherite', mc(
    gear('diamond', TOOLS) + gear('diamond', ARMOUR) + ['diamond_horse_armor']
    + gear('netherite', TOOLS) + gear('netherite', ARMOUR)
    + ['netherite_ingot', 'netherite_scrap', 'netherite_block', 'ancient_debris']))
tag('item', 'banned_loot/tools', mc(gear('wooden', TOOLS) + gear('stone', TOOLS) + ['trident']))
tag('item', 'banned_loot/industrial', mc(
    ['tnt', 'furnace', 'blast_furnace', 'smoker', 'stonecutter', 'brewing_stand', 'smithing_table', 'fire_charge',
     'lodestone']))
tag('item', 'banned_loot/mob_crops', mc(['carrot', 'potato', 'baked_potato', 'poisonous_potato']))

# Banned at every level until a module of that metal moves its tag into until_level_N.
tag('item', 'banned_loot/always', ['#trtr:banned_loot/gold', '#trtr:banned_loot/diamond_netherite',
                                   '#trtr:banned_loot/tools', '#trtr:banned_loot/industrial'])
UNTIL = {2: ['#trtr:banned_loot/copper'], 4: ['#trtr:banned_loot/iron']}
for level in range(1, 9):
    tag('item', f'banned_loot/until_level_{level}', UNTIL.get(level, []))

# ---- global loot modifiers. The list file is shared: append, keep what other generators wrote.
MODIFIERS = 'data/neoforge/loot_modifiers/global_loot_modifiers.json'
entries = json.loads((ROOT / MODIFIERS).read_text(encoding='utf-8'))['entries']
for entry in ['trtr:relics', 'trtr:banned_loot', 'trtr:zombie_crops']:  # relics first, then the filters
    if entry not in entries:
        entries.append(entry)
write(MODIFIERS, {'replace': False, 'entries': entries})


def tables(names):
    return [{'condition': 'minecraft:any_of', 'terms': [
        {'condition': 'neoforge:loot_table_id', 'loot_table_id': MC + name} for name in names]}]


RELIC_CHESTS = ['simple_dungeon', 'desert_pyramid', 'jungle_temple', 'igloo_chest', 'abandoned_mineshaft']
write('data/trtr/loot_modifiers/relics.json', {
    'type': 'trtr:relic_loot', 'conditions': tables(['chests/' + name for name in RELIC_CHESTS]),
    'table': 'trtr:chests/relics'})
write('data/trtr/loot_modifiers/banned_loot.json', {'type': 'trtr:banned_loot', 'conditions': []})
write('data/trtr/loot_modifiers/zombie_crops.json', {
    'type': 'trtr:banned_loot', 'conditions': tables(['entities/zombie', 'entities/husk', 'entities/zombie_villager']),
    'extra': 'trtr:banned_loot/mob_crops'})


def relic(name, weight, low, high):
    return {'type': 'minecraft:item', 'name': name if ':' in name else 'trtr:' + name, 'weight': weight,
            'functions': [{'function': 'minecraft:set_count',
                           'count': {'type': 'minecraft:uniform', 'min': low, 'max': high}}]}


# Relics of earlier people: level 0 things only (docs/021 section 2).
write('data/trtr/loot_table/chests/relics.json', {'type': 'minecraft:chest', 'pools': [
    {'rolls': {'type': 'minecraft:uniform', 'min': 3, 'max': 6}, 'entries': [
        relic('flint_shard', 10, 1, 4), relic(MC + 'flint', 6, 1, 3), relic('flint_blade', 4, 1, 2),
        relic(MC + 'bone', 10, 1, 4), relic('potsherd', 10, 1, 3), relic('ochre', 6, 1, 3),
        relic('hide', 5, 1, 2), relic('rope', 5, 1, 2), relic('plant_fiber', 6, 1, 4),
        relic(MC + 'clay_ball', 6, 1, 4), relic('stone_bead', 3, 1, 2)]},
    {'rolls': {'type': 'minecraft:uniform', 'min': 1, 'max': 2}, 'entries': [
        relic(MC + 'wheat_seeds', 10, 1, 4), relic(MC + 'beetroot_seeds', 5, 1, 3),
        relic(MC + 'melon_seeds', 4, 1, 2), relic(MC + 'pumpkin_seeds', 4, 1, 2)]}]})

# ---- mobs the world does not spawn by itself (cancelled when they join the level)
tag('entity_type', 'no_natural_spawn', mc(['pillager', 'witch', 'wandering_trader', 'trader_llama', 'iron_golem']))

# ---- the wild-world pack: worldgen registries are fixed when a world loads, so a gamerule cannot switch them.
# They live in their own built-in pack (enabled by default) that a modpack can disable.
PACK = 'datapacks/wild_world/'
write(PACK + 'pack.mcmeta', {'pack': {
    'description': 'TRTR: no villages, outposts, mansions, shipwrecks, buried treasure or ocean ruins; no witches',
    'pack_format': 48}})
PLACEMENTS = {  # vanilla 1.21.1 placements, kept so that only the structure list changes
    'villages': {'type': 'minecraft:random_spread', 'salt': 10387312, 'separation': 8, 'spacing': 34},
    'pillager_outposts': {
        'type': 'minecraft:random_spread', 'exclusion_zone': {'chunk_count': 10, 'other_set': 'minecraft:villages'},
        'frequency': 0.2, 'frequency_reduction_method': 'legacy_type_1', 'salt': 165745296, 'separation': 8,
        'spacing': 32},
    'woodland_mansions': {'type': 'minecraft:random_spread', 'salt': 10387319, 'separation': 20, 'spacing': 80,
                          'spread_type': 'triangular'},
    'shipwrecks': {'type': 'minecraft:random_spread', 'salt': 165745295, 'separation': 4, 'spacing': 24},
    'buried_treasures': {'type': 'minecraft:random_spread', 'frequency': 0.01,
                         'frequency_reduction_method': 'legacy_type_2', 'locate_offset': [9, 0, 9], 'salt': 0,
                         'separation': 0, 'spacing': 1},
    'ocean_ruins': {'type': 'minecraft:random_spread', 'salt': 14357621, 'separation': 8, 'spacing': 20},
}
for name, placement in PLACEMENTS.items():
    write(PACK + f'data/minecraft/worldgen/structure_set/{name}.json', {'structures': [], 'placement': placement})
write(PACK + 'data/trtr/neoforge/biome_modifier/remove_witches.json', {
    'type': 'neoforge:remove_spawns', 'biomes': '#minecraft:is_overworld', 'entity_types': 'minecraft:witch'})
write(PACK + 'data/trtr/neoforge/structure_modifier/remove_hut_witches.json', {
    'type': 'neoforge:remove_spawns', 'structures': 'minecraft:swamp_hut', 'entity_types': 'minecraft:witch'})

# ---- vanilla recipes that would bypass the mod's metallurgy (ADR-008). Read by civ.DisabledRecipes.
# Everything made with diamonds stays vanilla, and so does what follows from it: the netherite upgrade, the smithing
# table, and flint and steel, which lights the Nether portal (and the gas producer and ammonia burner).
DISABLED = (
    [name for material in ['iron', 'golden'] for name in gear(material, TOOLS) + gear(material, ARMOUR)]
    + ['bucket', 'shears', 'shield', 'crossbow', 'anvil', 'fire_charge', 'tnt_minecart', 'furnace_minecart'])
write('data/trtr/trtr/disabled_recipes/vanilla_metal.json', {'replace': False, 'values': mc(DISABLED)})

# ---- translations
LEVELS = [('荒野', 'Wilderness'), ('定居', 'Settled'), ('铜器', 'Copper Age'), ('青铜', 'Bronze Age'),
          ('铁器', 'Iron Age'), ('钢与水力', 'Steel and Water Power'), ('蒸汽', 'Steam'), ('化工', 'Chemical Industry'),
          ('电气', 'Electricity')]
translations = {f'civ.trtr.level.{level}': names for level, names in enumerate(LEVELS)}
translations.update({
    'item.trtr.stone_bead': ('石珠', 'Stone Bead'),
    'item.trtr.potsherd': ('陶片', 'Potsherd'),
    'item.trtr.ochre': ('赭石', 'Ochre'),
    'message.trtr.civ_level_up': ('文明等级提升：%s', 'Civilisation has advanced: %s'),
    'commands.trtr.civ.get': ('文明等级 %s（%s）', 'Civilisation level %s (%s)'),
    'commands.trtr.civ.get.team': ('队伍 %s 的文明等级 %s（%s）', 'Civilisation level of team %s: %s (%s)'),
    'commands.trtr.civ.set': ('文明等级设为 %s（%s）', 'Civilisation level set to %s (%s)'),
    'commands.trtr.civ.set.team': ('队伍 %s 的文明等级设为 %s（%s）', 'Civilisation level of team %s set to %s (%s)'),
    'gamerule.trtrSettlers': ('移民与行商', 'Settlers and traders'),
    'gamerule.trtrSettlers.description': ('关闭后没有移民和行商，原料全靠自己找。',
                                          'When off, no settlers or traders arrive.'),
    'gamerule.trtrPollution': ('污染', 'Pollution'),
    'gamerule.trtrPollution.description': ('关闭后排放没有环境后果。', 'When off, emissions have no consequences.'),
    'gamerule.trtrChronicPoison': ('慢性中毒', 'Chronic poisoning'),
    'gamerule.trtrChronicPoison.description': ('关闭后没有铅、汞、砷负荷。',
                                               'When off, lead, mercury and arsenic do not accumulate.'),
    'gamerule.trtrTorchBurnout': ('火把会燃尽', 'Torches burn out'),
    'gamerule.trtrTorchBurnout.description': ('关闭时火把永久燃烧（原版行为）。',
                                              'When off, torches burn forever as in vanilla.'),
    'gamerule.trtrVanillaStructures': ('原版结构内容', 'Vanilla structure contents'),
    'gamerule.trtrVanillaStructures.description': (
        '开启后恢复原版战利品、怪物掉落与生成、矿井铁轨（破坏进程，仅供整合包）。村庄等结构另需停用数据包 mod/trtr:datapacks/wild_world。',
        'Restores vanilla loot, mob drops and spawns, mineshaft rails (breaks progression). '
        'Villages also need the data pack mod/trtr:datapacks/wild_world disabled.'),
    'gamerule.trtrCivTeamScope': ('文明等级按队伍', 'Civilisation level per team'),
    'gamerule.trtrCivTeamScope.description': ('开启后各队伍分别记文明等级；世界内容仍按全服最高。',
                                              'Teams keep separate levels; world content follows the highest.'),
})
lang(translations)
