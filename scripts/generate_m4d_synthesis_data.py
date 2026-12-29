"""Synthesis module (docs/014 M4d): synthesis gas, ammonia, nitric acid, Bayer alumina, hydrofluoric acid
and cryolite, thermite, alloy steel.

Recipes, models, loot, tags and translations of the `synthesis` module (com.trtr.synthesis).
Every model references one texture, trtr:block/<id> or trtr:item/<id>; see texture_requests/synthesis.md.
"""
import json

from trtr_gen import ROOT, FACING_ROTATION, block_item_model, drops_self, item_model, lang, shaped, tag, unlock, write

# block -> has a horizontal facing
BLOCKS = {
    'gas_producer': True, 'shift_converter': True, 'gas_scrubber': True, 'stoneware_scrubber': True, 'lead_scrubber': True, 'gas_compressor': True,
    'ammonia_converter': True, 'ammonia_condenser': False, 'ammonia_burner': True, 'bayer_digester': True,
    'rotary_kiln': True, 'lead_retort': True, 'thermite_pot': True, 'steel_ladle': True, 'tube_furnace': True,
}
ITEMS = ['shift_catalyst', 'raw_iron_catalyst', 'iron_catalyst', 'platinum_gauze', 'soft_iron_liner', 'green_anode',
         'carbon_anode', 'alloy_steel_ingot', 'thermite_regulus', 'ammonium_nitrate', 'coke_standin', 'pitch_standin']

for name, facing in BLOCKS.items():
    write(f'assets/trtr/models/block/{name}.json', {
        'parent': 'minecraft:block/cube_all', 'textures': {'all': f'trtr:block/{name}'}})
    if facing:
        write(f'assets/trtr/blockstates/{name}.json', {'variants': {
            f'facing={side}': {'model': f'trtr:block/{name}', 'y': rotation} for side, rotation in FACING_ROTATION.items()}})
    else:
        write(f'assets/trtr/blockstates/{name}.json', {'variants': {'': {'model': f'trtr:block/{name}'}}})
    block_item_model(name)
    drops_self(name)
    tag('block', 'mineable/pickaxe', [f'trtr:{name}'], 'minecraft')

for name in ITEMS:
    item_model(name)

# Raw materials other modules will supply: accepted by tag, with one clearly named stand-in each.
tag('item', 'materials/coke', ['trtr:coke_standin'])
tag('item', 'materials/pitch', ['trtr:pitch_standin'])
tag('item', 'materials/platinum', [])

