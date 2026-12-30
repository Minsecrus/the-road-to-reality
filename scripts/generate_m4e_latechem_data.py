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

# Platinum buttons, a tenth of a mole in all, drawn through the draw plate into the contact process's platinum net.
write('data/trtr/recipe/platinum_net_from_buttons.json', {'type': 'trtr:platinum_net_drawing', 'category': 'misc'})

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
