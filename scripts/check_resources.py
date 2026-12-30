"""Static resource validation (docs/032). No client is started.

What is checked, for every block and item the game actually registers:

  blockstate   a blockstate file exists, its variant keys name real properties and values, every state of the
               block is covered, and every variant / multipart model exists
  model        the parent chain resolves (vanilla parents are looked up in the Minecraft resources jar), every
               texture reference resolves to a PNG or to a #variable defined along the chain
  item_model   every item has models/item/<id>.json; override models exist
               A missing PNG that scripts/texture_requests/*.md asks an artist for is reported as
               "texture_pending" and does not fail: modules deliberately ship without art (docs/briefs rule 7).
  texture      every PNG is 16x16 (or an animation strip with an .mcmeta) unless it is a declared exception
  lang         every block/item/entity name and every translation key used from Java or from data files
               exists in both zh_cn.json and en_us.json; both files have the same key set
  loot         loot tables reference existing items / tags; every block that expects a loot table has one
  recipe       recipes reference existing items / tags / serializers and were actually loaded by the server
  advancement  advancements reference existing parents, items and recipes and were actually loaded
  tag          tag files reference existing entries
  data         the mod's own data folders (deposits, economy, world generation ...) reference existing ids

The registered ids come from the registry dump that the game test `ResourceDumpGameTests` writes to
run/m0-gametest/trtr-registry-dump.json (run `./gradlew.bat runGameTestServer` first). Without the dump the
script falls back to the ids it can infer from the blockstate, item-model and lang files, which cannot find a
block that has no files at all.

Documented exceptions live in scripts/check_resources_exceptions.json: {"<category>": {"<subject>": "<why>"}}.
A subject may end in * to match a prefix. Excepted findings are printed separately and do not fail the run.

Exit status: 0 when nothing but documented exceptions and notes remain, 1 otherwise.
"""
import argparse
import itertools
import json
import re
import struct
import sys
import zipfile
from collections import defaultdict
from pathlib import Path

REPO = Path(__file__).resolve().parents[1]
RES = REPO / 'src/main/resources'
ASSETS = RES / 'assets'
DATA = RES / 'data'
JAVA = REPO / 'src/main/java'
DUMP = REPO / 'run/m0-gametest/trtr-registry-dump.json'
EXCEPTIONS = Path(__file__).with_name('check_resources_exceptions.json')
ARTIFACTS = REPO / 'build/moddev/artifacts'
MOD = 'trtr'
BUILTIN_PARENTS = {'minecraft:builtin/generated', 'minecraft:builtin/entity', 'minecraft:builtin/missing'}
# Folders whose textures are not block/item sprites and therefore not 16x16.
SIZE_FREE_FOLDERS = ('textures/entity/', 'textures/gui/', 'textures/models/', 'textures/painting/', 'textures/font/')

problems = defaultdict(list)   # category -> [(subject, message)]
notes = defaultdict(list)      # informational, never fails
pending = []                   # textures a module asked for in scripts/texture_requests and nobody painted yet


def problem(category, subject, message):
    problems[category].append((subject, message))


def note(category, subject, message=''):
    notes[category].append((subject, message))


def ident(name, default='minecraft'):
    return name if ':' in name else f'{default}:{name}'


def read_json(path):
    try:
        return json.loads(Path(path).read_text(encoding='utf-8'))
    except (OSError, ValueError) as error:
        problem('json', rel(path), f'cannot be parsed: {error}')
        return None


def rel(path):
    try:
        return Path(path).resolve().relative_to(REPO).as_posix()
    except ValueError:
        return str(path)


# ---------------------------------------------------------------- vanilla resources

class Vanilla:
    """Models, textures and lang keys shipped by Minecraft and NeoForge (read from the moddev artifacts)."""

    def __init__(self):
        self.zips = []
        self.names = set()
        for jar in sorted(ARTIFACTS.glob('*.jar')) if ARTIFACTS.exists() else []:
            if jar.name.endswith('-sources.jar') or jar.name.startswith('trtr-'):
                continue
            try:
                archive = zipfile.ZipFile(jar)
            except zipfile.BadZipFile:
                continue
            self.zips.append(archive)
            self.names.update(name for name in archive.namelist() if name.startswith('assets/'))
        self.available = any(name.startswith('assets/minecraft/models/') for name in self.names)

    def has(self, path):
        return path in self.names

    def read(self, path):
        for archive in self.zips:
            try:
                return json.loads(archive.read(path).decode('utf-8'))
            except KeyError:
                continue
        return None


