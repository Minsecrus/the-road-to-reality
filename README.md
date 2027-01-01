# The Road to Reality

Minecraft 1.21.1 的 NeoForge 模组：从打制燧石开始，照真实的矿物、化学反应和工艺，一步步走到晶体管和反应堆。

## 现在能玩到什么

| 阶段 | 做得成的事 |
|---|---|
| 石器 | 打制燧石刀斧、搓绳、钻木取火、刮皮晾皮、火堆和陶窑烧陶 |
| 铜与青铜 | 找露头和指示植物，烧木炭，坩埚炉炼铜、浇铸、冷锻，配锡青铜和砷青铜 |
| 石灰与玻璃 | 石灰窑、砂浆、耐火砖、水泥，吹玻璃、退火、铅玻璃 |
| 采矿 | 按岩层找矿，火爆法、木楔、钢钎和火药，支护、通风、排水、瓦斯，重选、磁选和浮选 |
| 铁与钢 | 块炼铁、锻打、渗碳、淬火回火；高炉、搅炼、贝塞麦与托马斯转炉、平炉、轧机和机床；灰铁铸件，铸铁炮 |
| 铅银锌 | 炼铅、灰吹、熔析、蒸馏锌、黄铜 |
| 动力 | 畜力、水轮、风车、传动轴；锅炉、瓦特机、高压机、汽轮机 |
| 运输 | 挎包、背篓、牛车、索道、运河驳船、蒸汽机车、卡车；散料堆场、漏斗和输送带 |
| 酸碱 | 硝田、铅室法和接触法硫酸、硝酸、路布兰法、索尔维法、氯和漂白粉 |
| 电 | 发电机、导线、蓄电池、碳丝灯；电解铜、锌、烧碱、钠、镁、铝；电阻炉和电弧炉；交流发电机、变压器、高压输电线 |
| 合成 | 水煤气、合成氨、化肥、液态空气；铬、锰、镍、钨、钼、钒、硅的合金钢，硒 |
| 有机与石油 | 焦油蒸馏，染料、水杨酸、电木；找油、钻井、分馏、裂化；煤气机、汽油机、柴油机，拖拉机 |
| 电子 | 钨丝、高真空、电子管、X 光；自己设计电路板，收音机和电台，控制柜，示波器；锗和硅，晶体管、太阳能板、芯片 |
| 核 | 铀矿、镭、盖革计数器，辐射和防护；石墨堆、重水，核能发电，乏燃料贮存 |
| 生活 | 作物与地力、鞣皮、织布、腌熏保存；移民、行商、货币和聚落，值班工人守着工厂 |
| 兵器与盔甲 | 青铜剑到硬质合金刃剑，矛、盾、钢弩和滑轮弩；棉甲、青铜甲、锁子甲、板甲，尼龙和插板背心；油锯，附魔照原版 |
| 知识 | 笔记本、化验、天平、比重计、高温计；没有仪器时只能看见火色、气味这些现象 |

污染、慢性中毒、塌方、井下空气、食物腐坏、耕地耗肥、移民、辐射等都能用 `trtr` 开头的游戏规则单独关掉。

原版村庄、沉船等结构默认生成，矿井保留铁轨，怪物照常生成并掉落装备。部分遗迹宝箱会额外放入模组物品。想从荒野开局，可以在创建世界时启用数据包 `TRTR: wild world`。

熔炉、高炉、烟熏炉、切石机和熔炉矿车可以照原版合成。食物、染料、建筑材料和远古残骸等照常烧制。铜、铁、金的矿石和粗矿仍需走冶金工艺。钻石工具、下界合金升级、锻造台和打火石照旧。

## 安装

