package com.trtr.engine;

import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.Solution;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.FluidItems;
import com.trtr.fluid.WaterPails;
import com.trtr.process.EngineRules;
import com.trtr.process.EngineRules.Cycle;
import com.trtr.process.EngineRules.Motor;
import java.util.Locale;
import com.trtr.upkeep.Fault;
import com.trtr.upkeep.Upkeep;
import com.trtr.upkeep.Mender;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/** 伺候一台发动机：加油加水加机油，装电瓶、起动机、散热器，换活塞，摇车。机座上的和车上的是同一套手续。 */
final class Servicing {
    /** 烧着机油的排气。 */
    static final net.minecraft.core.particles.DustParticleOptions BLUE_SMOKE = new net.minecraft.core.particles.DustParticleOptions(new org.joml.Vector3f(0.62F, 0.68F, 0.85F), 1.3F);
    /** 人摇一把做的功，J：两秒里能使出一百五十瓦上下，摇得再急也只算这么多。 */
    static final double PULL_JOULES = 150;
    static final float PULL_EXHAUSTION = com.trtr.process.Muscle.exhaustion(PULL_JOULES, com.trtr.process.Muscle.Limb.ARMS);
    static final int PULL_TICKS = 8;

    /** 这件东西用不用得到发动机上。客户端也调用。 */
    static boolean wants(ItemStack held) {
        return WaterPails.full(held) || FluidItems.capacity(held) > 0 || held.is(EngineModule.LUBRICANTS) || held.is(EngineModule.STARTER_BATTERY.get())
                || held.is(EngineModule.STARTER_MOTOR.get()) || held.is(EngineModule.RADIATOR.get()) || held.is(EngineModule.PISTON.get())
                || held.is(com.trtr.ironworks.IronworksModule.PRESSURE_GAUGE.get());
    }

    /** 服务端：把手里的东西用上去。返回要对玩家说的话。 */
    static Component apply(Motor motor, Player player, InteractionHand hand, ItemStack held) {
        Level level = player.level();
        if (held.is(com.trtr.ironworks.IronworksModule.PRESSURE_GAUGE.get())) { // screwed in at the spark plug, and the engine turned over by hand
            if (motor.running()) return Component.translatable("message.trtr.engine.stop_first");
            sound(level, player, SoundEvents.PISTON_CONTRACT);
            double full = motor.model.cycle.squeezedAtm;
            return Component.translatable("message.trtr.engine.squeezed", String.format(Locale.ROOT, "%.1f", full * motor.compression()), String.format(Locale.ROOT, "%.0f", full),
                    Component.translatable(motor.compression() < motor.model.cycle.compression ? "message.trtr.engine.squeezed.dead" : motor.wear() >= WORN_RINGS ? "message.trtr.engine.squeezed.rings"
                            : motor.compression() < 0.9 ? "message.trtr.engine.squeezed.bore" : "message.trtr.engine.squeezed.sound"));
        }
        if (held.is(EngineModule.STARTER_BATTERY.get())) {
            double charge = StarterBatteryItem.charge(held);
            if (charge < 0) return Component.translatable("message.trtr.starter_battery.dry");
            ItemStack old = motor.hasBattery() ? StarterBatteryItem.charged(motor.charge()) : ItemStack.EMPTY;
            held.consume(1, player);
            motor.setCharge(charge);
            if (!old.isEmpty()) KnappingMenu.give(player, old);
            sound(level, player, SoundEvents.COPPER_PLACE);
        } else if (held.is(EngineModule.STARTER_MOTOR.get()) || held.is(EngineModule.RADIATOR.get())) {
            boolean starter = held.is(EngineModule.STARTER_MOTOR.get());
            if (starter ? motor.starter() : motor.radiator()) return Component.translatable("message.trtr.engine.already_fitted", held.getHoverName());
            Component name = held.getHoverName();
            if (starter) motor.setStarter(true);
            else motor.setRadiator(true);
            held.consume(1, player);
            sound(level, player, SoundEvents.SMITHING_TABLE_USE);
            return Component.translatable("message.trtr.engine.fitted", name);
        } else if (held.is(EngineModule.PISTON.get())) {
            if (motor.running()) return Component.translatable("message.trtr.engine.stop_first");
            if (motor.wear() < 0.1) return Component.translatable("message.trtr.engine.sound");
            motor.repair();
            // The old one comes out, rings worn thin and all: as much iron as the new one that went in.
            ItemStack old = oldPiston(held);
            held.consume(1, player);
            if (!old.isEmpty()) KnappingMenu.give(player, old);
            sound(level, player, SoundEvents.SMITHING_TABLE_USE);
        } else if (held.is(EngineModule.LUBRICANTS)) {
            // 一件油有多少毫升只问它的成分（life.Tallow）：油脂那本账是土地与生命记的。
            double mb = com.trtr.life.Tallow.millilitres(held);
            if (motor.freeOilMb() < mb / 2) return Component.translatable("message.trtr.engine.oil_full");
            motor.addOil(mb);
            held.consume(1, player);
            sound(level, player, SoundEvents.BOTTLE_EMPTY);
        } else if (WaterPails.full(held)) {
            if (motor.freeWaterMb() < 100) return Component.translatable("message.trtr.engine.water_full");
            motor.addWater(WaterPails.BUCKET_MB);
            if (!player.hasInfiniteMaterials()) player.setItemInHand(hand, WaterPails.emptied(held));
            sound(level, player, SoundEvents.BUCKET_EMPTY);
        } else if (FluidItems.capacity(held) > 0) {
            Solution carried = FluidItems.content(held);
            if (carried.isEmpty()) {
                if (!siphon(motor, player, hand, held)) return status(motor);
                sound(level, player, SoundEvents.BOTTLE_FILL);
            } else {
                double taken = pour(motor, carried);
                if (taken <= 0) return refusal(motor, carried);
                if (!player.hasInfiniteMaterials()) {
                    FluidItems.setContent(held, taken >= carried.volumeMb() - 1 ? Solution.EMPTY : carried.scaled(1 - taken / carried.volumeMb()));
                }
                sound(level, player, SoundEvents.BOTTLE_EMPTY);
            }
        }
        return status(motor);
    }

