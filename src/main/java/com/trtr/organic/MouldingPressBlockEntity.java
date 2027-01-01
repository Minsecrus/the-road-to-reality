package com.trtr.organic;

import com.trtr.chem.Heat;
import com.trtr.fluid.Atmosphere;
import com.trtr.synthesis.SynthesisBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 热压模（docs/038 电木）：蒸汽夹层的铸铁压模。装酚醛树脂，下面生火把平台烧热，
 * 夹层把平台温度压在 {@value #JACKET_K} K 上（数是为玩法选的：真实压模 420～460 K，蒸汽恒温）。
 * 到了 {@value #MIN_K} K 树脂在模里交联固化：出来的电木板不再熔化——这是它和沥青、虫胶的根本区别。
 */
public class MouldingPressBlockEntity extends SynthesisBlockEntity implements com.trtr.measure.Heated {
    /** 固化开始的平台温度。 */
    public static final double MIN_K = 410;
    /** 蒸汽夹层压住的平台温度上限。 */
    public static final double JACKET_K = 460;
    /** 一压的时间，秒。 */
    public static final int SECONDS = 30;
    /** 一张电木板要几块树脂。 */
    public static final int RESIN_PER_SHEET = 2;
    public static final int CAPACITY_RESIN = 16;

    /** 模里压的一种活：perPressing 份料出一件 product。milestone 可空。 */
    public record Moulding(java.util.function.Supplier<? extends net.minecraft.world.level.ItemLike> stock,
            java.util.function.Supplier<? extends net.minecraft.world.level.ItemLike> product, int perPressing,
            String milestone) {}

    private static final java.util.List<Moulding> MOULDINGS = new java.util.concurrent.CopyOnWriteArrayList<>();

    /** 扩展点：压模还能压什么（聚合物模块的生胎、PVC）。电木是头一条。 */
    public static void registerMoulding(Moulding moulding) {
        MOULDINGS.add(moulding);
    }

    static {
        registerMoulding(new Moulding(() -> OrganicModule.BAKELITE_RESIN.get(), () -> OrganicModule.BAKELITE.get(),
                RESIN_PER_SHEET, "organic/bakelite"));
    }

    private int resin;
    private int sheets;
    private int seconds;
    private double temperature = Heat.AMBIENT_K;
    /** 装着哪种料（物品 id）；空串就是还没装。旧存档没有这个字段，按电木读。 */
    private String charge = "";

    public MouldingPressBlockEntity(BlockPos pos, BlockState state) {
        super(OrganicModule.MOULDING_PRESS_ENTITY.get(), pos, state);
    }

    public int sheets() {
        return sheets;
    }

    /** 此刻装着的活：没装料时是电木那条。 */
    private Moulding moulding() {
        for (Moulding moulding : MOULDINGS) {
            if (charge.isEmpty() ? moulding.stock().get().asItem() == OrganicModule.BAKELITE_RESIN.get()
                    : net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(moulding.stock().get().asItem()).toString().equals(charge)) {
                return moulding;
            }
        }
        return MOULDINGS.get(0);
    }

    public double temperatureK() {
        return temperature;
    }

    @Override
    protected boolean showsRunning() {
        return resin >= moulding().perPressing() && temperature >= MIN_K;
    }

    @Override
    public void stepSecond() {
        double fire = fireBelowK();
        temperature = Math.min(JACKET_K, Heat.step(temperature, Double.isNaN(fire) ? Atmosphere.ambientK(level, worldPosition) : fire));
        Moulding moulding = moulding();
        if (resin < moulding.perPressing() || temperature < MIN_K) {
            seconds = 0;
            return;
        }
        if (++seconds >= SECONDS) {
            seconds = 0;
            resin -= moulding.perPressing();
            sheets++;
            sound(SoundEvents.ANVIL_USE, 1.4F);
            if (moulding.milestone() != null && level instanceof net.minecraft.server.level.ServerLevel server) {
                com.trtr.knowledge.Milestones.awardNear(server, worldPosition, 16, moulding.milestone());
            }
        }
    }

    @Override
    public boolean wants(ItemStack held) {
        if (resin >= CAPACITY_RESIN) return false;
        for (Moulding moulding : MOULDINGS) {
            if (!held.is(moulding.stock().get().asItem())) continue;
            // 一次只压一种料：模里有别的料或还没取走的件就不收
            return (resin == 0 && sheets == 0) || moulding() == moulding;
        }
        return false;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        int taken = Math.min(CAPACITY_RESIN - resin, held.getCount());
        if (taken > 0) {
            if (resin == 0 && sheets == 0) {
                charge = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(held.getItem()).toString();
            }
            resin += taken;
            held.consume(taken, player);
            sound(SoundEvents.SAND_PLACE, 1.0F);
        }
    }

    @Override
    public void useEmpty(Player player) {
        if (sheets > 0) {
            int taken = Math.min(64, sheets);
            sheets -= taken;
            com.trtr.crafting.KnappingMenu.give(player, new ItemStack(moulding().product().get(), taken));
        } else {
            player.displayClientMessage(status(), true);
        }
    }

    @Override
    public Component status() {
        String state = resin < moulding().perPressing() ? "empty" : temperature < MIN_K ? "cold" : "pressing";
        return Component.translatable("message.trtr.moulding_press.status", com.trtr.knowledge.Senses.heat(this, temperature), resin, sheets,
                Component.translatable("message.trtr.moulding_press." + state));
    }

    @Override
    public void dropContents() {
        Moulding moulding = moulding();
        for (int left = resin; left > 0; left -= 64) drop(new ItemStack(moulding.stock().get(), Math.min(64, left)));
        for (int left = sheets; left > 0; left -= 64) drop(new ItemStack(moulding.product().get(), Math.min(64, left)));
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("resin", resin);
        tag.putInt("sheets", sheets);
        tag.putInt("seconds", seconds);
        tag.putDouble("temperature", temperature);
        if (!charge.isEmpty()) tag.putString("charge", charge);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        resin = tag.getInt("resin");
        sheets = tag.getInt("sheets");
        seconds = tag.getInt("seconds");
        temperature = tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K;
        charge = tag.contains("charge") ? tag.getString("charge") : "";
    }

    /** 测点：温度。 */
    @Override
    public double measuredK() {
        return temperature;
    }
}
