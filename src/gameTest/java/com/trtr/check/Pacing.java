package com.trtr.check;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.mojang.logging.LogUtils;
import com.trtr.TRTRItems;
import com.trtr.bronze.BronzeModule;
import com.trtr.integration.CrossModuleLinks;
import com.trtr.lime.LimeModule;
import com.trtr.process.BronzeSmelting;
import com.trtr.process.Carburising;
import com.trtr.process.Forging;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * 早期流程的账本：从燧石到一把钢工具，每一段要采多少、烧多少、等多少秒、点多少下。等的秒数按一件件接着做算，能同时等的没有折算。
 * 数字不是抄来的——{@link com.trtr.ProgressionSmoke} 走整条主线时顺手记下来的，它用的是真方块、真规则。
 * 写到 {@code run/m0-gametest/trtr-pacing-ledger.tsv}。
 *
 * <p>只有少数几样量不出来（砂矿要淘多少筛是概率，一把镐要锤多少下主线上没锻），
 * 由各自的规则算出来，在报告里标作 computed。
 */
public final class Pacing {
    private static final org.slf4j.Logger LOG = LogUtils.getLogger();

    /** 一段流程的账。 */
    public static final class Stage {
        final String name;
        int actions;
        int seconds;
        int fuel;
        int heaps;
        double winning;
        final Map<String, Integer> gathered = new TreeMap<>();

        Stage(String name) {
            this.name = name;
        }
    }

    private static final Map<String, Stage> STAGES = new LinkedHashMap<>();
    private static Stage stage = new Stage("before");

    /**
     * 从天然界来、玩家得自己采的东西：挖的方块、淘的砂、割的草。第二个数是得到一件要在世界里动几下手
     * （掉落概率的倒数，加上出机前的加工），取自各自的规则，不是拍出来的。
     */
    private static final Map<Item, String> NATURE = new LinkedHashMap<>();
    private static final Map<Item, Double> WINNING = new LinkedHashMap<>();

    private static void nature(Item item, String what, double actions) {
        NATURE.put(item, what);
        WINNING.put(item, actions);
    }

    private static boolean filled;

    private static synchronized void fill() {
        if (filled) return;
        filled = true;
        // 无时运时，沙砾有一成概率掉原版燧石，另有四分之一概率掉燧石片（SurvivalInteractions.onPlantDrops）。
        nature(Items.FLINT, "flint from gravel", 10);
        nature(TRTRItems.FLINT.get(), "flint shards from gravel", 4);
        // 纤维草三成四的概率不出纤维（同上，0.75）。
        nature(TRTRItems.PLANT_FIBER.get(), "grass cut for fibre", 1 / 0.75);
        nature(Items.OAK_LOG, "logs felled", 1);
        nature(Items.CLAY_BALL, "clay dug", 1);
        nature(Items.SAND, "sand dug", 1);
        nature(Items.GRAVEL, "gravel dug", 1);
        nature(TRTRItems.LOOSE_STONE.get(), "loose stone picked up", 1);
        nature(Items.GRANITE, "granite mined", 1);
        nature(Items.STONE, "stone mined", 1);
        nature(Items.COBBLESTONE, "stone mined", 1);
        nature(Items.RAW_IRON, "iron ore mined", 1);
        // 一块矿石：挖一下，石锤砸一下（HammerItem），筛子淘一下（SieveItem）。
        nature(TRTRItems.CRUSHED_ORE.get(), "ore mined and crushed", 2);
        nature(TRTRItems.ORE_CONCENTRATE.get(), "ore mined, crushed and washed", 3);
        nature(BronzeModule.TIN_CONCENTRATE.get(), "tin panned from river gravel", pansPerTinLot(false));
        nature(LimeModule.LIMESTONE_ITEM.get(), "limestone mined", 1);
        nature(Items.WATER_BUCKET, "water drawn", 1);
    }

    /** 开始记新的一段。 */
    public static void stage(String name) {
        fill();
        stage = STAGES.computeIfAbsent(name, Stage::new);
    }

    /** 钢工具到手，账到此为止：主线往后走的不记。 */
    public static void close() {
        stage = new Stage("after");
    }

    /** 一次手上的动作：右键、敲一下、合成一次、拉一下风箱。 */
    public static void act() {
        act(1);
    }

    public static void act(int times) {
        stage.actions += times;
    }

    /** 守着火、守着窑、等砂浆干的秒数。 */
    public static void seconds(int seconds) {
        stage.seconds += seconds;
    }

    /** 烧掉的燃料件数。 */
    public static void fuel(int pieces) {
        stage.fuel += pieces;
    }

    public static void heap() {
        stage.heaps++;
    }

    /** 从世界里拿来的一件东西；不是天然物的不记。 */
    public static void gather(ItemStack stack, int count) {
        if (stack.isEmpty() || count <= 0) return;
        gather(stack.getItem(), count);
    }

    public static void gather(Item item, int count) {
        if (count <= 0) return;
        fill();
        String what = NATURE.get(item);
        if (what == null) return;
        stage.gathered.merge(BuiltInRegistries.ITEM.getKey(item).getPath() + " (" + what + ")", count, Integer::sum);
        stage.winning += count * WINNING.getOrDefault(item, 1.0);
    }