# ---------------------------------------------------------------- registry

def load_registry(path):
    if path.exists():
        dump = json.loads(path.read_text(encoding='utf-8'))
        dump['source'] = rel(path)
        return dump
    blocks = {f'{MOD}:{file.stem}': {'properties': None, 'description_id': f'block.{MOD}.{file.stem}',
                                     'loot_table': None, 'module': '?'}
              for file in (ASSETS / MOD / 'blockstates').glob('*.json')}
    items = {f'{MOD}:{file.stem}': {'description_id': None, 'module': '?', 'block_item': f'{MOD}:{file.stem}' in blocks}
             for file in (ASSETS / MOD / 'models/item').glob('*.json')}
    lang = read_json(ASSETS / MOD / 'lang/en_us.json') or {}
    for key in lang:
        parts = key.split('.')
        if len(parts) == 3 and parts[1] == MOD and parts[0] == 'item':
            items.setdefault(f'{MOD}:{parts[2]}', {'description_id': key, 'module': '?', 'block_item': False})
        if len(parts) == 3 and parts[1] == MOD and parts[0] == 'block':
            blocks.setdefault(f'{MOD}:{parts[2]}', {'properties': None, 'description_id': key, 'loot_table': None,
                                                    'module': '?'})
    return {'source': 'inferred from blockstates, item models and lang (no registry dump found)',
            'blocks': blocks, 'items': items, 'entities': {}, 'inferred': True}


# ---------------------------------------------------------------- models

class Models:
    def __init__(self, vanilla):
        self.vanilla = vanilla
        self.cache = {}
        self.used_models = set()
        self.used_textures = set()
        self.missing_textures = defaultdict(set)   # texture -> models that use it

    def path(self, model):
        namespace, name = ident(model).split(':', 1)
        return f'assets/{namespace}/models/{name}.json'

    def load(self, model):
        model = ident(model)
        if model in self.cache:
            return self.cache[model]
        path = self.path(model)
        local = RES / path
        if local.exists():
            value = read_json(local)
        elif self.vanilla.has(path):
            value = self.vanilla.read(path)
        elif model in BUILTIN_PARENTS:
            value = {'builtin': True}
        elif not self.vanilla.available and not model.startswith(MOD + ':'):
            value = {'assumed': True}
        else:
            value = None
        self.cache[model] = value
        return value

    def exists(self, model):
        return self.load(model) is not None

    def texture_exists(self, texture):
        namespace, name = ident(texture).split(':', 1)
        path = f'assets/{namespace}/textures/{name}.png'
        if (RES / path).exists() or self.vanilla.has(path):
            return True
        return not self.vanilla.available and namespace != MOD

    def check(self, model, origin):
        """Validates a model that is actually rendered (referenced by a blockstate or an item model)."""
        model = ident(model)
        chain, current, seen = [], model, set()
        while current is not None:
            if current in seen:
                problem('model', model, f'parent loop at {current} (used by {origin})')
                return
            seen.add(current)
            value = self.load(current)
            if value is None:
                what = 'model' if current == model else f'parent {current}'
                problem('model', model, f'missing {what} (used by {origin})')
                return
            self.used_models.add(current)
            chain.append((current, value))
            current = ident(value['parent']) if isinstance(value.get('parent'), str) else None
        if any(value.get('assumed') for _, value in chain):
            return
        textures, elements = {}, None
        for _, value in reversed(chain):
            textures.update(value.get('textures', {}))
        for _, value in chain:
            if 'elements' in value:
                elements = value['elements']
                break
        for _, value in chain:  # neoforge:composite: each child is a model of its own, with textures of its own
            for layer, child in value.get('children', {}).items():
                self.check_faces(f'{model} ({layer})', {**textures, **child.get('textures', {})}, child.get('elements', []), origin)
        root_name, root = chain[-1]
        needed = set()
        if elements is not None:
            for element in elements:
                for face in element.get('faces', {}).values():
                    if 'texture' in face:
                        needed.add(face['texture'].lstrip('#'))
        elif root.get('builtin') and root_name == 'minecraft:builtin/generated' or \
                any(name == 'minecraft:item/generated' for name, _ in chain):
            needed.update(key for key in textures if key.startswith('layer'))
            if not needed:
                problem('model', model, f'generated item model without layer0 (used by {origin})')
        if model.startswith(f'{MOD}:block/') and elements is not None and 'particle' not in textures:
            note('model without particle texture', model)
        self.check_textures(model, textures, needed | ({'particle'} if 'particle' in textures else set()), origin)

    def check_faces(self, model, textures, elements, origin):
        self.check_textures(model, textures, {face['texture'].lstrip('#') for element in elements
                                              for face in element.get('faces', {}).values() if 'texture' in face}, origin)

    def check_textures(self, model, textures, needed, origin):
        for key in sorted(needed):
            value, hops = textures.get(key), 0
            while isinstance(value, str) and value.startswith('#') and hops < 16:
                value, hops = textures.get(value[1:]), hops + 1
            if isinstance(value, dict):
                value = value.get('sprite')
            if not isinstance(value, str) or value.startswith('#'):
                problem('texture_ref', model, f'texture variable #{key} is never defined (used by {origin})')
                continue
            self.used_textures.add(ident(value))
            if not self.texture_exists(value):
                self.missing_textures[ident(value)].add(model)


