"""The sheets of paint_looks_textures.py, one function per module."""
from __future__ import annotations


def fluids(k) -> None:
    # The pump's drive sheet: wheel face at (0,0)-(8,8), its rim strip at (0,8)-(8,10).
    k['sheet']('pump_drive_running', k['ring_smear'](k['smear'](k['existing']('pump_drive'), (0, 8, 8, 10)), (0, 0, 8, 8)))


def life(k) -> None:
    art, sheet = k['art'], k['sheet']
    water = {'a': (150, 200, 240, 255), 'b': (92, 150, 222, 255), 'c': (63, 118, 228, 255), 'd': (44, 92, 190, 255)}
    sheet('look/water', art(water,
        'ccccbbcccccccdcc', 'cbbbccccccbbcccc', 'ccccccddccccccbb', 'bbcccccccccbbccc',
        'ccccabbcccccccdd', 'cddcccccccddcccc', 'ccccccccbbcccccc', 'cccbbccccccccabc',
        'ddccccccccddcccc', 'ccccccbbbccccccc', 'cbbccccccccccbbc', 'ccccddcccccccccc',
        'cccccccccabbcccd', 'bbcccddccccccccc', 'cccccccccccddccb', 'ccbbbccccccccccc'))
    # Broth with pieces in it: barley, a bit of root, fat eyes.
    stew = {'a': (214, 170, 96, 255), 'b': (176, 122, 60, 255), 'c': (146, 96, 46, 255), 'd': (112, 70, 34, 255),
            'g': (232, 214, 150, 255), 'o': (206, 110, 52, 255), 'm': (128, 62, 44, 255), 'f': (240, 226, 178, 255)}
    sheet('look/stew', art(stew,
        'ccccbbccccdccccc', 'cbgbccccccccbbcc', 'ccccccoocccgcccc', 'bcccmmcooccccccb',
        'cccmmmccccccfccc', 'cgccmccccbbccccc', 'cccccccccbgbcmmc', 'ccfccdcccccccmmc',
        'cccccccgccoocccc', 'cbbccccccccooccc', 'cbgbccmmcccccccb', 'cccccmmmccccgccc',
        'ccdccccmccfccccc', 'ccccgccccccccbbc', 'bccccccoocccccgc', 'cccbbccoccdccccc'))
    # Hides under the liquor: overlapping pale skins with a dark gap of liquor showing between them.
    hide = {'h': (214, 188, 150, 255), 'i': (192, 162, 122, 255), 'j': (162, 130, 94, 255), 'k': (124, 96, 68, 255)}
    sheet('look/hides', art(hide,
        '................', '..khhhhhk.......', '.khhihhhhkkkkk..', '.hhhhhhihhhhhhk.',
        '.hihhhhhhhihhhh.', '.hhhhjhhhhhhhhh.', '.khhhhhhhjhhihk.', '..kkkjjkkhhhhhk.',
        '.khhhhhhkkhhhk..', '.hhihhhhhhkkk...', '.hhhhhjhhhhhhk..', '.hhhhhhhhihhhh..',
        '.khhihhhhhhhhk..', '..khhhhhjhhhk...', '...kkkkkkkkk....', '................'))
    # The steamer's perforated lid.
    ware = {'a': (214, 150, 104, 255), 'b': (186, 118, 78, 255), 'c': (152, 90, 58, 255), 'd': (106, 60, 40, 255), 'o': (48, 30, 24, 255)}
    sheet('look/steamer_top', art(ware,
        'dddddddddddddddd', 'dccccccccccccccd', 'dcbbbbbbbbbbbbcd', 'dcbaabbbbbbbbbcd',
        'dcbabbbbbbbbbbcd', 'dcbbbobbobbobbcd', 'dcbbbbbbbbbbbbcd', 'dcbbbbbbbbbbbbcd',
        'dcbbbobbobbobbcd', 'dcbbbbbbbbbbbbcd', 'dcbbbbbbbbbbbbcd', 'dcbbbobbobbobbcd',
        'dcbbbbbbbbbbbccd', 'dcbbbbbbbbbbccd.'.replace('.', 'd'), 'dccccccccccccccd', 'dddddddddddddddd'))


