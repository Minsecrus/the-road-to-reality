package com.trtr.component;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.TreeMap;

import com.mojang.serialization.Codec;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Portions;
import com.trtr.chem.TRTRSubstances;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;

/**
 * 物品上的成分表（ADR-006）：物质 id → mol。不可变、按 id 排序。未知 id 原样保留（存档向前兼容，docs/023）。
 * 写入时只抹掉浮点的尾数（{@link Portions#QUANTUM}），好让同一份料分出来的几件叠得起来；这点误差称不出来，反复拆合也攒不成量。
 * 想让先后两炉的东西也叠在一起，靠取料时按档取、零头留在锅里（{@link Portions#pour}），不靠这里抹。
 */
public record Composition(Map<String, Double> amounts) {
    public static final Composition EMPTY = new Composition(Map.of());
    public static final Codec<Composition> CODEC =
            Codec.unboundedMap(Codec.STRING, Codec.DOUBLE).xmap(Composition::new, Composition::amounts);
    public static final StreamCodec<ByteBuf, Composition> STREAM_CODEC = ByteBufCodecs
            .<ByteBuf, String, Double, HashMap<String, Double>>map(HashMap::new, ByteBufCodecs.STRING_UTF8, ByteBufCodecs.DOUBLE)
            .map(Composition::new, composition -> new HashMap<>(composition.amounts()));

    public Composition {
        TreeMap<String, Double> sorted = new TreeMap<>();
        amounts.forEach((id, amount) -> {
            double rounded = Portions.rounded(amount);
            if (rounded > 0) {
                sorted.put(id, rounded);
            }
        });
        amounts = Collections.unmodifiableMap(sorted);
    }

    public static Composition of(Mixture mixture) {
        Map<String, Double> map = new HashMap<>();
        mixture.asMap().forEach((substance, amount) -> map.put(substance.id(), amount));
        return new Composition(map);
    }

    public Mixture toMixture() {
        Mixture mixture = Mixture.empty(Heat.AMBIENT_K);
        for (Map.Entry<String, Double> entry : amounts.entrySet()) {
            mixture = mixture.plus(TRTRSubstances.orUnknown(entry.getKey()), entry.getValue());
        }
        return mixture;
    }

    public boolean isEmpty() {
        return amounts.isEmpty();
    }
}
