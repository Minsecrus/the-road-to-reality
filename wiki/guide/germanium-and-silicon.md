---
title: 锗与硅
order: 190
icon: trtr:silicon_crystal
---

晶体管要的锗和硅，一亿个原子里不能多出一个外来的。锗容易，先做锗；硅要先变成液体蒸馏，再变回来。

## 锗从哪来

<Item id="trtr:sphalerite_ore" /> 里藏着一点锗、铟和镓。照常炼锌就行：矿焙烧，进 <Item id="trtr:zinc_retort" />。锗一半随白烟跑掉，一半留在渣里。所以蒸锌罐上面要接几节 <Item id="trtr:flue" />，空手清出来的烟尘和罐里的渣都留着。两样都收干净，五十来块矿出一根锗条；只收渣就要一百块。

拿到锗有两条路。

**省事的**：渣或烟尘投进 <Item id="trtr:retort" />，倒浓盐酸，下面生火，旁边放 <Item id="trtr:condenser" />，冷凝器下面的容器里装半缸凉水。蒸出来的东西一碰水就是一层白粉，滤出来是粗二氧化锗，剩下的杂质靠后面的区熔赶。

<Reaction id="germanium_chlorination" />

**干净的**：渣或烟尘放进 <Item id="trtr:chlorination_bed" />，通干的氯化氢，得到液体的四氯化锗，过精馏柱，装进瓶子。<Item id="trtr:etching_sink" /> 里倒大半槽清水，把瓶子放进去，出 <Item id="trtr:pure_germanium_dioxide" />。床里剩的灰别扔，铟和镓都在里面。

烟尘里多半是氧化锌，它先吃盐酸。先用稀硫酸洗掉氧化锌，省酸。

## 还原成锗条

二氧化锗放进 <Item id="trtr:diffusion_furnace" />，出气口对面接氢气，设 950 K。过了 1000 K 有两成会升华跑掉。状态行说二氧化锗没有了，再把温度调到 1225 K 以上，锗化开，冷成一根 <Item id="trtr:germanium_bar" />。

碎锗、锯下来的尾巴也能放进去重新化成条。

## 区熔

<Recipe id="trtr:zone_refiner" />

锗条放进 <Item id="trtr:zone_refiner" />，一小段熔区从头走到尾，把杂质带到尾巴上。

- 蹲着点侧面换速度。一定用最慢的 5 cm/h：走得快，杂质来不及散开，又被冻回去，走多少遍都没用。
- 蹲着点顶面定走几遍，粗锗走十遍上下。空手随时取下来。
- 走完用 <Item id="trtr:wire_saw" /> 锯掉尾巴：另一只手拿锗条，右键锯掉更脏的那四分之一。锯两次，剩下的一半可以拿去拉晶体，尾巴攒起来回炉。

慢走过的锗条晶粒大，蹲着拿线锯右键，切得出四粒 <Item id="trtr:germanium_seed" />。

## 量一量

- <Item id="trtr:hot_probe" />：分得出 n 型和 p 型。
- <Item id="trtr:four_point_probe" />：沿着长度量四处，读出电阻率和载流子寿命。锗最高到四五十 Ω·cm，再纯也不涨了。

两样都是一只手拿探针右键，另一只手拿晶体或晶圆。

## 硅：先变成液体

区熔赶不动硅里的硼，所以走另一条路。

1. <Item id="trtr:arc_furnace" /> 里只放沙子和焦炭（别放铁），2000 K，炼出的硅含杂质百分之一二。
2. 硅放进 <Item id="trtr:chlorination_bed" />，通干的氯化氢。床温 575 K 时九成是三氯氢硅，越热四氯化硅越多。
3. 冷凝液接管子流进 <Item id="trtr:rectifying_column" />。上面叠 <Item id="trtr:column_section" />，至少三节，放空的 <Item id="trtr:reagent_bottle" /> 接。蹲着空手点换回流比，越大越干净，也越慢。
4. 蒸剩的和四氯化硅从管道送回氯化床，床温调到 800 K，有氢气就变回三氯氢硅。

<Recipe id="trtr:chlorination_bed" />

<Recipe id="trtr:rectifying_column" />

氯硅烷见水就冒呛人的盐酸雾，结成一团硅胶。容器要干，别拆装着料的设备；戴上滤罐面具。

## 再变回硅

<Recipe id="trtr:siemens_reactor" />

<Item id="trtr:siemens_reactor" /> 放三瓶 <Item id="trtr:trichlorosilane_bottle" />，通氢气，十分钟长出一根 <Item id="trtr:silicon_rod" />。要 20 kW。出来的氯化氢和氢气接管子送回氯化床，尾液送回氯化床或精馏柱，一样都不丢。

<Reaction id="siemens_deposition" />

## 拉单晶

<Recipe id="trtr:crystal_puller" />

1. 放料，至少半根，至多两根。硅要 <Item id="trtr:quartz_crucible" />，一炉一只；锗不要。
2. 放掺杂丸定型号：磷、砷做 n 型，硼、镓、铟做 p 型。一整根硅棒放一粒磷正好做晶体管。丸子拿磷、硼酸、砒霜、铟或镓的晶体和一份沙子合成，一次十六粒。
3. 放籽晶。第一粒硅籽晶也从慢走过的硅棒上切。
4. 通电。化透了籽晶自己浸下去。

然后要人看着。空手点侧面：**左半边是加热，右半边是拉速**，点一下加一档，蹲着点减一档。

- **先细颈**：加热 5、拉速 2 开头，让它细着长十来秒，籽晶里的位错就走光了。
- **再放大**：拉速回到 1，加热回到 3，直径长到 1 就稳住。
- **一路往回调**：液面越沉，熔体越热，晶体越来越细，加热要一档档往下减，到最后减到零下几档。

太粗会沿坩埚壁结成多晶，太细会断。粗细不对的那几段不算数，跟锅底一起回炉。

不想守着，就用比较器：比较器读直径，7 是正好；红石信号 7 不加热也不减热，大了加热，小了降温。用四只比较器接成一圈送回炉子（红石线会衰减，比较器不会），它自己控制粗细。或者雇一个拉晶工：自己拉成过一根，就能派人；工位是单晶炉，仓库里备好硅棒、坩埚、籽晶、掺杂丸，再给一把线锯。

### 浮区

区熔炉装上 <Item id="trtr:rf_coil" />，放硅棒和一粒籽晶，走一遍就是单晶，不碰坩埚，最干净。头上放一粒掺杂丸，熔区把它匀到整根。高耐压的整流管用这种。

## 切片、抛光

<Recipe id="trtr:wafer_saw" />

<Item id="trtr:wafer_saw" /> 接轴，放晶体和碳化硅粉，一段切四片。锯过的表面碎了一层，要到 <Item id="trtr:etching_sink" /> 里抛光：槽里氢氟酸、硝酸都要每升 1 mol 以上。抛一次两面各去 20 µm。

通风柜要通电抽风，顶上接烟囱。断了电，氢氟酸的蒸气留在屋里；徒手伸进槽里，一分钟后才发作。戴手套。
