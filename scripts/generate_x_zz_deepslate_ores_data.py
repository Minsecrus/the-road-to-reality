"""Ores whose deposits reach into the deepslate have a second look (com.trtr.geology.DeepslateOre). Runs last: it replaces the
block states the other scripts wrote for these ores. Textures: paint_deepslate_ores.py."""
from trtr_gen import write

GRADED = ['chalcopyrite_ore', 'galena_ore', 'sphalerite_ore', 'silver_ore', 'pitchblende_ore', 'magnetite_ore', 'chromite_ore']
PLAIN = ['pyrite_ore', 'molybdenite_ore', 'scheelite_ore', 'pentlandite_ore']


def model(name):
    write(f'assets/trtr/models/block/deepslate_{name}.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': f'trtr:block/deepslate_{name}'}})
    return {'false': {'model': f'trtr:block/{name}'}, 'true': {'model': f'trtr:block/deepslate_{name}'}}


for name in GRADED:
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {
        f'deepslate={deep},grade={grade}': look for grade in ('poor', 'medium', 'rich') for deep, look in model(f'{name}_{grade}').items()}})
for name in PLAIN:
    write(f'assets/trtr/blockstates/{name}.json', {'variants': {f'deepslate={deep}': look for deep, look in model(name).items()}})
