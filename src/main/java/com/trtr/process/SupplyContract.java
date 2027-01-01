package com.trtr.process;

/**
 * 一份供货合同（docs/055 第 274 条）：什么货、几件、一件多少钱、几天里交齐。
 *
 * <ul>
 * <li>一件货顶样品几件，看它在同一项用度里顶多大用处：成色好的一件顶一件多，差的不到一件，不到样品 {@link #QUALITY} 的不收。
 * 同一项用度里的别种东西也照这个算，所以没有陶罐时拿碗碟去也行。</li>
 * <li>可以分几次交，交一次结一次的钱。价钱从签的那天起就不变，不会像零卖那样越卖越低。</li>
 * <li>过了日子没交齐，合同作废，没交的那部分按一成赔。</li>
 * </ul>
 */
public final class SupplyContract {
    /** 顶样品八成的还收；差得再多就不是说好的东西了。为玩法选的。 */
    public static final double QUALITY = 0.8;
    /** 交期。够邻镇之间来回几趟，也够一间作坊把货做出来；为玩法选的。 */
    public static final int DAYS = 20;
    /** 违约金，按没交的货款算。通行的合同多在一成到三成，取低的。 */
    public static final double DAMAGES = 0.1;

    private final int id;
    private final HouseholdRules.Need need;
    private final String good;
    private final int count;
    private final double worth;
    private final double price;
    private double delivered;

    /**
     * @param good  样品的物品 id
     * @param worth 一件样品在这项用度里顶多少
     * @param price 一件的价钱
     */
    public SupplyContract(int id, HouseholdRules.Need need, String good, int count, double worth, double price, double delivered) {
        this.id = id;
        this.need = need;
        this.good = good;
        this.count = count;
        this.worth = worth;
        this.price = price;
        this.delivered = delivered;
    }

    public int id() {
        return id;
    }

    public HouseholdRules.Need need() {
        return need;
    }

    public String good() {
        return good;
    }

    public int count() {
        return count;
    }

    public double worth() {
        return worth;
    }

    public double price() {
        return price;
    }

    /** 已经交了的，折成样品几件。 */
    public double delivered() {
        return delivered;
    }

    public double remaining() {
        return Math.max(0, count - delivered);
    }

    public boolean done() {
        return remaining() < 1e-6;
    }

    /** 顶 each 用处的一件，折成样品几件；太差的不收，是 0。 */
    public double standard(double each) {
        double share = each / worth;
        return share + 1e-9 < QUALITY ? 0 : share;
    }

    /** 这样的货有 have 件，还要几件。最后一件可以多出零头。 */
    public int wants(double each, int have) {
        double standard = standard(each);
        return standard <= 0 || done() ? 0 : (int) Math.min(have, Math.ceil(remaining() / standard - 1e-9));
    }

    /** 交 pieces 件，返回该付多少；超出约定的零头不算钱。 */
    public double deliver(double each, int pieces) {
        double units = Math.min(remaining(), pieces * standard(each));
        delivered += units;
        return units * price;
    }

    /** 还没付的货款：他们一直给你留着。 */
    public double outstanding() {
        return remaining() * price;
    }

    public double damages() {
        return DAMAGES * outstanding();
    }
}
