package com.trtr.cold;

import java.util.Locale;

import com.trtr.chem.Solution;
import com.trtr.fluid.ItemPort;
import com.trtr.fluid.LiquidPort;
import com.trtr.fluid.WaterPails;
import com.trtr.process.Refrigeration;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 制冰机（docs/051）：盐水槽里的冰桶。灌清水（水桶、水管都行），贴着的蒸发器盘管把热搬走，
 * 一桶水冻成一块冰。要搬走多少热由水温和冰的熔化潜热算（{@link Refrigeration#iceCanJoules}），
 * 所以膨胀阀调得冷、机器功率大，出冰就快。
 *
 * <p>冻好的冰堆在出口，漏斗接得走——接到冰窖里去，冰窖就从"挖来的"变成"做出来的"。
 */
public class IcePlantBlockEntity extends ColdBlockEntity implements LiquidPort, ItemPort.Device {
    /** 出口上攒得下这么多块冰。 */
    public static final int STOCK = 16;

    private double waterMb;
    private double temperatureK = com.trtr.chem.Heat.AMBIENT_K;
    private double heldJoules;
    private int ice;
    private int made;

    public IcePlantBlockEntity(BlockPos pos, BlockState state) {
        super(ColdModule.ICE_PLANT_ENTITY.get(), pos, state);
    }

    public double waterMb() {
        return waterMb;
    }

    public int ice() {
        return ice;
    }

    /** 一共做出过多少块。 */
    public int made() {
        return made;
    }

    /** 还用得上冷：桶里有水，出口还放得下。 */
    public boolean wantsCold() {
        return waterMb >= Refrigeration.ICE_CAN_MB - 1e-6 && ice < STOCK;
    }

    /** 盘管给冷。 */
    public void addCold(double joules) {
        heldJoules += Math.max(0, joules);
        setChanged();
    }

    // —— 液口：只收清水 ——

    @Override
    public double freeMb() {
        return Math.max(0, Refrigeration.ICE_TANK_MB - waterMb);
    }

    @Override
    public double fill(Solution incoming) {
        if (incoming.isEmpty() || !incoming.solutes().isEmpty() || !incoming.suspended().isEmpty()) {
            return 0; // a brine or a liquor would not freeze into clean ice
        }
        double taken = Math.min(incoming.waterMb(), freeMb());
        if (taken <= 1e-6) {
            return 0;
        }
        // Water that carries no temperature of its own (a pail, a pump) is as warm as the water of the place.
        double poured = incoming.temperatureK() == com.trtr.chem.Heat.AMBIENT_K
                ? Math.max(273, com.trtr.fluid.Atmosphere.meanK(level, worldPosition)) : incoming.temperatureK();
        temperatureK = (waterMb * temperatureK + taken * poured) / (waterMb + taken);
        waterMb += taken;
        setChanged();
        return taken;
    }

    @Override
    public void stepSecond() {
        if (level == null) {
            return;
        }
        if (!wantsCold()) {
            heldJoules = 0;
            return;
        }
        double needed = Refrigeration.iceCanJoules(temperatureK);
        if (heldJoules + 1e-6 < needed) {
            return;
        }
        heldJoules -= needed;
        waterMb -= Refrigeration.ICE_CAN_MB;
        if (waterMb <= 1e-6) {
            waterMb = 0;
            temperatureK = com.trtr.chem.Heat.AMBIENT_K;
        }
        ice++;
        made++;
        com.trtr.integration.ProgressLinks.near(level, worldPosition, "electric/summer_ice");
        setChanged();
    }

    // —— 漏斗口：只出冰，不收料 ——

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        return false;
    }

    @Override
    public ItemStack extractItem(int max, boolean simulate) {
        if (ice <= 0 || max <= 0) {
            return ItemStack.EMPTY;
        }
        int taken = Math.min(ice, max);
        if (!simulate) {
            ice -= taken;
            setChanged();
        }
        return new ItemStack(Items.ICE, taken);
    }

    @Override
    public boolean wants(ItemStack held) {
        return WaterPails.full(held) && freeMb() > 0;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (level == null || !WaterPails.full(held)) {
            return;
        }
        fill(Solution.water(Math.min(1000, freeMb())));
        if (!player.isCreative()) player.setItemInHand(hand, WaterPails.emptied(held));
        player.displayClientMessage(status(), true);
    }

    @Override
    protected boolean showsRunning() {
        return waterMb > 0;
    }

    @Override
    public void dropContents() {
        if (level != null && ice > 0) {
            Block.popResource(level, worldPosition, new ItemStack(Items.ICE, ice));
            ice = 0;
        }
    }

    @Override
    public Component status() {
        double needed = Refrigeration.iceCanJoules(temperatureK);
        return Component.translatable("message.trtr.ice_plant", Math.round(waterMb), Math.round(Refrigeration.ICE_TANK_MB),
                String.format(Locale.ROOT, "%.0f", 100 * Math.min(1, heldJoules / Math.max(1, needed))), ice, made);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("water", waterMb);
        tag.putDouble("temperature", temperatureK);
        tag.putDouble("held", heldJoules);
        tag.putInt("ice", ice);
        tag.putInt("made", made);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        waterMb = tag.getDouble("water");
        temperatureK = tag.contains("temperature") ? tag.getDouble("temperature") : com.trtr.chem.Heat.AMBIENT_K;
        heldJoules = tag.getDouble("held");
        ice = tag.getInt("ice");
        made = tag.getInt("made");
    }
}
