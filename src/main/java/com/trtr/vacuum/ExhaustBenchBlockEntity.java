package com.trtr.vacuum;

import java.util.Locale;

import com.trtr.chem.FluidSubstances;
import com.trtr.chem.Mixture;
import com.trtr.crafting.KnappingMenu;
import com.trtr.electric.ElectricBlockEntity;
import com.trtr.fluid.GasReceiver;
import com.trtr.fluid.ItemPort;
import com.trtr.integration.ProgressLinks;
import com.trtr.network.ElectricSettlement;
import com.trtr.synthesis.GasRouting;
import com.trtr.vacuum.VacuumRules.Load;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 排气台：一次架四只同样的毛坯。空手右键（或一下红石信号）走一步：
 *
 * <pre>
 * 抽气 → 罩上烘炉烤玻壳 → 灯丝、阳极通电烧红 → 封口
 * </pre>
 *
 * 每一步停多久由看着真空计的人定：压力不再往下掉，这一步的气就放干净了。
 * 封口以后台子自己蒸散消气剂、通电老练十秒，好坏当场就见。
 */
public class ExhaustBenchBlockEntity extends ElectricBlockEntity implements VacuumPart, GasReceiver, ItemPort.Device, com.trtr.electric.Insulated {
    @Override
    protected com.trtr.process.Insulation.Kind insulatedAs() {
        return com.trtr.process.Insulation.Kind.HEATER;
    }

    public static final int CAPACITY = 4;
    private static final int AGEING_SECONDS = 10;
    /** 充气灯泡灌到八成大气压，一只的气，mol；日光灯管只要几百帕，按同样的算。 */
    private static final double FILL_MOL = 0.8 * VacuumRules.AIR_PA * VacuumRules.BULB_L / VacuumRules.PA_L_PER_MOL;
    private static final double FILL_BUFFER = 0.5;

    public enum Stage { IDLE, PUMP, BAKE, GLOW, AGE }

    private ItemStack load = ItemStack.EMPTY;
    private ItemStack done = ItemStack.EMPTY;
    private Load gas = new Load();
    private Stage stage = Stage.IDLE;
    private int ageing;
    /** 接在台上的氩气或氮气，mol。 */
    private double fill;
    private boolean argon;
    private boolean signal;

    public ExhaustBenchBlockEntity(BlockPos pos, BlockState state) {
        super(VacuumModule.EXHAUST_BENCH_ENTITY.get(), pos, state);
    }

    public Stage stage() { return stage; }
    public Load gas() { return gas; }
    public ItemStack load() { return load; }
    public ItemStack done() { return done; }

    @Override
    public boolean pumping() {
        return stage != Stage.IDLE && stage != Stage.AGE;
    }

    @Override
    public double demandWatts() {
        return switch (stage) {
            case BAKE -> VacuumRules.OVEN_WATTS;
            case GLOW -> VacuumRules.OVEN_WATTS + VacuumRules.GLOW_WATTS;
            case AGE -> VacuumRules.GLOW_WATTS;
            default -> 0;
        };
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        if (stage == Stage.IDLE) return;
        if (stage == Stage.AGE) {
            if (ratio > 0 && --ageing <= 0) {
                stage = Stage.IDLE;
                level.playSound(null, worldPosition, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.7F, done.has(VacuumModule.FAULT.get()) ? 0.6F : 1.5F);
            }
        } else {
            VacuumLine.Pull pull = VacuumLine.at(level, worldPosition).pull();
            gas.step(pull.litresPerSecond(), pull.pa(), stage == Stage.BAKE || stage == Stage.GLOW ? ratio : 0, stage == Stage.GLOW ? ratio : 0,
                    load.getCount());
        }
        setChanged();
        look();
    }

    private void look() {
        boolean blue = stage == Stage.AGE && "glow".equals(done.get(VacuumModule.FAULT.get()));
        VacuumDeviceBlock.show(this, blue ? 3 : stage == Stage.BAKE || stage == Stage.GLOW || stage == Stage.AGE ? 2 : load.isEmpty() && done.isEmpty() ? 0 : 1);
    }