1. 装好 Minecraft 1.21.1 和 NeoForge 21.1.248 或更新的 21.1 版本。
2. 从 [Releases](https://github.com/Minsecrus/the-road-to-reality/releases) 下载模组 jar，放进 `mods` 文件夹；联机时服务端和客户端都要装。还没有发布的版本照下一节自己构建。
3. 新建一个世界。矿床和岩层只出现在新生成的区块里。

## 可以一起装的模组

都不是必需的。

| 模组 | 装上以后 |
|---|---|
| JEI、EMI | 查看烧窑、熔炼、选矿、制酸、电解等工序；反应要先在笔记本里记下才看得到 |
| Jade | 准星对着机器就显示状态，手边有仪器时显示温度 |
| Serene Seasons | 冬天水轮封冻，风力随季节变化 |
| Curios API | 护目镜、口罩、手套、围裙可以戴在饰品栏 |
| JourneyMap、Xaero's Minimap | 在地图上标出找到的矿点 |
| KubeJS | 用脚本加物质、反应和配方，写法见 [docs/029](docs/029-integrations-world.md)，例子在 [docs/examples](docs/examples) |

## 玩法说明

[wiki](https://minsecrus.github.io/the-road-to-reality/) 有全部物品、反应、矿床的资料和按进度排的攻略。源文件在 [`wiki/`](wiki)，也可以在本地看：先跑一次 `runGameTestServer`（见下），再

```
cd wiki
npm ci
npm run data
npm run dev
```

`npm run data` 要 Python 和 `scripts/requirements.txt` 里的包。

## 构建

需要 Java 21。Windows 用 `gradlew.bat`，其他系统用 `./gradlew`。

| 命令 | 作用 |
|---|---|
| `./gradlew build` | 编译并跑单元测试，jar 在 `build/libs/` |
| `./gradlew runClient` | 启动开发用的客户端 |
| `./gradlew runGameTestServer` | 无窗口的游戏测试，日志出现 `All N required tests passed` 才算通过；同时导出 wiki 用的数据 |
| `./gradlew runWorldgenCheck` | 在真实地形上检查岩层和矿床的生成 |
| `./gradlew buildShowcaseWorld` | 生成摆着各种装置的展览存档，见 [docs/035](docs/035-showcase-world.md) |

## 开发文档

数值和行为只在代码和生成的数据里，玩法在 wiki。`docs/` 写别处看不出的：为什么这样做，依据什么化学、物理和历史，以及接口怎么用。

- [决策](docs/001-decisions.md)
- 设计规划：[装备、收纳与基地储物](docs/053-inventory.md) · [改进计划 01–31](docs/054-proposals.md) · [生产与生活 32–287](docs/055-production-and-life.md) · [从第一炉铜到第一把铜剑](docs/056-first-copper.md) · [一个世界，几套规律](docs/057-one-world.md) · [水只有一本账](docs/058-water.md)
- 工艺的依据：[火与铜](docs/012-m2-fire-and-copper.md)、[铁器时代](docs/013-m3-iron-age.md)、[工业](docs/014-m4-industry.md)、[材料](docs/017-materials.md)、[物质与反应](docs/016-substances-and-reactions.md)
- 世界的依据：[地质与矿床](docs/015-geology-and-deposits.md)、[岩石破裂](docs/007-rock-fracture-physics.md)、[采矿与选矿](docs/019-mining-and-dressing.md)、[机器、动力与物流](docs/018-machines-power-logistics.md)、[生活与农业](docs/020-life-and-agriculture.md)、[移民与经济](docs/021-world-settlers-economy.md)、[抄书人](docs/048-scribe.md)、[知识与仪器](docs/022-knowledge-and-instruments.md)、[内燃机与车](docs/040-engines.md)、[制冷](docs/051-refrigeration.md)
- 写代码：[架构](docs/023-architecture.md)、[写一个模块](docs/024-module-guide.md)、[炉窑](docs/025-furnace-api.md)、[网络](docs/026-network-api.md)、[流体](docs/027-fluid-api.md)、[查看器接入](docs/028-integrations.md)、[其他模组接入](docs/029-integrations-world.md)
- 检查和发布：[世界生成](docs/031-worldgen-verification.md)、[资源和画面](docs/032-client-verification.md)、[展览世界](docs/035-showcase-world.md)、[发版与 wiki](docs/036-release.md)

许可证：[MIT](LICENSE)