def metals(k) -> None:
    art, sheet = k['art'], k['sheet']
    # Cold lead in the pan: dull grey pigs and scraps lying on the dark iron.
    lead = {'h': (176, 184, 200, 255), 'l': (140, 148, 166, 255), 'm': (108, 114, 132, 255), 'd': (74, 78, 94, 255), 'k': (44, 44, 52, 255)}
    sheet('look/lead_charge', art(lead,
        'kkdmmmdkkkkdmmdk', 'kdmllllmdkdmllmd', 'kmlhhllmdkmlhlmd', 'kmllllmmdkmlllmd',
        'kdmmmmmddkdmmmdk', 'kkdddddkkkkdddkk', 'kkkkkkkkdmmmdkkk', 'dmmmdkkdmllllmdk',
        'mlhlmdkmlhhllmdk', 'mlllmdkmllllmmdk', 'dmmmdkkdmmmmmddk', 'kdddkkkkdddddkkk',
        'kkkkkdmmmmdkkkkk', 'kkkkdmlhllmdkdmd', 'kkkkdmllllmdkmlm', 'kkkkkdmmmmdkkdmd'))


def works(k) -> None:
    art, sheet = k['art'], k['sheet']
    # An open charging door: black inside, a little light on the lower lip.
    dark = {'k': (14, 12, 12, 255), 'd': (26, 22, 22, 255), 'm': (44, 38, 36, 255), 'l': (70, 60, 54, 255)}
    sheet('look/hatch_dark', art(dark, *(['kkkkkkkkkkkkkkkk'] * 2 + ['kkddddddddddddkk'] * 2 + ['kdddmmmmmmmmdddk'] * 3
                                         + ['kddmmmllllmmmddk'] * 2 + ['kdddmmmmmmmmdddk'] * 3 + ['kkddddddddddddkk'] * 2
                                         + ['kkkkkkkkkkkkkkkk'] * 2)))
    # Catalyst pellets heaped behind a sight glass: brown-black iron oxide beads with worn highlights.
    bead = {'h': (150, 112, 86, 255), 'l': (112, 78, 60, 255), 'm': (82, 54, 44, 255), 'd': (52, 34, 30, 255), 'k': (30, 20, 20, 255)}
    sheet('look/catalyst', art(bead,
        'dlmdklmdkdlmdkml', 'lhlmdlhmdlhlmdlh', 'mlmdkmlmdmlmdkml', 'dmdkdmdkkdmdkdmd',
        'klmdklmdlmdklmdk', 'lhlmlhlmhlmlhlmd', 'mlmdmlmdlmdmlmdk', 'dmdkdmdkmdkdmdkd',
        'dlmdklmdkdlmdkml', 'lhlmdlhmdlhlmdlh', 'mlmdkmlmdmlmdkml', 'dmdkdmdkkdmdkdmd',
        'klmdklmdlmdklmdk', 'lhlmlhlmhlmlhlmd', 'mlmdmlmdlmdmlmdk', 'dmdkdmdkmdkdmdkd'))
    # The top of a rammed sand mould: damp dark sand, a pattern's print, pouring gate and riser.
    sand = {'a': (196, 164, 110, 255), 'b': (170, 138, 90, 255), 'c': (140, 110, 72, 255), 'd': (104, 80, 54, 255), 'k': (58, 44, 34, 255)}
    sheet('look/mould', art(sand,
        'bbbcbbbbbbcbbbbb', 'bcbbbbabbbbbbcbb', 'bbbbbbbbbbbbbbbb', 'bbbdddddddddcbbb',
        'bbcdkkkkkkkkdbbb', 'bbbdkddddddkdbab', 'babdkdccccdkdbbb', 'bbbdkdccccdkdbbb',
        'bbbdkddddddkdbbc', 'bcbdkkkkkkkkdbbb', 'bbbcdddddddddbbb', 'bbbbbbbbbbbbbbbb',
        'bbkkbbbbabbbkkbb', 'bbkkbbbbbbbbkkbb', 'cbbbbbbcbbbbbbbb', 'bbbbabbbbbbbcbbb'))


