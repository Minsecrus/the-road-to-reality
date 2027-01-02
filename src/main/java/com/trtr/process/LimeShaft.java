package com.trtr.process;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;

/**
 * 竖窑的料柱：石头和炭一件件码着往下走，先被烟气烘热，到了火边才分解，烧透了落到窑底。每秒一步 {@link #second}，
 * 窑真烧的和试算（{@link LimeTrial}）往前推的是同一步。W 是一件料，游戏里是一件物品。
 */
public final class LimeShaft<W> {
    /** 料柱认得的料。 */
    public interface Pieces<W> extends WareFiring.Wares<W> {
        /** 能和石头一层层码在一起的燃料：木炭、煤、焦炭。木柴太长，只进火膛。不是燃料返回 null。 */
        FurnaceFuel fuel(W piece);

        boolean stone(W piece);

        default boolean takes(W piece) {
            return stone(piece) || fuel(piece) != null;
        }
    }

    private final Pieces<W> rules;
    /** 自下而上；每个元素是一件石头或一块炭。 */
    private final List<W> pieces = new ArrayList<>();
    /** 每一件够热以后已经保温了几秒，和 pieces 一一对着。 */
    private double[] soak = {};
    /** 料柱里的东西变过几次：没变就不用重新过秤。 */
    private int changes;

    public LimeShaft(Pieces<W> rules) {
        this.rules = rules;
    }

    public LimeShaft<W> copy() {
        return copy(rules);
    }

    /** 抄一份，按 by 来认料。 */
    LimeShaft<W> copy(Pieces<W> by) {
        LimeShaft<W> out = new LimeShaft<>(by);
        out.pieces.addAll(pieces);
        out.soak = soak.clone();
        return out;
    }

    /** 料柱里的料，从下往上；别动它。 */
    public List<W> pieces() {
        return pieces;
    }

    public int size() {
        return pieces.size();
    }

    int changes() {
        return changes;
    }

    /** 读存档、读界面的标签；soakMs 是 {@link #soakMs} 写的。 */
    public void restore(List<W> saved, int[] soakMs) {
        clear();
        pieces.addAll(saved);
        soak = new double[soakMs.length];
        WareFiring.recall(soak, soakMs, new int[0]);
    }

    public int[] soakMs() {
        return WareFiring.milliseconds(soak);
    }

    public void clear() {
        pieces.clear();
        soak = new double[0];
        changes++;
    }

    /** 第 index 件石头烧透了几成；炭是 0。 */
    public double baked(int index) {
        W piece = pieces.get(index);
        return index >= soak.length || !rules.stone(piece) ? 0 : Math.min(1, soak[index] / rules.soakSeconds(piece));
    }

    public int stones() {
        int stones = 0;
        for (W piece : pieces) if (rules.stone(piece)) stones++;
        return stones;
    }

    /** 往顶上码一件。不是石灰岩、炭，或者满了，返回 false。 */
    public boolean charge(W one, int capacity) {
        if (pieces.size() >= capacity || !rules.takes(one)) return false;
        pieces.add(one);
        changes++;
        return true;
    }

    /** 把最顶上那一件拿回来；空的时候别问。 */
    public W takeTop() {
        W top = pieces.getLast();
        if (soak.length < pieces.size()) soak = Arrays.copyOf(soak, pieces.size());
        take(pieces.size() - 1);
        return top;
    }

    /** 第 index 件在窑膛的第几层。 */
    public static int tier(int index, int tiers) {
        return Math.min(tiers - 1, index / LimeRules.COLUMN_ENTRIES_PER_CELL);
    }

    /** 第 tier 层里的那几件要吃多少热。 */
    public Mixture load(int tier, int tiers) {
        Mixture all = Mixture.empty(Heat.AMBIENT_K);
        for (int index = 0; index < pieces.size(); index++) if (tier(index, tiers) == tier) all = all.plusAll(rules.load(pieces.get(index)));
        return all;
    }

    /** 料柱盖住窑口几成，火光就少照出去几成。 */
    public static FurnaceParams covered(FurnaceParams here, int size, int capacity) {
        double cover = size <= 0 || capacity <= 0 ? 0 : Math.min(1, (double) size / capacity);
        return cover <= 0 ? here : here.toBuilder().loss(here.lossWattsPerK() * (1 - FurnaceParams.OPEN_LOSS_SHARE * cover)).build();
    }

    private void take(int index) {
        pieces.remove(index);
        System.arraycopy(soak, index + 1, soak, index, soak.length - index - 1);
        soak[soak.length - 1] = 0;
        changes++;
    }

    /**
     * 一秒：石头照窑膛里的规矩吃热分解；火膛有空，最底下的炭落下去；烧透了的落到窑底。
     *
     * @param room   窑底还堆得下几件
     * @param changed 一件石头烧透的那一刻（之前, 之后）
     * @param fallen 落到窑底的那一件
     */
    public void second(FurnaceModel furnace, FurnaceParams params, int capacity, int room, BiConsumer<W, W> changed, Consumer<W> fallen) {
        if (pieces.isEmpty()) return;
        if (soak.length < capacity + 1) soak = Arrays.copyOf(soak, capacity + 1);
        int tiers = furnace.tiers();
        WareFiring.soak(pieces, soak, furnace, index -> tier(index, tiers), false, rules, (before, after) -> {
            changes++;
            changed.accept(before, after);
        });
        // The fire reaches for the nearest charcoal as soon as it wants some; what lies right above it falls in by itself.
        for (int index = 0; index < pieces.size() && (tier(index, tiers) == 0 || furnace.fuelCount() == 0); index++) {
            FurnaceFuel fuel = rules.fuel(pieces.get(index));
            if (fuel == null) continue;
            if (!furnace.addFuel(fuel, params)) break;
            take(index--);
        }
        for (; !pieces.isEmpty() && room > 0 && !rules.takes(pieces.getFirst()); room--) {
            fallen.accept(pieces.getFirst());
            take(0);
        }
    }
}
