package com.trtr.process;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 配料单（docs/021 职业）：一炉的操作序列。每步记下它发生在第几秒（从开始记录起炉子走过的步数）、
 * 做了什么、用的什么。冶工按秒重放，不判断、不补救。
 */
public final class ChargeSheetRules {
    public enum Kind {
        /** 侧面加燃料；item 是燃料物品 id。 */
        FUEL,
        /** 炉口装料；item 是物品 id。 */
        CHARGE,
        LIGHT,
        /** 开或合炉盖。 */
        LID,
        /** 压一次风箱；face 是它朝哪边吹，按设备正面朝北来说。 */
        PUMP,
        /** 浇铸；item 是范的形状（ingot、axe……或 coin）。 */
        CAST,
        SKIM,
        /**
         * 对设备的一次右键，原样重放（坩埚炉以外的一切设备）：item 是手里的物品 id（空手为空串），
         * face 是点的那一面，sneak 是否潜行，used 是这一下用掉几件（0 = 工具，用完还在手里）。
         */
        CLICK
    }

    public record Op(int second, Kind kind, String item, String face, boolean sneak, int used) {
        public Op {
            if (second < 0 || used < 0) throw new IllegalArgumentException("Negative second or count");
            item = item == null ? "" : item;
            face = face == null || face.isEmpty() ? "up" : face;
        }

        public Op(int second, Kind kind, String item) {
            this(second, kind, item, "up", false, 0);
        }

        /** 一次原样重放的右键。 */
        public static Op click(int second, String item, String face, boolean sneak, int used) {
            return new Op(second, Kind.CLICK, item, face, sneak, used);
        }
    }

    /** 给人看的摘要：每炉装什么、烧什么、鼓风几秒（合盖）、吹炼几秒（开盖）、浇什么范。 */
    public record Summary(Map<String, Integer> charge, Map<String, Integer> fuel, int blastSeconds, int blowSeconds,
            List<String> molds, int totalSeconds) {}

    /**
     * @param pumpSeconds 压一次风箱给几秒鼓风
     * @param pumpLimit 鼓风最多积累几秒
     * @param lidOpenAtStart 开始时炉盖是否开着
     */
    public static Summary summarise(List<Op> ops, int totalSeconds, int pumpSeconds, int pumpLimit, boolean lidOpenAtStart) {
        Map<String, Integer> charge = new LinkedHashMap<>();
        Map<String, Integer> fuel = new LinkedHashMap<>();
        List<String> molds = new ArrayList<>();
        int blast = 0;
        int blastSeconds = 0;
        int blowSeconds = 0;
        boolean open = lidOpenAtStart;
        int next = 0;
        int end = Math.max(totalSeconds, ops.isEmpty() ? 0 : ops.get(ops.size() - 1).second());
        for (int second = 0; second <= end; second++) {
            while (next < ops.size() && ops.get(next).second() <= second) {
                Op op = ops.get(next++);
                switch (op.kind()) {
                    case CHARGE -> charge.merge(op.item(), 1, Integer::sum);
                    case CLICK -> {
                        if (op.used() > 0) charge.merge(op.item(), op.used(), Integer::sum);
                    }
                    case FUEL -> fuel.merge(op.item(), 1, Integer::sum);
                    case CAST -> molds.add(op.item());
                    case LID -> open = !open;
                    case PUMP -> blast = Math.min(pumpLimit, blast + pumpSeconds);
                    default -> { }
                }
            }
            // The furnace step that follows this second consumes one second of blast.
            if (second < end && blast > 0) {
                blast--;
                if (open) blowSeconds++; else blastSeconds++;
            }
        }
        return new Summary(charge, fuel, blastSeconds, blowSeconds, molds, end);
    }

    /** 重放一炉要从仓库取的物品：装料和燃料，按 id 计数。范另算（不消耗，只磨损）。 */
    public static Map<String, Integer> requirements(List<Op> ops) {
        Map<String, Integer> needed = new LinkedHashMap<>();
        for (Op op : ops) {
            if (op.kind() == Kind.CHARGE || op.kind() == Kind.FUEL) {
                needed.merge(op.item(), 1, Integer::sum);
            } else if (op.kind() == Kind.CLICK && !op.item().isEmpty()) {
                needed.merge(op.item(), op.used(), Integer::sum);
            }
        }
        // A tool that is never used up (a torch, a rake) still has to be in hand: one of it.
        needed.replaceAll((item, count) -> Math.max(1, count));
        return needed;
    }

    /** 用到的范的形状，不重复。 */
    public static List<String> molds(List<Op> ops) {
        List<String> molds = new ArrayList<>();
        for (Op op : ops) {
            if (op.kind() == Kind.CAST && !molds.contains(op.item())) molds.add(op.item());
        }
        return molds;
    }

    /**
     * 一张能用的配料单各步按时间排好，而且做成了事：坩埚炉的至少浇出过一件，别的设备的至少有一次生效的操作。
     */
    public static boolean valid(List<Op> ops) {
        boolean done = false;
        int last = 0;
        for (Op op : ops) {
            if (op.second() < last) return false;
            last = op.second();
            done |= op.kind() == Kind.CAST || op.kind() == Kind.CLICK;
        }
        return done;
    }

    private ChargeSheetRules() {}
}
