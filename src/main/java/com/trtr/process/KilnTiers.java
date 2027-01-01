package com.trtr.process;

import java.util.Arrays;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;

/**
 * 窑膛里火膛以上的几层（docs/057 热）。烟气从下往上走，在每一层把热留给窑壁和坯，出去时和那一层一样热，所以越高越凉，
 * 也热得越晚：直焰窑上下差几十到一百多度，窑工把要大火的放底下，低温的放上头。热是烟气里本来就要跑掉的那一份，
 * 窑越高、装得越满，留下的越多。
 */
final class KilnTiers {
    private double[] kelvins = {};
    private Mixture[] wares = {};
    private double body;

    KilnTiers copy() {
        KilnTiers out = new KilnTiers();
        out.kelvins = kelvins.clone();
        out.wares = wares.clone();
        out.body = body;
        return out;
    }

    int count() {
        return kelvins.length;
    }

    /** 改成这么多层；新添的层从 startK 起。 */
    void resize(int count, double startK, double bodyJoulesPerK) {
        body = bodyJoulesPerK;
        int had = kelvins.length;
        if (had == count) return;
        kelvins = Arrays.copyOf(kelvins, count);
        wares = Arrays.copyOf(wares, count);
        for (int i = had; i < count; i++) {
            kelvins[i] = startK;
            wares[i] = Mixture.empty(Heat.AMBIENT_K);
        }
    }

    double kelvin(int tier) {
        return kelvins[tier];
    }

    void setKelvin(int tier, double kelvin) {
        kelvins[tier] = kelvin;
    }

    Mixture ware(int tier) {
        return wares[tier];
    }

    void setWare(int tier, Mixture ware) {
        wares[tier] = ware;
    }

    double capacity(int tier) {
        return body + wares[tier].heatCapacity();
    }

    /** 这一层从 0 K 起存着多少热，J。 */
    double stored(int tier) {
        return capacity(tier) * kelvins[tier] + wares[tier].fusedJoules(kelvins[tier]);
    }

    void store(int tier, double joules) {
        kelvins[tier] = Math.max(0, wares[tier].settled(joules, capacity(tier)));
    }

    /** 一秒：gasJoulesPerK 的烟气从火膛带着 gasK 上来，逐层换热；每层的壁另散 lossWattsPerK。返回烟气出窑时几度。 */
    double pass(double gasJoulesPerK, double gasK, double lossWattsPerK, double ambientK) {
        double incoming = gasK;
        for (int tier = 0; tier < kelvins.length; tier++) {
            kelvins[tier] = wares[tier].settled(stored(tier) + gasJoulesPerK * incoming + lossWattsPerK * ambientK, capacity(tier) + gasJoulesPerK + lossWattsPerK);
            incoming = kelvins[tier];
        }
        return incoming;
    }
}
