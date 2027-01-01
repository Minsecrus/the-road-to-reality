"""Item models that show a state: ore by grade, slag by what is in it, tools by wear, forgings by heat (docs/022).

Runs last: it adds overrides to item models the other scripts wrote, and writes those of the ores and the slag itself.
The values of the predicates come from com.trtr.integration.ItemLooks and com.trtr.forge.ForgeLooks; the last override that
holds wins, so heat stands at the end. Textures: paint_state_textures.py.
"""
import json

from state_shapes import FORGINGS, MOLDS, TOOLS
from trtr_gen import ROOT, write

FLAT = 'minecraft:item/generated'
OURS = {'trtr:grade', 'trtr:slag', 'trtr:wear', 'trtr:glow', 'trtr:leaked'}
GRADES = {0: 'poor', 0.5: 'medium', 1: 'rich'}


def path(name):
    return f'assets/trtr/models/item/{name}.json'


def sprite(name, *layers, parent=FLAT):
    """A flat model of one or more layers."""
    write(path(name), {'parent': parent, 'textures': {f'layer{i}': f'trtr:item/{texture}' for i, texture in enumerate(layers)}})
    return f'trtr:item/{name}'


def glowing(name, *layers, lit, parent=FLAT):
    """The same, one layer of which shines by itself: a red-hot bar is red in the dark as well."""
    write(path(name), {'parent': parent, 'loader': 'neoforge:item_layers',
                       'textures': {f'layer{i}': f'trtr:item/{texture}' for i, texture in enumerate(layers)},
                       'neoforge_data': {'layers': {str(lit): {'block_light': 15, 'sky_light': 15}}}})
    return f'trtr:item/{name}'


def read(name):
    """The model as its own generator left it, without what this script added in an earlier run."""
    value = json.loads((ROOT / path(name)).read_text(encoding='utf-8'))
    value['overrides'] = [o for o in value.get('overrides', []) if not OURS & set(o['predicate'])]
    return value


def override(model, **predicate):
    return {'predicate': {f'trtr:{key}': value for key, value in predicate.items()}, 'model': model}


# ---- ore: gangue, mineral and outline are layers of their own, tinted by what the stack holds
def graded(name, layers):
    """layers: grade -> textures. In a recipe viewer, where nothing is known of it, the thing shows its middle grade."""
    write(path(name), {'parent': FLAT, 'textures': {f'layer{i}': f'trtr:item/{texture}' for i, texture in enumerate(layers('medium'))},
                       'overrides': [override(sprite(f'state/{name}_{grade}', *layers(grade)), grade=value) for value, grade in GRADES.items()]})


graded('malachite_chunk', lambda grade: [f'state/malachite_chunk_{grade}'])
for ore in ('crushed_ore', 'ore_concentrate'):
    graded(ore, lambda grade: [f'state/{ore}_{grade}', f'state/{ore}_{grade}_specks', f'state/{ore}_{grade}_outline'])
graded('ore_chunk', lambda grade: ['ore_chunk', 'ore_chunk_mineral' if grade == 'medium' else f'state/ore_chunk_mineral_{grade}'])

# ---- slag: com.trtr.process.SlagLooks.Kind in its order
write(path('slag'), {'parent': FLAT, 'textures': {'layer0': 'trtr:item/state/slag', 'layer1': 'trtr:item/state/slag_outline'},
                     'overrides': [override(sprite(f'state/{kind}', f'state/{kind}', f'state/{kind}_specks', f'state/{kind}_outline'), slag=value)
                                   for value, kind in ((0.25, 'slag_prills'), (0.5, 'charge_unmelted'), (0.75, 'charge_unreduced'))]})

# ---- wear, for every alloy the tool is shown in
TOOL_SPRITES = {name for sprites in TOOLS.values() for name in sprites}


def worn(name, stages):
    model = read(name)
    parent = model['parent']
    looks = [({}, model['textures']['layer0'])]
    for old in model['overrides']:
        looks.append((old['predicate'], json.loads((ROOT / path(old['model'].split('item/', 1)[1])).read_text(encoding='utf-8'))['textures']['layer0']))
    overrides = []
    for (predicate, texture), kept in zip(looks, [None, *model['overrides']]):
        look = texture.split('item/', 1)[1]
        overrides += [kept] if kept else []
        overrides += [{'predicate': {**predicate, 'trtr:wear': value}, 'model': sprite(f'state/{look}_{stage}', f'state/{look}_{stage}', parent=parent)}
                      for value, stage in stages.items()]
    write(path(name), {**model, 'overrides': overrides})


for name in sorted(TOOL_SPRITES):
    if not name.startswith(('arsenical_', 'bronze_', 'white_bronze_', 'steel_')):  # those are looks of the copper and iron ones
        worn(name, {0.5: 'worn', 1: 'chipped'})
for name in MOLDS:
    worn(name, {0.5: 'crazed', 1: 'cracked'})

# ---- heat
for name in FORGINGS:
    model = read(name) if name not in TOOL_SPRITES else json.loads((ROOT / path(name)).read_text(encoding='utf-8'))
    write(path(name), {**model, 'overrides': model['overrides'] + [override(glowing(f'state/{name}_glow', f'state/{name}_glow', lit=0), glow=1)]})
for name in ('wooden_tongs', 'iron_tongs'):  # trtr:holding=1: the cold piece stays underneath, the glow lies on it
    glowing(f'{name}_hot', f'{name}_cold', f'state/{name}_glow', lit=1, parent='minecraft:item/handheld')

# ---- the clay seal of a carburising box that was fired too hot
model = read('carburising_box')
write(path('carburising_box'), {**model, 'overrides': [override(sprite('state/carburising_box_leaked', 'state/carburising_box_leaked'), leaked=1)]})