    /** 按一下：走到下一步。返回要告诉人的话。 */
    public Component next() {
        if (stage == Stage.AGE) return status();
        if (load.isEmpty()) return Component.translatable("message.trtr.exhaust.empty");
        if (!done.isEmpty()) return Component.translatable("message.trtr.exhaust.full");
        Exhaustible work = Exhaustible.of(load);
        // Lamps have nothing but the filament inside: they go from the oven straight to the flame.
        if (stage == Stage.GLOW || stage == Stage.BAKE && !work.electrodes()) {
            double wanted = work.fill() ? FILL_MOL * load.getCount() : 0;
            if (fill < wanted) return Component.translatable("message.trtr.exhaust.no_fill");
            if (work.argonOnly() && !argon) return Component.translatable("message.trtr.exhaust.argon_only");
            fill -= wanted;
            done = work.finish(load, gas);
            load = ItemStack.EMPTY;
            stage = Stage.AGE;
            ageing = AGEING_SECONDS;
            level.playSound(null, worldPosition, SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 0.4F, 1.8F);
            if (!done.has(VacuumModule.FAULT.get())) ProgressLinks.near(level, worldPosition, work.milestone());
        } else {
            if (stage == Stage.IDLE) gas = work.gas(load);
            stage = Stage.values()[stage.ordinal() + 1];
            level.playSound(null, worldPosition, SoundEvents.LEVER_CLICK, SoundSource.BLOCKS, 0.5F, 1.2F);
        }
        setChanged();
        look();
        return status();
    }

    /** 拆下来：气进去了，下次从头抽。灯丝已经在空气里烧断的就是废管。 */
    private ItemStack takeOff() {
        ItemStack taken = gas.burnt && stage != Stage.IDLE ? Exhaustible.of(load).finish(load, gas) : load;
        load = ItemStack.EMPTY;
        stage = Stage.IDLE;
        gas = new Load();
        setChanged();
        look();
        return taken;
    }

    @Override
    public void neighbourChanged() {
        super.neighbourChanged();
        boolean now = level.hasNeighborSignal(worldPosition);
        if (now && !signal) next();
        signal = now;
    }

    @Override
    public Mixture receiveGas(Mixture incoming) {
        double ar = incoming.amountOf(VacuumChemistry.ARGON), n2 = incoming.amountOf(FluidSubstances.NITROGEN);
        // Only a clean inert gas goes into a lamp.
        if (GasRouting.busy(this) || ar + n2 < 0.98 * incoming.totalMoles() || ar + n2 <= 0) return incoming;
        double room = FILL_BUFFER - fill;
        if (room <= 1e-6) return incoming;
        double taken = Math.min(room, ar + n2);
        if (fill <= 1e-9) argon = true;
        argon &= ar >= n2;
        fill += taken;
        setChanged();
        return incoming.scaled(1 - taken / (ar + n2));
    }

