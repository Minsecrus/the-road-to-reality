package com.trtr.process;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.trtr.chem.Heat;
import com.trtr.chem.IronChemistry;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.Reaction;
import com.trtr.chem.ReactionRegistry;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRReactions;
import com.trtr.chem.TRTRSubstances;
import com.trtr.process.BloomeryRules.Kind;
import com.trtr.process.BloomeryRules.Outcome;

/**
 * 块炼竖炉的逐层求解（docs/013 M3b）。可变状态：料柱（自下而上的料层）、炉缸里的铁坯、铁水和渣、各风口的鼓风余量。
 * 温度、点火、炉衬由通用炉窑模型（{@link FurnaceModel}）管，这里只在每一步前后与它对接：
 *
 * <pre>
 * beforeStep  料柱里有炭就给模型续一份"虚拟燃料"；把正在鼓风的风口数告诉模型
 * model.step  模型算出风口温度（参数见 {@link #params}）
 * afterStep   有鼓风：攒够 20 秒下行一层（{@link #descend}）；没有：最底下的炭慢慢烧掉
 * </pre>
 *
 * 一次下行：最底一层落进炉缸（造渣、直接还原、成坯或化成铁水、炭烧成 CO），
 * 煤气自下而上穿过其余各层，每层按所在一格的温度和煤气里剩下的 CO 做三步间接还原和渗碳。
 * 回收率、含碳量都是这个求解的结果，没有查表。
 */
public final class ShaftFurnace {
    /** 一层料：固体成分、矿石的还原性（按铁加权）、已投入的炭、矿、熔剂份数。 */
    public static final class Layer {
        private Mixture solids = Mixture.empty(Heat.AMBIENT_K);
        private double reducibility = 1;
        private double temperatureK = Heat.AMBIENT_K;
        private int fuel;
        private int ore;
        private int flux;

        public Layer() {}

        public Layer(Mixture solids, double reducibility, double temperatureK, int fuel, int ore, int flux) {
            this.solids = solids;
            this.reducibility = reducibility;
            this.temperatureK = temperatureK;
            this.fuel = fuel;
            this.ore = ore;
            this.flux = flux;
        }

        public Mixture solids() { return solids; }
        public double reducibility() { return reducibility; }
        public double temperatureK() { return temperatureK; }
        public int fuel() { return fuel; }
        public int ore() { return ore; }
        public int flux() { return flux; }

        public double carbonMol() {
            return solids.amountOf(TRTRSubstances.CARBON);
        }
    }

    /** 一次下行的记录，供测试和方块实体的提示用。 */
    public record Descent(double hearthK, boolean slagFlowed, double ironToBloom, double ironToMelt, double topGasCoShare) {}

    private static final ReactionRegistry SLAGGING = new ReactionRegistry()
            .register(TRTRReactions.SLAG_FORMATION).register(IronChemistry.FAYALITE_FORMATION)
            .register(IronChemistry.FAYALITE_FLUXING).register(IronChemistry.PHOSPHATE_SLAG);
    private static final ReactionRegistry DECOMPOSITION = new ReactionRegistry()
            .register(IronChemistry.GOETHITE_DEHYDRATION).register(IronChemistry.SIDERITE_DECOMPOSITION)
            .register(TRTRReactions.LIME_CALCINATION);

    private final List<Layer> layers = new ArrayList<>();
    private final Map<Long, Integer> blast = new LinkedHashMap<>();
    private Mixture bloom = Mixture.empty(Heat.AMBIENT_K);
    private Mixture melt = Mixture.empty(Heat.AMBIENT_K);
    private Mixture slag = Mixture.empty(Heat.AMBIENT_K);
    /** 最底一层已经烧掉了几块炭。 */
    private double progress;
    /** 风口刚送进来、还没交给模型的空气。 */
    private AirBag wind = new AirBag();
    private double ironCharged;
    private double ironTaken;
    private double castIronTapped;
    private int descents;
    private boolean blocked;
    private Descent last;

    // ---- burden

    public List<Layer> layers() {
        return Collections.unmodifiableList(layers);
    }

    public int layerCount() {
        return layers.size();
    }

    public static int capacity(int height) {
        return BloomeryRules.LAYERS_PER_CELL * Math.max(0, height);
    }

    public double burdenCarbonMol() {
        double carbon = 0;
        for (Layer layer : layers) carbon += layer.carbonMol();
        return carbon;
    }

