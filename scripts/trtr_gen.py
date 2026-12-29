"""Shared helpers for the per-milestone data generators (generate_*_data.py).

Each generator owns its recipes, models, loot tables, tags and translations, so that
milestones can be regenerated independently. Run scripts/generate_all.py to rebuild everything.
"""
import json
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1] / 'src/main/resources'
FACES = ['north', 'south', 'east', 'west', 'up', 'down']


def write(path, value):
    target = ROOT / path
    target.parent.mkdir(parents=True, exist_ok=True)
    target.write_text(json.dumps(value, ensure_ascii=False, indent=2) + '\n', encoding='utf-8')


def ident(name):
    return name if ':' in name else 'trtr:' + name


def item(name):
    return {'tag': name[1:]} if name.startswith('#') else {'item': ident(name)}


def shaped(name, pattern, key, output=None, count=1, kind='minecraft:crafting_shaped'):
    write(f'data/trtr/recipe/{name}.json', {
        'type': kind, 'category': 'misc', 'pattern': pattern,
        'key': {symbol: item(value) for symbol, value in key.items()},
        'result': {'id': ident(output or name), 'count': count}})


def shapeless(name, ingredients, output=None, count=1):
    write(f'data/trtr/recipe/{name}.json', {
        'type': 'minecraft:crafting_shapeless', 'category': 'misc',
        'ingredients': [item(value) for value in ingredients],
        'result': {'id': ident(output or name), 'count': count}})


def unlock(recipe, ingredient):
    """Recipe-book unlock when the player first holds the given ingredient."""
    write(f'data/trtr/advancement/recipes/{recipe}.json', {
        'parent': 'minecraft:recipes/root',
        'criteria': {'has_material': {'trigger': 'minecraft:inventory_changed', 'conditions': {
            'items': [{'items': ident(ingredient)}]}}},
        'requirements': [['has_material']], 'rewards': {'recipes': ['trtr:' + recipe]}})


def item_model(name, texture=None, parent='minecraft:item/generated'):
    write(f'assets/trtr/models/item/{name}.json',
          {'parent': parent, 'textures': {'layer0': texture or f'trtr:item/{name}'}})


def layered_item_model(name, *textures):
    """Flat item of several layers; the item colour handler tints layer 0."""
    write(f'assets/trtr/models/item/{name}.json', {'parent': 'minecraft:item/generated', 'textures': {
        f'layer{index}': f'trtr:item/{texture}' for index, texture in enumerate(textures)}})


# Forms of the goods told apart only by their composition, in the order of com.trtr.process.ProductForm.
PRODUCT_FORMS = ['button', 'ingot', 'lump', 'powder', 'crystals', 'jar', 'flask']


def product_item_model(name, usual):
    """Item whose composition decides its shape: the client sets trtr:form, each value picks a model item/form/<form>."""
    write(f'assets/trtr/models/item/{name}.json', {
        'parent': f'trtr:item/form/{usual}',
        'overrides': [{'predicate': {'trtr:form': index}, 'model': f'trtr:item/form/{form}'}
                      for index, form in enumerate(PRODUCT_FORMS)]})


def block_item_model(name, model=None):
    write(f'assets/trtr/models/item/{name}.json', {'parent': f'trtr:block/{model or name}'})


def box(start, end, texture, cull=None):
    faces = {face: {'texture': texture} for face in FACES}
    if cull:
        for face in cull:
            faces[face]['cullface'] = face
    return {'from': start, 'to': end, 'faces': faces}


def pool(name, conditions=None, count=1):
    entry = {'type': 'minecraft:item', 'name': ident(name)}
    if count != 1:
        entry['functions'] = [{'function': 'minecraft:set_count', 'count': count}]
    result = {'rolls': 1, 'entries': [entry]}
    if conditions:
        result['conditions'] = conditions
    return result


def state_is(block, **properties):
    return {'condition': 'minecraft:block_state_property', 'block': ident(block),
            'properties': {key: str(value).lower() if isinstance(value, bool) else str(value)
                           for key, value in properties.items()}}


def block_loot(name, pools):
    write(f'data/trtr/loot_table/blocks/{name}.json', {'type': 'minecraft:block', 'pools': pools})


def drops_self(name):
    block_loot(name, [pool(name, [{'condition': 'minecraft:survives_explosion'}])])