# ---------------------------------------------------------------- checks

def when_pairs(when):
    """All (property, value) pairs named anywhere in a multipart condition."""
    if not when:
        return
    for key, value in when.items():
        if key in ('OR', 'AND'):
            for inner in value:
                yield from when_pairs(inner)
        else:
            yield key, value


def when_holds(when, state):
    if not when:
        return True
    if 'OR' in when:
        return any(when_holds(inner, state) for inner in when['OR'])
    if 'AND' in when:
        return all(when_holds(inner, state) for inner in when['AND'])
    for key, value in when.items():
        value = str(value)
        negate, options = value.startswith('!'), value.lstrip('!').split('|')
        if (state.get(key) in options) == negate:
            return False
    return True


def check_blockstates(registry, models):
    folder = ASSETS / MOD / 'blockstates'
    known = set(registry['blocks'])
    for file in sorted(folder.glob('*.json')):
        if f'{MOD}:{file.stem}' not in known:
            note('blockstate file without a registered block', rel(file))
    for block, info in sorted(registry['blocks'].items()):
        name = block.split(':', 1)[1]
        file = folder / f'{name}.json'
        if not file.exists():
            problem('blockstate', block, 'no blockstate file')
            continue
        state = read_json(file)
        if state is None:
            continue
        properties = info.get('properties')
        variants = state.get('variants')
        if variants is not None:
            parsed = []
            for key, value in variants.items():
                pairs = dict(part.split('=', 1) for part in key.split(',') if '=' in part)
                if properties is not None:
                    for prop, val in pairs.items():
                        if prop not in properties:
                            problem('blockstate', block, f'variant "{key}" names unknown property {prop}')
                        elif val not in properties[prop]:
                            problem('blockstate', block, f'variant "{key}": {prop} has no value {val}')
                parsed.append(pairs)
                for entry in value if isinstance(value, list) else [value]:
                    models.check(entry.get('model', ''), f'blockstates/{name}.json')
            if properties is not None:
                names = sorted(properties)
                missing = 0
                example = None
                for combo in itertools.product(*(properties[prop] for prop in names)):
                    actual = dict(zip(names, combo))
                    if not any(all(actual.get(prop) == val for prop, val in pairs.items()) for pairs in parsed):
                        missing += 1
                        example = example or ','.join(f'{prop}={val}' for prop, val in actual.items())
                if missing:
                    problem('blockstate', block, f'{missing} state(s) have no variant, e.g. {example}')
        elif 'multipart' in state:
            conditions = []
            for part in state['multipart']:
                apply = part.get('apply', {})
                for entry in apply if isinstance(apply, list) else [apply]:
                    models.check(entry.get('model', ''), f'blockstates/{name}.json')
                when = part.get('when')
                conditions.append(when)
                if properties is not None:
                    for prop, val in when_pairs(when):
                        if prop not in properties:
                            problem('blockstate', block, f'multipart condition names unknown property {prop}')
                        else:
                            for one in str(val).lstrip('!').split('|'):
                                if one not in properties[prop]:
                                    problem('blockstate', block, f'multipart condition: {prop} has no value {one}')
            if properties is not None:  # every state must show at least one part
                names = sorted(properties)
                bare = sum(1 for combo in itertools.product(*(properties[prop] for prop in names))
                           if not any(when_holds(when, dict(zip(names, combo))) for when in conditions))
                if bare:
                    problem('blockstate', block, f'{bare} state(s) show no multipart part')
                if properties is not None:
                    check_when(block, part.get('when', {}), properties)
        else:
            problem('blockstate', block, 'neither variants nor multipart')