    /** 抄一份，接着往下推不动真的：试算（{@link BloomeryTrial}）用。 */
    public ShaftFurnace copy() {
        ShaftFurnace out = new ShaftFurnace();
        for (Layer layer : layers) out.layers.add(new Layer(layer.solids, layer.reducibility, layer.temperatureK, layer.fuel, layer.ore, layer.flux));
        out.blast.putAll(blast);
        out.bloom = bloom;
        out.melt = melt;
        out.slag = slag;
        out.progress = progress;
        out.wind = wind.copy();
        out.ironCharged = ironCharged;
        out.ironTaken = ironTaken;
        out.castIronTapped = castIronTapped;
        out.descents = descents;
        out.blocked = blocked;
        out.last = last;
        return out;
    }

    /** 这种料再来几件，正好把眼下码着的这一层铺满；装不下了是 0。 */
    public int roomInLayer(Kind kind, int height) {
        if (!canCharge(kind, height)) return 0;
        Layer top = !layers.isEmpty() && fits(layers.getLast(), kind) ? layers.getLast() : new Layer();
        return switch (kind) {
            case FUEL -> BloomeryRules.LAYER_FUEL_PIECES - top.fuel;
            case ORE, METAL -> BloomeryRules.LAYER_ORE_PIECES - top.ore;
            case FLUX -> BloomeryRules.LAYER_FLUX_PIECES - top.flux;
        };
    }

    private static boolean fits(Layer top, Kind kind) {
        return switch (kind) {
            // Charcoal thrown on top of ore starts the next layer.
            case FUEL -> top.fuel < BloomeryRules.LAYER_FUEL_PIECES && top.ore == 0 && top.flux == 0;
            case ORE, METAL -> top.ore < BloomeryRules.LAYER_ORE_PIECES;
            case FLUX -> top.flux < BloomeryRules.LAYER_FLUX_PIECES;
        };
    }

    public boolean canCharge(Kind kind, int height) {
        if (kind == null) {
            return false;
        }
        return layers.size() < capacity(height) || (!layers.isEmpty() && fits(layers.getLast(), kind));
    }

    /**
     * 从炉口投入一份料。炭接着矿投就另起一层；一层装满也另起一层；料柱满了投不进，返回 false。
     */
    public boolean charge(Mixture piece, int height) {
        return charge(piece, height, BloomeryRules.reducibility(piece));
    }

    /**
     * 同上，还原性由调用方给出：致密的赤铁矿焙烧前后成分几乎一样，是否焙烧过要看物品（方块实体知道）。
     */
    public boolean charge(Mixture piece, int height, double reducibility) {
        Kind kind = BloomeryRules.kindOf(piece);
        if (!canCharge(kind, height)) {
            return false;
        }
        Layer top = layers.isEmpty() || !fits(layers.getLast(), kind) ? null : layers.getLast();
        if (top == null) {
            top = new Layer();
            layers.add(top);
        }
        switch (kind) {
            case FUEL -> top.fuel++;
            case FLUX -> top.flux++;
            case ORE, METAL -> {
                double before = BloomeryRules.oreIronMol(top.solids);
                double added = BloomeryRules.oreIronMol(piece);
                if (before + added > 0) {
                    top.reducibility = (top.reducibility * before + reducibility * added) / (before + added);
                }
                top.ore++;
                ironCharged += added;
            }
        }
        top.solids = top.solids.plusAll(piece.atTemperature(Heat.AMBIENT_K));
        return true;
    }

    // ---- blast

    /** 某个风口的风箱压一个冲程。 */
    public void pump(long tuyere) {
        blow(tuyere, FurnaceModel.STROKE_MOL, Double.NaN);
    }

    /** 某个风口进来 mol 的空气，kelvin 是风温（NaN 是没预热过）。 */
    public void blow(long tuyere, double mol, double kelvin) {
        if (mol <= 0) return;
        blast.put(tuyere, FurnaceModel.BLAST_PER_PUMP);
        wind.blow(mol, kelvin);
    }

    /** 渣面淹到风口，风吹不进。 */
    public boolean choked() {
        return slagLevel() >= 1;
    }

    /** 此刻真正送风的风口数。炉门开着（blocked）或渣淹了风口时为 0。 */
    public int activeBellows() {
        if (blocked || choked()) {
            return 0;
        }
        int active = 0;
        for (int seconds : blast.values()) {
            if (seconds > 0) active++;
        }
        return active;
    }