# ---- recipes (crafting table; all 3 wide, none shares a shape and ingredients with another)
PLATE, PIPE, GAS, LEAD = 'iron_plate', 'iron_pipe', 'gas_pipe', '#c:ingots/lead'
RECIPES = {
    'gas_producer': (['BPB', 'BRB', 'BGB'], {'B': 'minecraft:bricks', 'P': PLATE, 'R': 'minecraft:iron_bars', 'G': GAS}, PLATE),
    'shift_converter': (['PGP', 'P P', 'PPP'], {'P': PLATE, 'G': GAS}, PLATE),
    'gas_scrubber': (['PGP', 'PKP', 'PPP'], {'P': PLATE, 'G': GAS, 'K': 'minecraft:charcoal'}, PLATE),
    'stoneware_scrubber': (['BGB', 'BKB', 'BBB'], {'B': 'minecraft:bricks', 'G': GAS, 'K': 'minecraft:charcoal'}, GAS),
    'lead_scrubber': (['LGL', 'LKL', 'LLL'], {'L': LEAD, 'G': GAS, 'K': 'minecraft:charcoal'}, GAS),
    'gas_compressor': (['PSP', 'IXI', 'PGP'], {'P': PLATE, 'S': 'iron_shaft', 'I': PIPE, 'X': 'gearbox', 'G': GAS}, 'gearbox'),
    'ammonia_converter': (['III', 'IGI', 'III'], {'I': 'minecraft:iron_block', 'G': GAS}, GAS),
    'ammonia_condenser': (['PCP', 'CGC', 'PCP'], {'P': PLATE, 'C': 'minecraft:copper_ingot', 'G': GAS}, GAS),
    'ammonia_burner': (['PGP', 'B B', 'PBP'], {'P': PLATE, 'G': GAS, 'B': 'minecraft:bricks'}, GAS),
    'bayer_digester': (['PPP', 'P P', 'PIP'], {'P': PLATE, 'I': PIPE}, PLATE),
    'rotary_kiln': (['BBB', 'PSP', 'BBB'], {'B': 'minecraft:bricks', 'P': PLATE, 'S': 'iron_shaft'}, 'iron_shaft'),
    'lead_retort': (['LLL', 'L L', ' LG'], {'L': LEAD, 'G': GAS}, GAS),
    'thermite_pot': (['B B', 'B B', ' B '], {'B': 'minecraft:brick'}, 'minecraft:brick'),
    'steel_ladle': (['P P', 'PBP', 'PPP'], {'P': PLATE, 'B': 'minecraft:bricks'}, PLATE),
    'tube_furnace': (['BBB', 'GIG', 'BBB'], {'B': 'minecraft:bricks', 'G': GAS, 'I': PIPE}, PIPE),
    'soft_iron_liner': (['P P', 'P P', 'P P'], {'P': PLATE}, PLATE),
    'shift_catalyst': (['MMM', 'MCM', 'MMM'], {'M': 'magnetite_ore', 'C': 'minecraft:clay_ball'}, 'magnetite_ore'),
    'raw_iron_catalyst': (['MMM', 'AMH', 'MMM'], {'M': 'magnetite_ore', 'A': 'bauxite', 'H': 'hearth_ash'}, 'magnetite_ore'),
    'platinum_gauze': (['WWW', 'WWW'], {'W': '#trtr:materials/platinum'}, None),
    'green_anode': (['CCC', 'CPC', 'CCC'], {'C': '#trtr:materials/coke', 'P': '#trtr:materials/pitch'}, 'coke_standin'),
}
for name, (pattern, key, trigger) in RECIPES.items():
    shaped(name, pattern, key)
    if trigger:
        unlock(name, trigger)

# ---- texture requests
TEXTURES = {
    'block/gas_producer': 'Firebrick shaft with an iron band and a small charging door; soot around the door.',
    'block/shift_converter': 'Riveted dark iron drum with a bolted flange and a small sight port.',
    'block/gas_scrubber': 'Tall riveted iron tower plate, a row of rivets and a faint tide line of white soda crust.',
    'block/stoneware_scrubber': 'Grey-brown salt-glazed stoneware tower section with a yellow-brown acid stain.',
    'block/lead_scrubber': 'Dull blue-grey lead sheet over iron hoops, a soldered seam down the middle.',
    'block/gas_compressor': 'Cast-iron cylinder block with cooling fins and a brass pressure gauge.',
    'block/ammonia_converter': 'Thick forged steel wall, heavy bolt heads around the edge, heat-blued in the middle.',
    'block/ammonia_condenser': 'Copper coil seen through an iron frame, frosted white where the ammonia runs.',
    'block/ammonia_burner': 'Iron casing with a round window glowing orange (the platinum gauze).',
    'block/bayer_digester': 'Riveted steel pressure vessel plate with a caustic-stained red-brown streak (red mud).',
    'block/rotary_kiln': 'Rusty steel kiln shell with a girth gear band; brick lining visible at the rim.',
    'block/lead_retort': 'Grey lead pot with a domed lid and a swan-neck outlet, slightly sagging.',
    'block/thermite_pot': 'Pale fireclay crucible with a scorched rim and a plugged tap hole.',
    'block/steel_ladle': 'Dark iron ladle shell with brick lining at the rim and a pouring lip.',
    'block/tube_furnace': 'Firebrick block with a white porcelain tube running through it end to end.',
    'item/shift_catalyst': 'A handful of black magnetite pellets.',
    'item/raw_iron_catalyst': 'Grey-black lumps of mixed magnetite, with pale specks of alumina and potash.',
    'item/iron_catalyst': 'Fused, glassy black granules with a metallic glint.',
    'item/platinum_gauze': 'A round fine-woven wire gauze, bright silver-white.',
    'item/soft_iron_liner': 'A thin-walled grey iron sleeve seen at an angle.',
    'item/green_anode': 'A matte black pressed block, slightly tarry and crumbly at the edges.',
    'item/carbon_anode': 'A hard grey-black block with a stub hole on top.',
    'item/alloy_steel_ingot': 'A bright steel ingot, cooler and bluer than plain iron.',
    'item/thermite_regulus': 'A rounded button of bright metal with a crust of white slag on one side.',
    'item/ammonium_nitrate': 'A small sack of white prills.',
    'item/coke_standin': 'A grey porous lump of coke (placeholder until the ironworks module supplies coke).',
    'item/pitch_standin': 'A glossy black lump of coal-tar pitch (placeholder until the ironworks module supplies it).',
}
lines = ['# Texture requests: synthesis module', '',
         'Every texture path the models of `scripts/generate_m4d_synthesis_data.py` reference. None of them exist yet.',
         'All are 16x16. Block models are plain cubes with the one texture on every face.', '',
         '| Path | Description |', '|---|---|']