    /** 一件物品手上少了几个：use() 前后的对比，天然物才记。 */
    public static void consumed(ItemStack before, ItemStack after) {
        if (before.isEmpty()) return;
        int left = after.isEmpty() || !after.is(before.getItem()) ? 0 : after.getCount();
        gather(before, before.getCount() - left);
    }

    // ---- 算出来的几个数

    /**
     * 一把镐头要在砧上落多少锤：铁坯含渣 25%，一锤在焊合温度下挤掉 30%，打到 2% 以下才算条料；
     * 再按成品表的目标状态拔长、弯折、冲孔，最后定形一下。全部取自 {@link Forging}。
     */
    public static int strikesFor(Forging.Product product) {
        int consolidation = 0;
        for (double slag = Forging.BLOOM_SLAG_PERCENT; slag >= Forging.BAR_SLAG_PERCENT; slag *= 1 - Forging.EXPEL_PER_STRIKE) {
            consolidation++;
        }
        Forging.State target = product.target();
        int shaping = Math.abs(target.length()) + target.bend() + target.holes();
        return consolidation * product.bars() + shaping + 1;
    }

    /**
     * 砂锡要淘多少筛才得一份精矿：一筛里锡石出现的概率是丰度的一半（富集点三倍），
     * 出现时 0.1～0.5 mol，再按"这一筛的量 ÷ 一份的量"折成整份（{@link CrossModuleLinks#panPlacer}）。
     * 这里按上游紧挨着锡矿床（丰度 1）算，富集点与普通河段各一个数。
     */
    public static double pansPerTinLot(boolean trap) {
        double abundance = 1.0;
        double appears = Math.min(1, abundance * 0.5 * (trap ? com.trtr.geology.Prospecting.TRAP_ENRICHMENT : 1));
        double meanMol = 0.1 + 0.2 * abundance;
        return 1 / (appears * meanMol / BronzeSmelting.TIN_CONCENTRATE_MOL);
    }

    // ---- 写出来

    public static List<String> lines() {
        List<String> out = new ArrayList<>();
        out.add("stage\tactions_at_the_bench\tactions_in_the_world\twait_s\twait_min\tfuel_pieces\tcharcoal_heaps\tgathered");
        int actions = 0;
        int seconds = 0;
        int fuel = 0;
        int heaps = 0;
        double winning = 0;
        for (Stage each : STAGES.values()) {
            if (each.actions + each.seconds + each.fuel == 0 && each.gathered.isEmpty()) continue;
            actions += each.actions;
            seconds += each.seconds;
            fuel += each.fuel;
            heaps += each.heaps;
            winning += each.winning;
            out.add(String.format("STAGE\t%s\t%d\t%.0f\t%d\t%.1f\t%d\t%d\t%s", each.name, each.actions, each.winning,
                    each.seconds, each.seconds / 60.0, each.fuel, each.heaps, each.gathered));
        }
        out.add(String.format("TOTAL\tflint to a quenched steel tool\t%d\t%.0f\t%d\t%.1f\t%d\t%d\t", actions, winning,
                seconds, seconds / 60.0, fuel, heaps));
        out.add("computed\tvalue\tfrom");
        for (Forging.Product product : List.of(Forging.Product.PICKAXE_HEAD, Forging.Product.AXE_HEAD,
                Forging.Product.KNIFE_HEAD, Forging.Product.PLATE, Forging.Product.ANVIL)) {
            out.add("COMPUTED\tstrikes for " + product.key() + " (" + product.bars() + " bar)\t" + strikesFor(product)
                    + "\tForging.BLOOM_SLAG_PERCENT, EXPEL_PER_STRIKE, BAR_SLAG_PERCENT, the product table");
        }
        out.add(String.format("COMPUTED\tpans for one tin concentrate, plain river\t%.0f\tProspecting.panSample, CrossModuleLinks.panPlacer",
                pansPerTinLot(false)));
        out.add(String.format("COMPUTED\tpans for one tin concentrate, a trap\t%.0f\tProspecting.panSample, TRAP_ENRICHMENT",
                pansPerTinLot(true)));
        out.add("COMPUTED\tcarburising seconds to the core\t" + (int) Carburising.THROUGH_SECONDS + "\tCarburising.THROUGH_SECONDS");
        out.add("COMPUTED\tcarburising seconds with bone meal\t"
                + (int) (Carburising.THROUGH_SECONDS * Carburising.CATALYST_TIME_FACTOR) + "\tCATALYST_TIME_FACTOR");
        return out;
    }

    public static void write(Path dir) {
        List<String> out = lines();
        out.forEach(line -> LOG.info("TRTR pacing: {}", line));
        try {
            Files.createDirectories(dir);
            Files.write(dir.resolve("trtr-pacing-ledger.tsv"), out, StandardCharsets.UTF_8);
        } catch (Exception error) {
            LOG.warn("TRTR pacing: could not write the ledger", error);
        }
    }

    private Pacing() {}
}
