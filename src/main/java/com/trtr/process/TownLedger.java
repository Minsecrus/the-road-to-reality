package com.trtr.process;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.trtr.process.HouseholdRules.Need;

/**
 * 一座村镇的账：几口人，地里和矿里还有多少，仓里存着什么，家家户户手里还剩几天的用度。一天一天地过：
 * 先从自己的出产里留够自家用的，吃、用，再下地，剩下的工夫做自己拿手的东西。
 *
 * <p>货不会凭空来，也不会凭空没：
 * <ul>
 * <li>做出来的每一件都花了工（价值就是工，{@link Economy}），矿还要从自己那座矿床里挖，挖完就没了。</li>
 * <li>卖掉多少，仓里就少多少，剩得少就贵；仓满了没人来买，就不再做。</li>
 * <li>买进来的是过日子、干活用得上的，够用了就不再买，用掉才会再买；缺得厉害才肯出高价。</li>
 * <li>日子过得好不好、有没有像样的工具，决定一天能做多少（和自家居民同一条 {@link SettlerRules#efficiency}）。
 * 所以卖给他们盐和工具，他们就做得出更多东西来换。</li>
 * </ul>
 * 一天就是一步，隔多久没人管，回头一天一天补上，和天天看着算的一样。
 */
public final class TownLedger {
    /** 一样出产。 */
    public static final class Line {
        private final String good;
        private double reserve;
        private double stock;

        /** @param reserve 地里还剩几件；每年长得出来的是正无穷 */
        public Line(String good, double reserve, double stock) {
            this.good = good;
            this.reserve = reserve;
            this.stock = stock;
        }

        public String good() {
            return good;
        }

        public double reserve() {
            return reserve;
        }

        public double stock() {
            return stock;
        }
    }

    /** 一样东西顶哪一项用度，顶多少价值。 */
    public record Use(Need need, double worth) {}

    /** 账外的行情：价钱跟着世上的技术走，用度跟着天气走。 */
    public interface Market {
        /** 一件的基准价值；没人知道返回 NaN。 */
        double value(String good);

        /** 一个人一天在这一项上用掉多少，按价值计。口粮和工具不问这里。 */
        double perPersonDay(Need need);

        /** 这样出产自己用得上的话，一件顶什么；用不上返回 null。 */
        Use ownUse(String good);
    }

    /** 住在产地的长处：矿在脚下，人人会做，一个工做得出别处两个工的货。 */
    private static final double ADVANTAGE = 2;
    /** 仓里平常存着这么多天的出产，这时按基准价值卖；存到两倍就满了，歇手。 */
    private static final double NORMAL_DAYS = 10;
    /** 种地以外的工夫平常占多少。 */
    private static final double CRAFT_SHARE = 0.4;
    /** 手里没有像样的工具，一天只做得出八成。 */
    private static final double BARE_HANDS = 0.8;
    /** 学会新工艺的长进：熟练一倍省两成工（Wright 1936 的学习曲线，b = 0.322）。 */
    private static final double LEARNING = 0.322;
    /** 一户人家平常备着够用几天的：吃的二十天，别的一个月；衣服、陶罐、工具本来就用得久，备着一年的。 */
    private static final double FOOD_DAYS = 20;
    private static final double PANTRY_DAYS = 30;

    private int people;
    private final int houses;
    /** 周围的地一天最多出几份口粮。 */
    private final double land;
    private final List<Line> lines;
    private final EnumMap<Need, Double> larder = new EnumMap<>(Need.class);
    private final EnumSet<Need> lacking = EnumSet.noneOf(Need.class);
    private int hungryDays;
    private int goodDays;
    private int sheets;

    public TownLedger(int people, int houses, double land, List<Line> lines) {
        this.people = people;
        this.houses = houses;
        this.land = land;
        this.lines = new ArrayList<>(lines);
    }

    /** 头一次立账：仓里是平常的存货；吃的备足，外头来的盐和好工具只剩一点底。 */
    public void settleIn(Market market) {
        for (Line line : lines) line.stock = Math.min(line.reserve, Math.floor(normal(line, market)));
        for (Need need : Need.values()) {
            double share = switch (need) {
                case FOOD -> 1;
                case SALT, TOOLS, MEDICINE -> 0.2;
                default -> 0.5;
            };
            larder.put(need, share * target(need, market));
        }
    }

    public int people() {
        return people;
    }

    public int houses() {
        return houses;
    }

    public double land() {
        return land;
    }

    public List<Line> lines() {
        return java.util.Collections.unmodifiableList(lines);
    }