lines += [f'| `assets/trtr/textures/{path}.png` | {text} |' for path, text in TEXTURES.items()]
(ROOT.parents[2] / 'scripts/texture_requests/synthesis.md').write_text('\n'.join(lines) + '\n', encoding='utf-8')

# ---- translations
NAMES = {
    'block.trtr.gas_producer': ('水煤气发生炉', 'Gas Producer'),
    'block.trtr.shift_converter': ('变换炉', 'Shift Converter'),
    'block.trtr.gas_scrubber': ('洗涤塔', 'Gas Scrubber'),
    'block.trtr.stoneware_scrubber': ('炻器洗涤塔', 'Stoneware Scrubber'),
    'block.trtr.lead_scrubber': ('铅衬洗涤塔', 'Lead-Lined Scrubber'),
    'block.trtr.gas_compressor': ('压缩机', 'Gas Compressor'),
    'block.trtr.ammonia_converter': ('合成塔', 'Ammonia Converter'),
    'block.trtr.ammonia_condenser': ('氨冷器', 'Ammonia Condenser'),
    'block.trtr.ammonia_burner': ('氨氧化炉', 'Ammonia Burner'),
    'block.trtr.bayer_digester': ('溶出器', 'Digester'),
    'block.trtr.rotary_kiln': ('回转窑', 'Rotary Kiln'),
    'block.trtr.lead_retort': ('铅甑', 'Lead Retort'),
    'block.trtr.thermite_pot': ('铝热罐', 'Thermite Pot'),
    'block.trtr.steel_ladle': ('钢包', 'Steel Ladle'),
    'block.trtr.tube_furnace': ('管式炉', 'Tube Furnace'),
    'item.trtr.shift_catalyst': ('变换催化剂', 'Shift Catalyst'),
    'item.trtr.raw_iron_catalyst': ('铁触媒生料', 'Raw Iron Catalyst'),
    'item.trtr.iron_catalyst': ('铁触媒', 'Iron Catalyst'),
    'item.trtr.platinum_gauze': ('铂网', 'Platinum Gauze'),
    'item.trtr.soft_iron_liner': ('软铁内衬', 'Soft Iron Liner'),
    'item.trtr.green_anode': ('生阳极块', 'Green Anode'),
    'item.trtr.carbon_anode': ('碳阳极块', 'Carbon Anode'),
    'item.trtr.alloy_steel_ingot': ('合金钢锭', 'Alloy Steel Ingot'),
    'item.trtr.thermite_regulus': ('铝热金属块', 'Thermite Regulus'),
    'item.trtr.ammonium_nitrate': ('硝酸铵', 'Ammonium Nitrate'),
    'item.trtr.coke_standin': ('焦炭（替身）', 'Coke (stand-in)'),
    'item.trtr.pitch_standin': ('煤沥青（替身）', 'Coal-Tar Pitch (stand-in)'),
    'tooltip.trtr.gas_producer': ('装木炭或焦炭，打火点着；风箱鼓风升温并出发生炉煤气，停风后通蒸汽出水煤气，床温 1100 K 以下要再鼓风',
                                  'Charge charcoal or coke and light it. Blow with bellows to heat (producer gas); when the blast stops, steam makes water gas until the bed falls below 1100 K'),
    'tooltip.trtr.shift_converter': ('CO + 水 → CO₂ + 氢；600～750 K，要变换催化剂和水。垫篝火正好，垫炉子太热',
                                     'CO + water → CO₂ + hydrogen at 600–750 K; needs shift catalyst and water. A campfire below is right, a furnace is too hot'),
    'tooltip.trtr.gas_scrubber': ('气体穿过塔底的洗液。碱液洗去 CO₂，清水只能带走一点；怕酸',
                                  'Gas passes through the liquor in the sump. Lye takes out CO₂, plain water only a little. Not for acids'),
    'tooltip.trtr.stoneware_scrubber': ('炻器：用水吸收氮氧化物成硝酸，也耐盐酸；怕氢氟酸',
                                        'Stoneware: absorbs nitrous gases in water as nitric acid, also stands hydrochloric acid; not hydrofluoric'),
    'tooltip.trtr.lead_scrubber': ('铅衬：用水吸收氟化氢，稀硫酸吸氨；可投固体做反应槽（合成冰晶石）',
                                   'Lead lined: absorbs hydrogen fluoride in water and ammonia in dilute sulfuric acid; solids can be thrown in to react (cryolite)'),
    'tooltip.trtr.gas_compressor': ('15 kW 机械负载；把气体打进出口那一面的合成塔，到 200 atm',
                                    'A 15 kW mechanical load; pumps gas into the converter on its outlet side, up to 200 atm'),
    'tooltip.trtr.ammonia_converter': ('铁触媒，650～800 K，≥150 atm；单程 15%。普通钢壳会氢脆爆裂，要装软铁内衬或含铬钢锭。潜行空手放空',
                                       'Iron catalyst, 650–800 K, ≥150 atm; 15% per pass. A plain steel shell bursts from hydrogen attack: fit a soft iron liner or a chrome steel ingot. Sneak with an empty hand to purge'),
    'tooltip.trtr.ammonia_condenser': ('放在合成塔出口那一面：把氨从回路里分出来，从另一侧送走',
                                       'Placed on the converter outlet: takes the ammonia out of the loop and passes it on'),
    'tooltip.trtr.ammonia_burner': ('装铂网，打火点着；氨和空气烧成氮氧化物，送去炻器洗涤塔成硝酸',
                                    'Fit a platinum gauze and light it; ammonia and air burn to nitrous gases, to be absorbed in a stoneware scrubber as nitric acid'),
    'tooltip.trtr.bayer_digester': ('钢制压力容器：浓碱液 + 铝土矿，下面生火到 420 K。红石信号把料浆放进出口那一面的容器',
                                    'Steel pressure vessel: strong lye and bauxite, fire below to 420 K. A redstone signal discharges the slurry into the vessel on its outlet side'),
    'tooltip.trtr.rotary_kiln': ('1 kW 机械负载；投木炭当燃料、氢氧化铝当料，1300 K 烧成氧化铝',
                                 'A 1 kW mechanical load; charcoal for fuel, aluminium hydroxide for charge, calcined to alumina at 1300 K'),
    'tooltip.trtr.lead_retort': ('硫酸 + 萤石，下面生火到 450 K 出氟化氢。酸不能浓过 78%',
                                 'Sulfuric acid and fluorite, fire below to 450 K gives hydrogen fluoride. Acid over 78% eats the lead'),
    'tooltip.trtr.thermite_pot': ('装金属氧化物和铝粉，用含镁的东西引燃；正下方放钢包接钢水',
                                  'Charge a metal oxide and aluminium, ignite with something that contains magnesium; put a ladle right below to catch the metal'),
    'tooltip.trtr.steel_ladle': ('盛钢水；趁液态加铁合金，空手右键浇锭',
                                 'Holds molten steel; add ferroalloys while it is liquid, use an empty hand to cast ingots'),
    'tooltip.trtr.tube_furnace': ('料舟里放三氧化钨或黑钨矿，下面生火到 1100 K，通氢气还原',
                                  'Tungsten trioxide or wolframite in the boat, fire below to 1100 K, reduce in a stream of hydrogen'),
    'tooltip.trtr.soft_iron_liner': ('装进合成塔：内衬软铁、外筒承压，不再氢脆',
                                     'Fitted into the ammonia converter: the shell no longer suffers hydrogen attack'),
    'tooltip.trtr.green_anode': ('入窑 1250 K 焙烧成碳阳极块', 'Bake in a kiln at 1250 K to a carbon anode'),
    'tooltip.trtr.carbon_anode': ('铝电解槽的阳极，含碳 75 mol', 'Anode for the aluminium cell, 75 mol of carbon'),
    'tooltip.trtr.raw_iron_catalyst': ('入窑 1250 K 烧成铁触媒', 'Fire in a kiln at 1250 K to iron catalyst'),
    'tooltip.trtr.coke_standin': ('占位物品：等炼铁模块的焦炭', 'Placeholder until the ironworks module supplies coke'),
    'tooltip.trtr.pitch_standin': ('占位物品：等副产焦炉的煤沥青', 'Placeholder until the by-product coke oven supplies pitch'),
    'tooltip.trtr.thermite_regulus': ('铝热法得到的无碳金属，可加进钢包', 'Carbon-free metal from the thermite process; goes into a ladle'),
    'tooltip.trtr.catalyst_activity': ('活性 %s%%', 'Activity %s%%'),
    'tooltip.trtr.gauze_left': ('铂剩余 %s%%', 'Platinum left %s%%'),
    'tooltip.trtr.alloy_steel': ('C %s%% · Cr %s%% · Ni %s%% · W %s%% · Mn %s%%', 'C %s%% · Cr %s%% · Ni %s%% · W %s%% · Mn %s%%'),
    'tooltip.trtr.alloy_steel_hardness': ('退火硬度 %s', 'Annealed hardness %s'),
    'tooltip.trtr.alloy_steel_stainless': ('不锈', 'Stainless'),
    'tooltip.trtr.alloy_steel_high_speed': ('高速钢：机床切削速度 ×3', 'High-speed steel: lathes cut three times as fast'),
    'message.trtr.gas_producer': ('床温 %s K · 碳 %s mol · 水 %s mB · %s', 'Bed %s K · carbon %s mol · water %s mB · %s'),
    'message.trtr.gas_producer.blow': ('鼓风', 'blowing'),
    'message.trtr.gas_producer.steam': ('制气', 'making gas'),
    'message.trtr.gas_producer.idle': ('床温不够，要鼓风', 'too cool: blow'),
    'message.trtr.gas_producer.cold': ('没点着', 'not lit'),
    'message.trtr.shift_converter': ('%s K · 水 %s mB · 活性 %s%% · %s', '%s K · water %s mB · activity %s%% · %s'),
    'message.trtr.in_window': ('温度合适', 'in the window'),
    'message.trtr.too_cold': ('太冷', 'too cold'),
    'message.trtr.too_hot': ('太热', 'too hot'),
    'message.trtr.scrubber': ('洗液 %s / %s mB · 完好 %s', 'Liquor %s / %s mB · integrity %s'),
    'message.trtr.ammonia_converter': ('%s K · %s atm · 活性 %s%% · %s · 已出氨 %s mol', '%s K · %s atm · activity %s%% · %s · ammonia made %s mol'),
    'message.trtr.shell.carbon_steel': ('碳钢壳', 'carbon steel shell'),
    'message.trtr.shell.lined': ('软铁内衬', 'soft iron liner'),
    'message.trtr.shell.chrome_steel': ('铬钢内筒', 'chrome steel liner'),
    'message.trtr.gas_compressor': ('进气 %s mol · 已送 %s mol', 'Intake %s mol · delivered %s mol'),
    'message.trtr.ammonia_burner': ('%s · 铂网 %s%%', '%s · gauze %s%%'),
    'message.trtr.lit': ('烧着', 'lit'),
    'message.trtr.unlit': ('没点着', 'not lit'),
    'message.trtr.digester': ('料液 %s / %s mB · %s K', 'Liquor %s / %s mB · %s K'),
    'message.trtr.red_mud': ('赤泥 %s mol', 'red mud %s mol'),
    'message.trtr.lead_retort': ('酸 %s mB · %s K · 完好 %s', 'Acid %s mB · %s K · integrity %s'),
    'message.trtr.thermite_pot': ('料 %s mol · %s', 'Charge %s mol · %s'),
    'message.trtr.thermite_ready': ('可以引燃', 'ready to ignite'),
    'message.trtr.thermite_not_ready': ('还缺氧化物或铝', 'needs an oxide and aluminium'),
    'message.trtr.ladle': ('钢水 %s mol · %s K（液相线 %s K）· %s', 'Melt %s mol · %s K (liquidus %s K) · %s'),
    'message.trtr.ladle_molten': ('液态', 'molten'),
    'message.trtr.ladle_frozen': ('已凝', 'frozen'),
    'message.trtr.tube_furnace': ('%s K', '%s K'),
    'message.trtr.rotary_kiln': ('%s K · 燃料 %s MJ · 氢氧化铝 %s mol · 氧化铝 %s mol', '%s K · fuel %s MJ · hydroxide %s mol · alumina %s mol'),
    'message.trtr.hf_burn': ('手上钻心地疼：那是早先沾上的氢氟酸', 'A deep pain in your hands: the hydrofluoric acid from a while ago'),
}
SUBSTANCES = {
    'nitric_oxide': ('一氧化氮', 'Nitric Oxide'), 'nitrogen_dioxide': ('二氧化氮', 'Nitrogen Dioxide'),
    'hydrofluoric_acid': ('氢氟酸', 'Hydrofluoric Acid'), 'gibbsite': ('氢氧化铝', 'Aluminium Hydroxide'),
    'alumina': ('氧化铝', 'Alumina'), 'sodium_aluminate': ('铝酸钠', 'Sodium Aluminate'), 'fluorite': ('萤石', 'Fluorite'),
    'cryolite': ('冰晶石', 'Cryolite'), 'aluminum': ('铝', 'Aluminium'), 'magnesium': ('镁', 'Magnesium'),
    'chromium': ('铬', 'Chromium'), 'manganese': ('锰', 'Manganese'), 'nickel': ('镍', 'Nickel'), 'tungsten': ('钨', 'Tungsten'),
    'vanadium': ('钒', 'Vanadium'), 'silicon': ('硅', 'Silicon'), 'platinum': ('铂', 'Platinum'), 'sulfur': ('硫', 'Sulfur'),
    'chromia': ('氧化铬', 'Chromia'), 'pyrolusite': ('软锰矿', 'Pyrolusite'), 'tungsten_trioxide': ('三氧化钨', 'Tungsten Trioxide'),
    'chromite': ('铬铁矿', 'Chromite'), 'wolframite': ('黑钨矿', 'Wolframite'), 'ammonium_sulfate': ('硫酸铵', 'Ammonium Sulfate'),
    'ammonium_nitrate': ('硝酸铵', 'Ammonium Nitrate'), 'carbon_monoxide': ('一氧化碳', 'Carbon Monoxide'),
    'carbon_dioxide': ('二氧化碳', 'Carbon Dioxide'), 'hydrogen': ('氢气', 'Hydrogen'), 'oxygen': ('氧气', 'Oxygen'),
    'iron': ('铁', 'Iron'), 'carbon': ('碳', 'Carbon'), 'hematite': ('赤铁矿', 'Hematite'), 'silica': ('石英', 'Silica'),
    'kaolinite': ('高岭石', 'Kaolinite'),
}
# Substance names are shared: only add the ones nobody has translated yet.
existing = json.loads((ROOT / 'assets/trtr/lang/en_us.json').read_text(encoding='utf-8'))
NAMES.update({f'substance.trtr.{key}': value for key, value in SUBSTANCES.items()
              if f'substance.trtr.{key}' not in existing or existing[f'substance.trtr.{key}'] == value[1]})
lang(NAMES)