    /** 炉门开着时鼓风无效。 */
    public void setBlocked(boolean blocked) {
        this.blocked = blocked;
    }

    public int blastSeconds() {
        int most = 0;
        for (int seconds : blast.values()) most = Math.max(most, seconds);
        return most;
    }

    // ---- coupling with the generic furnace model

    /** 本设备的模型参数：料柱堵着，自然抽风小；炉缸小而壁厚，散热也小。耐温、酸碱性、炉体沿用 base（来自扫描结果）。 */
    public FurnaceParams params(FurnaceParams base) {
        return BloomeryRules.hearth(base.toBuilder()).build();
    }

    /** 模型步进之前：料柱里的炭就是燃料；把鼓风状态交给模型。 */
    public void beforeStep(FurnaceModel model) {
        boolean fuel = burdenCarbonMol() > 1e-6;
        FurnaceFuel burning = model.burning();
        boolean lit = model.isLit();
        if (!fuel) {
            model.setFuel(FurnaceFuel.CHARCOAL, 0);
            burning = null;
            lit = false;
        } else if (model.fuelCount(FurnaceFuel.CHARCOAL) == 0) {
            model.setFuel(FurnaceFuel.CHARCOAL, 1);
        }
        if (activeBellows() > 0) model.blow(wind.mol(), wind.kelvin(Double.NaN));
        wind = new AirBag();
        model.restore(model.temperature(), burning, model.left(), lit, model.blastMol(), model.liningWear());
    }

    /** 模型步进之后：下行或闷烧，风箱余量减一秒，把渣交给模型算炉衬侵蚀。 */
    public Descent afterStep(FurnaceModel model) {
        model.takeBurnt(FurnaceFuel.CHARCOAL, Integer.MAX_VALUE);
        Descent result = null;
        if (model.isLit() && !layers.isEmpty()) {
            if (activeBellows() > 0) {
                progress += model.burntPieces();
                if (progress >= descentPieces()) {
                    progress = 0;
                    result = descend(model.temperature());
                }
            } else {
                smoulder(model.burntPieces() * CharcoalHeap.CHARCOAL_PIECE_MOL);
            }
        }
        blast.replaceAll((tuyere, seconds) -> Math.max(0, seconds - 1));
        blast.values().removeIf(seconds -> seconds <= 0);
        model.setContents(slag);
        return result;
    }

    /** 最底一层要烧掉几块炭才落得下去；没有炭的料层也要等炉缸里烧掉一块。 */
    private double descentPieces() {
        return Math.max(1, layers.isEmpty() ? 1 : layers.getFirst().carbonMol() / CharcoalHeap.CHARCOAL_PIECE_MOL) - 1e-9;
    }

    /** 一只风箱吹着，最底一层要多少秒烧完：风多就快。 */
    public int descentSeconds() {
        return (int) Math.ceil(BloomeryRules.DESCENT_SECONDS * descentPieces());
    }

    /** 一秒：三步合在一起。规则测试用它；方块实体把中间那步交给基类。 */
    public Descent second(FurnaceModel model, FurnaceParams base) {
        beforeStep(model);
        model.step(params(base), false);
        return afterStep(model);
    }

    /** 不鼓风时最底下的炭以一份 90 秒的速度烧掉，料不下行。 */
    private void smoulder(double carbonMol) {
        double left = carbonMol;
        for (Layer layer : layers) {
            double burnt = Math.min(left, layer.carbonMol());
            layer.solids = layer.solids.plus(TRTRSubstances.CARBON, -burnt);
            left -= burnt;
            if (left <= 1e-9) break;
        }
    }

    // ---- the per-layer solve

    private static boolean isGas(Substance substance) {
        return substance.equals(TRTRSubstances.CARBON_MONOXIDE) || substance.equals(TRTRSubstances.CARBON_DIOXIDE)
                || substance.equals(TRTRSubstances.WATER) || substance.equals(TRTRSubstances.OXYGEN);
    }

    private static double gasTotal(Mixture work) {
        return work.amountOf(TRTRSubstances.CARBON_MONOXIDE) + work.amountOf(TRTRSubstances.CARBON_DIOXIDE)
                + work.amountOf(TRTRSubstances.WATER);
    }

    public static double coShare(Mixture gas) {
        double total = gasTotal(gas);
        return total <= 1e-12 ? 0 : gas.amountOf(TRTRSubstances.CARBON_MONOXIDE) / total;
    }