def spinning(k) -> None:
    """Blurred twins of the sheets the running models ask for (block/look/spin/<sheet>, see trtr_gen.running_states):
    end-on sheets (rounds, ends, faces, hubs) run together in rings, everything else is blurred across."""
    import json
    import re
    from PIL import ImageFilter
    wanted = set()
    for path in sorted((k['ROOT'] / 'src/main/resources/assets/trtr/models/block').glob('*_running.json')):
        wanted.update(re.findall(r'trtr:block/look/spin/([a-z0-9_/]+)', path.read_text(encoding='utf-8')))
    for name in sorted(wanted):
        src = k['existing'](name)
        end_on = re.search(r'(_round|_end|_face|_hub|_disc|_top|_gap|flange|_bed|_blade)$', name)
        if end_on:
            out = k['ring_smear'](src, (0, 0, 16, 16))
        else:
            wide = src.convert('RGBA')
            tiled = k['Image'].new('RGBA', (48, 48))
            for x in range(3):
                for y in range(3):
                    tiled.paste(wide, (x * 16, y * 16))
            blurred = tiled.filter(ImageFilter.BoxBlur(2)).crop((16, 16, 32, 32))
            out = k['Image'].blend(wide, blurred, 0.8)
            out.putalpha(wide.getchannel('A'))
        k['sheet'](f'look/spin/{name}', out)
    # The arms of an iron flywheel run together: rings of grey, lighter where eight arms overlapped most (near the hub).
    disc = k['Image'].new('RGBA', (16, 16), (0, 0, 0, 0))
    tones = [(150, 152, 160, 255), (128, 130, 140, 255), (104, 106, 116, 255), (120, 122, 132, 255), (96, 98, 108, 255),
             (112, 114, 124, 255), (88, 90, 100, 255), (104, 106, 116, 255)]
    for y in range(16):
        for x in range(16):
            radius = int(((x - 7.5) ** 2 + (y - 7.5) ** 2) ** 0.5)
            if radius < 8:
                disc.putpixel((x, y), tones[radius])
    k['sheet']('look/spin_arms', disc)


