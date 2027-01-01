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
    if isinstance(name, dict):  # a custom ingredient, see WATER_PAIL
        return name
    return {'tag': name[1:]} if name.startswith('#') else {'item': ident(name)}


# One bucket of fresh water: a vanilla water bucket or a full wooden one (fluid.WaterPails). The pail stays in the grid.
WATER_PAIL = {'type': 'trtr:water_pail'}
# A bucket of milk, vanilla or wooden (life.MilkPails).
MILK_PAIL = {'type': 'trtr:milk_pail'}
# A whole ingot, bar or plate of steel with at least 13% chromium (fluid.StainlessSteel).
STAINLESS_STEEL = {'type': 'trtr:stainless_steel'}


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


# ---- looks: block states that only change what a block shows. Called by the module generators after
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
            if any(key in when and when[key] not in value.split('|') for key, value in extra.items()):
                continue  # this variant never shows that overlay
            parts.append({'when': {**when, **extra}, 'apply': {'model': f'trtr:block/{model}', **turn}})
    write(f'assets/trtr/blockstates/{name}.json', {'multipart': parts})


def surface_model(name, a, b, texture, tint=None, glow=False, particle=None, faces=('up',), uv=None, cutout=False):
    """A flat sheet (liquid surface, charge, cloth) from a to b, facing up unless told otherwise; tint: tint index
    for the block colour handler; glow: full brightness; cutout: the sheet has holes (they come out black without it)."""
    face = {'texture': '#surface'}
    if tint is not None:
        face['tintindex'] = tint
    if glow:
        face['neoforge_data'] = {'block_light': 15, 'sky_light': 15, 'ambient_occlusion': False}
    boxes = list(zip(a, b)) if isinstance(a[0], (list, tuple)) else [(a, b)]  # several sheets: lists of corners
    elements = []
    for lo, hi in boxes:
        flat = {'up': [lo[0], lo[2], hi[0], hi[2]], 'down': [lo[0], 16 - hi[2], hi[0], 16 - lo[2]]}
        elements.append({'from': list(lo), 'to': list(hi), 'shade': not glow,
                         'faces': {f: {'uv': uv or flat.get(f, [0, 0, 16, 16]), **face} for f in faces}})
    full = texture if ':' in texture else f'trtr:block/{texture}'
    part = particle if particle is None or ':' in particle else f'trtr:block/{particle}'
    write(f'assets/trtr/models/block/{name}.json', {
        **({'render_type': 'minecraft:cutout'} if cutout else {}),
        'ambientocclusion': False, 'textures': {'surface': full, 'particle': part or full}, 'elements': elements})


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


def _swap_textures(node, wanted):
    """Point the listed textures (None: all of the mod's block textures) of a model at their blurred twins."""
    for key, value in list(node.get('textures', {}).items()):
        base = value.split('trtr:block/', 1)[-1]
        if key != 'particle' and value.startswith('trtr:block/') and not base.startswith('look/') and (wanted is None or base in wanted):
            node['textures'][key] = f'trtr:block/look/spin/{base}'
    for child in node.get('children', {}).values():
        _swap_textures(child, wanted)


def running_states(name, textures=None, models=None):
    """Give a block a second look for running=true: every model its variants use is written again as
    <model>_running with the named textures (None: all) swapped for blurred ones, block/look/spin/<texture>, which
    paint_looks_textures.py derives from the still ones. models: the already existing running models, by still model,
    for blocks whose generator builds them itself."""
    used = sorted({apply['model'].split('trtr:block/', 1)[1] for apply in read_states(name)['variants'].values()})
    for model in used if models is None else []:
        value = json.loads((ROOT / f'assets/trtr/models/block/{model}.json').read_text(encoding='utf-8'))
        _swap_textures(value, None if textures is None else set(textures))
        write(f'assets/trtr/models/block/{model}_running.json', value)
    split_states(name, 'running', {'false': '', 'true': (lambda model: 'trtr:block/' + models[model.split('/', 1)[1]]) if models else '_running'})


def turning_states(name, frames=None):
    """running=true for a block whose turning parts are drawn at the true speed of the shaft by power.client.ShaftClient:
    the block model keeps only what stands still. frames: still model -> the model of that; a model not named there turns
    as a whole and leaves nothing behind (<model>_frame, which still knows its particles)."""
    used = sorted({apply['model'].split('trtr:block/', 1)[1] for apply in read_states(name)['variants'].values()})
    frames = frames or {}
    for model in used:
        if model not in frames:
            value = json.loads((ROOT / f'assets/trtr/models/block/{model}.json').read_text(encoding='utf-8'))
            write(f'assets/trtr/models/block/{model}_frame.json', {'textures': {'particle': value['textures']['particle']}})
    split_states(name, 'running', {'false': '', 'true': lambda model: 'trtr:block/' + frames.get(model.split('/', 1)[1], model.split('/', 1)[1] + '_frame')})


def tinted_item_model(name):
    """Item coloured by what it is made of (com.trtr.integration.ProductTints): layer 0 is the grey body the
    item colour handler tints, layer 1 the outline; paint_looks_textures.py makes both, from its own PRODUCTS maps or, for
    an item not listed there, by splitting textures/item/<name>.png."""
    layered_item_model(name, f'tint/{name}', f'tint/{name}_outline')