    /** 还能拿去还原的 CO：用到 CO 份额降到 floor 为止。 */
    private static double usableCo(Mixture work, double floor) {
        return Math.max(0, work.amountOf(TRTRSubstances.CARBON_MONOXIDE) - floor * gasTotal(work));
    }

    private static Mixture apply(Mixture work, Reaction reaction, double extent) {
        if (extent <= 1e-12) {
            return work;
        }
        com.trtr.chem.ReactionLog.record(reaction); // 分层求解绕过 solve：自报（docs/035 笔记本记录）
        Mixture out = work;
        for (var entry : reaction.reactants().entrySet()) out = out.plus(entry.getKey(), -extent * entry.getValue());
        for (var entry : reaction.products().entrySet()) out = out.plus(entry.getKey(), extent * entry.getValue());
        return out;
    }

    private static boolean hot(Reaction reaction, double temperatureK) {
        return temperatureK >= reaction.condition().minTempK();
    }

    /** 以 CO 为还原剂的一步：受动力学份额、煤气里可用的 CO 两头限制。 */
    private static Mixture reduce(Mixture work, Reaction reaction, Substance oxide, double share, double floor, double temperatureK) {
        if (!hot(reaction, temperatureK) || share <= 0) {
            return work;
        }
        double perOxide = reaction.reactants().get(oxide);
        double extent = Math.min(share * work.amountOf(oxide) / perOxide, usableCo(work, floor));
        return apply(work, reaction, extent);
    }

    /** 煤气穿过一层料。返回离开这一层的煤气。 */
    /** 每 20 秒完成 share 的过程，在 periods 个 20 秒里完成的份额。 */
    private static double over(double share, double periods) {
        return 1 - Math.pow(1 - Math.min(1, share), periods);
    }

    /**
     * 煤气穿过一层料。periods：这一步相当于几个 20 秒（一层两份炭要烧 40 秒，料在原地多待一倍时间）。
     * 返回离开这一层的煤气。
     */
    private static Mixture react(Layer layer, Mixture gas, double cellK, double periods) {
        // Cold charge warms at a fixed pace until it matches the gas around it.
        // Raw ore has water or CO2 to drive off first, so it warms more slowly in the same proportion.
        layer.temperatureK = Math.min(cellK,
                layer.temperatureK + BloomeryRules.BURDEN_HEATING_K * periods * layer.reducibility);
        double temperatureK = layer.temperatureK;
        Mixture work = DECOMPOSITION.settle(layer.solids.atTemperature(temperatureK).plusAll(gas));
        double rate = layer.reducibility;
        work = reduce(work, IronChemistry.HEMATITE_TO_MAGNETITE, TRTRSubstances.HEMATITE,
                over(BloomeryRules.RATE_HEMATITE * rate, periods), BloomeryRules.CO_FLOOR_HEMATITE, temperatureK);
        work = reduce(work, IronChemistry.MAGNETITE_TO_WUSTITE, TRTRSubstances.MAGNETITE,
                over(BloomeryRules.RATE_MAGNETITE * rate, periods), BloomeryRules.CO_FLOOR_MAGNETITE, temperatureK);
        work = reduce(work, IronChemistry.WUSTITE_REDUCTION, IronChemistry.WUSTITE,
                over(BloomeryRules.RATE_WUSTITE * rate, periods), BloomeryRules.CO_FLOOR_WUSTITE, temperatureK);
        if (hot(IronChemistry.CARBURIZATION, temperatureK)) {
            // Iron takes up carbon only where the gas is richer in CO than the FeO/Fe line and the layer has
            // (nearly) no wustite left to buffer it.
            double excess = (coShare(work) - BloomeryRules.CO_FLOOR_WUSTITE) / (1 - BloomeryRules.CO_FLOOR_WUSTITE);
            double iron = work.amountOf(TRTRSubstances.IRON);
            double cementite = work.amountOf(IronChemistry.CEMENTITE);
            double atoms = iron + 3 * cementite;
            double clean = atoms <= 1e-9 ? 0
                    : 1 - work.amountOf(IronChemistry.WUSTITE) / (BloomeryRules.CARBURISE_WUSTITE_GATE * atoms);
            if (excess > 0 && clean > 0) {
                double room = BloomeryRules.carbonPerIron(BloomeryRules.SOLID_CARBON_LIMIT) * atoms - cementite;
                double extent = Math.min(Math.min(BloomeryRules.CARBURISE_RATE * periods * atoms * excess * clean, room),
                        Math.min(work.amountOf(TRTRSubstances.CARBON), iron / 3));
                work = apply(work, IronChemistry.CARBURIZATION, Math.max(0, extent));
            }
        }
        layer.solids = work.filter(substance -> !isGas(substance)).atTemperature(Heat.AMBIENT_K);
        return work.filter(ShaftFurnace::isGas);
    }

