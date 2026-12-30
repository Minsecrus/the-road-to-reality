"""Late-chemistry gap fillers (com.trtr.latechem): docs/014 M4e, docs/016."""
from pathlib import Path

from trtr_gen import block_item_model, drops_self, lang, shaped, shapeless, split_states, tag, unlock, write

TEXTURES = {}


def machine(name, look_side, look_top, tool='pickaxe', running=None):
    """A plain full-cube device: one texture round the sides, one on top and bottom.
    running: the look of the lit side texture; the block then gets a running=true variant whose sides glow."""
    write(f'assets/trtr/models/block/{name}.json', {'parent': 'minecraft:block/cube_bottom_top', 'textures': {
        'side': f'trtr:block/{name}_side', 'top': f'trtr:block/{name}_top', 'bottom': f'trtr:block/{name}_top'}})
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {'': {'model': f'trtr:block/{name}'}}})
    block_item_model(name)
    tag('block', f'mineable/{tool}', [f'trtr:{name}'], 'minecraft')
    drops_self(name)
    TEXTURES[f'block/{name}_side'] = look_side
    TEXTURES[f'block/{name}_top'] = look_top
    if running:
        write(f'assets/trtr/models/block/{name}_running.json', {'parent': 'minecraft:block/cube_bottom_top', 'textures': {
            'side': f'trtr:block/{name}_side_running', 'top': f'trtr:block/{name}_top', 'bottom': f'trtr:block/{name}_top'}})
        split_states(name, 'running', {'false': '', 'true': '_running'})
        TEXTURES[f'block/{name}_side_running'] = running


# ---- Deacon reactor: a brick-set iron retort; hydrogen chloride and air over cupric chloride
machine('deacon_reactor',
        'Firebrick setting round a dark iron retort; a small charging door in the middle, green copper-salt stains under it.',
        'Firebrick top with a round iron flange in the centre (the gas outlet).',
        running='The same brick setting with the charging door aglow orange and a thin green flame licking its seam.')
shaped('deacon_reactor', ['RRR', 'RGR', 'RIR'], {'R': 'refractory_brick', 'G': 'gas_pipe', 'I': 'minecraft:iron_ingot'})
unlock('deacon_reactor', 'gas_pipe')

# ---- Air liquefier: compression and throttling; oxygen out the front, nitrogen out the back (docs/014 M4e)
for suffix, side in (('', 'air_liquefier_side'), ('_running', 'air_liquefier_side_running')):
    write(f'assets/trtr/models/block/air_liquefier{suffix}.json', {'parent': 'minecraft:block/orientable', 'textures': {
        'front': 'trtr:block/air_liquefier_front', 'side': f'trtr:block/{side}', 'top': 'trtr:block/air_liquefier_top'}})
write('assets/trtr/blockstates/air_liquefier.json', {'variants': {
    f'facing={d},running={r}': ({'model': f'trtr:block/air_liquefier{"_running" if r == "true" else ""}', **({'y': y} if y else {})})
    for d, y in (('north', 0), ('east', 90), ('south', 180), ('west', 270)) for r in ('false', 'true')}})
block_item_model('air_liquefier')
tag('block', 'mineable/pickaxe', ['trtr:air_liquefier'], 'minecraft')
drops_self('air_liquefier')
TEXTURES['block/air_liquefier_front'] = 'Riveted steel face with a round frosted outlet flange, rime creeping from its rim.'
TEXTURES['block/air_liquefier_side'] = 'Riveted steel shell with a vertical finned heat-exchanger coil, frost at the joints.'
TEXTURES['block/air_liquefier_side_running'] = 'The same shell thickly rimed with frost, a plume of cold vapour streaking it.'
TEXTURES['block/air_liquefier_top'] = 'Steel top with a belt-drive pulley recess and four bolts.'
shaped('air_liquefier', ['PGP', 'PBP'], {'P': 'iron_plate', 'G': 'gas_pipe', 'B': 'bearing'})
unlock('air_liquefier', 'bearing')

# Platinum buttons, a tenth of a mole in all, drawn through the draw plate into the contact process's platinum net.
write('data/trtr/recipe/platinum_net_from_buttons.json', {'type': 'trtr:platinum_net_drawing', 'category': 'misc'})

