package com.trtr.block;

import java.util.Locale;

import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.Solution;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceModel;
import com.trtr.process.SensoryCues;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * 只管外观的方块状态属性：装了多少、装的是哪一类液体、某个部件在不在。
 * 设备的真实状态仍在方块实体里；这些属性是它的一个粗略投影，让模型能画出来。
 * <p>
 * 用法：方块实现 {@link Source}，在 {@code createBlockStateDefinition} 里加属性；
 * 方块实体在 {@code setChanged()} 里调用 {@link #refresh}。只在投影变了的时候写方块，只通知客户端。
 * 旧存档里没有这些属性的方块状态按默认值（空、无、停）读入，第一次 {@code setChanged} 时补上。
 */
public final class Looks {
    /** 0 空，1 有一些，2 满（超过三分之二）。 */
    public static final IntegerProperty FILL = IntegerProperty.create("fill", 0, 2);
    public static final EnumProperty<Liquid> LIQUID = EnumProperty.create("liquid", Liquid.class);
    /** 可拆装的部件在不在：模子、灰皿、滤布、催化剂。 */
    public static final BooleanProperty FITTED = BooleanProperty.create("fitted");
    /** 锅里的料熔了没有。 */
    public static final BooleanProperty MOLTEN = BooleanProperty.create("molten");
    /** 床、炉膛到了工作温度。不用原版的 lit：下面的方块带 lit 会被当成火（DeviceBlock.heatBelowK）。 */
    public static final BooleanProperty HOT = BooleanProperty.create("hot");
    public static final BooleanProperty RUNNING = RunningState.RUNNING;
    /** 小炉的炉体多热，见 {@link SensoryCues#heatStep}：0 凉透，1 烫手不发光，2 起暗红到黄白。火灭了照样一档一档退下来。 */
    public static final IntegerProperty HEAT = IntegerProperty.create("heat", 0, SensoryCues.HOTTEST_STEP);
    /** 炉膛里还没烧到的那些是什么。 */
    public static final EnumProperty<Fuel> FUEL = EnumProperty.create("fuel", Fuel.class);
    /** 炉膛里攒下的灰够掏一份。 */
    public static final BooleanProperty ASH = BooleanProperty.create("ash");

    public enum Fuel implements StringRepresentable {
        NONE, WOOD, CHARCOAL;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** 两样都有，看见的是多的那样。 */
        public static Fuel in(FurnaceModel furnace) {
            int wood = furnace.fuelCount(FurnaceFuel.FIREWOOD) + furnace.fuelCount(FurnaceFuel.GREEN_FIREWOOD);
            int other = furnace.fuelCount() - wood;
            return wood + other == 0 ? NONE : wood > other ? WOOD : CHARCOAL;
        }
    }

    /** 带 {@link #HEAT} 的小炉发多少光：炉体的火色，刚点着时至少有火苗的光。与 {@link FireGlow#light} 一致。 */
    public static int furnaceLight(BlockState state) {
        int glow = SensoryCues.heatLight(state.getValue(HEAT));
        return state.getValue(BlockStateProperties.LIT) ? Math.max(FireGlow.KINDLING_LIGHT, glow) : glow;
    }

    /** 液体的颜色类别。颜色给客户端的方块着色器用（tintindex 0）。 */
    public enum Liquid implements StringRepresentable {
        WATER(0x3F76E4), BRINE(0x9FC4C0), ACID(0xC9D36A), LYE(0xB9A98C), OIL(0xD2A84A), CRUDE(0x2C1D13);

        private final int color;

        Liquid(int color) {
            this.color = color;
        }

        public int color() {
            return color;
        }

        @Override
        public String getSerializedName() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** 液面上看见的是什么：有油先看油（浮着的盖住水面，沉底的要占到一半）；水溶液强酸、强碱优先，其次看溶质多少。 */
        public static Liquid of(Solution solution) {
            Mixture oil = Oils.layer(solution);
            if (!oil.isEmpty()) {
                double share = Oils.volumeMb(oil) / solution.volumeMb();
                if (share > (Oils.floats(oil) ? 0.02 : 0.5)) return dark(oil) ? CRUDE : OIL;
            }
            if (solution.isEmpty() || solution.waterMb() <= 0) {
                return WATER;
            }
            double ph = solution.pH();
            if (ph < 3) {
                return ACID;
            }
            if (ph > 11) {
                return LYE;
            }
            return solution.solutes().totalMoles() / (solution.waterMb() / 1000.0) > 0.5 ? BRINE : WATER;
        }
    }

    /** 深色的油：沥青、焦油只要有一成就把整份染黑。 */
    private static boolean dark(Mixture oil) {
        double mass = 0;
        for (var part : oil.asMap().entrySet()) {
            int color = part.getKey().colorTint();
            if ((color >> 16 & 255) + (color >> 8 & 255) + (color & 255) < 240) mass += part.getKey().molarMass() * part.getValue();
        }
        return mass > 0.1 * oil.totalMass();
    }

    /** 方块把方块实体的状态投影成方块状态。 */
    public interface Source {
        BlockState look(BlockState state, BlockEntity entity);
    }

    /** 装了 amount、最多 capacity 时的档位。 */
    public static int fill(double amount, double capacity) {
        if (capacity <= 0 || amount <= capacity * 0.005) {
            return 0;
        }
        return amount >= capacity * 2 / 3 ? 2 : 1;
    }

    /** 把方块状态对上方块实体此刻的情形。 */
    public static void refresh(BlockEntity entity) {
        Level level = entity.getLevel();
        if (level == null || level.isClientSide() || entity.isRemoved()) {
            return;
        }
        BlockState state = entity.getBlockState();
        if (state.getBlock() instanceof Source source) {
            BlockState shown = source.look(state, entity);
            if (shown != state && level.getBlockState(entity.getBlockPos()) == state) {
                level.setBlock(entity.getBlockPos(), shown, Block.UPDATE_CLIENTS);
            }
        }
    }

    /** 只改一个属性；方块没有这个属性就不管。 */
    public static <T extends Comparable<T>> void show(BlockEntity entity, Property<T> property, T value) {
        Level level = entity.getLevel();
        BlockState state = entity.getBlockState();
        if (level != null && !level.isClientSide() && !entity.isRemoved() && state.hasProperty(property)
                && !state.getValue(property).equals(value) && level.getBlockState(entity.getBlockPos()) == state) {
            level.setBlock(entity.getBlockPos(), state.setValue(property, value), Block.UPDATE_CLIENTS);
        }
    }

    private Looks() {}
}
