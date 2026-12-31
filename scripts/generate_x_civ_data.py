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

# ---- banned loot: what the world may not hand out (filtered from mob drops, fishing and bartering; chests and other structure loot stay vanilla)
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
CHEST_LOOT = ['relics', 'mineshaft', 'desert', 'jungle', 'igloo', 'stronghold', 'library', 'nether', 'ancient_city',
              'trial_chambers', 'end_city']
for entry in [f'trtr:{name}' if name == 'relics' else f'trtr:chest_{name}' for name in CHEST_LOOT] + ['trtr:banned_loot', 'trtr:zombie_crops']:
    if entry not in entries:
        entries.append(entry)
write(MODIFIERS, {'replace': False, 'entries': entries})


def tables(names):
    return [{'condition': 'minecraft:any_of', 'terms': [
        {'condition': 'neoforge:loot_table_id', 'loot_table_id': MC + name} for name in names]}]


write('data/trtr/loot_modifiers/banned_loot.json', {'type': 'trtr:banned_loot', 'conditions': []})
write('data/trtr/loot_modifiers/zombie_crops.json', {
    'type': 'trtr:banned_loot', 'conditions': tables(['entities/zombie', 'entities/husk', 'entities/zombie_villager']),
    'extra': 'trtr:banned_loot/mob_crops'})


def relic(name, weight, low, high):
    return {'type': 'minecraft:item', 'name': name if ':' in name else 'trtr:' + name, 'weight': weight,
            'functions': [{'function': 'minecraft:set_count',
                           'count': {'type': 'minecraft:uniform', 'min': low, 'max': high}}]}


# What the mod adds to vanilla chests; the vanilla loot itself is untouched (docs/021 section 2). Left out on purpose:
# fired pottery and copper or bronze tools, because holding one raises the civilisation level.
def chest_loot(name, chests, rolls, *entries):
    modifier = name if name == 'relics' else 'chest_' + name
    write(f'data/trtr/loot_modifiers/{modifier}.json', {
        'type': 'trtr:relic_loot', 'conditions': tables(['chests/' + chest for chest in chests]), 'table': f'trtr:chests/{name}'})
    write(f'data/trtr/loot_table/chests/{name}.json', {'type': 'minecraft:chest', 'pools': [
        {'rolls': {'type': 'minecraft:uniform', 'min': rolls[0], 'max': rolls[1]}, 'entries': [relic(*entry) for entry in entries]}]})


chest_loot('relics', ['simple_dungeon', 'desert_pyramid', 'jungle_temple', 'igloo_chest', 'abandoned_mineshaft', 'ruined_portal'], (1, 3),
           ('potsherd', 10, 1, 3), ('ochre', 6, 1, 3), ('stone_bead', 3, 1, 2), ('barley', 3, 1, 4), ('millet', 3, 1, 4),
           ('bean', 3, 1, 4), ('sesame', 2, 1, 3), ('rapeseed', 2, 1, 3))
chest_loot('mineshaft', ['abandoned_mineshaft'], (1, 2),
           ('wooden_wedge', 8, 2, 6), ('rope', 8, 1, 3), ('fuse', 5, 1, 4), ('drill_steel', 4, 1, 1), ('hand_lodestone', 2, 1, 1),
           ('sulfur', 3, 1, 4))
chest_loot('desert', ['desert_pyramid'], (1, 2),
           ('salt', 8, 2, 6), ('copper_ring', 5, 1, 3), ('coin', 5, 2, 8), ('silver_button', 2, 1, 1), ('glass_lens', 1, 1, 1))
chest_loot('jungle', ['jungle_temple'], (1, 2),
           ('resin', 8, 1, 4), ('cotton_seeds', 6, 1, 4), ('copper_ring', 5, 1, 3), ('silver_button', 2, 1, 1))
chest_loot('igloo', ['igloo_chest'], (1, 2), ('dried_meat', 8, 1, 4), ('bone_needle', 5, 1, 1), ('hide', 5, 1, 3), ('sinew', 5, 1, 3))
chest_loot('stronghold', ['stronghold_corridor', 'stronghold_crossing'], (0, 2),
           ('coin', 8, 3, 12), ('lead_ingot', 6, 1, 3), ('saltpeter', 5, 1, 4), ('iron_tongs', 3, 1, 1), ('forging_hammer', 3, 1, 1),
           ('silver_ingot', 2, 1, 2))
chest_loot('library', ['stronghold_library'], (0, 1), ('glass_lens', 5, 1, 2), ('magnifier', 3, 1, 1), ('mercury_flask', 2, 1, 1))
chest_loot('nether', ['nether_bridge', 'bastion_other', 'bastion_bridge', 'bastion_treasure', 'bastion_hoglin_stable'], (0, 2),
           ('sulfur', 8, 2, 8), ('obsidian_flake', 6, 1, 3), ('saltpeter', 4, 1, 4), ('silver_ingot', 1, 1, 2))
chest_loot('ancient_city', ['ancient_city'], (0, 2),
           ('coin', 6, 3, 12), ('silver_ingot', 4, 1, 3), ('mercury_flask', 3, 1, 1), ('glass_lens', 3, 1, 2))
chest_loot('trial_chambers', ['trial_chambers/supply', 'trial_chambers/corridor', 'trial_chambers/entrance', 'trial_chambers/intersection'],
           (0, 2), ('smoked_meat', 6, 1, 3), ('rope', 6, 1, 3), ('coin', 5, 2, 8), ('drill_steel', 2, 1, 1))
chest_loot('end_city', ['end_city_treasure'], (0, 2), ('silver_ingot', 5, 1, 4), ('platinum_net', 1, 1, 1))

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
          ('电气', 'Electricity'), ('石油', 'Petroleum'), ('电子', 'Electronics'), ('核能', 'Nuclear Power')]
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
        '开启后恢复原版怪物掉落与生成、矿井铁轨（破坏进程，仅供整合包）。村庄等结构另需停用数据包 mod/trtr:datapacks/wild_world。',
        'Restores vanilla mob drops and spawns, mineshaft rails (breaks progression). '
        'Villages also need the data pack mod/trtr:datapacks/wild_world disabled.'),
    'gamerule.trtrCivTeamScope': ('文明等级按队伍', 'Civilisation level per team'),
    'gamerule.trtrCivTeamScope.description': ('开启后各队伍分别记文明等级；世界内容仍按全服最高。',
                                              'Teams keep separate levels; world content follows the highest.'),
})
lang(translations)

# One usage line each (shown by integration.UsageTooltips): civ.RelicLootModifier puts them in structure chests.
lang({
 'tooltip.trtr.stone_bead': ('古人留下的东西，能卖给行商', 'Left by older people; a trader will buy it'),
 'tooltip.trtr.potsherd': ('古人留下的碎陶，能卖给行商', 'Broken pottery left by older people; a trader will buy it'),
})
