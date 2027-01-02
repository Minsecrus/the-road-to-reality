"""Optional integrations (docs/028): translations for the JEI/EMI process categories, their condition lines,
and the Jade tooltips. No recipes, models or tags: the integrations only display what other modules register."""
import json

from trtr_gen import ROOT, lang, write

T = {}

# ---- category titles (JEI and EMI share them)
for key, zh, en in [
    ('knapping', '打制', 'Knapping'),
    ('kiln', '陶窑：烧成、焙烧、退火', 'Kiln: Firing, Roasting, Annealing'),
    ('charcoal_heap', '柴堆烧炭', 'Charcoal Heap'),
    ('dressing', '碎矿与淘洗', 'Crushing and Washing'),
    ('ore_dressing', '选矿：手选、破碎、重选、磁选、浮选、堆烧', 'Ore Dressing: Picking, Crushing, Gravity, Magnetic, Flotation, Heap Roasting'),
    ('crucible', '坩埚熔炼', 'Crucible Smelting'),
    ('casting', '压范与浇铸', 'Moulds and Casting'),
    ('cold_working', '冷锻', 'Cold Working'),
    ('tool_assembly', '组装工具', 'Tool Assembly'),
    ('bronze', '青铜与锡', 'Bronze and Tin'),
    ('forging', '锻打', 'Forging'),
    ('carburising', '渗碳', 'Carburising'),
    ('quench_temper', '淬火与回火', 'Quenching and Tempering'),
    ('lime', '石灰：煅烧、消化、砂浆', 'Lime: Burning, Slaking, Mortar'),
    ('glass', '玻璃', 'Glass'),
    ('machining', '捣矿、磨、锯、抽真空', 'Stamping, Milling, Sawing, Exhausting Lamps'),
    ('woodworking', '木工', 'Woodworking'),
    ('tanning', '鞣皮', 'Tanning'),
    ('handwork', '零活：蘸锡、熬酱、漂白', 'Handwork: Tinning, Preserving, Bleaching'),
    ('rock_breaking', '破岩', 'Rock Breaking'),
    ('reaction', '反应', 'Reactions'),
    # M4
    ('coking', '炼焦', 'Coking'),
    ('blast_furnace', '鼓风炉', 'Blast Furnace'),
    ('steelmaking', '炼钢', 'Steelmaking'),
    ('rolling', '轧制', 'Rolling'),
    ('machine_tools', '机床', 'Machine Tools'),
    ('acid_works', '酸', 'Acid Works'),
    ('alkali_works', '碱', 'Alkali Works'),
    ('cement', '水泥与混凝土', 'Cement and Concrete'),
    ('electrolysis', '电解', 'Electrolysis'),
    ('electric_heat', '电热与电弧', 'Electric Heat and Arc'),
    ('synthesis', '合成与轻金属', 'Synthesis and Light Metals'),
    # after electricity
    ('organic', '煤焦油：分馏、染料、药、电木', 'Coal Tar: Fractions, Dyes, Medicine, Bakelite'),
]:
    T[f'compat.trtr.category.{key}'] = (zh, en)
    # EMI looks its category names up under this key when a plugin does not override getName.
    T[f'emi.category.trtr.{key}'] = (zh, en)

# ---- shared words
T.update({
    'compat.trtr.word.equation_unknown': ('（方程式未知：两边物质的化学式还没认全）', '(equation unknown: not every formula on both sides is known yet)'),
    'compat.trtr.separator': ('、', ', '),
    'compat.trtr.word.below_red': ('还没烧红', 'below red heat'),
    'compat.trtr.word.scalding': ('烫手', 'scalding hot'),
})

