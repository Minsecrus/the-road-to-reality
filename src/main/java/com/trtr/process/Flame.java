package com.trtr.process;

import com.trtr.chem.Mixture;

/**
 * 一团火（docs/057 热）：有多热，给得出多少热。架在火上的东西只认这个；给出去的焦耳从那团火里扣，
 * 所以火小了，架在上面的就热得慢。世界里的火由 {@code heat.Fires} 找。
 */
public interface Flame {
    /** 架在火上的一格设备每热 1 K 散掉多少瓦：外面一两平方米，空气和照出去的合起来每平方米十几瓦。 */
    double LOSS_W_PER_K = 25;

    /** 火有多热，K。 */
    double kelvin();

    /** 这一秒要 joules 的热，返回给得出的；给出去的就从火里扣掉。 */
    double give(double joules);

    /** 热容 capacity（J/K）的东西这一秒想从 kelvin 热到 wantedK；火给得出就到，给不出就热得少。散掉的那一点也要火来补。 */
    default double warm(double kelvin, double wantedK, double capacity, double aroundK) {
        return warm(Mixture.empty(kelvin), capacity, kelvin, wantedK, aroundK);
    }

    /** 同上，器皿热容 vessel，里面装着 load：料要化开的话，熔化热也从火里来。 */
    default double warm(Mixture load, double vessel, double kelvin, double wantedK, double aroundK) {
        double capacity = vessel + load.heatCapacity(), lost = LOSS_W_PER_K * Math.max(0, kelvin - aroundK);
        double wanted = capacity * (wantedK - kelvin) + load.fusedJoules(wantedK) - load.fusedJoules(kelvin) + lost;
        return load.warmedFrom(kelvin, give(Math.max(0, wanted)) - lost, vessel);
    }
}
