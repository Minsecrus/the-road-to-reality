package com.trtr.process;

/**
 * 磨粉和筛粉（docs/020 磨）。纯规则：麦子连皮磨碎是全麦粉，一件麦子一件粉，一点不少；过一道筛绢，
 * 白面、次粉、麸皮分开，各得几成、各带走多少氮磷钾。
 *
 * <p>一粒麦子外面是皮（麸），里面是胚乳。胚乳磨得细，穿过筛绢就是白面；皮碎成片留在筛上是麸；
 * 夹在中间的粗渣和胚是次粉。蛋白质、磷、钾大半在皮和胚里，所以白面白、耐放、卖得贵，养分却少；
 * 麸和次粉是最好的精饲料，喂出来的粪把磷钾送回田里。
 *
 * <p>出粉率和各段的成分取面粉厂的常见值：白面七成二（Kent、Evers《Technology of Cereals》），成分按美国农业部
 * 食物成分表的白面粉、全麦粉、麦麸，次粉按美国国家研究委员会（NRC）饲料表的小麦次粉。各段加起来正好是一粒麦子。
 */
public final class Milling {
    /** 连皮磨的全麦粉：成分和麦粒一样。 */
    public static final String MEAL = "trtr:flour";

    /**
     * 过了筛绢分出的三段。mass 是占全麦粉的重量份，n、p、k 是各占全麦粉里那一样的份；四列各自加起来都是 1。
     */
    public enum Fraction {
        /** 白面：胚乳的细粉，蛋白约 10%，磷钾各约 0.1%。 */
        FLOUR("trtr:white_flour", 0.72, 0.630, 0.205, 0.206),
        /** 次粉：粗渣和胚，蛋白约 16%，磷约 0.9%、钾约 1%。 */
        MIDDLINGS("trtr:middlings", 0.10, 0.138, 0.248, 0.238),
        /** 麸皮：蛋白约 15%，磷约 1.1%、钾约 1.2%。 */
        BRAN("trtr:bran", 0.18, 0.232, 0.547, 0.556);

        private final String item;
        private final double mass;
        private final double n;
        private final double p;
        private final double k;

        Fraction(String item, double mass, double n, double p, double k) {
            this.item = item;
            this.mass = mass;
            this.n = n;
            this.p = p;
            this.k = k;
        }

        public String item() {
            return item;
        }

        /** 一份全麦粉里有几份落在这一段。 */
        public double mass() {
            return mass / total(Fraction::rawMass);
        }

        /** 这一段每千克里的氮磷钾是全麦粉的几倍。 */
        public double nTimes() {
            return n / total(Fraction::rawN) / mass();
        }

        public double pTimes() {
            return p / total(Fraction::rawP) / mass();
        }

        public double kTimes() {
            return k / total(Fraction::rawK) / mass();
        }

        private double rawMass() {
            return mass;
        }

        private double rawN() {
            return n;
        }

        private double rawP() {
            return p;
        }

        private double rawK() {
            return k;
        }

        private static double total(java.util.function.ToDoubleFunction<Fraction> column) {
            double sum = 0;
            for (Fraction fraction : values()) sum += column.applyAsDouble(fraction);
            return sum;
        }
    }

    /** 一座筛粉箱里攒着的：各段还不够一件的千克数。 */
    public record Pools(double[] kg) {
        public static Pools empty() {
            return new Pools(new double[Fraction.values().length]);
        }

        /** 筛 kg 千克全麦粉，返回各段这回够出的件数（每件 each 千克）；零头留在里面。 */
        public int[] sift(double kg, double each) {
            int[] out = new int[Fraction.values().length];
            for (Fraction fraction : Fraction.values()) {
                int i = fraction.ordinal();
                this.kg[i] += kg * fraction.mass();
                out[i] = (int) Math.floor(this.kg[i] / each + 1e-9);
                this.kg[i] = Math.max(0, this.kg[i] - out[i] * each);
            }
            return out;
        }
    }

    /** 一个面包（原版的，一公斤）要几份面粉：三件面粉 0.8 kg，和水揉了、发了、烤掉一点水，一公斤上下。 */
    public static final int FLOUR_PER_LOAF = 3;

    private Milling() {}
}