# ---- condition lines: compat.trtr.cond.<key>
COND = {
    'time_seconds': ('历时约 %s 秒', 'Takes about %s s'),
    'melt_above': ('金属在 %s 以上熔化', 'The metal melts above %s'),
    # knapping
    'knap_chips': ('敲去 %s 格，留下 %s 格的形状', 'Chip away %s cells, leaving the %s-cell shape'),
    'knap_byproduct': ('敲下来的边角料还能出一件小东西', 'The offcuts yield a small extra piece'),
    'knap_edge': ('只能从边缘或已敲开处下手', 'Chips must start from an edge or an opened cell'),
    'knap_ruin': ('敲掉形状里的一格，这块燧石就废了', 'Removing a cell of the shape ruins the flint'),
    # kiln
    'kiln_fire': ('烧成：窑温 %s 以上，保温 %s 秒', 'Firing: kiln at %s or hotter, soak %s s'),
    'kiln_roast': ('焙烧：窑温 %s 以上，保温 %s 秒', 'Roasting: kiln at %s or hotter, soak %s s'),
    'kiln_anneal': ('退火：窑温 %s 以上，保温 %s 秒，冷锻硬化消除', 'Annealing: kiln at %s or hotter, soak %s s; work hardening is removed'),
    'kiln_fuel': ('陶窑烧%s即可', 'A kiln burning %s is hot enough'),
    'kiln_fuel_chimney': ('陶窑烧%s，烟囱至少 %s 节', 'Kiln burning %s with a chimney of at least %s'),
    'kiln_needs_masonry': ('陶窑到不了这个温度，要用砌筑的大窑', 'A clay kiln cannot get this hot; use a masonry kiln'),
    'kiln_fumes': ('冒毒烟：烟囱不足 %s 节时，%s 格内伤人', 'Toxic fumes: without a %s-block chimney they harm anyone within %s blocks'),
    # charcoal heap
    'heap_ignite': ('点燃柴堆后把它盖严', 'Light the stack, then cover it'),
    'heap_sealed': ('六面盖严', 'Covered on all six sides'),
    'heap_open': ('有 %s 面敞着：进气多，烧掉的也多', '%s open faces: more air, more wood burnt away'),
    'heap_burnt_out': ('烧成了灰，什么也不剩', 'Burns to ash; nothing is left'),
    # dressing
    'crush_hammer': ('矿块放在石头上用石锤敲；或一手石锤、一手矿块，右键', 'Lay the ore on a rock and strike it with the hammer; or hammer in one hand, ore in the other, and use'),
    'crush_keeps_composition': ('成分原样带到碎矿上', 'The crushed ore keeps the chunk\'s composition'),
    'wash_at_water': ('筛子搁进水里，倒进碎矿空手摇；或一手筛子、一手碎矿，对着水右键', 'Set the sieve in water, tip in the ore and shake it empty-handed; or sieve in one hand, ore in the other, and use on water'),
    'wash_by_density': ('重的矿物留下，轻的脉石冲走；一样重的杂质洗不掉', 'Heavy minerals stay, light gangue washes away; equally heavy impurities remain'),
    # ore dressing
    'dress_hand_pick': ('在分拣台上手选：挑掉约 %s%% 的脉石，矿物只损失约 %s%%', 'Hand pick on the sorting table: about %s%% of the gangue goes, only about %s%% of the mineral is lost'),
    'dress_hand_pick_once': ('一块矿只能选一遍', 'A chunk can only be picked once'),
    'dress_mortar': ('在研钵里捣到%s', 'Pound in the mortar to %s'),
    'dress_crush_to': ('碎到%s', 'Crushes to %s'),
    'dress_liberation': ('这种矿要碎到%s才解离；没解离的分不干净', 'This ore is liberated at %s; coarser feed separates poorly'),
    'dress_pan': ('一手淘金盘，一手矿料，对着水右键；只留密度 %s 以上的', 'Pan in one hand, ore in the other; use on water. Only minerals denser than %s stay'),
    'dress_kept': ('重矿物留下约 %s%%，轻的也混进约 %s%%', 'Keeps about %s%% of the heavy minerals and lets about %s%% of the light ones through'),
    'dress_sluice': ('流水的溜槽，至少 %s 节才有十足效果，每份料 %s 秒；精矿留在槽里，尾矿从末端流出', 'A sluice in running water, at least %s segments for full effect, %s s per portion; concentrate stays in the riffles, tailings leave at the end'),
    'dress_cut': ('密度分界 %s', 'Density cut %s'),
    'dress_cut_adjustable': ('潜行空手右键调分界，可以把两种重矿物分开', 'Sneak-use with an empty hand to move the cut and part two heavy minerals'),
    'dress_flotation': ('只收细粒：硫化矿物留下约 %s%%，其余只留约 %s%%', 'Fine grain only: keeps about %s%% of the sulfides and about %s%% of the rest'),
    'dress_reagent': ('一份药剂够浮选 %s 份矿', 'One reagent dose floats %s portions'),
    'dress_magnetic': ('磁性矿物吸走约 %s%%，其余只带走约 %s%%', 'Pulls out about %s%% of the magnetic minerals and about %s%% of the rest'),
    'dress_magnetic_power': ('耗电 %s W；没有电网时红石信号顶替', 'Draws %s W; a redstone signal stands in until there is a grid'),
    'dress_roast_heap': ('矿和木柴堆在露天点燃，一堆最多 %s 件，烧约 %s 秒', 'Pile ore and firewood in the open and light it: up to %s pieces a heap, about %s s'),
    'dress_roast_incomplete': ('堆烧只脱掉约 %s%% 的硫，剩下的进窑再焙', 'A heap drives off only about %s%% of the sulfur; finish the rest in a kiln'),
    'dress_roast_open_air': ('必须露天', 'It must be open to the sky'),
    'dress_roast_fumes': ('冒刺鼻的黄烟，别站在下风', 'It gives off choking yellow fumes; stay out of them'),
    # crucible
    'crucible_lid_closed': ('盖着盖，鼓风', 'Lid closed, bellows working'),
    'crucible_under_carbon': ('炭不够：一部分铜留在渣里', 'Too little charcoal: some copper stays in the slag'),
    'crucible_over_carbon': ('炭过量：坩埚里剩着炭', 'Too much charcoal: carbon is left in the crucible'),
    'crucible_balanced': ('炭量正好', 'The charcoal is just enough'),
    'crucible_iron_pickup': ('矿里的铁也被炭还原出来混进了铜：出的是粗铜', 'Carbon also reduces iron from the ore into the copper: the result is crude copper'),
    'crucible_refine': ('熔化后开盖吹炼约 %s 秒：铁先烧进渣里，铜就够锭的成色', 'Once molten, open the lid for about %s s: the iron burns into the slag and the copper reaches ingot grade'),
    'crucible_refine_loss': ('吹过头铜也会烧损；吹完扒渣再浇', 'Blow too long and copper burns away too; skim the slag before pouring'),
    # casting
    'mold_press': ('一手范坯，一手样板，右键压出生范', 'Mould blank in one hand, pattern in the other; use to press a raw mould'),
    'mold_carve': ('没有样板就单拿范坯右键，照着轮廓刻', 'Without a pattern, use the blank alone and carve along the outline'),
    'mold_fire': ('生范要进窑烧过才能用', 'The raw mould must be fired in a kiln'),
    'cast_melt': ('坩埚里要有 %s 锭的金属液', 'Needs %s ingots\' worth of melt in the crucible'),
    'cast_mold_uses': ('一只陶范能浇 %s 次', 'A mould lasts %s pours'),
    # cold working
    'cold_work_blows': ('最多冷锻 %s 次，每次更硬一点', 'Up to %s blows, each a little harder'),
    'cold_work_crack': ('再锤就裂成粗铜，只能回炉', 'One more blow cracks it into crude copper for remelting'),
    'cold_work_anneal': ('进窑退火后可以重新锻，不用烧红', 'Anneal in a kiln to work it again; it need not glow'),
    # tool assembly
    'assembly_keeps_material': ('工具头的材质带到成品上', 'The head\'s material carries over to the tool'),
    'assembly_durability': ('耐久按材质算', 'Durability follows the material'),
    # bronze
    'bronze_cast_ingot_mold': ('熔化后用锭范浇出', 'Once molten, pour into an ingot mould'),
    'bronze_harder': ('比纯铜硬', 'Harder than pure copper'),
    'bronze_work_limit': ('还能冷锻 %s 次', 'Can still be cold worked %s times'),
    'bronze_brittle': ('锡太多：发脆，不能冷锻', 'Too much tin: brittle, cannot be cold worked'),
    # forging
    'forge_consolidate': ('在焊合温度下锤约 %s 次，把渣挤出去', 'About %s blows at welding heat squeeze the slag out'),
    'forge_weld_heat': ('焊合温度：%s，再高就过烧', 'Welding heat: %s; any hotter and it burns'),
    'forge_pile': ('先把 %s 条在焊合温度（%s 以上）锻合成一块', 'First weld %s bars into one piece at welding heat (%s or hotter)'),
    'forge_strikes': ('锤法：%s', 'Blows: %s'),
    'forge_heat': ('锻造温度：%s 到 %s；凉了只会硬化', 'Forging heat: %s to %s; a cold piece only hardens'),
    'forge_finish': ('蹲下轻敲定形', 'Sneak and tap to finish'),
    'forge_finish_weld': ('在焊合温度（%s 以上）蹲下轻敲定形', 'Sneak and tap at welding heat (%s or hotter) to finish'),
    'forge_alternative': ('定形得到的是同形的另一件，再定形一次改成这件', 'Finishing first gives the other piece of the same shape; finish again for this one'),
    # carburising
    'carburise_soak': ('装盒进窑，%s 以上累计保温 %s 秒', 'Packed in its box, soak in a kiln at %s or hotter for %s s in total'),
    'carburise_depth': ('渗层：%s', 'Case: %s'),
    'carburise_fold': ('表里不匀（泡钢），折叠锻打后才均匀', 'Uneven case (blister steel); fold and weld to even it out'),
    'carburise_cracked': ('渗过头：开裂成碎铁', 'Overdone: it cracks into scrap'),
    'carburise_catalyst': ('装盒时加%s，渗得更快', 'Packing it with %s speeds the process'),
    # quench and temper
    'quench_medium': ('淬入%s', 'Quench in %s'),
    'quench_from': ('工件要烧到 %s 以上', 'The piece must be at %s or hotter'),
    'quench_may_crack': ('高碳钢可能淬裂', 'High-carbon steel may crack'),
    'quench_gentle': ('不会淬裂，硬度略低', 'Never cracks; slightly less hard'),
    'quench_then_temper': ('淬硬后很脆，要回火', 'Brittle after hardening; temper it'),
    'quench_no_hardening': ('只是冷却，不变硬', 'It only cools; no hardening'),
    'temper_reheat': ('把淬过的工件重新加热到回火色：%s', 'Reheat the hardened piece to temper colour: %s'),
    'temper_at': ('约 %s', 'About %s'),
    'temper_hard': ('保住硬度，仍然偏脆', 'Keeps its hardness, still rather brittle'),
    'temper_balanced': ('硬度与韧性折中', 'A balance of hardness and toughness'),
    'temper_tough': ('最韧，硬度降得多', 'Toughest, at a cost in hardness'),
    # lime
    'lime_burn': ('砌筑窑里烧到 %s 以上，保温 %s 秒', 'Burn in a masonry kiln at %s or hotter, soak %s s'),
    'lime_dead_burnt': ('烧到 %s 就烧死了，不再出石灰', 'At %s it is dead-burnt and yields no lime'),
    'lime_keep_dry': ('生石灰遇水发热，要干着存放', 'Quicklime heats up when wet; keep it dry'),
    'lime_slake': ('先往消化坑里加水，再投生石灰；%s 格内会被烫到', 'Fill the pit with water, then add quicklime; it scalds within %s blocks'),
    'lime_fresh': ('马上取出是新石灰膏（陈伏要 %s 秒）', 'Taken at once it is fresh putty (ageing takes %s s)'),
    'lime_aged': ('在坑里陈伏 %s 秒后取出是石灰膏', 'Left to age %s s in the pit it becomes lime putty'),
    'mortar_apply': ('拿着砂浆右键砌好的砖', 'Use the mortar on laid bricks'),
    'mortar_cures': ('在空气里慢慢硬化，约 %s 秒', 'Hardens slowly in air, about %s s'),
    'mortar_hydraulic': ('水硬砂浆立刻凝结（硬化约 %s 秒的是气硬的）', 'Hydraulic mortar sets at once (air lime takes about %s s)'),
    # glass
    'glass_melt': ('玻璃窑 %s 以上熔化，澄清 %s 秒', 'Melt in a glass furnace at %s or hotter, fine for %s s'),
    'glass_result': ('得到%s，%s', 'Gives %s, %s'),
    'glass_never_fines': ('炉子再热也澄清不了：%s', 'No furnace heat will fine it: %s'),
    'glass_unworkable': ('这种料吹不成器', 'This melt cannot be blown'),
    'glass_blow': ('吹管挑料后按住吹：%s 秒到 %s 秒之间壁厚均匀', 'Gather with the blowpipe and hold: between %s s and %s s the wall is even'),
    'glass_unannealed': ('刚吹成的制品没有退火，会自己炸裂', 'Fresh ware is unannealed and may shatter by itself'),
    'glass_anneal': ('退火窑 %s 以上保温 %s 秒', 'Soak in an annealing oven at %s or hotter for %s s'),
    'glass_anneal_oven': ('退火窑最高只到 %s', 'An annealing oven reaches %s at most'),
    'glass_cylinder': ('圆筒在退火窑里摊平成 %s 块窗玻璃', 'A cylinder flattens into %s window panes'),
    # machines
    'machine_kind': ('设备：%s', 'Machine: %s'),
    'machine_power': ('耗功 %s W，满功率每件 %s 秒', 'Draws %s W; %s s per piece at full power'),
    'machine_slow': ('动力不足时变慢，太少就停转', 'Runs slower when underpowered and stalls when starved'),
    'woodworking_bench': ('在木工台上选定图样，材料从背包里扣', 'Pick the pattern at the woodworking bench; materials come from your inventory'),
    'quern': ('手推石磨盘：放一份料，空手右键摇着磨', 'On the hand quern: put a piece in and turn it with an empty hand'),
    # tanning
    'tan_bath': ('鞣池里先倒水，再下这份料；一池泡 %s 张，用一批就乏', 'Fill the pit with water, then add this; a bath soaks %s hides and is spent after one batch'),
    'tan_water': ('倒一池清水就行', 'A pit of clean water is enough'),
    'tan_days': ('泡 %s 个游戏日', 'Soak %s game days'),
    'tan_rinse': ('放进去马上能取', 'Ready at once'),
    # handwork
    'tin_dip': ('坩埚炉里化着锡（≥%s%%），开着盖，拿着它对炉口点一下', 'Molten tin (at least %s%%) in an open crucible furnace: use the piece on the furnace'),
    'tin_dip_uses': ('一锭锡蘸 %s 件', 'One ingot of tin does %s pieces'),
    'preserve_grid': ('在 2×2 合成格里做，锅留下', 'Made in the 2×2 grid; the pot stays'),
    'preserve_verdigris': ('没挂锡的铜锅溶出铜绿，吃了反胃中毒', 'Bare copper gives off verdigris: eating it sickens and poisons'),
    'peroxide_bleach': ('拿着它对装过氧化氢的容器点一下；一件用掉 %s mol', 'Use it on a vessel of hydrogen peroxide; each piece takes %s mol'),
    'grinder_wheel': ('拿一份碳化硅（≥%s mol）对磨床点一下，换上砂轮，磨得快 %s 倍', 'Use silicon carbide (at least %s mol) on the grinder to fit the wheel; it grinds %s times as fast'),
    # rock breaking
    'rock_reference': ('以普通石头为例；越硬的岩石越费事', 'Figures are for ordinary stone; harder rock takes more'),
    'rock_hammer': ('锤击岩面约 %s 次', 'About %s hammer blows on the face'),
    'rock_damage_stays': ('裂纹不会愈合，各种办法可以接着用', 'Cracks never heal, so methods can be combined'),
    'rock_wedge_needs_crack': ('木楔只能打进已有细纹的岩石', 'A wedge only goes into rock that already shows fine cracks'),
    'rock_wedge': ('再打约 %s 根就裂开', 'About %s more wedges split it'),
    'rock_wedge_layered': ('有层理的岩石沿层裂下石坯', 'Layered rock splits along its bedding into a stone blank'),
    'rock_fire_heat': ('贴着岩面烧火，约 %s 秒后岩石%s', 'Burn a fire against the face; after about %s s the rock is %s'),
    'rock_fire_quench': ('每轮烧 %s 秒再泼水，约 %s 轮碎裂', 'Burn %s s then douse with water; about %s rounds break it'),
    'rock_fire_air': ('不泼水、等它自己凉，效果只有三分之一', 'Left to cool in air it is a third as effective'),
    'rock_fire_steam': ('泼水时 %s 格内有蒸汽烫人', 'Dousing throws scalding steam within %s blocks'),
    'rock_blast_charge': ('炮眼里最多装 %s 份药、%s 格引线，每格烧 %s 秒', 'A hole takes up to %s charges and %s fuse; each fuse burns %s s'),
    'rock_blast_radius': ('一份药炸碎 %s 格内的石头，装满 %s 格', 'One charge shatters stone within %s blocks, a full hole within %s'),
    'rock_blast_unconfined': ('摊在表面的药只有五分之一的劲', 'Powder lying on the surface has a fifth of the force'),
    'rock_blast_dud': ('可能哑炮；哑炮 %s 秒内别碰', 'It may misfire; leave a dud alone for %s s'),
    # reactions
    'reaction_id': ('%s', '%s'),
    'reaction_equation': ('%s', '%s'),
    'reaction_above': ('%s 以上发生', 'Proceeds at %s or hotter'),
    'reaction_below': ('%s 以下发生', 'Proceeds below %s'),
    'reaction_between': ('%s 到 %s 之间发生', 'Proceeds between %s and %s'),
    'reaction_any_temperature': ('任何温度都发生', 'Proceeds at any temperature'),
    'reaction_catalyst': ('催化剂：%s', 'Catalyst: %s'),
    'reaction_site': ('发生地：%s', 'Where: %s'),
    # M4: one line per device
    'coking_covered': ('点着后上面和四周盖严，没盖严就烧光', 'Light it, then cover top and sides; uncovered it burns away'),
    'coking_byproducts': ('每块煤另出煤气 %s mol、焦油 %s mB、氨 %s mol（要挨着冷凝器）',
                          'Each coal also gives %s mol gas, %s mB tar and %s mol ammonia (set a condenser beside it)'),
    'blast_coke_rate': ('焦比：冷风 %s，热风 %s', 'Coke rate: %s cold blast, %s hot blast'),
    'blast_basicity': ('碱度 CaO/SiO₂ 保持 1.0～1.3，偏了丢铁或冻炉', 'Keep basicity 1.0-1.3 or lose iron or freeze the hearth'),
    'puddle': ('每锭人工搅 %s 秒，碳烧到 0.05%%', 'Stir %s s an ingot; carbon burns down to 0.05%%'),
    'converter_blow': ('活塞鼓风机底吹：硅锰期、碳期，火焰骤落即终点', 'Bottom-blown by a piston blower: silicon, then carbon; the flame drops at the end point'),
    'hearth_slow': ('慢而可控：取样勺看成分，加赤铁矿立刻脱碳', 'Slow and controllable: sample with the spoon; hematite decarburises at once'),
    'rolling_hot': ('坯料要 1100 K 以上，3 秒 1 件', 'Stock above 1100 K; one piece in 3 s'),
    'rolling_clean': ('坯料要 1100 K 以上且夹渣不超过 1%%', 'Stock above 1100 K with no more than 1%% slag'),
    'machine_seconds': ('脚踏：踩一下顶 %s 秒', 'Treadle: each tread counts %s s'),
    'machine_watts': ('接轴 %s W，8 秒 1 件', 'Shaft-driven at %s W; one piece in 8 s'),
    'bell_jar': ('水封上点燃 %s 秒，得 %s mol 稀酸', 'Burn %s s over a water seal for %s mol of weak acid'),
    'lead_chamber': ('室酸封顶 %s%%；两座回收塔把硝耗降到百分之一', 'Chamber acid tops out at %s%%; the two towers cut the nitre tenfold'),
    'contact_window': ('%s～%s K 的窗口里过催化剂', 'Pass the catalyst between %s and %s K'),
    'vanadium_slag': ('磁铁矿炼的铁水，炉里不加石灰，吹过硅锰期出钢，倒出的渣就是', 'Iron smelted from magnetite, blown past the silicon period without lime: the slag poured off is it'),
    'vanadium_soda': ('渣里 1 mol 钒尖晶石配 1 mol 纯碱', 'One mol of soda for each mol of coulsonite in the slag'),
    'vanadium_leach': ('在窑里烧；熟料水浸，钒进水，铁红沉底', 'Fired in a kiln; steeped, the clinker gives its vanadium to the water and leaves iron red'),
    'vanadium_precipitate': ('熟料的清液舀进陶缸加铵盐，浑液过滤布架或倒进沉降槽，刮出沉淀', 'Ladle the clear liquor of the clinker into a stoneware vat and add ammonium salt; filter the cloudy liquor or let it stand in a settling tank, then scrape out the precipitate'),
    'vanadium_catalyst': ('沉淀入窑 ≥%s K 烧成五氧化二钒，每 %s mol 出一份', 'Fire the precipitate past %s K to vanadium pentoxide; every %s mol makes one'),
    'deacon_window': ('氯化铜床在 %s～%s K；总有三成氯化氢穿过去', 'The cupric-chloride bed between %s and %s K; a third of the acid gas passes'),
    'nitre_bed': ('沤 %s 个游戏日成硝土', 'Ripens to nitre earth in %s game days'),
    'leblanc': ('芒硝配石灰石和煤 ≥1150 K 成黑灰，浸取出纯碱', 'Salt cake, limestone and coal past 1150 K make black ash; steep for the soda'),
    'solvay': ('氨盐水通 CO₂，低于 %s K 才析出小苏打', 'Carbonate the ammoniacal brine below %s K or nothing drops'),
    'bleach': ('氯气进室，熟石灰低于 %s K 才吃得下', 'The lime takes the chlorine only below %s K'),
    'cement_kiln': ('回转窑 %s W、每份 %s 秒；游离石灰不得超过 5%%', 'Rotary kiln at %s W, %s s a charge; free lime at most 5%%'),
    'concrete_cures': ('模板里浇筑，%s 秒硬化', 'Pour into formwork; hardens in %s s'),
    'cell_energy': ('槽压 %s V，每 mol 产品 %s mol 电子', 'Cell at %s V, %s mol of electrons per mol of product'),
    'electric_hold': ('电阻炉保持 %s K', 'The resistance furnace holds %s K'),
    'arc_reduce': ('电弧炉定在 %s K 以上，配炭还原；断电后出炉', 'Set the arc furnace to %s K or more, with carbon; switch it off to tap'),
    'arc_phosphorus': ('炉旁挨一口装水的陶缸，磷蒸气在水里凝住', 'Stand a vat of water beside it: the phosphorus vapour settles there'),
    'cell_molten': ('熔融的料，保持 %s 以上', 'A molten bath, kept at %s or hotter'),
    'cell_copper': ('粗铜挂阳极，硫酸铜加酸的槽液；贵金属沉成阳极泥', 'Crude copper as the anode in acid copper sulfate; the precious metals drop as slime'),
    'cell_zinc': ('槽液里不能有铜和铁', 'The liquor must be free of copper and iron'),
    'cell_water': ('碱液只是导电，耗掉的是水：阴极出氢，阳极出氧', 'The lye only carries the current; water is used up, hydrogen at one side, oxygen at the other'),
    'cell_diaphragm': ('出烧碱液带着盐；阴极出氢，阳极出氯', 'Gives lye with salt in it, hydrogen and chlorine'),
    'cell_mercury': ('要浓盐水；出的烧碱不带盐，每次流失一点汞', 'Needs strong brine; the soda is free of salt, and a little mercury is lost'),
    'cell_downs': ('盐掺氯化钙降低熔点；出氯气', 'Calcium chloride lowers the melting point; chlorine comes off'),
    'cell_magnesium': ('出氯气', 'Chlorine comes off'),
    'cell_aluminium': ('氧化铝溶在冰晶石里，碳阳极边用边烧；氧化铝见底会冒火花', 'Alumina dissolved in cryolite; the carbon anode burns away, and the pot flares when the alumina runs out'),
    'haber_gas': ('氢三份、氮一份，要洗干净；冷凝后用水吸收成氨水', 'Three parts hydrogen to one of nitrogen, washed clean; condense it and take it up in water'),
    'alumina_kiln': ('回转窑里烧掉水', 'The rotary kiln drives the water off'),
    'haber': ('≥%s atm、铁触媒；压缩机 %s kW', 'At %s atm or more over the iron catalyst; the compressor takes %s kW'),
    'bayer': ('浓碱液 420 K 加压溶出，降温加晶种析出', 'Digest in strong caustic at 420 K under pressure; cool and seed to drop the hydrate'),
    'tube_furnace': ('料舟通氢，1100 K 还原', 'Hydrogen over the boat at 1100 K'),
    'silvering': ('罐里装硝酸银的氨水，每面用银 0.1 mol；罐子留下', 'The jar holds silver nitrate in ammonia water, 0.1 mol of silver a mirror; you keep the jar'),
    'thermite': ('镁条引燃，一次反应到底', 'Lit with magnesium; it runs to the end in one go'),
    # coal tar (docs/038)
    'wash_oil': ('洗油吃进自身质量的 %s%%，洗的是沸点 %s K 以下的轻油（苯、甲苯）',
                 'The wash oil takes up %s%% of its weight of the light oil (benzene, toluene) boiling below %s K'),
    'tar_still': ('甑上砌 %s 节精馏柱：裸甑分不开 %s K 的沸点差，砌柱后缩到 %s K；中油凉到 %s K 以下，萘自己结晶沉底',
                  'With %s column sections on the still: a bare pot cannot split boilers %s K apart, the column cuts that to %s K; cool the middle oil below %s K and its naphthalene crystallises out'),
    'phenol_extraction': ('碱液把焦油酸洗成酚钠进水层，通二氧化碳又顶出来，细晶在沉降池落底刮成石炭酸',
                          'Caustic washes the tar acid out as phenolate into the water layer; carbon dioxide springs it back, and the fine crystals settle in a tank to be scraped as carbolic acid'),
    'salicylic_window': ('干酚钠在管式炉里烧热再退火，降温穿过 %s～%s K 的窗口吃下二氧化碳成水杨酸钠，加硫酸游离出水杨酸',
                         'Dry phenolate heats then anneals in the tube furnace; falling back through the %s–%s K window it takes up carbon dioxide to sodium salicylate, and sulfuric acid frees the salicylic acid'),
    'dye_nitration': ('常温混酸硝化，别让它热过 %s K（过热直奔二硝基苯）',
                      'Mixed-acid nitration kept cold, below %s K (hotter runs on to dinitrobenzene)'),
    'dye_reduction': ('铁屑加一点盐酸，煮开还原；铁屑多给些，先把剩的硫酸吃成绿矾再还原',
                      'Iron filings and a little hydrochloric acid, reduced at the boil; give iron enough to first kill the spent sulfuric acid as copperas'),
    'dye_oxidation': ('冷着（%s K 以下）用铬酸盐氧化苯胺，苯胺紫沉底，染羊毛和布',
                      'Chromate oxidises the aniline cold (below %s K); the mauve drops and dyes wool and cloth'),
    'madder_oxidation': ('铬酸氧化蒽成蒽醌；蒽不够时萘在 %s～%s K 过五氧化二钒成苯酐，再和苯闭环补上',
                         'Chromate oxidises anthracene to anthraquinone; when anthracene is short, naphthalene over vanadia at %s–%s K gives phthalic anhydride, which closes with benzene to make up the rest'),
    'madder_fusion': ('蒽醌和烧碱在管式炉里通氧熔融氧化成茜素，明矾媒染才咬得住毛和布',
                      'Anthraquinone fuses with caustic under air in the tube furnace to alizarin, which bites wool and cloth only over an alum mordant'),
    'wood_spirit': ('%s 根原木隔绝空气烧到 %s K、保温 %s 秒，每根出约 %s 份甲醇，木炭和木焦油留在釜里',
                    '%s logs charred without air at %s K for %s s; each gives about %s mol of methanol, with charcoal and wood tar left in the retort'),
    'formox': ('甲醇蒸气带空气过银网（%s K 以上）氧化脱氢成甲醛，从吸收塔收成福尔马林',
               'Methanol vapour with air over a silver gauze (above %s K) dehydrogenates to formaldehyde, washed into water as formalin'),
    'resin_condensation': ('酚和福尔马林酸催化缩成线型酚醛树脂，还会熔的中间体',
                           'Phenol and formalin condense under acid to a linear phenolic resin, an intermediate that still melts'),
    'press_cure': ('蒸汽夹层把平台压在 %s K，到 %s K 树脂交联固化，%s 块树脂一张，约 %s 秒一张；电木不再熔化',
                   'The steam jacket holds the platen at %s K; from %s K the resin cures, %s lumps a sheet, about %s s a sheet — and bakelite will not melt again'),
    'creosote_prop': ('一罐杂酚油对着支柱或棚梁倒出 %s 份，木头从此不腐',
                      'A jar of creosote painted onto a prop or cap gives up %s mol; the wood no longer rots'),
}
for key, values in COND.items():
    T[f'compat.trtr.cond.{key}'] = values

