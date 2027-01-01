"""Which items wear, crack and glow, and where: shared by paint_state_textures.py and generate_x_zz_looks_data.py.

BITES and CHIPS list pixels as two hex digits, x then y. BITES are gone once a third of the life is used (the edge has gone
blunt), CHIPS besides when two thirds are (it has broken out). Shapes are shared: a bronze axe breaks where a steel one does.
"""
ALLOYS = ('copper', 'arsenical', 'bronze', 'white_bronze')
CAST = ('pickaxe', 'axe', 'shovel', 'hoe', 'knife', 'sword')
FORGED = ('pickaxe', 'axe', 'shovel', 'hoe', 'knife', 'sword', 'spear', 'chisel', 'file', 'saw')

# shape -> sprites drawn to it
TOOLS = {shape: [f'{metal}_{shape}' for metal in (*(ALLOYS if shape in CAST else ()), 'iron', 'steel')] for shape in FORGED}
TOOLS['hammer'] = ['forging_hammer', 'steel_forging_hammer']
# Heads taken off a worn tool remember its wear (trtr:wear); a cast head never does.
TOOLS |= {f'{shape}_head': [f'{metal}_{shape}_head' for metal in ('iron', 'steel')] for shape in (*FORGED, 'hammer')}
TOOLS |= {name: [name] for name in ('flint_axe', 'flint_knife', 'flint_shovel', 'flint_hoe', 'crude_stone_pickaxe', 'stone_hammer', 'hand_axe',
                                    'flint_scraper', 'flint_spear', 'flint_sickle', 'rough_stone_axe', 'ground_stone_axe', 'copper_chisel', 'iron_sickle')}

BITES = {
    'pickaxe': '31 40 41 42 ec db eb fb', 'axe': '07 09 19 1a', 'shovel': 'f1 e0 e1 f4', 'hoe': '29 39 28 38', 'knife': 'e0 e1 f1 d0 d7',
    'sword': 'e0 f1 e1 c6', 'spear': 'e0 f1 e1', 'chisel': 'c0 d0 e1 d1', 'saw': 'f2 e2', 'hammer': '80 70 bd bc',
    'pickaxe_head': '1c 0b 1b 2b ec db eb fb', 'axe_head': '17 2c 3c 3d', 'shovel_head': '9d 8e 9e ad', 'hoe_head': '1e 2e 1d',
    'knife_head': 'd0 e0 e1 d1 c7', 'sword_head': 'e0 f1 e1 d5', 'spear_head': 'd0 e1 d1', 'chisel_head': 'c0 d0 e1 d1', 'saw_head': 'f2 e2',
    'hammer_head': 'f7 e7',
    'flint_axe': '26 36', 'flint_knife': 'c0 d0 d1 c1 e5', 'flint_shovel': 'a0 b0 b1 a1', 'flint_hoe': '1a 2a 19 29',
    'crude_stone_pickaxe': '12 22 13 d9 e9 f9 e8', 'stone_hammer': 'e5 d5', 'hand_axe': 'c0 d0 d1', 'flint_scraper': '7e 7d',
    'flint_spear': 'f0 e0 f1', 'flint_sickle': '74 84 94 a4 65 75 85 95 66 76 86', 'rough_stone_axe': '06', 'ground_stone_axe': '05 06',
    'copper_chisel': 'd0 e1 d1', 'iron_sickle': '14 24 25',
}
CHIPS = {
    'pickaxe': '50 51 52 60 61 da ea fa f6', 'axe': '17 14 24 29 2a', 'shovel': 'd0 d1 f2 e2 e4 f5', 'hoe': '18 48 27 37 17 47 14', 'knife': 'd1 d2 c7 f2 e2 f3 e3 f4 b9',
    'sword': 'd0 f2 e2 d1 b6 84 a8', 'spear': 'd0 d1 e2 f2 f3 84', 'chisel': 'f2 e2 f3 c1 b1 e3 d2', 'saw': 'e4 d4 f3 a8 b8', 'hammer': '81 71 60 ac ab bb cb db cc',
    'pickaxe_head': '0a 1a 2a da ea fa 84 94', 'axe_head': '27 16 22 32 31 4c 4d', 'shovel_head': '5d 6d 7d 8d 6e 7e 27 37', 'hoe_head': '0d 2d 3d 0c 1c 07',
    'knife_head': 'e2 d2 e3 b7 e4', 'sword_head': 'd0 d1 f2 e2 c5 84 a8', 'spear_head': 'c0 c1 e2 d2 73 83', 'chisel_head': 'f2 e2 f3 c1 b1 e3 d2', 'saw_head': 'e4 d4 f3 a8 b8',
    'hammer_head': 'f6 f8 e8 e6 03 13 12 04 0c 1c 1d',
    'flint_axe': '25 34 44 33 37 47', 'flint_knife': 'e2 d2 e3 d5 b7 a7', 'flint_shovel': '90 91 b2 c4 b4', 'flint_hoe': '09 39 18 28 05 15',
    'crude_stone_pickaxe': '32 31 21 41 d8 f8 e7', 'stone_hammer': 'f8 e8 f9 24 34 23', 'hand_axe': 'c1 b1 e2 d2 d6 c6 1a 2a', 'flint_scraper': '5d 5e ad ae 7c 8d 4d',
    'flint_spear': 'd0 e1 f2 e2 f3 93', 'flint_sickle': 'a5 b5 c5 96 a6 b6 c6', 'rough_stone_axe': '16 14 24 09 19 1a', 'ground_stone_axe': '15 16 13 23 08 18 19',
    'copper_chisel': 'c0 c1 e2 d2 94', 'iron_sickle': '34 13 23 b6 c6 b7',
}

# Fired moulds crack from the heat of the metal, one pour after another (the bell mould is broken open at the first).
MOLDS = [f'{shape}_mold' for shape in ('ingot', 'pickaxe', 'axe', 'shovel', 'hoe', 'knife', 'sword', 'plate', 'coin')]
FACE_CRACKS = ('a1 a2 93 94 a5', '5d 5c 6b 6a c4 b5 d9 ca')

# Everything com.trtr.forge.HotItem: can be heated, and then shows it. The steel sprites have the same shapes.
FORGINGS = ['iron_bloom', 'iron_scrap', 'wrought_iron_bar', 'iron_plate', 'iron_pipe', 'iron_nails', 'iron_chain',
            *(f'iron_{kind}_head' for kind in (*FORGED, 'hammer', 'crossbow')),
            'iron_helmet_bowl', 'iron_breastplate', 'iron_cuisses', 'iron_sabatons', 'iron_wire']