    /** 炉缸那一格（最底下 4 层）每 mol 炭要加热的炉料质量，相对标准装料。没有炭时按 3 倍算。 */
    public double hearthLoad() {
        double carbon = 0, mass = 0;
        for (int index = 0; index < Math.min(BloomeryRules.LAYERS_PER_CELL, layers.size()); index++) {
            Layer layer = layers.get(index);
            carbon += layer.carbonMol();
            mass += layer.solids.totalMass() - layer.carbonMol() * TRTRSubstances.CARBON.molarMass();
        }
        if (mass <= 1e-9) {
            return 0;
        }
        return carbon <= 1e-9 ? 3 : Math.min(3, mass / carbon / BloomeryRules.referenceLoad());
    }

    /**
     * 下行一层。tuyereK 是模型给出的风口温度；冷料压炉后的炉缸温度在这里算。
     */
    public Descent descend(double tuyereK) {
        if (layers.isEmpty()) {
            return null;
        }
        double hearthK = BloomeryRules.hearthK(tuyereK, hearthLoad());
        double periods = descentSeconds() / (double) BloomeryRules.DESCENT_SECONDS;
        Layer bottom = layers.removeFirst();
        Descent result = hearth(bottom, hearthK);
        Mixture gas = hearthGas;
        for (int index = 0; index < layers.size(); index++) {
            gas = react(layers.get(index), gas, BloomeryRules.shaftK(hearthK, index), periods);
        }
        descents++;
        last = new Descent(result.hearthK(), result.slagFlowed(), result.ironToBloom(), result.ironToMelt(), coShare(gas));
        return last;
    }

    private Mixture hearthGas = Mixture.empty(Heat.AMBIENT_K);

    private static boolean isMetal(Substance substance) {
        return substance.equals(TRTRSubstances.IRON) || substance.equals(IronChemistry.CEMENTITE)
                || substance.equals(IronChemistry.PHOSPHORUS) || substance.equals(com.trtr.chem.IronworksChemistry.MANGANESE);
    }