for key, zh, en in [
    ('charcoal_heap', '柴堆', 'charcoal heap'), ('kiln', '陶窑', 'kiln'), ('crucible', '坩埚', 'crucible'),
    ('lime_kiln', '石灰窑', 'lime kiln'), ('glass_furnace', '玻璃窑', 'glass furnace'),
    ('slaking_pit', '消化坑', 'slaking pit'), ('mortar', '砂浆', 'mortar'),
    ('roast_heap', '焙烧堆', 'roast heap'), ('vessel', '容器里的溶液', 'solution in a vessel'),
    ('mine', '有瓦斯的巷道', 'a gassy heading'), ('silvering', '合成格里给玻璃镀银', 'silvering glass in the crafting grid'), ('waste_heap', '露天的废渣堆', 'an open waste heap'),
]:
    T[f'compat.trtr.site.{key}'] = (zh, en)

for key, zh, en in [
    ('coarse', '粗粒（碎矿）', 'coarse grain (crushed ore)'), ('medium', '中粒（矿砂）', 'medium grain (ore sand)'),
    ('fine', '细粒（矿粉）', 'fine grain (ore flour)'),
]:
    T[f'compat.trtr.grain.{key}'] = (zh, en)

for key, zh, en in [
    ('draw', '拔长 ×%s', 'draw ×%s'), ('upset', '镦粗 ×%s', 'upset ×%s'),
    ('bend', '弯折 ×%s', 'bend ×%s'), ('punch', '冲孔 ×%s', 'punch ×%s'),
]:
    T[f'compat.trtr.strike.{key}'] = (zh, en)