def ghosts(k) -> None:
    """After-images of parts that move to and fro (model_kit.states.ghosting): the sheet itself, see-through and a
    little paler, as block/look/ghost/<sheet> and, for older positions, fainter still as block/look/trace/<sheet>."""
    import re
    wanted = set()
    for path in sorted((k['ROOT'] / 'src/main/resources/assets/trtr/models/block').glob('*_running.json')):
        wanted.update(re.findall(r'trtr:block/look/(ghost|trace)/([a-z0-9_/]+)', path.read_text(encoding='utf-8')))
    for kind, name in sorted(wanted):
        src = k['existing'](name)
        out = k['Image'].new('RGBA', (16, 16), (0, 0, 0, 0))
        for y in range(16):
            for x in range(16):
                r, g, b, alpha = src.getpixel((x, y))
                if alpha:
                    out.putpixel((x, y), tuple(v + (255 - v) // 5 for v in (r, g, b)) + (alpha * {'ghost': 112, 'trace': 56}[kind] // 255,))
        k['sheet'](f'look/{kind}/{name}', out)


# Goods whose colour comes from what they are made of: the body in greys only, light (w) to dark (e), its lights near
# white so that the tint comes out at full strength; k is the outline, x a hole or crack that stays dark whatever the
# colour, s and g the few details with a colour of their own. The silhouette says what kind of stuff it is.
TINTABLE = {'w': 255, 'h': 236, 'l': 206, 'm': 170, 'd': 134, 'e': 104}
UNTINTED = {'k': (0, 0, 0, 255), 'x': (34, 30, 32, 255), 's': (232, 238, 248, 255), 'g': (244, 206, 96, 255)}
PRODUCTS = {
    # Sharp broken fragments of different sizes, each with a lit facet and a shaded one.
    'crushed_ore': (
        '................', '...kk...........', '..kwhk....kk....', '..khhlkk.kwhk...', '.kwhllmdkkhlmk..', '.khhlmmdkkklmdk.',
        'kwhllmddk..kddk.', 'khlmmddk.kk.kk..', '.kkkkkk.kwhkk...', '..kk...kwhhlmk..', '.kwhk.kwhhlmmdk.', 'kwhlmkkhhllmmddk',
        'khllmdkkllmmddek', 'kllmddk.kkmddek.', '.kkkkk...kkkkk..', '................'),
    # A steep heap of fine wet sand: grains, no lumps.
    'ore_concentrate': (
        '................', '................', '................', '.......kk.......', '......kwhk......', '.....kwhllk.....',
        '....kwhlhlmk....', '....khwllmlk....', '...kwhlhlmldk...', '..kwhllhmlmdmk..', '..khwlhlmlmmdk..', '.kwhlhllmlmdmdk.',
        '.khlhlmlmldmdek.', 'khllmlmldmdmdedk', 'kkkkkkkkkkkkkkkk', '................'),
    # One irregular glassy lump: a mirror-bright glint, conchoidal ridges, gas bubbles.
    'slag': (
        '................', '........kkk.....', '...kkk.khwwk....', '..khwhkhsslmk...', '.khwwllhslllmk..', '.kwllxmlhlmmdkk.',
        'khhlmmhwhlmdddmk', 'khlmmhwllmmdmhdk', '.klmhllxmmdmhddk', '.kmmllmmmdhhdxek', 'kmhhmmmddhmdddek', 'kdmmhhdhhmdddek.',
        '.kdxdmmmdddxek..', '..kkdddkdeeek...', '....kkk.kkkk....', '................'),
    # A flat-bottomed cake out of the furnace bottom: blistered top, thick rough edge.
    'crude_copper': (
        '................', '................', '................', '....kkkkkkkk....', '..kkhwwhllhlkk..', '.khwwhlkhllwhlk.',
        '.kwhllxlwhllkllk', 'khllwhlllllxllmk', 'khlkhllhwllllmmk', 'kmhlllllhlllmmdk', 'kdmmlllllmmmddek', 'kdxdmmmmmmddxdek',
        '.keddddxdddddek.', '..kkeeeddeeekk..', '....kkkkkkkk....', '................'),
    # Cracked, porous lumps: the roast has opened them.
    'roasted_iron_ore': (
        '................', '.....kkkk.......', '....kwhhlkk.....', '...kwhxhlmmk....', '...khhlxxlmdk...', '...khxllmxmdk...',
        '....kllmmmdkkk..', '..kkkkmddkkwhkk.', '.kwhhlkkkkwhhlmk', 'kwhxhlmk.khhxlmk', 'khhlxlmdkkhlxmdk', 'khxlllxdkkllmxdk',
        'kllmxmddk.kmmdk.', '.kmmmddk...kkk..', '..kkkkk.........', '................'),
    # The casting shape itself: a D-section bar with the notch where it is broken, sand-rough, broken end showing.
    'pig_iron': (
        '................', '................', '.........kkk....', '.......kkwwwkk..', '.....kkwwwwhhhk.', '...kkwwwwhhhlldk',
        '.kkwwwwhhhlllddk', 'khhwwhhhxxllddek', 'kllhhhhxllxddeek', 'kmdlllkmlddeeek.', 'kdmdmmkddeeekk..', 'kmdmdmkdeekk....',
        'kkdmdmkekk......', '..kkddkk........', '....kk..........', '................'),
    # Sand, ash and lime shovelled together: a low, wide heap with streaks of its parts and two pebbles of cullet.
    'glass_batch': (
        '................', '................', '................', '................', '......kkkk......', '....kkwwhhkk....',
        '...kwwhhhllwk...', '..kwhhllllwwhk..', '..khhlmmlwwhlk..', '.kwhlmmllhhllmk.', '.khllllwwlllsmk.', 'kwhlsslwhllmssmk',
        'khllslhhllmmmmdk', 'klllllllmmmmdddk', 'kkkkkkkkkkkkkkkk', '................'),
    # A round cast disc on its edge, holed like a sponge where the lead has sweated out.
    'liquation_cake': (
        '................', '.....kkkkkk.....', '...kkhwwhhlkk...', '..khwwhhlllldk..', '.khwhxhllxllmdk.', '.kwhhllllllxmdk.',
        'khhxllhwhllllmek', 'khhlllwkkmllxmek', 'khllxlhkkmllmmek', 'khlllllmmllxmdek', '.klxllllllmmmdek', '.kmllxllxmmmdek.',
        '..kmmllmmmxdek..', '...kkmmmmddkk...', '.....kkkkkk.....', '................'),
    # Wet mud slumped off a shovel, with the specks worth having.
    'anode_slime': (
        '................', '................', '................', '......kkkk......', '....kkhwwhkk....', '...khwwhhllmk...',
        '...khhllgllmdk..', '..khhlllllmmdk..', '..kllsllmmmhmdk.', '.khlllmmmhwhmdk.', '.kllmmmgmmhlmdek', 'khwhmmmmmmmmsdek',
        'klllmmsmmgmmddek', 'kmmmddddddddeeek', '.kkkkkkkkkkkkkk.', '................'),
    # Kiln nodules: round balls, dull, a pore or two.
    'cement_clinker': (
        '................', '...kkkk.........', '..khwhlk..kkk...', '.khwhllmkkhwlk..', '.kwhlxlmkkwhlmk.', '.khllllmdkhlxmk.',
        '.klllmmdk.kmmk..', '..kmmddkkkkkk...', '...kkkkkhwwhlk..', '..kkk.khwhhllmk.', '.khwlkkwhhlllmdk', 'khwhlmkhhlxllmdk',
        'khlxlmkhlllmmddk', 'kllmmdkklmmxddk.', '.kmmdk..kddddk..', '..kkk....kkkk...'),
}


def tint_layers(k) -> None:
    """Items coloured by composition (trtr_gen.tinted_item_model): the ten above are painted as two layers. The platinum
    gauzes keep their sprite, split into a grey body, which the item colour handler tints, and its outline with the
    darkest details, which keeps its own colour."""
    for name, rows in PRODUCTS.items():
        assert len(rows) == 16 and all(len(row) == 16 for row in rows), name
        k['sheet'](f'../item/tint/{name}', k['art']({key: (v, v, v, 255) for key, v in TINTABLE.items()},
                                                    *(''.join(c if c in TINTABLE else '.' for c in row) for row in rows)))
        k['sheet'](f'../item/tint/{name}_outline', k['art'](UNTINTED, *(''.join(c if c in UNTINTED else '.' for c in row) for row in rows)))
    import json
    item_models = k['ROOT'] / 'src/main/resources/assets/trtr/models/item'
    items = k['ROOT'] / 'src/main/resources/assets/trtr/textures/item'
    for path in sorted(item_models.glob('*.json')):
        layers = json.loads(path.read_text(encoding='utf-8')).get('textures', {})
        if layers.get('layer0') != f'trtr:item/tint/{path.stem}' or path.stem in PRODUCTS:
            continue
        src = k['Image'].open(items / f'{path.stem}.png').convert('RGBA')
        body = k['Image'].new('RGBA', (16, 16), (0, 0, 0, 0))
        line = k['Image'].new('RGBA', (16, 16), (0, 0, 0, 0))
        lum = lambda p: (p[0] * 3 + p[1] * 6 + p[2]) / 10
        solid = [(x, y) for y in range(16) for x in range(16) if src.getpixel((x, y))[3] > 0]
        clear = lambda x, y: not (0 <= x < 16 and 0 <= y < 16) or src.getpixel((x, y))[3] == 0
        edge = {(x, y) for x, y in solid if any(clear(x + dx, y + dy) for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)))}
        inner = [p for p in solid if p not in edge]
        mean = sum(lum(src.getpixel(p)) for p in inner) / max(1, len(inner))
        for p in solid:
            pixel = src.getpixel(p)
            if p in edge or lum(pixel) < mean * 0.45:
                line.putpixel(p, pixel)
            else:
                value = max(90, min(255, round(lum(pixel) * 205 / max(1.0, mean))))
                body.putpixel(p, (value, value, value, 255))
        k['sheet'](f'../item/tint/{path.stem}', body)
        k['sheet'](f'../item/tint/{path.stem}_outline', line)


def paint_all(k) -> None:
    for painter in (fluids, life, metals, works, spinning, ghosts, tint_layers):
        painter(k)