    /** 发动机该修什么：机油快没了，活塞环磨得漏气，缺油抱了缸。机座上的、车上的都问这里；click 是拿着合它的东西对这台机器右键。 */
    @Nullable
    static Fault due(BlockPos at, Component name, Motor motor, java.util.function.BiConsumer<Mender, java.util.function.Predicate<ItemStack>> click) {
        double oil = motor.oil() / EngineRules.SUMP_MB;
        Fault.First first = motor.running() ? Fault.First.STOP : Fault.First.NOTHING;
        if (motor.stopped().equals("seized") || motor.wear() >= WORN_RINGS) {
            boolean seized = motor.stopped().equals("seized");
            Fault.Spare piston = Upkeep.just(EngineModule.PISTON.get(), 1);
            return new Fault(at, name, seized ? "engine.seized" : "engine.worn", "piston", seized ? Fault.Urgency.STOPPED : Fault.Urgency.BAD, first, java.util.List.of(piston), 1000, who -> click.accept(who, piston.part()));
        }
        if (oil >= 1 / 3.0) return null;
        java.util.function.Predicate<ItemStack> grease = stack -> stack.is(EngineModule.LUBRICANTS);
        return new Fault(at, name, "engine.dry", "engine_oil", oil < 0.1 ? Fault.Urgency.BAD : Fault.Urgency.SOON, Fault.First.NOTHING,
                java.util.List.of(new Fault.Spare(grease, new ItemStack(com.trtr.life.LifeModule.TALLOW.get()), 1)), 40, who -> click.accept(who, grease));
    }

    /** 环磨掉四成，冒的蓝烟、漏的气就看得出来了；柴油机再过一点就压不着火。 */
    private static final double WORN_RINGS = 0.4;

    private static ItemStack oldPiston(ItemStack fresh) {
        double iron = com.trtr.component.Weights.kgEach(fresh) * 1000 / com.trtr.chem.Element.FE.atomicMass();
        return com.trtr.ironworks.IronworksModule.chips(com.trtr.forge.Workpieces.wroughtIron(iron));
    }

    /** 空罐子从油箱里抽一罐出来：加错了油就这样倒掉。 */
    private static boolean siphon(Motor motor, Player player, InteractionHand hand, ItemStack held) {
        if (motor.model.cycle == Cycle.GAS || motor.fuel().isEmpty()) return false;
        Mixture all = motor.drainFuel();
        double part = Math.min(1, FluidItems.capacity(held) / Oils.volumeMb(all));
        motor.addFuel(all.scaled(1 - part));
        ItemStack filled = held.copyWithCount(1);
        FluidItems.setContent(filled, Oils.of(all.scaled(part)));
        held.shrink(1);
        if (held.isEmpty()) player.setItemInHand(hand, filled);
        else KnappingMenu.give(player, filled);
        return true;
    }