for key, zh, en in [
    ('none', '没有渗进去', 'none'), ('shallow', '浅', 'shallow'), ('medium', '中等', 'medium'), ('through', '渗透', 'through'),
]:
    T[f'compat.trtr.depth.{key}'] = (zh, en)

for key, zh, en in [
    ('air', '空气（空冷）', 'air (left to cool)'), ('oil', '油', 'oil'), ('water', '水', 'water'), ('brine', '盐水（海水）', 'brine (sea water)'),
]:
    T[f'compat.trtr.quench.{key}'] = (zh, en)

# ---- Jade
T.update({
    'config.jade.plugin_trtr.device_status': ('炉窑与机械的状态', 'Furnace and machine status'),
    'config.jade.plugin_trtr.block_state': ('晾皮架与炭堆', 'Drying rack and charcoal heap'),
    'jade.trtr.blast': ('鼓风中', 'Blast on'),
    'jade.trtr.blast_hard': ('猛吹中', 'Blowing hard'),
    'jade.trtr.fire_fuel': ('%s · 燃料 %s', '%s · fuel %s'),
    'jade.trtr.structure_valid': ('结构完好', 'Structure sound'),
    'jade.trtr.structure_invalid': ('结构无效：%s', 'Structure invalid: %s'),
    'jade.trtr.pot_empty': ('坩埚空', 'Pot empty'),
    'jade.trtr.pot_melting': ('料在熔化，还没澄清', 'Batch melting, not yet fined'),
    'jade.trtr.pot_ready': ('玻璃液已澄清，可以挑料', 'Glass fined, ready to gather'),
    'jade.trtr.heap.unlit': ('还没点燃', 'Not lit'),
    'jade.trtr.heap.drying': ('冒白烟：还在脱水', 'White smoke: still drying'),
    'jade.trtr.heap.tarring': ('冒黄烟：出焦油', 'Yellow smoke: tar coming off'),
    'jade.trtr.heap.charring': ('青烟稀薄：快烧成了', 'Thin blue smoke: nearly done'),
    'jade.trtr.heap.sealed': ('盖得严实', 'Well covered'),
    'jade.trtr.heap.leaking': ('有地方漏气', 'Air is leaking in'),
    'jade.trtr.network.running': ('运转中', 'Running'),
    'jade.trtr.network.strained': ('转得比它该有的慢', 'Turning slower than it should'),
    'jade.trtr.network.stalled': ('带不动，停着', 'Too heavy, standing still'),
    'jade.trtr.network.jammed': ('齿轮别死了', 'Gears locked'),
    'jade.trtr.network.idle': ('停着，没有力', 'At rest, nothing drives it'),
    'jade.trtr.drying_rack.0': ('空着', 'Empty'),
    'jade.trtr.drying_rack.wood.1': ('木柴刚摊上，断面还深', 'Firewood just spread, dark at the ends'),
    'jade.trtr.drying_rack.wood.2': ('木柴半干', 'Firewood half dry'),
    'jade.trtr.drying_rack.wood.3': ('木柴干透了，可以取下', 'Firewood dry, ready to take down'),
    'jade.trtr.drying_rack.bricks.1': ('砖坯刚上架，还湿', 'Freshly molded bricks, still wet'),
    'jade.trtr.drying_rack.bricks.2': ('砖坯半干', 'Bricks leather-hard'),
    'jade.trtr.drying_rack.bricks.3': ('砖坯干透了，可以进窑', 'Bricks dry, ready for the kiln'),
    'jade.trtr.drying_rack.1': ('刚挂上，还湿', 'Freshly hung, still wet'),
    'jade.trtr.drying_rack.2': ('半干', 'Half dry'),
    'jade.trtr.drying_rack.3': ('干透了，可以取下', 'Dry, ready to take down'),
    'jade.trtr.charcoal_heap.1': ('一小堆炭', 'A little charcoal'),
    'jade.trtr.charcoal_heap.2': ('一堆炭', 'A heap of charcoal'),
    'jade.trtr.charcoal_heap.3': ('一大堆炭', 'A big heap of charcoal'),
})