    /** 家家户户手里的一项用度，按价值计（口粮一份是 1）。 */
    public double larder(Need need) {
        return larder.getOrDefault(need, 0.0);
    }

    /** 昨天不够用的几项。 */
    public Set<Need> lacking() {
        return java.util.Collections.unmodifiableSet(lacking);
    }

    public int hungryDays() {
        return hungryDays;
    }

    public int goodDays() {
        return goodDays;
    }

    /** 学会了几张配料单。 */
    public void setSheets(int sheets) {
        this.sheets = sheets;
    }

    /** 读档。 */
    public void restore(Map<Need, Double> larder, Set<Need> lacking, int hungryDays, int goodDays) {
        this.larder.clear();
        this.larder.putAll(larder);
        this.lacking.clear();
        this.lacking.addAll(lacking);
        this.hungryDays = hungryDays;
        this.goodDays = goodDays;
    }

    private Line line(String good) {
        for (Line line : lines) if (line.good.equals(good)) return line;
        return null;
    }

    // ---- 一天

    public void day(Market market) {
        keepForThemselves(market);

        lacking.clear();
        for (Need need : Need.values()) {
            if (need == Need.TOOLS) continue; // worn by the work, below
            if (!use(need, people * perPersonDay(need, market))) lacking.add(need);
        }

        double work = people * Freight.DAY_WAGE * SettlerRules.efficiency(mood());
        double worn = work * HouseholdRules.TOOL_SHARE;
        double equipped = worn <= 0 ? 1 : Math.min(1, larder(Need.TOOLS) / worn);
        if (!use(Need.TOOLS, worn)) lacking.add(Need.TOOLS);
        work *= BARE_HANDS + (1 - BARE_HANDS) * equipped;

        // The fields first: a ration is half a day's work, as in the value table.
        double wanted = Math.max(0, FOOD_DAYS * people - larder(Need.FOOD));
        double grown = Math.min(wanted, Math.min(land, work));
        larder.merge(Need.FOOD, grown, Double::sum);
        craft(work - grown, market);

        boolean fed = !lacking.contains(Need.FOOD);
        hungryDays = fed ? 0 : hungryDays + 1;
        goodDays = fed && lacking.size() <= 2 ? goodDays + 1 : 0;
        if (hungryDays >= SettlerRules.STARVE_DAYS && people > 1) people--;
        else if (goodDays >= SettlerRules.ARRIVAL_INTERVAL_DAYS && people < houses * (int) HouseholdRules.HOUSEHOLD) {
            people++;
            goodDays = 0;
        }
    }

    /** 自家做的东西先自家用：盐村不缺盐，伐木的不缺柴。 */
    private void keepForThemselves(Market market) {
        for (Line line : lines) {
            Use use = market.ownUse(line.good);
            if (use == null || !(use.worth() > 0)) continue;
            int kept = (int) Math.min(Math.floor(line.stock), Math.ceil((target(use.need(), market) - larder(use.need())) / use.worth()));
            if (kept <= 0) continue;
            line.stock -= kept;
            larder.merge(use.need(), kept * use.worth(), Double::sum);
        }
    }

    private boolean use(Need need, double amount) {
        double have = larder(need);
        larder.put(need, Math.max(0, have - amount));
        return have + 1e-9 >= amount;
    }

    private double perPersonDay(Need need, Market market) {
        return switch (need) {
            case FOOD -> 1;
            case TOOLS -> Freight.DAY_WAGE * HouseholdRules.TOOL_SHARE;
            default -> market.perPersonDay(need);
        };
    }

    /** 日子过得怎么样，和自家居民同一张表。 */
    private int mood() {
        return SettlerRules.satisfaction(new SettlerRules.Needs(!lacking.contains(Need.FOOD), true, !lacking.contains(Need.SALT), 1,
                !lacking.contains(Need.CLOTHING), !lacking.contains(Need.POTTERY), false, false, true, true, false, false, false,
                !lacking.contains(Need.WARMTH)), 0);
    }

    /** 剩下的工夫做自己拿手的：主业占一半，副业分另一半；哪样仓满了、矿空了，工夫就挪给别的。 */
    private void craft(double work, Market market) {
        double left = work;
        for (int round = 0; round < 2 && left > 1e-9; round++) {
            double pool = left;
            for (Line line : lines) {
                double value = market.value(line.good);
                if (!(value > 0)) continue;
                double hours = round == 0 ? pool * share(line) : left;
                double made = Math.min(hours * ADVANTAGE * skill() / value, Math.min(line.reserve, 2 * normal(line, market) - line.stock));
                if (made <= 0) continue;
                line.stock += made;
                line.reserve -= made;
                left -= made * value / ADVANTAGE / skill();
            }
        }
    }