def check_when(block, when, properties):
    for key, value in when.items():
        if key in ('OR', 'AND'):
            for sub in value:
                check_when(block, sub, properties)
        elif key not in properties:
            problem('blockstate', block, f'multipart condition names unknown property {key}')
        else:
            for option in str(value).lstrip('!').split('|'):
                if option not in properties[key]:
                    problem('blockstate', block, f'multipart condition: {key} has no value {option}')


def check_item_models(registry, models):
    folder = ASSETS / MOD / 'models/item'
    known = set(registry['items'])
    referenced = set()
    for item in sorted(known):
        name = item.split(':', 1)[1]
        file = folder / f'{name}.json'
        if not file.exists():
            problem('item_model', item, 'no item model')
            continue
        models.check(f'{MOD}:item/{name}', f'item {item}')
        value = read_json(file) or {}
        for override in value.get('overrides', []):
            referenced.add(ident(override.get('model', '')))
            models.check(override.get('model', ''), f'override in models/item/{name}.json')
    for file in sorted(folder.glob('*.json')):
        model = f'{MOD}:item/{file.stem}'
        if f'{MOD}:{file.stem}' not in known and model not in referenced and model not in models.used_models:
            note('item model without a registered item', rel(file))


def png_size(path):
    with open(path, 'rb') as handle:
        header = handle.read(24)
    if header[:8] != b'\x89PNG\r\n\x1a\n':
        return None
    return struct.unpack('>II', header[16:24])


def check_textures(models):
    for file in sorted((ASSETS / MOD / 'textures').rglob('*.png')):
        path = rel(file)
        size = png_size(file)
        if size is None:
            problem('texture_size', path, 'not a PNG file')
            continue
        inside = file.relative_to(ASSETS / MOD).as_posix()
        if inside.startswith(SIZE_FREE_FOLDERS):
            note('texture size not constrained (entity / GUI)', path, f'{size[0]}x{size[1]}')
        elif size != (16, 16):
            animated = file.with_name(file.name + '.mcmeta').exists() and size[0] == 16 and size[1] % 16 == 0
            if not animated:
                problem('texture_size', path, f'{size[0]}x{size[1]}, expected 16x16')
        name = f'{MOD}:{inside[len("textures/"):-len(".png")]}'
        if name not in models.used_textures and not inside.startswith(SIZE_FREE_FOLDERS):
            note('texture not referenced by any used model', path)
    for file in sorted((ASSETS / MOD / 'models').rglob('*.json')):
        inside = file.relative_to(ASSETS / MOD / 'models').with_suffix('').as_posix()
        if f'{MOD}:{inside}' not in models.used_models:
            note('model not referenced by any blockstate or item', rel(file))


def requested_textures():
    """Textures that scripts/texture_requests/*.md asks an artist for: known to be unpainted (docs/briefs rule 7)."""
    found = {}
    folder = REPO / 'scripts/texture_requests'
    for file in sorted(folder.glob('*.md')) if folder.exists() else []:
        text = file.read_text(encoding='utf-8')
        for kind, name in re.findall(r'\b(block|item|entity|gui)/([a-z0-9_/]+)\.png', text):
            found.setdefault(f'{MOD}:{kind}/{name}', file.name)
        for kind, name in re.findall(MOD + r':(block|item|entity|gui)/([a-z0-9_/]+)', text):
            found.setdefault(f'{MOD}:{kind}/{name}', file.name)
    return found


