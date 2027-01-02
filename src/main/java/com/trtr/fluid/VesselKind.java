package com.trtr.fluid;

import com.trtr.process.MaterialCompatibility.Material;

/**
 * 容器的种类（docs/018「容器与管道」「溶液」）：容量 mB、材质、用途。
 * portable：拆下来时带着里面的液体（组件 trtr:fluid），也可以拿在手里舀和倒。
 */
public enum VesselKind {
    EARTHEN_JAR(250, Material.EARTHENWARE, Role.STORAGE, true),
    GLAZED_JAR(250, Material.GLAZED, Role.STORAGE, true),
    WOODEN_BUCKET(1000, Material.WOOD, Role.STORAGE, true),
    LARGE_BARREL(8000, Material.WOOD, Role.STORAGE, false),
    STONEWARE_VAT(4000, Material.GLAZED, Role.DISSOLVER, false),
    LEAD_TANK(1000, Material.LEAD, Role.STORAGE, false),
    IRON_TANK(16000, Material.IRON, Role.STORAGE, false),
    /** 不锈钢罐：Cr ≥ 13% 的钢焊成，硝酸、碱、清水都不蚀它；盐酸、氢氟酸、湿氯照样蚀穿。 */
    STAINLESS_TANK(16000, Material.STAINLESS, Role.STORAGE, false),
    LEACHING_TANK(4000, Material.WOOD, Role.DISSOLVER, false),
    EVAPORATING_PAN(1000, Material.GLAZED, Role.PAN, false),
    CRYSTALLISING_POND(2000, Material.GLAZED, Role.CRYSTALLISER, false),
    FILTER_RACK(1000, Material.WOOD, Role.FILTER, false),
    SETTLING_TANK(4000, Material.WOOD, Role.SETTLER, false),
    RETORT(1000, Material.GLAZED, Role.STILL, false),
    ABSORPTION_TOWER(1000, Material.GLAZED, Role.TOWER, false),
    /** 铅锅（chemworks，docs/014 M4b）：室酸蒸到 78%；再浓腐蚀矩阵就把它蚀穿。 */
    LEAD_EVAPORATING_PAN(1000, Material.LEAD, Role.PAN, false),
    /** 铸铁锅（ironworks 的铸件，docs/014 盐饼："NaCl + H2SO4（铸铁锅，≥350 K）"）：架在火上熬盐饼的锅。 */
    CAST_IRON_POT(1000, Material.CAST_IRON, Role.PAN, true),
    /** 塑料桶（聚合物模块，docs/046）：轻，拎着就走，酸碱不蚀；别架在火上。 */
    PLASTIC_PAIL(1000, Material.POLYETHYLENE, Role.STORAGE, true),
    /** 聚乙烯储罐：酸、碱、盐水都装得住的便宜罐子。 */
    PLASTIC_TANK(8000, Material.POLYETHYLENE, Role.STORAGE, false),
    /** 搪瓷罐：铁壳承力，里外一层玻璃挡酸。瓷裂了、剥了，酸就碰上铁（clay.Glazing）。 */
    ENAMELLED_TANK(16000, Material.GLASS, Role.STORAGE, false),
    /** 衬四氟乙烯的钢罐：装氢氟酸和热酸的那一只。 */
    PTFE_LINED_TANK(4000, Material.PTFE, Role.STORAGE, false),
    /** 低压聚乙烯桶（聚合物模块，docs/046）：吹塑大桶的祖先——比软聚乙烯硬、耐热到 390 K，拎着就走。 */
    PLASTIC_DRUM(2000, Material.HDPE, Role.STORAGE, true),
    /** 低压聚乙烯储罐：软聚乙烯罐 350 K 就软，这只装得住滚烫的卤水和洗液。 */
    HDPE_TANK(8000, Material.HDPE, Role.STORAGE, false);

    public enum Role {
        /** 只储存。 */
        STORAGE,
        /** 溶解、浸出槽：可以投入带成分的固体物品。 */
        DISSOLVER,
        /** 蒸发锅：下面有火就煮，露天白天就晒。 */
        PAN,
        /** 结晶池：缓慢降温，析出的晶体干净。 */
        CRYSTALLISER,
        /** 滤布架：悬浮物留在滤布上，清液漏到下面的容器。 */
        FILTER,
        /** 沉降池：悬浮物慢慢沉底。 */
        SETTLER,
        /** 甑：下面有火就蒸，蒸气去旁边的冷凝器。 */
        STILL,
        /** 填料吸收塔的一段。 */
        TOWER
    }

    private final int capacityMb;
    private final Material material;
    private final Role role;
    private final boolean portable;

    /**
     * 每热 1 K 散多少瓦：敞着口的缸、锅、池子水面一直冒汽，散得最多；盖着盖的桶、罐只从壁上散；小罐子面积小。
     * 一立方米的敞口水面和壁加起来约五平方米，每平方米每度十瓦上下（自然对流加辐射，水面蒸发再添一倍）。
     */
    public double lossWattsPerK() {
        if (portable) return lossWattsPerK(capacityMb);
        return switch (role) {
            case PAN, CRYSTALLISER -> 90;
            case DISSOLVER, FILTER, SETTLER -> 60;
            case STORAGE, STILL, TOWER -> material == Material.WOOD ? 20 : 35;
        };
    }

    /** 拎得动的罐子、桶，捧在手里和搁在地上一样凉。 */
    static double lossWattsPerK(double capacityMb) {
        return capacityMb <= 250 ? 5 : 12;
    }

    VesselKind(int capacityMb, Material material, Role role, boolean portable) {
        this.capacityMb = capacityMb;
        this.material = material;
        this.role = role;
        this.portable = portable;
    }

    public int capacityMb() {
        return capacityMb;
    }

    public Material material() {
        return material;
    }

    public Role role() {
        return role;
    }

    public boolean portable() {
        return portable;
    }

    public String id() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }
}
