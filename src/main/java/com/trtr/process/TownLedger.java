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
 * <li>鱼、奶、肉放着会坏（{@link Hoard}）：仓里的、家里的都一样一天天老，到头的扔掉。所以会坏的只存几天的，也只买吃得完的。</li>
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
        private final Hoard stock;

        /** @param reserve 地里还剩几件；每年长得出来的是正无穷 */
        public Line(String good, double reserve, Hoard stock) {
            this.good = good;
            this.reserve = reserve;
            this.stock = stock;
        }

        public Line(String good, double reserve, double stock) {
            this(good, reserve, new Hoard(Hoard.FOREVER, stock));
        }

        public String good() {
            return good;
        }

        public double reserve() {
            return reserve;
        }

        public double stock() {
            return stock.total();
        }

        /** 分几批，各还能放几天。 */
        public Hoard hoard() {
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

        /** 刚做好的能放几天，按常温算。 */
        default double keeps(String good) {
            return Hoard.FOREVER;
        }

        /** 外头订下还没来取的件数：先做它，仓里存到这个数也不歇手。 */
        default double ordered(String good) {
            return 0;
        }

        /** 这几天的冷热，过一天顶常温的几天（{@link Freshness#rate}）。 */
        default double ageing() {
            return 1;
        }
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
    private final EnumMap<Need, Hoard> larder = new EnumMap<>(Need.class);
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
        for (Line line : lines) line.stock.add(market.keeps(line.good), Math.min(line.reserve, Math.floor(normal(line, market))));
        for (Need need : Need.values()) {
            double share = switch (need) {
                case FOOD -> 1;
                case SALT, TOOLS, MEDICINE -> 0.2;
                default -> 0.5;
            };
            larder.put(need, new Hoard(Hoard.FOREVER, share * target(need, market)));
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
        return pantry(need).total();
    }

    /** 同上，分几批，各还能放几天。 */
    public Hoard pantry(Need need) {
        return larder.computeIfAbsent(need, key -> new Hoard());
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
    public void restore(Map<Need, Hoard> larder, Set<Need> lacking, int hungryDays, int goodDays) {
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
        for (Line line : lines) line.stock.age(market.ageing());
        pantry(Need.FOOD).age(market.ageing());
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
        pantry(Need.FOOD).add(Hoard.FOREVER, grown); // grain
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
            double room = room(use.need(), target(use.need(), market), line.stock.batches().isEmpty() ? 0 : line.stock.batches().getFirst().left(), market);
            int kept = (int) Math.min(Math.floor(line.stock()), Math.ceil((room - larder(use.need())) / use.worth()));
            if (kept <= 0) continue;
            for (Hoard.Batch batch : line.stock.take(kept)) {
                pantry(use.need()).add(use.need() == Need.FOOD ? batch.left() : Hoard.FOREVER, batch.amount() * use.worth());
            }
        }
    }

    private boolean use(Need need, double amount) {
        double have = larder(need);
        pantry(need).take(amount);
        return have + 1e-9 >= amount;
    }

    /** 这一项最多备到多少：会坏的吃的，只备坏之前吃得完的。 */
    private double room(Need need, double most, double left, Market market) {
        return need != Need.FOOD || left == Hoard.FOREVER ? most
                : Math.min(most, larder(need) - pantry(need).within(left) + people * Math.floor(left / Math.max(0.05, market.ageing())));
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

    /** 剩下的工夫先做人家订的，再做自己拿手的：主业占一半，副业分另一半；哪样仓满了、矿空了，工夫就挪给别的。 */
    private void craft(double work, Market market) {
        double left = work;
        for (Line line : lines) {
            double ordered = market.ordered(line.good);
            if (ordered > 0) left -= make(line, left, ordered + normal(line, market), market);
        }
        for (int round = 0; round < 2 && left > 1e-9; round++) {
            double pool = left;
            for (Line line : lines) {
                left -= make(line, Math.min(left, round == 0 ? pool * share(line) : left), 2 * normal(line, market), market);
            }
        }
    }

    /** 花 hours 这么多工夫做一样，仓里有了 most 件就停。返回真花了多少。 */
    private double make(Line line, double hours, double most, Market market) {
        double value = market.value(line.good);
        if (!(value > 0)) return 0;
        double made = Math.min(hours * ADVANTAGE * skill() / value, Math.min(line.reserve, most - line.stock()));
        if (made <= 0) return 0;
        line.stock.add(market.keeps(line.good), made);
        line.reserve -= made;
        return made * value / ADVANTAGE / skill();
    }

    private double share(Line line) {
        int at = lines.indexOf(line);
        return lines.size() == 1 ? 1 : at == 0 ? 0.5 : 0.5 / (lines.size() - 1);
    }

    private double skill() {
        return Math.pow(1 + sheets, LEARNING);
    }

    /** 这样东西平常存多少件；会坏的只存保质期一半的日子，不等它烂在仓里。 */
    private double normal(Line line, Market market) {
        double value = market.value(line.good);
        double days = Math.min(NORMAL_DAYS, market.keeps(line.good) / Math.max(0.05, market.ageing()) / 2);
        return !(value > 0) ? 0 : Math.max(1, people * Freight.DAY_WAGE * CRAFT_SHARE * share(line) * ADVANTAGE * skill() / value * days);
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
        return line == null || line.stock() < 1 ? Double.NaN : market.value(good) * factor(line.stock(), normal(line, market));
    }

    /** 仓里取走 count 件，先取存得久的。返回拿的是哪几批。 */
    public List<Hoard.Batch> sell(String good, int count) {
        Line line = line(good);
        if (line == null || line.stock() + 1e-9 < count) throw new IllegalArgumentException("The town has not got " + count + " of " + good);
        return line.stock.take(count);
    }

    /** 有人往仓里放了几件他们自己的出产（村里的桶），还能放 left 天。 */
    public void put(String good, int count, double left) {
        Line line = line(good);
        if (line != null) line.stock.add(left, count);
    }

    /** 收几件、一共出多少；left 是这几件还能放几天。 */
    public record Bid(Need need, double worth, int count, double total, double left) {
        public static final Bid NONE = new Bid(null, 0, 0, 0, 0);
    }

    /**
     * 有人拿来 count 件一样的东西，他们收几件、出多少。一件一件往上加，越买越不缺，也就越不肯出高价；
     * 够用了、钱不够了就停。吃的便宜的时候宁可买，省下人手去做别的，所以肯多备一倍。
     *
     * @param value 一件的基准价值：再缺也不会为一件东西出远过它用处的价
     * @param means 付得出多少
     * @param left  还能放几天：会坏的只买坏之前吃得完的
     */
    public Bid bid(Use use, double value, int count, double means, double left, Market market) {
        double target = target(use.need(), market), room = room(use.need(), (use.need() == Need.FOOD ? 2 : 1) * target, left, market);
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
        return taken == 0 ? Bid.NONE : new Bid(use.need(), worth, taken, total, left);
    }

    /** 为一件比用处贵的好东西，最多多付这么多。 */
    private static final double FANCY = 1.5;

    /** 买下了：东西分到各家。 */
    public void buy(Bid bid) {
        if (bid.count() > 0) pantry(bid.need()).add(bid.need() == Need.FOOD ? bid.left() : Hoard.FOREVER, bid.count() * bid.worth());
    }

    /** 这一项离备齐还差多少，按价值计（吃的按口粮）。 */
    public double gap(Need need, Market market) {
        return Math.max(0, target(need, market) - larder(need));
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
