"""The barge (docs/018 solid logistics, com.trtr.barge): item, the two half models BargeClient draws, translations."""
from model_kit.fire import Model
from trtr_gen import item_model, lang, shaped, shapeless, tag, unlock

# ---- recipes
shaped('barge', ['PGP', 'PPP', 'LLL'], {'P': '#minecraft:planks', 'G': 'pitch_glue', 'L': '#minecraft:logs'})
unlock('barge', 'pitch_glue')
# The tow line and the halter; vanilla asks for slime.
shapeless('lead_from_cable', ['cable', 'minecraft:stick'], output='minecraft:lead')
unlock('lead_from_cable', 'cable')
item_model('barge')

# A lead can be made fast to the mooring post.
tag('block', 'fences', ['trtr:mooring_post'], 'minecraft')


# ---- models: half of the barge, from amidships (z = 0) to the bow (z = 32), about x = 8. Drawn twice.
def cells(lo, hi):
    """lo..hi cut where the texture starts anew."""
    edges = [lo] + [edge for edge in (-16, 0, 16, 32) if lo < edge < hi] + [hi]
    return list(zip(edges, edges[1:]))


def big(m, a, b, tex, only='nsewud', **faces):
    """A box larger than a texture, in pieces; only its outside has faces."""
    for x0, x1 in cells(a[0], b[0]):
        for z0, z1 in cells(a[2], b[2]):
            outer = ''.join(side for side, edge in (('w', x0 == a[0]), ('e', x1 == b[0]), ('n', z0 == a[2]), ('s', z1 == b[2]), ('u', True), ('d', True))
                            if edge and side in only)
            if outer:
                m.box(x0, a[1], z0, x1, b[1], z1, tex, only=outer, **faces)


HULL, DECK, RIM = 'barge_hull', 'mech_oak_boards', 'mech_dark_boards'
m = Model(HULL)
big(m, (-7, 0, 0), (23, 3, 22), HULL, only='sewud', u=RIM)  # bottom; its upper side is the floor of the hold
for x0, x1, inner in ((-7, -3, 'e'), (19, 23, 'w')):  # sides, the deck running along them
    big(m, (x0, 3, 0), (x1, 9, 22), HULL, only='ewu', u=DECK, **{inner: RIM})
big(m, (-3, 3, 17), (19, 9, 22), HULL, only='nu', u=DECK, n=RIM)
big(m, (-5, 1.5, 22), (21, 9, 27), HULL, only='ewsud', u=DECK)  # the bow, raked in three steps
big(m, (-2, 4, 27), (18, 9, 31), HULL, only='ewsud', u=DECK)
for x0, x1 in ((-7.4, -5.8), (21.8, 23.4)):  # gunwale
    big(m, (x0, 7.6, 0), (x1, 10.4, 22.4), RIM, only='ewsud')
big(m, (-5.4, 7.6, 22), (-3.8, 10.4, 27.4), RIM, only='ewsud')
big(m, (19.8, 7.6, 22), (21.4, 10.4, 27.4), RIM, only='ewsud')
big(m, (-2.4, 7.6, 29.8), (18.4, 10.8, 31.4), RIM)
for x0, x1 in ((-4, -3), (19, 20)):  # hatch coaming
    big(m, (x0, 9, 0), (x1, 12, 18), RIM, only='ewsu')
big(m, (-3, 9, 17), (19, 12, 18), RIM, only='nsu')
m.box(6, 9, 24, 10, 13.6, 26, 'fire/oak_upright').box(4.4, 11.4, 24.4, 11.6, 12.6, 25.6, 'trim:wrought')  # the towing bitt
m.write('barge_half')

# What lies in the hold when there is anything: crates below, sacking lashed over them.
m = Model('mech_canvas')
big(m, (-2.6, 6, 0), (18.6, 13, 16.6), 'mech_canvas', only='ewsu')
big(m, (0, 13, 0), (16, 15.4, 13), 'mech_canvas', only='ewsu')
for z in (4, 11):
    big(m, (-2.8, 6, z), (18.8, 13.2, z + 0.8), 'mech_rope_coil', only='ewnsu')
    big(m, (-0.2, 13.2, z), (16.2, 15.6, z + 0.8), 'mech_rope_coil', only='ewnsu')
m.write('barge_half_load')

lang({
    'item.trtr.barge': ('驳船', 'Barge'), 'entity.trtr.barge': ('驳船', 'Barge'),
    'container.trtr.barge_fore': ('驳船前舱', 'Barge, Fore Hold'), 'container.trtr.barge_aft': ('驳船后舱', 'Barge, After Hold'),
    'tooltip.trtr.barge': ('放在水上，两格宽的水道就能走。划不动：用拴绳拖，或顺水漂；潜行右键开舱',
                           'Floats in a channel two blocks wide. It cannot be rowed: tow it with a lead or let it drift; sneak-use opens the holds'),
    'message.trtr.barge_needs_water': ('驳船要放在水上', 'A barge has to be launched on water'),
    'message.trtr.barge_no_room': ('水道太窄：驳船要两格宽', 'Too narrow: a barge needs two blocks of width'),
    'message.trtr.barge_hitched': ('%s 拖着这条驳船', '%s is towing this barge'),
})
print('Barge generated.')
