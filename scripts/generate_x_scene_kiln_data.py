"""The pottery kiln's screen (scene.KilnMenu, scene.client.KilnScreen): what the inspect key says about each part."""
from trtr_gen import lang

lang({'screen.trtr.kiln.' + key: value for key, value in {
    'slot': ('空窑位', 'Empty shelf'),
    'slot.raw': ('还没烧成', 'Not fired yet'),
    'slot.soaking': ('正在保温，已烧 %s%%', 'Soaking, %s%% done'),
    'slot.cracks': ('还通红，硬掏会裂掉四分之一', 'Still glowing: pulled out now, a quarter of them crack'),
    'slot.hot': ('还烫，这件不怕急冷，可以取', 'Still hot, but sudden cold does not hurt it: take it if you like'),
    'slot.ready': ('可以取', 'Ready to take'),
    'slot.airless': ('这件要见空气才烧得成，风门关着，窑里没有空气', 'This needs air to fire, and with the damper shut there is none in the kiln'),
    'slot.endless': ('够热了就一直起变化，烧多久看你要多少', 'It goes on changing for as long as it is hot enough: how long is up to you'),

    'fire': ('火膛', 'Firebox'),
    'fire.stoke': ('火膛 · 添燃料', 'Firebox · add fuel'),
    'fire.add': ('火膛 · 添%s', 'Firebox · add %s'),
    'fire.light': ('火膛 · 点火', 'Firebox · light it'),

    'fire.torch': ('拿着火把点这里就着，火把不会用掉。柴放多了，空手右键拿回来', 'Touch it with a torch to light it; the torch is not used up. Too much fuel in? Take it back with an empty-handed right click'),

    'ash': ('灰堆', 'Ash heap'),
    'ash.ready': ('能掏出 %s 份草木灰', '%s wood ash to rake out'),
    'ash.short': ('还不够一份。%s 份木柴攒一份', 'Not enough for one yet: it takes %s pieces of firewood'),

    'vent': ('风门 · %s', 'Damper · %s'),
    'vent.0': ('封火', 'shut'),
    'vent.1': ('半开', 'half open'),
    'vent.2': ('平常', 'normal'),
    'vent.3': ('全开', 'wide open'),
    'vent.note': ('上下拖动，共四档。开大烧得更热也更费柴', 'Drag it up and down, four settings. Wider burns hotter and uses more fuel'),
    'vent.none': ('风门 · 没装', 'Damper · none fitted'),
    'vent.none.note': ('拿一扇风门贴着窑的侧面放，或者叠进窑顶的烟囱，装上就能在这里拖',
                       'Set a furnace damper against the side of the kiln or in its chimney, and it can be worked from here'),

    'scale': ('火色标尺 · %s', 'Fire colours · %s'),
    'scale.now': ('现在%s', 'Now: %s'),
    'chimney': ('烟囱 · %s 节', 'Chimney · %s high'),
    'chimney.note': ('在世界里往窑顶上叠。越高抽风越急，窑越热，柴也烧得越快；一节比一节添得少', 'Build it up on top of the kiln, out in the world. The taller it is the harder it draws: a hotter kiln that burns its wood faster, each block adding less than the last'),

    'empty': ('窑是空的', 'The kiln is empty'),
    'done': ('已烧成，可以取', 'Fired and ready to take'),
    'done.cooling': ('已烧成。再等约 %s，砖就不怕裂', 'Fired. In about %s the bricks can come out without cracking'),
    'ready.endless': ('约 %s后到火候，往后烧多久就变多少', 'Up to heat in about %s; after that, the longer it burns the further it goes'),
    'bricks': ('砖', 'bricks'),
    'try.dry': ('把木柴晾干', 'dry the firewood first'),
    'try.lower_shelf': ('把要大火的挪到下面那层', 'move what needs the hotter fire to the lower shelf'),
    'try.charcoal': ('换木炭', 'burn charcoal'),
    'try.open': ('开大风门', 'open the damper'),
    'try.chimney': ('加烟囱', 'build up the chimney'),
    'try.damper': ('装一扇风门开到最大', 'fit a damper and open it wide'),
    'try.firewood': ('换木柴', 'burn firewood'),
    'try.shut': ('关小风门', 'close the damper a little'),
    'try.damper_shut': ('装一扇风门关小', 'fit a damper and close it a little'),
    'try.lower': ('拆掉一节烟囱', 'take a block off the chimney'),
}.items()})
# What a trial firing (process.FurnaceTrial) comes to, in words: shared by the screens of every furnace (scene.client.TrialWords).
lang({'trial.trtr.' + key: value for key, value in {
    'ready': ('约 %s烧成', 'Done in about %s'),
    'ready_cool': ('约 %s烧成，约 %s后取%s不会裂', 'Done in about %s; after about %s the %s can come out without cracking'),
    'short': ('还缺 %s 份%s。加够后约 %s烧成', '%s more %s wanted. With that it is done in about %s'),
    'too_cool': ('这样烧只到%s，还差一截。加%s没有用，%s', 'This fire only gets to %s, short of what is needed. More %s will not help: %s'),
    'too_cool_at_best': ('这样烧只到%s。这种炉子怎么改也烧不到要的火色，得换大的、封得严的',
                         'This fire only gets to %s. Nothing done to this kind of furnace makes it hot enough: it takes a bigger, tighter one'),
    'long': ('火色够了（%s），可这一窑吃热太多，%s添满了也烧不透：烧着接着添，压风箱，或者少装些',
             'Hot enough (%s), but this load drinks heat: a hearth full of %s will not see it through. Keep feeding the fire, use bellows, or load less'),
    'too_hot': ('这样烧到%s，过了头：里头有的东西只在%s上下烧得成。%s', 'This fire gets to %s, which is too much: part of this load only works at about %s. Try: %s'),
    'no_air': ('闷着烧，炉里见不到空气，有的东西烧不成。把风门开大', 'The fire is smothered and there is no air in the furnace, which part of this load needs. Open the damper'),
    'comma': ('、', ', '),
    'or': ('或', ' or '),
    'seconds': ('%s 秒', '%s s'),
    'minutes': ('%s 分钟', '%s min'),
    'minutes_seconds': ('%s 分 %s 秒', '%s min %s s'),
}.items()})
print('Kiln screen data generated.')