    // ---- hands and hoppers

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        if (Exhaustible.of(one) == null || stage != Stage.IDLE || load.getCount() >= CAPACITY
                || !load.isEmpty() && !ItemStack.isSameItemSameComponents(load, one)) return false;
        if (!simulate) {
            if (load.isEmpty()) load = one.copyWithCount(1);
            else load.grow(1);
            setChanged();
            look();
        }
        return true;
    }

    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        if (done.isEmpty() || stage == Stage.AGE) return ItemStack.EMPTY;
        ItemStack taken = done.copyWithCount(Math.min(max, done.getCount()));
        if (!simulate) {
            done.shrink(taken.getCount());
            if (done.isEmpty()) done = ItemStack.EMPTY;
            setChanged();
            look();
        }
        return taken;
    }

    @Override
    public boolean wants(ItemStack held) {
        return Exhaustible.of(held) != null;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        while (!held.isEmpty() && insertItem(held, false)) held.consume(1, player);
        player.displayClientMessage(status(), true);
    }

    @Override
    public void useEmpty(Player player) {
        ItemStack ready = extractItem(CAPACITY, false);
        if (!ready.isEmpty()) {
            KnappingMenu.give(player, ready);
        } else if (player.isShiftKeyDown() && !load.isEmpty()) {
            KnappingMenu.give(player, takeOff());
        } else {
            player.displayClientMessage(next(), true);
            return;
        }
        player.displayClientMessage(status(), true);
    }

    static String pascal(double pa) {
        return pa >= 0.1 ? String.format(Locale.ROOT, pa >= 100 ? "%.0f" : "%.1f", pa) : String.format(Locale.ROOT, "%.1e", pa);
    }

    @Override
    public Component status() {
        if (stage == Stage.IDLE) {
            return !done.isEmpty() ? Component.translatable("message.trtr.exhaust.done", done.getCount(), done.getHoverName())
                    : load.isEmpty() ? Component.translatable("message.trtr.exhaust.empty")
                    : Component.translatable("message.trtr.exhaust.loaded", load.getCount(), load.getHoverName());
        }
        MutableComponent text = Component.translatable("message.trtr.exhaust." + stage.name().toLowerCase(Locale.ROOT));
        if (stage == Stage.AGE) return text;
        VacuumLine line = VacuumLine.at(level, worldPosition);
        if (stage != Stage.PUMP) text.append(" · ").append(Component.literal(Math.round(gas.ovenK) + " K"));
        text.append(" · ").append(line.gauged() ? Component.literal(pascal(gas.pa) + " Pa") : Component.translatable("message.trtr.exhaust.no_gauge"));
        if (line.pull().litresPerSecond() <= 0) text.append(" · ").append(Component.translatable("message.trtr.exhaust.no_pump"));
        return text;
    }

    @Override
    public int analogSignal() {
        return !done.isEmpty() && stage == Stage.IDLE ? 15 : stage.ordinal();
    }

    @Override
    public void dropContents() {
        if (!load.isEmpty()) drop(takeOff());
        drop(done);
        done = ItemStack.EMPTY;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!load.isEmpty()) tag.put("load", load.save(registries));
        if (!done.isEmpty()) tag.put("done", done.save(registries));
        tag.putInt("stage", stage.ordinal());
        tag.putInt("ageing", ageing);
        tag.putDouble("fill", fill);
        tag.putBoolean("argon", argon);
        tag.putBoolean("signal", signal);
        CompoundTag air = new CompoundTag();
        air.putDouble("pa", gas.pa);
        air.putDouble("water", gas.water);
        air.putDouble("metal", gas.metal);
        air.putDouble("coating", gas.coating);
        air.putDouble("oven", gas.ovenK);
        air.putDouble("glow", gas.glowK);
        air.putBoolean("leaking", gas.leaking);
        air.putBoolean("burnt", gas.burnt);
        tag.put("gas", air);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        load = ItemStack.parseOptional(registries, tag.getCompound("load"));
        done = ItemStack.parseOptional(registries, tag.getCompound("done"));
        stage = Stage.values()[Math.floorMod(tag.getInt("stage"), Stage.values().length)];
        ageing = tag.getInt("ageing");
        fill = tag.getDouble("fill");
        argon = tag.getBoolean("argon");
        signal = tag.getBoolean("signal");
        gas = new Load();
        if (!tag.contains("gas")) return;
        CompoundTag air = tag.getCompound("gas");
        gas.pa = air.getDouble("pa");
        gas.water = air.getDouble("water");
        gas.metal = air.getDouble("metal");
        gas.coating = air.getDouble("coating");
        gas.ovenK = air.getDouble("oven");
        gas.glowK = air.getDouble("glow");
        gas.leaking = air.getBoolean("leaking");
        gas.burnt = air.getBoolean("burnt");
    }
}