def check_missing_textures(models):
    requested = requested_textures()
    for texture, users in sorted(models.missing_textures.items()):
        users = sorted(users)
        message = f'no PNG; used by {len(users)} model(s): {", ".join(users[:3])}' + (' ...' if len(users) > 3 else '')
        if texture in requested:
            pending.append((texture, f'requested in scripts/texture_requests/{requested[texture]}'))
        else:
            problem('texture_missing', texture, message + ' (and not listed in scripts/texture_requests)')
    for texture, origin in sorted(requested.items()):
        namespace, name = texture.split(':', 1)
        if texture not in models.missing_textures and not (ASSETS / namespace / 'textures' / (name + '.png')).exists():
            note('texture requested but not used by any rendered model', texture, origin)


KEY_LITERAL = re.compile(r'"((?:[A-Za-z_]+\.)+' + MOD + r'\.[A-Za-z0-9_.]*)"')
TRANSLATABLE = re.compile(r'translatable(?:WithFallback)?\(\s*"([^"]+)"')


def check_lang(registry):
    zh = read_json(ASSETS / MOD / 'lang/zh_cn.json') or {}
    en = read_json(ASSETS / MOD / 'lang/en_us.json') or {}
    for key in sorted(set(zh) - set(en)):
        problem('lang', key, 'in zh_cn.json but not in en_us.json')
    for key in sorted(set(en) - set(zh)):
        problem('lang', key, 'in en_us.json but not in zh_cn.json')
    required = {}
    for kind in ('blocks', 'items', 'entities'):
        for name, info in registry[kind].items():
            if info.get('description_id'):
                required.setdefault(info['description_id'], f'name of {kind[:-1]} {name}')
    prefixes = {}
    for file in sorted(JAVA.rglob('*.java')):
        text = file.read_text(encoding='utf-8')
        found = set(KEY_LITERAL.findall(text))
        found.update(key for key in TRANSLATABLE.findall(text) if f'.{MOD}.' in key or key.startswith(f'{MOD}.'))
        for key in found:
            if key.endswith(('.', '_')):
                prefixes.setdefault(key, rel(file))
            else:
                required.setdefault(key, rel(file))
    for file in sorted(DATA.rglob('*.json')):
        value = read_json(file)
        for key in translate_keys(value):
            if f'.{MOD}.' in key:
                required.setdefault(key, rel(file))
    for key, origin in sorted(required.items()):
        for locale, content in (('zh_cn', zh), ('en_us', en)):
            if key in content:
                continue
            # A literal that is itself only the stem of longer keys (built by concatenation) is a prefix.
            if origin.endswith('.java') and any(other.startswith(key + '.') for other in content):
                continue
            problem('lang', key, f'missing in {locale}.json (used by {origin})')
    for prefix, origin in sorted(prefixes.items()):
        if not any(key.startswith(prefix) for key in en):
            problem('lang', prefix + '*', f'no key with this prefix in en_us.json (built in {origin})')
        else:
            note('translation key built at run time (prefix only checked)', prefix + '*', origin)
    cjk = re.compile(r'[\u3400-\u9fff]')
    for key, value in sorted(zh.items()):
        if isinstance(value, str) and re.search(r'[A-Za-z]{3,}', value) and not cjk.search(value):
            note('zh_cn value without any Chinese character', key, value)


def translate_keys(value):
    if isinstance(value, dict):
        for key, child in value.items():
            if key == 'translate' and isinstance(child, str):
                yield child
            else:
                yield from translate_keys(child)
    elif isinstance(value, list):
        for child in value:
            yield from translate_keys(child)


