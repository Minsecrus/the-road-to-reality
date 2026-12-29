package com.trtr.compat.recipes;

import java.util.ArrayList;
import java.util.List;

/**
 * 一条工艺的显示数据：类别、输入、条件、输出。JEI、EMI 都只读这个，不各自抄表。
 *
 * @param temperatureK 条目所说的工作温度（K），没有则为 NaN；测试用它回查游戏规则
 * @param reactionId   "反应"类别的条目对应的反应 id，其余为 null
 */
public record ProcessEntry(ProcessCategory category, String id, List<Slot> inputs, List<Slot> outputs,
        List<Cond> conditions, double temperatureK, String reactionId) {
    public ProcessEntry {
        inputs = List.copyOf(inputs);
        outputs = List.copyOf(outputs);
        conditions = List.copyOf(conditions);
    }

    public static Builder of(ProcessCategory category, String id) {
        return new Builder(category, id);
    }

    public static final class Builder {
        private final ProcessCategory category;
        private final String id;
        private final List<Slot> inputs = new ArrayList<>();
        private final List<Slot> outputs = new ArrayList<>();
        private final List<Cond> conditions = new ArrayList<>();
        private double temperatureK = Double.NaN;
        private String reactionId;

        private Builder(ProcessCategory category, String id) {
            this.category = category;
            this.id = id;
        }

        public Builder in(Slot slot) {
            inputs.add(slot);
            return this;
        }

        public Builder in(String itemId, int count) {
            return in(Slot.of(itemId, count));
        }

        public Builder out(Slot slot) {
            outputs.add(slot);
            return this;
        }

        public Builder out(String itemId, int count) {
            return out(Slot.of(itemId, count));
        }

        public Builder cond(String key, Arg... args) {
            conditions.add(Cond.of(key, args));
            return this;
        }

        public Builder temperature(double kelvin) {
            temperatureK = kelvin;
            return this;
        }

        public Builder reaction(String reactionId) {
            this.reactionId = reactionId;
            return this;
        }

        public ProcessEntry build() {
            return new ProcessEntry(category, id, inputs, outputs, conditions, temperatureK, reactionId);
        }
    }
}
