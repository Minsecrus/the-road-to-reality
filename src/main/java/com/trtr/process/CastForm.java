package com.trtr.process;

/**
 * 浇得出来的形状，陶范、砂型、木模用同一份（docs/012 压范、docs/014 铸铁）：要多少金属，一模几件，多厚。
 * 物品、贴图各归各的模块，形状只在这里登记。
 */
public enum CastForm {
    // ---- 工具和小件：敞口的陶范刻得出、压得出，木模也留得下样子
    INGOT(10, 1, 1.0, Mould.CLAY), PICKAXE(30, 1, 0.6, Mould.CLAY), AXE(30, 1, 0.7, Mould.CLAY), SHOVEL(10, 1, 0.35, Mould.CLAY), HOE(20, 1, 0.5, Mould.CLAY),
    KNIFE(10, 1, 0.35, Mould.CLAY),
    /** 空心的钟只能失蜡。 */
    BELL(40, 1, 0.8, Mould.LOST_WAX),
    SWORD(20, 1, 0.35, Mould.CLAY), PLATE(20, 1, 0.3, Mould.CLAY),
    // ---- 铁件：木模压进型砂
    /** 不放砂型的砂沟，出生铁锭。 */
    PIG(10, 1, 2.7, Mould.OPEN_SAND),
    GRATE(10, 1, 0.6, Mould.SAND), POT(20, 1, 0.4, Mould.SAND), PIPE(10, 2, 0.5, Mould.SAND), GEAR_BLANK(20, 1, 1.2, Mould.SAND),
    ROLL(40, 1, 5, Mould.SAND), CYLINDER(40, 1, 1.5, Mould.SAND), FRAME(60, 1, 1.5, Mould.SAND), ANVIL(80, 1, 5, Mould.SAND),
    JAW_PLATE(20, 1, 2.5, Mould.SAND), CANNON(100, 1, 4, Mould.SAND), CANNON_BALL(10, 4, 2, Mould.SAND), RAIL_CHAIR(10, 4, 1.2, Mould.SAND);

    public enum Mould { CLAY, LOST_WAX, OPEN_SAND, SAND }

    private final double mol;
    private final int count;
    private final double modulus;
    private final Mould mould;

    CastForm(double mol, int count, double modulus, Mould mould) {
        this.mol = mol;
        this.count = count;
        this.modulus = modulus;
        this.mould = mould;
    }

    /** 一模要多少 mol 金属，冒口另算。铁件按铁算。 */
    public double mol() {
        return mol;
    }

    /** 锭当量，1 锭 = 10 mol。 */
    public int ingots() {
        return (int) Math.round(mol / BlastFurnaceRules.INGOT_FE_MOL);
    }

    /** 一模出几件。 */
    public int count() {
        return count;
    }

    /** 模数，cm：体积比散热的表面，说的是这件东西有多厚，凝得多慢（Chvorinov，1940）。按真实尺寸取。 */
    public double modulus() {
        return modulus;
    }

    public Mould mould() {
        return mould;
    }

    /** 型腔敞着，泥上刻得出也压得出。 */
    public boolean open() {
        return mould == Mould.CLAY;
    }

    /** 用木模压砂型的那些。 */
    public boolean sand() {
        return mould == Mould.SAND;
    }

    /**
     * 砂型里凝固要多少秒：Chvorinov 定则 t = B·M²，铁水在砂里 B 约 1.1 min/cm²。炮管、轧辊真的要凝半个小时，
     * 压缩二十四倍；薄件也留十秒，看得清铁水暗下去。
     */
    public int solidifySeconds() {
        return (int) Math.max(10, Math.round(66 * modulus * modulus / 24));
    }

    public String key() {
        return name().toLowerCase(java.util.Locale.ROOT);
    }

    /** 认不出返回 null。 */
    @org.jetbrains.annotations.Nullable
    public static CastForm byKey(String key) {
        for (CastForm form : values()) if (form.key().equals(key)) return form;
        return null;
    }
}