class Ids:
    """Existence of ids referenced from data files."""

    def __init__(self, registry):
        self.inferred = registry.get('inferred', False)
        self.items = set(registry.get('all_items', registry['items']))
        self.blocks = set(registry.get('all_blocks', registry['blocks']))
        self.entities = set(registry.get('all_entities', registry['entities']))
        self.fluids = set(registry.get('all_fluids', []))
        self.serializers = set(registry.get('recipe_serializers', []))
        self.recipes = set(registry.get('recipes', []))
        self.advancements = set(registry.get('advancements', []))
        self.loot_tables = set(registry.get('loot_tables', []))
        self.tags = {'item': set(registry.get('item_tags', [])), 'block': set(registry.get('block_tags', [])),
                     'entity_type': set(registry.get('entity_tags', [])), 'fluid': set(registry.get('fluid_tags', []))}
        for file in DATA.glob('*/tags/**/*.json'):
            parts = file.relative_to(DATA).parts
            kind = parts[2]
            name = '/'.join(parts[3:])[:-len('.json')]
            self.tags.setdefault(kind, set()).add(f'{parts[0]}:{name}')

    def foreign(self, name):
        """An id of another mod: only checkable when that mod is installed."""
        return ident(name).split(':', 1)[0] not in (MOD, 'minecraft', 'c', 'neoforge')

    def has_item(self, name):
        name = ident(name)
        return name in self.items or (self.inferred and not name.startswith(MOD + ':'))

    def has_block(self, name):
        name = ident(name)
        return name in self.blocks or (self.inferred and not name.startswith(MOD + ':'))

    def has_tag(self, kind, name):
        name = ident(name)
        return name in self.tags.get(kind, set()) or (self.inferred and not name.startswith(MOD + ':'))


def data_id(file):
    parts = file.relative_to(DATA).parts
    return parts[0], '/'.join(parts[2:])[:-len('.json')]


def conditional(value):
    return isinstance(value, dict) and 'neoforge:conditions' in value


def check_loot(registry, ids):
    for file in sorted(DATA.glob('*/loot_table/**/*.json')):
        value = read_json(file)
        if value is None:
            continue
        namespace, name = data_id(file)
        if ids.loot_tables and f'{namespace}:{name}' not in ids.loot_tables and not conditional(value):
            problem('loot', rel(file), 'the server did not load this loot table (see the game test log for the parse error)')
        for entry in walk_dicts(value):
            kind = ident(entry.get('type', '')) if isinstance(entry.get('type'), str) else ''
            target = entry.get('name')
            if kind == 'minecraft:item' and isinstance(target, str) and not ids.has_item(target) and not ids.foreign(target):
                problem('loot', rel(file), f'unknown item {target}')
            if kind == 'minecraft:tag' and isinstance(target, str) and not ids.has_tag('item', target) \
                    and not ids.foreign(target):
                problem('loot', rel(file), f'unknown item tag {target}')
    if ids.loot_tables:
        for block, info in sorted(registry['blocks'].items()):
            table = info.get('loot_table')
            if table and table != 'minecraft:empty' and table not in ids.loot_tables:
                problem('loot_missing', block, f'drops nothing: loot table {table} does not exist')


def walk_dicts(value):
    if isinstance(value, dict):
        yield value
        for child in value.values():
            yield from walk_dicts(child)
    elif isinstance(value, list):
        for child in value:
            yield from walk_dicts(child)


def check_recipes(ids):
    for file in sorted(DATA.glob('*/recipe/**/*.json')):
        value = read_json(file)
        if value is None:
            continue
        namespace, name = data_id(file)
        optional = conditional(value)
        kind = ident(value.get('type', ''))
        if ids.serializers and kind not in ids.serializers and not optional:
            problem('recipe', rel(file), f'unknown recipe type {kind}')
        if ids.recipes and f'{namespace}:{name}' not in ids.recipes and not optional:
            problem('recipe', rel(file), 'the server did not load this recipe (see the game test log for the parse error)')
        for entry in walk_dicts(value):
            for key in ('item', 'id'):
                target = entry.get(key)
                if isinstance(target, str) and not ids.has_item(target) and not (optional and ids.foreign(target)):
                    problem('recipe', rel(file), f'unknown item {target}')
            target = entry.get('tag')
            if isinstance(target, str) and not ids.has_tag('item', target) and not (optional and ids.foreign(target)):
                problem('recipe', rel(file), f'unknown item tag #{target}')