    private double share(Line line) {
        int at = lines.indexOf(line);
        return lines.size() == 1 ? 1 : at == 0 ? 0.5 : 0.5 / (lines.size() - 1);
    }

    private double skill() {
        return Math.pow(1 + sheets, LEARNING);
    }

    /** 这样东西平常存多少件。 */
    private double normal(Line line, Market market) {
        double value = market.value(line.good);
        return !(value > 0) ? 0 : Math.max(1, people * Freight.DAY_WAGE * CRAFT_SHARE * share(line) * ADVANTAGE * skill() / value * NORMAL_DAYS);
    }

    /** 一项用度平常备多少，按价值计。 */
    private double target(Need need, Market market) {
        double days = switch (need) {
            case FOOD -> FOOD_DAYS;
            case CLOTHING, POTTERY, TOOLS -> HouseholdRules.YEAR_DAYS;
            default -> PANTRY_DAYS;
        };
        return days * people * perPersonDay(need, market);
    }

    // ---- 买卖

    /** 存量对平常的比例定出来的价钱系数，和自家仓库同一条线（{@link Economy#scarcity}）：平常是 1，越少越贵。 */
    private static double factor(double have, double normal) {
        return Economy.scarcity(have, normal / Economy.TARGET_STOCK_DAYS);
    }

    /** 此刻买一件要多少；不卖、卖完了返回 NaN。 */
    public double ask(String good, Market market) {
        Line line = line(good);
        return line == null || line.stock < 1 ? Double.NaN : market.value(good) * factor(line.stock, normal(line, market));
    }

    /** 仓里取走 count 件。 */
    public void sell(String good, int count) {
        Line line = line(good);
        if (line == null || line.stock + 1e-9 < count) throw new IllegalArgumentException("The town has not got " + count + " of " + good);
        line.stock = Math.max(0, line.stock - count);
    }

    /** 有人往仓里放了几件他们自己的出产（村里的桶）。 */
    public void put(String good, int count) {
        Line line = line(good);
        if (line != null) line.stock += count;
    }

    /** 收几件、一共出多少。 */
    public record Bid(Need need, double worth, int count, double total) {
        public static final Bid NONE = new Bid(null, 0, 0, 0);
    }

    /**
     * 有人拿来 count 件一样的东西，他们收几件、出多少。一件一件往上加，越买越不缺，也就越不肯出高价；
     * 够用了、钱不够了就停。吃的便宜的时候宁可买，省下人手去做别的，所以肯多备一倍。
     *
     * @param value 一件的基准价值：再缺也不会为一件东西出远过它用处的价
     * @param means 付得出多少
     */
    public Bid bid(Use use, double value, int count, double means, Market market) {
        double target = target(use.need(), market), room = (use.need() == Need.FOOD ? 2 : 1) * target;
        double worth = use.worth();
        if (!(worth > 0) || !(value > 0) || target <= 0) return Bid.NONE;
        double each = Math.min(value, worth * FANCY);
        double have = larder(use.need()), total = 0;
        int taken = 0;
        // The first piece is bought as long as they run short of it, even if it is more than they need: nobody buys half an axe.
        while (taken < count && have < room - 1e-9 && (taken == 0 && have < 0.5 * room || have + worth <= room + 1e-9)) {
            double price = each * factor(have + worth, target);
            if (total + price > means + 1e-9) break;
            total += price;
            have += worth;
            taken++;
        }
        return taken == 0 ? Bid.NONE : new Bid(use.need(), worth, taken, total);
    }

    /** 为一件比用处贵的好东西，最多多付这么多。 */
    private static final double FANCY = 1.5;

    /** 买下了：东西分到各家。 */
    public void buy(Bid bid) {
        if (bid.count() > 0) larder.merge(bid.need(), bid.count() * bid.worth(), Double::sum);
    }

    /** 眼下最缺的几项，缺得厉害的在前：备的不到平常的一半。 */
    public List<Need> wants(Market market) {
        List<Need> short_ = new ArrayList<>();
        EnumMap<Need, Double> share = new EnumMap<>(Need.class);
        for (Need need : Need.values()) {
            double target = target(need, market);
            double have = target <= 0 ? 1 : larder(need) / target;
            share.put(need, have);
            if (have < 0.5) short_.add(need);
        }
        short_.sort(java.util.Comparator.comparingDouble(share::get));
        return short_;
    }
}
