package com.trtr.knowledge;

import java.util.Optional;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.advancements.critereon.ContextAwarePredicate;
import net.minecraft.advancements.critereon.EntityPredicate;
import net.minecraft.advancements.critereon.SimpleCriterionTrigger;
import net.minecraft.server.level.ServerPlayer;

/**
 * 进度触发 trtr:milestone（docs/022 五）：原版触发器表达不了的条件都走它。
 * 进度文件里写 {"trigger": "trtr:milestone", "conditions": {"id": "copper/red_metal"}}，
 * 代码里调用 Milestones.award(player, "copper/red_metal")。
 */
public class MilestoneTrigger extends SimpleCriterionTrigger<MilestoneTrigger.TriggerInstance> {
    @Override
    public Codec<TriggerInstance> codec() {
        return TriggerInstance.CODEC;
    }

    public void trigger(ServerPlayer player, String id) {
        trigger(player, instance -> instance.id().equals(id));
    }

    public record TriggerInstance(Optional<ContextAwarePredicate> player, String id)
            implements SimpleCriterionTrigger.SimpleInstance {
        public static final Codec<TriggerInstance> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                EntityPredicate.ADVANCEMENT_CODEC.optionalFieldOf("player").forGetter(TriggerInstance::player),
                Codec.STRING.fieldOf("id").forGetter(TriggerInstance::id)).apply(instance, TriggerInstance::new));
    }
}