def tag(registry, name, values, namespace='trtr'):
    """Append to a tag. Tags are merged across generators, so read what is already there."""
    path = ROOT / f'data/{namespace}/tags/{registry}/{name}.json'
    existing = json.loads(path.read_text(encoding='utf-8'))['values'] if path.exists() else []
    merged = existing + [value for value in values if value not in existing]
    write(f'data/{namespace}/tags/{registry}/{name}.json', {'replace': False, 'values': merged})


def lang(translations):
    """translations: key -> (zh_cn, en_us)."""
    for index, locale in enumerate(['zh_cn', 'en_us']):
        path = f'assets/trtr/lang/{locale}.json'
        target = ROOT / path
        content = json.loads(target.read_text(encoding='utf-8')) if target.exists() else {}
        content.update({key: values[index] for key, values in translations.items()})
        write(path, content)


FACING_ROTATION = {'north': 0, 'east': 90, 'south': 180, 'west': 270}


# ---- looks (docs/033): block states that only change what a block shows. Called by the module generators after
# their kit has written the ordinary block state.

def _when(key):
    return dict(part.split('=') for part in key.split(',') if part)


def _key(props):
    return ','.join(f'{name}={props[name]}' for name in sorted(props))


def read_states(name):
    path = ROOT / f'assets/trtr/blockstates/{name}.json'
    return json.loads(path.read_text(encoding='utf-8'))


def split_states(name, prop, models):
    """Multiply the variants of a block by one more property. models: value -> suffix added to the model name, or a
    function of the model name; a model that does not exist falls back to the unsuffixed one."""
    table = {}
    for key, apply in read_states(name)['variants'].items():
        for value, change in models.items():
            model = change(apply['model']) if callable(change) else apply['model'] + change
            if not (ROOT / 'assets/trtr/models' / (model.split(':')[1] + '.json')).exists():
                model = apply['model']
            table[_key({**_when(key), prop: value})] = {**apply, 'model': model}
    write(f'assets/trtr/blockstates/{name}.json', {'variants': table})


def overlay_states(name, overlays, base=True):
    """Turn the variants of a block into a multipart and add parts shown on top: overlays is a list of
    (when, model name); each is turned the way the variant it lies on is. base=False drops the original parts whose
    model an overlay replaces (overlays then carry the whole look)."""
    parts = []
    for key, apply in read_states(name)['variants'].items():
        when = _when(key)
        turn = {k: v for k, v in apply.items() if k != 'model'}
        if base:
            parts.append({**({'when': when} if when else {}), 'apply': apply})
        for extra, model in overlays:
            parts.append({'when': {**when, **extra}, 'apply': {'model': f'trtr:block/{model}', **turn}})
    write(f'assets/trtr/blockstates/{name}.json', {'multipart': parts})


def surface_model(name, a, b, texture, tint=None, glow=False, particle=None, faces=('up',), uv=None):
    """A flat sheet (liquid surface, charge, cloth) from a to b, facing up unless told otherwise; tint: tint index
    for the block colour handler; glow: full brightness."""
    face = {'texture': '#surface'}
    if tint is not None:
        face['tintindex'] = tint
    if glow:
        face['neoforge_data'] = {'block_light': 15, 'sky_light': 15, 'ambient_occlusion': False}
    flat = {'up': [a[0], a[2], b[0], b[2]], 'down': [a[0], 16 - b[2], b[0], 16 - a[2]]}
    element = {'from': list(a), 'to': list(b), 'shade': not glow,
               'faces': {f: {'uv': uv or flat.get(f, [0, 0, 16, 16]), **face} for f in faces}}
    full = texture if ':' in texture else f'trtr:block/{texture}'
    write(f'assets/trtr/models/block/{name}.json', {
        'ambientocclusion': False, 'textures': {'surface': full, 'particle': particle or full}, 'elements': [element]})


def liquid_levels(name, half, full, texture='look/liquid', tint=0):
    """Two liquid-surface models <name>_liquid_1 / _2 (boxes as (x0, z0, x1, z1, y)) and the fill=1 / fill=2
    overlays of a block; either may be None."""
    overlays = []
    for level, box in ((1, half), (2, full)):
        if box:
            x0, z0, x1, z1, y = box
            surface_model(f'{name}_liquid_{level}', [x0, y, z0], [x1, y, z1], texture, tint=tint)
            overlays.append(({'fill': str(level)}, f'{name}_liquid_{level}'))
    return overlays