lang({
    'substance.trtr.barium_sulfide': ('硫化钡', 'Barium Sulfide'),
    'substance.trtr.barium_carbonate': ('碳酸钡', 'Barium Carbonate'),
    'substance.trtr.barium_oxide': ('氧化钡', 'Barium Oxide'),
    'substance.trtr.barium_peroxide': ('过氧化钡', 'Barium Peroxide'),
    'substance.trtr.hydrogen_peroxide': ('过氧化氢', 'Hydrogen Peroxide'),
    'substance.trtr.silicon_carbide': ('碳化硅', 'Silicon Carbide'),
    'reaction.trtr.barite_reduction': ('重晶石被炭还原成硫化钡', 'Barite reduced by carbon to barium sulfide'),
    'reaction.trtr.barium_carbonate_metathesis': ('硫化钡液加纯碱沉出碳酸钡', 'Soda drops barium carbonate from the sulfide liquor'),
    'reaction.trtr.witherite_calcination': ('碳酸钡烧成氧化钡', 'Barium carbonate burned to the oxide'),
    'reaction.trtr.brin_process': ('氧化钡吸氧成过氧化钡', 'Barium oxide takes up oxygen to the peroxide'),
    'reaction.trtr.barium_peroxide_acid': ('过氧化钡遇稀硫酸放出过氧化氢', 'Barium peroxide and dilute vitriol give hydrogen peroxide'),
    'reaction.trtr.carborundum': ('砂和焦炭烧成了碳化硅', 'Sand and coke fused to carborundum'),
    'block.trtr.air_liquefier': ('液态空气分馏机', 'Air Liquefier'),
    'tooltip.trtr.air_liquefier': ('接轴（15 kW）：氧从正面、氮从背面沿气管走', 'Drive it by shaft (15 kW): oxygen leaves the front, nitrogen the back, down gas pipes'),
    'message.trtr.air_liquefier': ('已分出氧 %s mol · 氮 %s mol', 'Oxygen made %s mol · nitrogen %s mol'),
})



lang({
    'substance.trtr.chloroplatinic_acid': ('氯铂酸', 'Chloroplatinic Acid'),
    'substance.trtr.ammonium_chloroplatinate': ('氯铂酸铵', 'Ammonium Chloroplatinate'),
    'block.trtr.deacon_reactor': ('迪肯炉', 'Deacon Reactor'),
    'tooltip.trtr.deacon_reactor': ('下面架篝火（650～750 K），装氯化铜；氯化氢从气管进来，出氯气——总有三成氯化氢没反应，过水洗塔收回',
                                    'Set it over a campfire (650-750 K) and charge cupric chloride; hydrogen chloride comes in by gas pipe and '
                                    'chlorine leaves - about a third of the acid gas passes unreacted, wash it out in a water tower'),
    'message.trtr.deacon_reactor.status': ('%s K · 氯化铜 %s mol · HCl %s mol · %s', '%s K · cupric chloride %s mol · HCl %s mol · %s'),
    'message.trtr.deacon_reactor.in_window': ('在温度窗口里', 'in the window'),
    'message.trtr.deacon_reactor.too_cold': ('不到 650 K，催化剂不起作用', 'below 650 K the catalyst does nothing'),
    'message.trtr.deacon_reactor.too_hot': ('超过 750 K，氯化铜在挥发', 'above 750 K the cupric chloride is boiling off'),
    'message.trtr.hydrogen_explosion': ('屋里的氢气炸了', 'The hydrogen in the room has exploded'),
    'message.trtr.gas_nitrogen_dioxide': ('棕色的烟，呛了一下', 'Brown fumes; a moment of choking'),
    'message.trtr.lung_oedema': ('胸口发紧，喘不上气——是几个小时前吸进去的棕烟', 'Tight chest, short of breath - the brown fumes of hours ago'),
})

# ---- texture requests (not painted: scripts/texture_requests/second_pass.md)
request = Path(__file__).resolve().parent / 'texture_requests' / 'second_pass.md'
START, END = '<!-- latechem:start -->', '<!-- latechem:end -->'
rows = '\n'.join(f'| `assets/trtr/textures/{path}.png` | {look} |' for path, look in TEXTURES.items())
section = (f'{START}\n## latechem (scripts/generate_m4e_latechem_data.py)\n\n| Path | Description |\n|---|---|\n{rows}\n{END}\n')
text = request.read_text(encoding='utf-8') if request.exists() else '# Texture requests: second pass\n\n'
if START in text:
    text = text[:text.index(START)] + section + text[text.index(END) + len(END):].lstrip('\n')
else:
    text = text.rstrip('\n') + '\n\n' + section
request.write_text(text, encoding='utf-8')
print('Late chemistry generated.')
