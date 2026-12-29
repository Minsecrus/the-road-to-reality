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