lang(T)

# ---- item tags in the recipe viewers: the ones a player meets in a recipe have names, the mod's own bookkeeping is left out
# of EMI's list of tags (it shows the bare id of a tag without a name).
TAGS = {
    'c:ingots/brass': ('黄铜锭', 'Brass Ingots'), 'c:ingots/lead': ('铅锭', 'Lead Ingots'), 'c:ingots/silver': ('银锭', 'Silver Ingots'),
    'c:ingots/zinc': ('锌锭', 'Zinc Ingots'), 'c:dusts/sulfur': ('硫黄', 'Sulfur'),
    'trtr:cooked_meat': ('熟肉', 'Cooked Meat'), 'trtr:raw_meat': ('生肉', 'Raw Meat'), 'trtr:grain': ('粮食', 'Grain'),
    'trtr:oil_seeds': ('油籽', 'Oil Seeds'), 'trtr:dyed_wool': ('染色羊毛', 'Dyed Wool'),
    'trtr:glass_lime': ('配玻璃的石灰', 'Lime for Glass'), 'trtr:neutralizing_lime': ('中和用的石灰', 'Lime for Neutralising'),
    'trtr:tanning_lime': ('脱毛用的石灰', 'Lime for Tanning'), 'trtr:glaze/lead_flux': ('铅釉料', 'Lead Glaze'), 'trtr:glaze/salt': ('盐釉料', 'Salt Glaze'),
    'trtr:porcelain_clays': ('瓷土', 'Porcelain Clays'), 'trtr:machine_core': ('电机铁芯', 'Machine Cores'),
    'trtr:materials/asbestos': ('石棉', 'Asbestos'), 'trtr:materials/borax': ('硼砂', 'Borax'), 'trtr:materials/carbon_filler': ('碳粉料', 'Carbon Filler'),
    'trtr:materials/coke': ('焦炭', 'Coke'), 'trtr:materials/copper_gauze': ('铜网', 'Copper Gauze'), 'trtr:materials/pig_iron': ('生铁', 'Pig Iron'),
    'trtr:materials/pitch': ('沥青', 'Pitch'), 'trtr:sealed_sources': ('放射源', 'Sealed Sources'),
    'trtr:materials/nylon_cloth': ('尼龙布', 'Nylon Cloth'), 'trtr:materials/aramid_cloth': ('芳纶布', 'Aramid Cloth'),
    'trtr:cylinders': ('气缸', 'Cylinders'), 'trtr:journal_bearings': ('轴瓦和轴承', 'Bushings and Bearings'),
    'trtr:woodworking_tools/saw': ('锯', 'Saws'), 'trtr:woodworking_tools/chisel': ('凿子', 'Chisels'), 'trtr:woodworking_tools/plane': ('刨子', 'Planes'),
    'trtr:chisels': ('凿子', 'Chisels'), 'trtr:iron_wedges': ('铁楔', 'Iron Wedges'), 'trtr:rock_drills': ('钢钎', 'Drill Steels'),
    'trtr:pneumatic_drills': ('风钻', 'Pneumatic Drills'), 'trtr:engine_lubricants': ('机油', 'Engine Lubricants'),
    'trtr:ore_chunks': ('矿块', 'Ore Chunks'), 'trtr:ore_lumps': ('矿石料', 'Ore Lumps'), 'trtr:circuit/crystal': ('检波矿石', 'Detector Crystals'), 'trtr:materials/board_base': ('电路板底板', 'Board Base'), 'trtr:insulators': ('绝缘子', 'Insulators'), 'trtr:timber_preservatives': ('木材防腐料', 'Timber Preservatives'),
}


def tag_key(tag):
    space, path = tag.split(':')
    return f"tag.item.{space}.{path.replace('/', '.')}"


lang({tag_key(tag): names for tag, names in TAGS.items()})
translated = json.loads((ROOT / 'assets/trtr/lang/zh_cn.json').read_text(encoding='utf-8'))
folder = ROOT / 'data/trtr/tags/item'
every = sorted('trtr:' + file.relative_to(folder).with_suffix('').as_posix() for file in folder.rglob('*.json'))
nameless = [tag for tag in every if tag_key(tag) not in translated]
write('assets/emi/tag/exclusions/trtr.json', {'item': nameless})
recipes = ''.join(file.read_text(encoding='utf-8') for file in (ROOT / 'data/trtr/recipe').rglob('*.json'))
for tag in nameless:
    if f'"{tag}"' in recipes:
        print(f'{tag} is in a recipe and has no name: add it to TAGS in generate_x_compat_viewers_data.py')