def check_advancements(ids):
    files = {}
    for file in sorted(DATA.glob('*/advancement/**/*.json')):
        namespace, name = data_id(file)
        files[f'{namespace}:{name}'] = file
    for name, file in files.items():
        value = read_json(file)
        if value is None:
            continue
        optional = conditional(value)
        if ids.advancements and name not in ids.advancements and not optional:
            problem('advancement', rel(file), 'the server did not load this advancement')
        parent = value.get('parent')
        if isinstance(parent, str) and ident(parent) not in files and ident(parent) not in ids.advancements \
                and not (ids.inferred and not parent.startswith(MOD + ':')):
            problem('advancement', rel(file), f'unknown parent {parent}')
        icon = value.get('display', {}).get('icon', {})
        if isinstance(icon.get('id'), str) and not ids.has_item(icon['id']):
            problem('advancement', rel(file), f'icon is an unknown item {icon["id"]}')
        for recipe in value.get('rewards', {}).get('recipes', []):
            if ids.recipes and ident(recipe) not in ids.recipes and not optional:
                problem('advancement', rel(file), f'rewards unknown recipe {recipe}')
        for entry in walk_dicts(value.get('criteria', {})):
            targets = entry.get('items')
            for target in [targets] if isinstance(targets, str) else targets if isinstance(targets, list) else []:
                if not isinstance(target, str):
                    continue
                if target.startswith('#'):
                    if not ids.has_tag('item', target[1:]):
                        problem('advancement', rel(file), f'unknown item tag {target}')
                elif not ids.has_item(target) and not ids.foreign(target):
                    problem('advancement', rel(file), f'unknown item {target}')


def check_tags(ids):
    lookup = {'item': ids.items, 'block': ids.blocks, 'entity_type': ids.entities, 'fluid': ids.fluids}
    for file in sorted(DATA.glob('*/tags/**/*.json')):
        parts = file.relative_to(DATA).parts
        kind = parts[2]
        value = read_json(file)
        if value is None or kind not in lookup or (ids.inferred and kind not in ('item', 'block')):
            continue
        for entry in value.get('values', []):
            required = True
            if isinstance(entry, dict):
                entry, required = entry.get('id', ''), entry.get('required', True)
            if not required:
                continue
            if entry.startswith('#'):
                if not ids.has_tag(kind, entry[1:]):
                    problem('tag', rel(file), f'unknown {kind} tag {entry}')
            elif ident(entry) not in lookup[kind] and not (ids.inferred and not entry.startswith(MOD + ':')):
                problem('tag', rel(file), f'unknown {kind} {entry} (a required entry that does not exist empties the whole tag)')


def check_other_data(ids):
    """The mod's own data folders and world generation: every trtr: id must be something that exists."""
    known = ids.items | ids.blocks | ids.entities | ids.fluids
    files_by_id = set()
    for file in DATA.rglob('*.json'):
        parts = file.relative_to(DATA).parts
        for depth in range(2, len(parts)):
            files_by_id.add(f'{parts[0]}:' + '/'.join(parts[depth:])[:-len('.json')])
    all_tags = set().union(*ids.tags.values())
    substances = set(re.findall(r'"([a-z0-9_]+)"', ' '.join(
        file.read_text(encoding='utf-8') for file in JAVA.rglob('*.java')
        if 'Substances' in file.name or 'defineIfAbsent' in file.read_text(encoding='utf-8'))))
    folders = [DATA / MOD / MOD, DATA / MOD / 'worldgen', DATA / MOD / 'neoforge', DATA / MOD / 'loot_modifiers',
               DATA / 'neoforge', DATA / MOD / 'curios', DATA / 'curios']
    pattern = re.compile(r'^#?' + MOD + r':[a-z0-9_/.]+$')
    for folder in folders:
        for file in sorted(folder.rglob('*.json')) if folder.exists() else []:
            value = read_json(file)
            for text in strings(value):
                if not pattern.match(text) or (isinstance(value, dict) and value.get('type') == text):
                    continue
                name = text.lstrip('#')
                if name in known or name in files_by_id or name in all_tags or name in ids.serializers:
                    continue
                if name.split(':', 1)[1] in substances:
                    continue
                problem('data', rel(file), f'{text} is not a registered id, a tag or a data file')


