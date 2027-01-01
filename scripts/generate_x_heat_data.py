"""Heat (docs/057 heat; com.trtr.heat): lagging, steam mains, radiators and what stands on them.

Recipes, models, loot, tags and translations. Textures come from paint_heat_textures.py.
"""
from trtr_gen import block_item_model, drops_self, item_model, lang, shaped, shapeless, tag, unlock, write

# ---- insulating bricks: chopped grass in the fireclay burns out and leaves the brick full of holes
shapeless('raw_insulating_brick', ['fireclay_ball', 'fireclay_ball', 'grass_bundle', 'grass_bundle'], count=4)
unlock('raw_insulating_brick', 'fireclay_ball')
shaped('insulating_bricks', ['BB', 'BB'], {'B': 'insulating_brick'})
unlock('insulating_bricks', 'insulating_brick')
for name in ('raw_insulating_brick', 'insulating_brick'):
    item_model(name)
write('assets/trtr/models/block/insulating_bricks.json', {'parent': 'minecraft:block/cube_all', 'textures': {'all': 'trtr:block/insulating_bricks'}})
write('assets/trtr/blockstates/insulating_bricks.json', {'variants': {'': {'model': 'trtr:block/insulating_bricks'}}})
block_item_model('insulating_bricks')
drops_self('insulating_bricks')
tag('block', 'mineable/pickaxe', ['trtr:insulating_bricks'], 'minecraft')
tag('block', 'heat/lagging', ['trtr:insulating_bricks'])

lang({
    'item.trtr.raw_insulating_brick': ('保温砖坯', 'Unfired Insulating Brick'), 'item.trtr.insulating_brick': ('保温砖', 'Insulating Brick'),
    'block.trtr.insulating_bricks': ('保温砖块', 'Insulating Bricks'),
    'tooltip.trtr.raw_insulating_brick': ('窑里烧到 1300 K，掺的草烧没了，留下一肚子气孔', 'Fire at 1300 K: the grass burns out and leaves it full of holes'),
    'tooltip.trtr.insulating_bricks': ('贴在窑、电炉、缸、罐外面，那一面几乎不散热。窑热得更快，当心烧过头', 'Set against a kiln, an electric furnace or a tank: that side loses next to no heat. The kiln runs hotter, so mind it'),
})
