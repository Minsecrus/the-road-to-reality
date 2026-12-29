"""Optional integrations (docs/029): protective-equipment item tags, Curios slot data, map-marker translations.

Nothing here needs the other mods to be installed: tags in the `curios` namespace and files under
data/trtr/curios/ are simply ignored without Curios.
"""
from trtr_gen import lang, tag, write

# ---- protective equipment (docs/020 section 4). The items come from the life module, which appends its
# items to these tags from its own generator; this module only defines the tags and where they are worn.
PROTECTIVE = {
    # tag            Curios slot
    'goggles': 'head',
    'mask': 'face',
    'gloves': 'hands',
    'apron': 'body',
}
for name in PROTECTIVE:
    tag('item', f'protective/{name}', [])

# ---- Curios: slot types and what may go in them (all data-driven).
# head / hands / body are Curios presets; face is ours.
write('data/trtr/curios/slots/face.json', {'order': 45, 'size': 1, 'validators': ['curios:tag']})
write('data/trtr/curios/entities/protective.json', {
    'entities': ['minecraft:player'],
    'slots': sorted(set(PROTECTIVE.values())),
})
for name, slot in PROTECTIVE.items():
    tag('item', slot, [f'#trtr:protective/{name}'], namespace='curios')

lang({
    'curios.identifier.face': ('面部', 'Face'),
    'curios.modifiers.face': ('戴在面部时：', 'When worn on face:'),
    'map.trtr.site.ore_site': ('矿点', 'Ore site'),
    'map.trtr.site.settlement': ('聚落', 'Settlement'),
    'map.trtr.site.furnace': ('炉窑', 'Furnace'),
    'map.trtr.site.site': ('地点', 'Site'),
})
