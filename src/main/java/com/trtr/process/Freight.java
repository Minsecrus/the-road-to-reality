package com.trtr.process;

/**
 * 运费从真的花费里来：人要吃饭拿工钱，牲口要喂，走多久花多久，摊到装得下的那么多货上。行商上门、邻镇送货都用这一份，
 * 自己派车去运就不再另收，花的是自己的人、车和油。
 *
 * <p>由此得出的比例和史料合得上：重货走陆路走不远，水运便宜好几倍，贵重的东西走多远都划得来
 * （戴克里先限价令，公元 301 年：一车麦子陆路走三百罗马里，运费就和麦价一样多）。
 */
public final class Freight {
    /** 白天赶路的刻数：一个工作日，合 {@link #WORK_HOURS} 工时。 */
    public static final double WORKDAY_TICKS = 12_000;
    public static final double WORK_HOURS = 8;
    /** 一个人一个工作日的工钱。 */
    public static final double DAY_WAGE = WORK_HOURS * Economy.WAGE_PER_HOUR;

    /** 一头骡、一头牛一天的草料，按口粮计。干重活的大牲口一天吃七八公斤干草和几公斤料，合两个人的粮。 */
    private static final double FEED = 2;
    /** 骡子驮得动的。 */
    private static final double PACK_KG = 100;
    private static final int PACK_ANIMALS = 2;
    /** 一头牛长时间拉得出的力，约体重的一成。 */
    private static final double OX_NEWTONS = 600;
    private static final double CART_TARE_KG = 250;
    /** 一条行商的小船：一个人撑，装三吨。 */
    private static final double BOAT_KG = 3000;
    private static final double GRAVITY = 9.81;

    /** 一支商队：一趟带得动多少，来回一趟花多少。 */
    public record Caravan(String kind, double capacityKg, double tripCost) {
        /** 每公斤货摊到多少。 */
        public double perKg() {
            return tripCost / capacityKg;
        }
    }

    /**
     * 走这条路最省的商队。没有路就赶两头骡子；全程修了路才赶得了车，装多重由最坏的那一段定：车轮的阻力是载重的一个比例，
     * 牛拉得动的就那么多。水路通就走船。
     */
    public static Caravan cheapest(Way way) {
        if (way.navigable()) return new Caravan("boat", BOAT_KG, cost(way.walkTicks(), 0));
        Caravan pack = new Caravan("pack", PACK_KG * PACK_ANIMALS, cost(way.walkTicks(), FEED * PACK_ANIMALS));
        if (way.worst() == RoadRules.Surface.NONE) return pack;
        double cargo = OX_NEWTONS / (EngineRules.rolling(way.worst()) * GRAVITY) - CART_TARE_KG;
        Caravan cart = new Caravan("cart", cargo, cost(way.cartTicks(), FEED));
        return cart.perKg() < pack.perKg() ? cart : pack;
    }

    /** 赶着牲口走这条路，来回花多少。 */
    public static double drove(Way way) {
        return cost(way.walkTicks(), 0);
    }

    /** 车夫走了 ticks 刻、一共运了 kg 千克，每百千克合多少。牲口、油是他自己的，不在这里。 */
    public static double wagePerHundredKg(double ticks, double kg) {
        return ticks / WORKDAY_TICKS * DAY_WAGE / kg * 100;
    }

    private static double cost(double oneWayTicks, double feed) {
        return 2 * oneWayTicks / WORKDAY_TICKS * (DAY_WAGE + feed);
    }

    private Freight() {}
}
