---
title: 钡与过氧化氢
order: 169
icon: trtr:barite_ore
---

从重晶石一路做到过氧化氢，五步，每步换一台设备。要准备：<Item id="trtr:arc_furnace" />、能鼓风的窑膛、<Item id="trtr:tube_furnace" />、氧气、两口 <Item id="trtr:stoneware_vat" />、滤布架、纯碱和硫酸。过氧化氢能漂白羊毛和地毯。

下面的数量都按**一块重晶石矿块**算。<Item id="trtr:barite_ore" /> 夹在石灰岩的铅锌矿里。

## 一、还原成硫化钡

一块重晶石、三四块木炭投进电弧炉，用默认的 2000 K 烧一分多钟，断电出炉。硫化钡在那件 <Item id="trtr:slag" /> 里。

<Reaction id="barite_reduction" />

## 二、沉出碳酸钡

1. 陶缸里倒四桶水，投进那件渣和 8 份 <Item id="trtr:soda_ash" />。
2. 几秒后水变浑：白色的碳酸钡悬在水里，石灰石和剩炭沉在底下。
3. 用陶管把陶缸接到低一格、装了滤布的 <Item id="trtr:filter_rack" />，下面再接一口陶缸。碳酸钡留在布上，空手右键滤布架刮下来。

别直接刮第一口缸的底：那是杂质。

<Reaction id="barium_carbonate_metathesis" />

## 三、烧成氧化钡

碳酸钡放进窑膛，要 1450 K 以上。陶窑烧木炭加三节烟囱也只到 1420 K，烧不动；砌好的高砖窑烧木炭，再用皮风箱对着窑膛鼓风才够。

<Reaction id="witherite_calcination" />

## 四、通氧成过氧化钡

<Recipe id="trtr:tube_furnace" />

1. 管式炉架在点着的篝火上，拿氧化钡右键放进料舟。篝火正好把它烧到 900 K；下面换成炉子就过热，吸不进氧。
2. 把氧气通进来：<Item id="trtr:air_liquefier" /> 的正面直接贴着管式炉，或者从储气柜接气管。
3. 一分钟左右空手右键取出过氧化钡。

<Reaction id="brin_process" />

## 五、加酸出过氧化氢

1. 凉的陶缸里装四桶稀硫酸，里面的硫酸至少要 8 mol。缸下面不能有火。
2. 投进过氧化钡。过氧化氢留在水里，硫酸钡成白色的泥。
3. 用滤布架滤掉泥，陶缸里就是过氧化氢溶液。滤下的硫酸钡可以送回电弧炉，从第一步再来。

反应会放热，液温过 310 K 就停，等它凉下来接着反应。水少了就容易过热。

<Reaction id="barium_peroxide_acid" />

## 六、漂白

拿染过色的羊毛或地毯右键装着过氧化氢的缸，就漂成白的。8 mol 过氧化氢漂 16 件。
