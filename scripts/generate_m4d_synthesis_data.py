"""Synthesis module (docs/014 M4d): synthesis gas, ammonia, nitric acid, Bayer alumina, hydrofluoric acid
and cryolite, thermite, alloy steel.

Recipes, models, loot, tags and translations of the `synthesis` module (com.trtr.synthesis).
The block models (geometry, faces, states) are in synthesis_models.py, their textures in paint_synthesis_machine_textures.py.
"""
import json

import synthesis_models
from trtr_gen import ROOT, drops_self, item_model, lang, layered_item_model, shaped, tag, unlock, write

BLOCKS = ['gas_producer', 'shift_converter', 'gas_scrubber', 'stoneware_scrubber', 'lead_scrubber', 'gas_compressor',
          'ammonia_converter', 'ammonia_condenser', 'ammonia_burner', 'bayer_digester', 'rotary_kiln', 'lead_retort', 'thermite_pot',
          'steel_ladle', 'tube_furnace']
ITEMS = ['shift_catalyst', 'raw_iron_catalyst', 'iron_catalyst', 'platinum_gauze', 'soft_iron_liner', 'green_anode',
         'carbon_anode', 'ammonium_nitrate']

synthesis_models.emit(BLOCKS)
for name in BLOCKS:
    drops_self(name)
    tag('block', 'mineable/pickaxe', [f'trtr:{name}'], 'minecraft')

for name in ITEMS:
    item_model(name)
# The metal is tinted by what it is made of; outline and slag crust are not (ProductClient).
layered_item_model('alloy_steel_ingot', 'alloy_steel_ingot', 'alloy_steel_ingot_outline')
layered_item_model('thermite_regulus', 'thermite_regulus', 'thermite_regulus_crust')

# Raw materials other modules supply, accepted by tag: coke (ironworks `coke`) and pitch (ironworks `coal_tar_pitch`).
# Those generators fill trtr:materials/coke and trtr:materials/pitch.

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
    'raw_iron_catalyst': (['MMM', 'AMH', 'MMM'], {'M': 'magnetite_ore', 'A': 'bauxite', 'H': 'wood_ash'}, 'magnetite_ore'),
    'green_anode': (['CCC', 'CPC', 'CCC'], {'C': '#trtr:materials/coke', 'P': '#trtr:materials/pitch'}, 'coke'),
}
for name, (pattern, key, trigger) in RECIPES.items():
    shaped(name, pattern, key)
    if trigger:
        unlock(name, trigger)

# Platinum gauze is woven by amount from the platinum buttons the resistance furnace parts out of anode slime.
write('data/trtr/recipe/platinum_gauze.json', {'type': 'trtr:platinum_gauze_weaving', 'category': 'misc'})