def strings(value):
    if isinstance(value, dict):
        for child in value.values():
            yield from strings(child)
    elif isinstance(value, list):
        for child in value:
            yield from strings(child)
    elif isinstance(value, str):
        yield value


# ---------------------------------------------------------------- report

def excepted(exceptions, category, subject):
    for pattern, reason in exceptions.get(category, {}).items():
        if subject == pattern or (pattern.endswith('*') and subject.startswith(pattern[:-1])):
            return reason
    return None


def main():
    parser = argparse.ArgumentParser(description=__doc__.split('\n')[0])
    parser.add_argument('--dump', type=Path, default=DUMP, help='registry dump written by ResourceDumpGameTests')
    parser.add_argument('--notes', action='store_true', help='print every informational note, not only the counts')
    parser.add_argument('--pending', action='store_true', help='list every requested-but-unpainted texture')
    parser.add_argument('--json', type=Path, help='also write the findings to this JSON file')
    args = parser.parse_args()
    if hasattr(sys.stdout, 'reconfigure'):
        sys.stdout.reconfigure(encoding='utf-8')

    vanilla = Vanilla()
    registry = load_registry(args.dump)
    models = Models(vanilla)
    ids = Ids(registry)
    exceptions = json.loads(EXCEPTIONS.read_text(encoding='utf-8')) if EXCEPTIONS.exists() else {}

    check_blockstates(registry, models)
    check_item_models(registry, models)
    check_missing_textures(models)
    check_textures(models)
    check_lang(registry)
    check_loot(registry, ids)
    check_recipes(ids)
    check_advancements(ids)
    check_tags(ids)
    check_other_data(ids)

    print(f'registry: {len(registry["blocks"])} blocks, {len(registry["items"])} items, '
          f'{len(registry["entities"])} entities ({registry["source"]})')
    print('vanilla resources: ' + ('read from build/moddev/artifacts' if vanilla.available
                                   else 'NOT FOUND - vanilla parents and textures are assumed to exist'))
    failing, allowed = 0, 0
    order = ['json', 'blockstate', 'model', 'texture_ref', 'texture_missing', 'item_model', 'texture_size', 'lang',
             'loot', 'loot_missing', 'recipe', 'advancement', 'tag', 'data']
    for category in order + sorted(set(problems) - set(order)):
        entries = sorted(set(problems.get(category, [])))
        real = [(subject, message) for subject, message in entries if excepted(exceptions, category, subject) is None]
        known = [(subject, message, excepted(exceptions, category, subject)) for subject, message in entries
                 if excepted(exceptions, category, subject) is not None]
        failing += len(real)
        allowed += len(known)
        status = 'ok' if not entries else f'{len(real)} problem(s)' + (f', {len(known)} documented exception(s)' if known else '')
        print(f'\n[{category}] {status}')
        for subject, message in real:
            print(f'  FAIL {subject}: {message}')
        for subject, message, reason in known:
            print(f'  except {subject}: {message}  -- {reason}')
    print(f'\n[texture_pending] {len(pending)} texture(s) requested from an artist and not painted yet '
          f'(the game shows the black-and-magenta placeholder); list them with --pending')
    if args.pending:
        for subject, message in pending:
            print(f'  pending {subject}: {message}')
    print('\nnotes (do not fail the check):')
    for category, entries in sorted(notes.items()):
        print(f'  {len(entries):4d}  {category}')
        if args.notes:
            for subject, message in sorted(set(entries)):
                print(f'          {subject}' + (f': {message}' if message else ''))
    if args.json:
        args.json.parent.mkdir(parents=True, exist_ok=True)
        args.json.write_text(json.dumps({
            'texture_pending': pending,
            'problems': {category: sorted(set(entries)) for category, entries in problems.items()},
            'notes': {category: sorted(set(entries)) for category, entries in notes.items()}},
            ensure_ascii=False, indent=2), encoding='utf-8')
    print(f'\n{failing} problem(s), {allowed} documented exception(s)')
    return 1 if failing else 0


if __name__ == '__main__':
    sys.exit(main())
