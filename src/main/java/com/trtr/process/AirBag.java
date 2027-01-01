package com.trtr.process;

/**
 * 风箱、鼓风机送进来还没用完的空气（docs/057）。风只有一个量：多少 mol，几度。两只风箱一起压，风就叠起来，更急。
 */
public final class AirBag {
    /** 每秒从攒着的风里送出去的那一份：压得越勤攒得越多，吹得越急。 */
    private static final double RELEASE = 1.0 / FurnaceModel.BLAST_PER_PUMP;

    private double mol;
    /** NaN 是没预热过，和进炉的空气一样。 */
    private double kelvin = Double.NaN;

    /** 又送进来 added mol，at 度（NaN 是没预热过）。 */
    public void blow(double added, double at) {
        if (added <= 0) return;
        if (mol <= 0) kelvin = at;
        else if (!Double.isNaN(at) && !Double.isNaN(kelvin)) kelvin = (mol * kelvin + added * at) / (mol + added);
        mol += added;
    }

    /** 这一秒吹出来多少 mol。不紧不慢地压，一个冲程正好吹 {@link FurnaceModel#BLAST_PER_PUMP} 秒；压得勤，吹得就急。 */
    public double release() {
        double out = Math.min(mol, Math.max(FurnaceModel.STROKE_MOL / FurnaceModel.BLAST_PER_PUMP, mol * RELEASE));
        mol = mol - out < 1e-9 ? 0 : mol - out;
        return out;
    }

    public double mol() {
        return mol;
    }

    public void set(double mol) {
        this.mol = mol;
    }

    /** 风温；没预热过就是 unheated。 */
    public double kelvin(double unheated) {
        return Double.isNaN(kelvin) ? unheated : kelvin;
    }

    /** 照平常的压法还吹几秒。 */
    public int seconds() {
        return (int) Math.ceil(mol / FurnaceModel.STROKE_MOL * FurnaceModel.BLAST_PER_PUMP - 1e-9);
    }

    public AirBag copy() {
        AirBag out = new AirBag();
        out.mol = mol;
        out.kelvin = kelvin;
        return out;
    }
}