# ---- texture requests
TEXTURES = {
    'item/shift_catalyst': 'A handful of black magnetite pellets.',
    'item/raw_iron_catalyst': 'Grey-black lumps of mixed magnetite, with pale specks of alumina and potash.',
    'item/iron_catalyst': 'Fused, glassy black granules with a metallic glint.',
    'item/platinum_gauze': 'A round fine-woven wire gauze, bright silver-white.',
    'item/soft_iron_liner': 'A thin-walled grey iron sleeve seen at an angle.',
    'item/green_anode': 'A matte black pressed block, slightly tarry and crumbly at the edges.',
    'item/carbon_anode': 'A hard grey-black block with a stub hole on top.',
    'item/alloy_steel_ingot': 'A square steel billet, grey: tinted by its alloying metals (outline on a second layer).',
    'item/thermite_regulus': 'A rounded button of metal, grey: tinted by its main metal; the slag crust is a second layer.',
    'item/ammonium_nitrate': 'A small sack of white prills.',
}
lines = ['# Texture requests: synthesis module', '',
         'Item textures of the models of `scripts/generate_m4d_synthesis_data.py`, all 16x16, painted by',
         '`scripts/paint_electric_group_textures.py`. The blocks are box models with a texture per face and part:',
         'geometry in `scripts/synthesis_models.py`, textures in `scripts/paint_synthesis_machine_textures.py`.', '',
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
    'item.trtr.platinum_gauze': ('氨氧化铂网', 'Ammonia-Burner Gauze'),
    'item.trtr.soft_iron_liner': ('软铁内衬', 'Soft Iron Liner'),
    'item.trtr.green_anode': ('生阳极块', 'Green Anode'),
    'item.trtr.carbon_anode': ('碳阳极块', 'Carbon Anode'),
    'item.trtr.alloy_steel_ingot': ('合金钢锭', 'Alloy Steel Ingot'),
    'item.trtr.thermite_regulus': ('铝热金属块', 'Thermite Regulus'),
    'item.trtr.ammonium_nitrate': ('硝酸铵', 'Ammonium Nitrate'),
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
    'tooltip.trtr.ammonia_converter': ('铁触媒，650～800 K，≥150 atm；单程 15%。普通钢壳会氢脆爆裂，要装软铁内衬或铬钼钢锭。潜行空手放空',
                                       'Iron catalyst, 650–800 K, ≥150 atm; 15% per pass. A plain steel shell bursts from hydrogen attack: fit a soft iron liner or a chrome steel ingot. Sneak with an empty hand to purge'),
    'tooltip.trtr.ammonia_condenser': ('放在合成塔出口那一面，把氨从回路里凝出来；接 2 kW 的轴才冷得下来，只靠空气每秒凝不了多少',
                                       'On the converter outlet: condenses the ammonia out of the loop. It wants 2 kW on a shaft; cooled by air alone it is slow'),
    'tooltip.trtr.ammonia_burner': ('装铂网，打火点着；氨和空气烧成氮氧化物，送去炻器洗涤塔成硝酸',
                                    'Fit a platinum gauze and light it; ammonia and air burn to nitrous gases, to be absorbed in a stoneware scrubber as nitric acid'),
    'tooltip.trtr.bayer_digester': ('钢制压力容器：浓碱液 + 铝土矿，下面生火到 420 K。红石信号把料浆放进出口那一面的容器',
                                    'Steel pressure vessel: strong lye and bauxite, fire below to 420 K. A redstone signal discharges the slurry into the vessel on its outlet side'),
    'tooltip.trtr.rotary_kiln': ('1 kW 机械负载；投木炭当燃料、氢氧化铝当料，1300 K 烧成氧化铝',
                                 'A 1 kW mechanical load; charcoal for fuel, aluminium hydroxide for charge, calcined to alumina at 1300 K'),
    'tooltip.trtr.lead_retort': ('硫酸 + 萤石，下面生火到 450 K 出氟化氢。酸不能浓过 78%',
                                 'Sulfuric acid and fluorite, fire below to 450 K gives hydrogen fluoride. Acid over 78% eats the lead'),
    'tooltip.trtr.thermite_pot': ('装铝粉和赤铁矿、三氧化二铬、软锰矿或五氧化二钒，用含镁的东西引燃；正下方放钢包接钢水，放铁轨就焊成长轨',
                                  'Charge aluminium with hematite, chromia, pyrolusite or vanadium pentoxide, ignite with something that contains magnesium; put a ladle right below to catch the metal, or rails to weld them into one'),
    'tooltip.trtr.steel_ladle': ('盛钢水；趁液态加铁合金，空手右键浇锭',
                                 'Holds molten steel; add ferroalloys while it is liquid, use an empty hand to cast ingots'),
    'tooltip.trtr.tube_furnace': ('料舟里放三氧化钨或黑钨矿，下面生火到 1100 K，通氢气还原',
                                  'Tungsten trioxide or wolframite in the boat, fire below to 1100 K, reduce in a stream of hydrogen'),
    'tooltip.trtr.soft_iron_liner': ('装进合成塔：内衬软铁、外筒承压，不再氢脆',
                                     'Fitted into the ammonia converter: the shell no longer suffers hydrogen attack'),
    'tooltip.trtr.green_anode': ('入窑 1250 K 焙烧成碳阳极块', 'Bake in a kiln at 1250 K to a carbon anode'),
    'tooltip.trtr.carbon_anode': ('铝电解槽的阳极，含碳 75 mol', 'Anode for the aluminium cell, 75 mol of carbon'),
    'tooltip.trtr.raw_iron_catalyst': ('入窑 1250 K 烧成铁触媒', 'Fire in a kiln at 1250 K to iron catalyst'),
    'tooltip.trtr.thermite_regulus': ('铝热法得到的无碳金属，可加进钢包', 'Carbon-free metal from the thermite process; goes into a ladle'),
    'tooltip.trtr.catalyst_activity': ('活性 %s%%', 'Activity %s%%'),
    'tooltip.trtr.gauze_left': ('铂剩余 %s%%', 'Platinum left %s%%'),
    'tooltip.trtr.alloy_steel': ('C %s%% · Cr %s%% · Ni %s%% · W %s%% · Mn %s%% · V %s%%', 'C %s%% · Cr %s%% · Ni %s%% · W %s%% · Mn %s%% · V %s%%'),
    'tooltip.trtr.alloy_steel_hardness': ('退火硬度 %s', 'Annealed hardness %s'),
    'tooltip.trtr.alloy_steel_stainless': ('不锈', 'Stainless'),
    'tooltip.trtr.alloy_steel_high_speed': ('高速钢：机床切削速度 ×3', 'High-speed steel: lathes cut three times as fast'),
    'message.trtr.gas_producer': ('床温 %s K · 碳 %s mol · 水 %s mB · %s', 'Bed %s K · carbon %s mol · water %s mB · %s'),
    'message.trtr.gas_producer.blow': ('鼓风', 'blowing'),
    'message.trtr.gas_producer.steam': ('制气', 'making gas'),
    'message.trtr.gas_producer.idle': ('床温不够，要鼓风', 'too cool: blow'),
    'message.trtr.gas_producer.cold': ('没点着', 'not lit'),
    'message.trtr.catalyst_sintering': ('太热，触媒正在烧结，活性回不来', 'too hot: the catalyst is sintering, its activity is lost for good'),
    'message.trtr.shift_converter': ('%s K · 水 %s mB · 活性 %s%% · %s', '%s K · water %s mB · activity %s%% · %s'),
    'message.trtr.in_window': ('温度合适', 'in the window'),
    'message.trtr.too_cold': ('太冷', 'too cold'),
    'message.trtr.too_hot': ('太热', 'too hot'),
    'message.trtr.scrubber': ('洗液 %s / %s mB · 完好 %s', 'Liquor %s / %s mB · integrity %s'),
    'message.trtr.ammonia_converter': ('%s K · %s atm · 活性 %s%% · %s · 已出氨 %s mol', '%s K · %s atm · activity %s%% · %s · ammonia made %s mol'),
    'message.trtr.ammonia_condenser': ('冷源：%s · 每秒凝下氨 %s mol（冷冻机要 %s W）', 'cooled by %s · %s mol of ammonia a second (the refrigerator wants %s W)'),
    'message.trtr.cold.power': ('冷冻机', 'refrigeration'), 'message.trtr.cold.water': ('旁边的水', 'the water beside it'), 'message.trtr.cold.air': ('空气', 'air alone'),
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
    'message.trtr.rails_welded': ('铁水灌进轨缝，焊好 %s 格长轨', 'The iron ran into the joints: %s blocks of long rail welded'),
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
NAMES.update({f'substance.trtr.{key}': value for key, value in SUBSTANCES.items() if f'substance.trtr.{key}' not in existing})
lang(NAMES)
# ---- coloured by composition (docs/033): one grey sprite tinted by what the stack holds, instead of one fixed picture.
from trtr_gen import tinted_item_model  # noqa: E402

for name in ['platinum_gauze']:
    tinted_item_model(name)

# One usage line each (shown by integration.UsageTooltips): process.AmmoniaLoop.SULFUR_POISON (0.1 activity per mol of
# SO2), SynGas.SHIFT_SULFUR_POISON, AmmoniaBurnerBlockEntity (the gauze burns away), SynthesisModule stock source.
lang({
 'tooltip.trtr.iron_catalyst': ('装进合成塔；煤气里的二氧化硫一 mol 毒掉一成活性，先洗净', 'Goes in the ammonia converter; each mol of sulfur dioxide in the gas kills a tenth of its activity, so scrub the gas first'),
 'tooltip.trtr.shift_catalyst': ('装进变换炉，600～750 K 起作用；二氧化硫慢慢毒坏它', 'Goes in the shift converter, works at 600-750 K; sulfur dioxide slowly poisons it'),
 'tooltip.trtr.platinum_gauze': ('装进氨氧化炉，铂会一点点烧掉，烧光就要换', 'Goes in the ammonia burner; the platinum wears away and the gauze must be replaced'),
 'tooltip.trtr.alloy_steel_ingot': ('进锻炉成条料，打成的工具按合金算硬度和韧性', 'Goes into the forge as bar stock; tools made from it take their hardness from the alloy'),
})