    private Descent hearth(Layer layer, double hearthK) {
        Mixture work = DECOMPOSITION.settle(layer.solids.atTemperature(hearthK));
        // The blast burns the layer's charcoal: CO above the co_formation threshold, CO2 in a fire too cold for it.
        // Direct reduction and phosphorus reduction draw on the same carbon and give CO mol for mol, so the gas
        // volume is the same either way; only carbon that dissolves in molten iron is lost to the gas.
        double carbon = work.amountOf(TRTRSubstances.CARBON);
        work = work.plus(TRTRSubstances.CARBON, -carbon);
        boolean reducing = hot(TRTRReactions.CO_FORMATION, hearthK);
        work = work.plus(reducing ? TRTRSubstances.CARBON_MONOXIDE : TRTRSubstances.CARBON_DIOXIDE, carbon);
        // Oxides that arrive unprepared take fresh gas before anything above them does.
        work = reduce(work, IronChemistry.HEMATITE_TO_MAGNETITE, TRTRSubstances.HEMATITE, 1, BloomeryRules.CO_FLOOR_HEMATITE, hearthK);
        work = reduce(work, IronChemistry.MAGNETITE_TO_WUSTITE, TRTRSubstances.MAGNETITE, 1, BloomeryRules.CO_FLOOR_MAGNETITE, hearthK);
        // Melting FeO runs over the sponge before it meets the gangue: it burns carbon out of the iron first.
        if (hot(IronChemistry.SLAG_DECARBURIZATION, hearthK)) {
            double extent = Math.min(work.amountOf(IronChemistry.CEMENTITE),
                    BloomeryRules.DECARB_PER_WUSTITE * work.amountOf(IronChemistry.WUSTITE));
            work = apply(work, IronChemistry.SLAG_DECARBURIZATION, extent);
        }
        work = SLAGGING.settle(work);
        double budget = reducing ? carbon : 0;
        if (hot(IronChemistry.DIRECT_REDUCTION, hearthK)) {
            double extent = Math.min(BloomeryRules.DIRECT_REDUCTION_SHARE * work.amountOf(IronChemistry.WUSTITE), budget);
            work = work.plus(IronChemistry.WUSTITE, -extent).plus(TRTRSubstances.IRON, extent);
            budget -= extent;
        }
        // Phosphorus the lime did not fix: a share is reduced into the iron, the rest stays in the slag as oxide.
        // Ore charged unroasted still carries it as the element, and all of that dissolves in the iron.
        if (hot(IronChemistry.PHOSPHORUS_REDUCTION, hearthK)) {
            double extent = Math.min(BloomeryRules.PHOSPHORUS_TO_METAL_SHARE
                    * work.amountOf(IronChemistry.PHOSPHORUS_PENTOXIDE) / 2, budget / 10);
            work = work.plus(IronChemistry.PHOSPHORUS_PENTOXIDE, -2 * extent).plus(IronChemistry.PHOSPHORUS, extent);
            budget -= 10 * extent;
        }
        // Manganese ore in the charge (docs/013 "含锰者天然出钢"): a share of the MnO2 is reduced on the charcoal bed
        // (016 manganese_reduction, MnO2 + 2C -> Mn + 2CO), and the manganese carries carbon into the sponge.
        double pyrolusite = work.amountOf(com.trtr.chem.IronworksChemistry.PYROLUSITE);
        if (pyrolusite > 1e-9 && hearthK >= 1500) {
            double extent = Math.min(BloomeryRules.MANGANESE_TO_METAL_SHARE * pyrolusite, budget / 2);
            work = work.plus(com.trtr.chem.IronworksChemistry.PYROLUSITE, -extent)
                    .plus(com.trtr.chem.IronworksChemistry.MANGANESE, extent);
            budget -= 2 * extent;
            double carbonIn = Math.max(0, Math.min(Math.min(BloomeryRules.CARBON_PER_MANGANESE * extent, budget),
                    work.amountOf(TRTRSubstances.IRON) / 3));
            work = work.plus(TRTRSubstances.IRON, -3 * carbonIn).plus(IronChemistry.CEMENTITE, carbonIn)
                    .plus(TRTRSubstances.CARBON_MONOXIDE, -carbonIn);
            budget -= carbonIn;
        }
        Mixture metal = work.filter(ShaftFurnace::isMetal);
        double iron = BloomeryRules.metallicIronMol(metal);
        boolean molten = iron > 1e-9 && hearthK >= com.trtr.chem.AlloySteel.liquidusK(IronProperties.carbonPercent(metal));
        if (molten) {
            // Liquid iron trickling through the charcoal bed takes up carbon to about 4%.
            double wanted = BloomeryRules.carbonPerIron(BloomeryRules.PIG_CARBON_PERCENT) * iron
                    - metal.amountOf(IronChemistry.CEMENTITE);
            double extent = Math.max(0, Math.min(Math.min(wanted, budget), metal.amountOf(TRTRSubstances.IRON) / 3));
            metal = metal.plus(TRTRSubstances.IRON, -3 * extent).plus(IronChemistry.CEMENTITE, extent);
            work = work.plus(TRTRSubstances.CARBON_MONOXIDE, -extent);
            melt = melt.plusAll(metal);
        } else {
            bloom = bloom.plusAll(metal);
        }
        Mixture rest = work.filter(substance -> !isGas(substance) && !isMetal(substance));
        boolean flows = hot(IronChemistry.FAYALITE_FORMATION, hearthK);
        if (flows) {
            double kept = molten ? 0 : BloomeryRules.SLAG_ENTRAINED;
            bloom = bloom.plusAll(rest.scaled(kept));
            slag = slag.plusAll(rest.scaled(1 - kept));
        } else {
            // Nothing melts: gangue, unreduced ore and sponge freeze together into a scaffold.
            bloom = bloom.plusAll(rest);
        }
        hearthGas = work.filter(ShaftFurnace::isGas);
        return new Descent(hearthK, flows, molten ? 0 : iron, molten ? iron : 0, 0);
    }

    // ---- products

    public Descent lastDescent() {
        return last;
    }

    public int descents() {
        return descents;
    }

    /** 最底一层烧掉了几成，也就是整根料柱往下坐了几成层高。 */
    public double fallen() {
        return Math.min(1, progress / descentPieces());
    }