    private static boolean all(Mixture mixture, java.util.function.Predicate<com.trtr.chem.Substance> kind) {
        return !mixture.isEmpty() && mixture.components().stream().allMatch(kind);
    }

    /** 倒进去：清水进水套，燃料进油箱，润滑油进油底壳。返回收下的体积，mB；掺着水的油、别的溶液不收。 */
    static double pour(Motor motor, Solution liquid) {
        double volume = liquid.volumeMb();
        boolean water = com.trtr.process.WaterQuality.fresh(liquid);
        if (volume <= 1e-6 || !water && !liquid.suspended().isEmpty()) return 0;
        Mixture solutes = liquid.solutes();
        if (water) {
            double taken = Math.min(volume, motor.freeWaterMb());
            motor.addWater(taken);
            return taken;
        }
        if (liquid.waterMb() > 0.01 * volume) return 0;
        // What the column cuts is never quite clean: mostly lubricant goes to the sump, fuel with a little of it in to the tank.
        boolean oils = all(solutes, oil -> EngineRules.isFuel(oil) || EngineRules.isLubricant(oil));
        if (oils && com.trtr.process.PetroleumRules.lubricant(solutes) || all(solutes, EngineRules::isLubricant)) {
            double taken = Math.min(volume, motor.freeOilMb());
            motor.addOil(taken);
            return taken;
        }
        if (motor.model.cycle == Cycle.GAS || !oils) return 0;
        double taken = Math.min(volume, motor.freeFuelMb());
        motor.addFuel(solutes.scaled(taken / volume));
        return taken;
    }

    private static Component refusal(Motor motor, Solution liquid) {
        boolean oil = !Oils.layer(liquid).isEmpty();
        String why = oil && liquid.waterMb() > 0.01 * liquid.volumeMb() ? "water_in_fuel"
                : motor.model.cycle == Cycle.GAS && oil ? "burns_gas"
                : all(liquid.solutes(), EngineRules::isFuel) ? "tank_full"
                : com.trtr.process.WaterQuality.fresh(liquid) ? "water_full" : all(liquid.solutes(), EngineRules::isLubricant) ? "oil_full" : "not_for_engine";
        return Component.translatable("message.trtr.engine." + why);
    }

    /** 一行状态：转没转、为什么不转，油、水、机油、电瓶。 */
    static MutableComponent status(Motor motor) {
        MutableComponent line = Component.translatable(motor.running() ? motor.knocking() ? "message.trtr.engine.knocking" : "message.trtr.engine.running"
                : "message.trtr.engine." + motor.stopped());
        line.append(" · ").append(Component.translatable(motor.model.cycle == Cycle.GAS ? "message.trtr.engine.bag" : "message.trtr.engine.tank",
                percent(motor.fuelFraction())));
        line.append(" · ").append(Component.translatable("message.trtr.engine.water", percent(motor.water() / motor.model.waterMb),
                String.valueOf(5 * Math.round((motor.kelvin() - 273) / 5))));
        line.append(" · ").append(motor.oil() > 0 ? Component.translatable("message.trtr.engine.oil", percent(motor.oil() / EngineRules.SUMP_MB))
                : Component.translatable("message.trtr.engine.no_oil"));
        if (motor.hasBattery()) {
            line.append(" · ").append(Component.translatable("message.trtr.engine.battery", percent(motor.charge() / EngineRules.BATTERY_JOULES)));
        }
        return line;
    }

    private static String percent(double fraction) {
        return String.format(Locale.ROOT, "%.0f", 100 * fraction);
    }

    static void sound(Level level, Player player, SoundEvent sound) {
        level.playSound(null, player.blockPosition(), sound, SoundSource.BLOCKS, 0.6F, 1.0F);
    }

    /** 拆掉时掉出来的附件；油水洒了。 */
    static void dropFittings(Motor motor, Level level, BlockPos pos) {
        if (motor.hasBattery()) drop(level, pos, StarterBatteryItem.charged(motor.charge()));
        if (motor.starter()) drop(level, pos, new ItemStack(EngineModule.STARTER_MOTOR.get()));
        if (motor.radiator()) drop(level, pos, new ItemStack(EngineModule.RADIATOR.get()));
        motor.setCharge(-1);
        motor.setStarter(false);
        motor.setRadiator(false);
    }

    private static void drop(Level level, BlockPos pos, ItemStack stack) {
        Containers.dropItemStack(level, pos.getX(), pos.getY(), pos.getZ(), stack);
    }

    private Servicing() {}
}