    /** 最底一层烧到哪了，按一只风箱的风折成秒。 */
    public int progress() {
        return (int) (progress * BloomeryRules.DESCENT_SECONDS);
    }

    /** 渣面：0 空，1 淹到风口。铁水也占地方。 */
    public double slagLevel() {
        return (slag.totalMoles() + melt.totalMoles()) / BloomeryRules.SLAG_CAPACITY_MOL;
    }

    public Mixture slag() {
        return slag;
    }

    public Mixture melt() {
        return melt;
    }

    public boolean hasBloom() {
        return !bloom.isEmpty();
    }

    /**
     * 铁坯的成分，按锻造模块的记法：金属铁、单质碳（渗碳体拆开）、磷，加上夹带的渣。常温。
     */
    public Mixture bloom() {
        double cementite = bloom.amountOf(IronChemistry.CEMENTITE);
        return bloom.plus(IronChemistry.CEMENTITE, -cementite).plus(TRTRSubstances.IRON, 3 * cementite)
                .plus(TRTRSubstances.CARBON, cementite).atTemperature(Heat.AMBIENT_K);
    }

    public double bloomIronMol() {
        return BloomeryRules.metallicIronMol(bloom);
    }

    public double bloomCarbonPercent() {
        return IronProperties.carbonPercent(bloom());
    }

    public double bloomSlagPercent() {
        return IronProperties.slagPercent(bloom());
    }

    public double meltIronMol() {
        return BloomeryRules.metallicIronMol(melt);
    }

    /** 已投入的矿石带进来的铁（mol）。 */
    public double ironCharged() {
        return ironCharged;
    }

    /** 已经取走的金属铁（铁坯和生铁，mol）。 */
    public double ironTaken() {
        return ironTaken;
    }

    /** 这一炉放出去的生铁里的铁（mol）。 */
    public double castIronTapped() {
        return castIronTapped;
    }

    /** 铁回收率：金属铁（炉里的铁坯、铁水，加上已经取走的）÷ 矿石带进来的铁。 */
    public double recovery() {
        return ironCharged <= 1e-9 ? 0 : (bloomIronMol() + meltIronMol() + ironTaken) / ironCharged;
    }

    /** 这一炉的结果：生铁（含已放出的）多于铁坯算生铁；否则看铁坯的含渣与含碳。 */
    public Outcome outcome() {
        return BloomeryRules.outcome(bloomIronMol(), bloomCarbonPercent(), bloomSlagPercent(),
                meltIronMol() + castIronTapped);
    }

    /** 取出铁坯（已换成锻造模块的记法）。 */
    public Mixture takeBloom() {
        Mixture taken = bloom();
        ironTaken += bloomIronMol();
        castIronTapped = 0;
        bloom = Mixture.empty(Heat.AMBIENT_K);
        return taken;
    }

    /** 放渣：渣全部流出。 */
    public Mixture tapSlag() {
        Mixture tapped = slag.atTemperature(Heat.AMBIENT_K);
        slag = Mixture.empty(Heat.AMBIENT_K);
        return tapped;
    }

    /** 放铁水。 */
    public Mixture tapMelt() {
        Mixture tapped = melt.atTemperature(Heat.AMBIENT_K);
        ironTaken += meltIronMol();
        castIronTapped += meltIronMol();
        melt = Mixture.empty(Heat.AMBIENT_K);
        return tapped;
    }

    /** 清空料柱，返回各层。 */
    public List<Layer> removeLayers() {
        List<Layer> removed = new ArrayList<>(layers);
        layers.clear();
        progress = 0;
        return removed;
    }

    // ---- persistence (plain values; the block entity maps them to NBT)

    public Mixture rawBloom() {
        return bloom;
    }

    public Map<Long, Integer> blastTimers() {
        return Collections.unmodifiableMap(blast);
    }

    public void restore(List<Layer> layers, Mixture bloom, Mixture melt, Mixture slag, int progress, double ironCharged,
            double ironTaken, double castIronTapped, int descents, Map<Long, Integer> blast) {
        this.ironTaken = ironTaken;
        this.castIronTapped = castIronTapped;
        this.layers.clear();
        this.layers.addAll(layers);
        this.bloom = bloom;
        this.melt = melt;
        this.slag = slag;
        this.progress = (double) progress / BloomeryRules.DESCENT_SECONDS;
        this.ironCharged = ironCharged;
        this.descents = descents;
        this.blast.clear();
        this.blast.putAll(blast);
    }
}
