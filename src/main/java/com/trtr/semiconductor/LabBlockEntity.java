package com.trtr.semiconductor;

import com.trtr.block.Looks;
import com.trtr.chem.Heat;
import com.trtr.chem.Substance;
import com.trtr.chem.TRTRSubstances;
import com.trtr.electric.ElectricEndpoint;
import com.trtr.electric.ElectricPort;
import com.trtr.fluid.Atmosphere;
import com.trtr.fluid.FluidModule;
import com.trtr.fluid.ItemPort;
import com.trtr.life.Protection;
import com.trtr.network.ElectricNode;
import com.trtr.network.ElectricSettlement;
import com.trtr.process.ProtectionRules;
import com.trtr.settler.SettlerEntity;
import com.trtr.synthesis.SynthesisBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;

/** 半导体设备的方块实体基类：接电、升温、放气、伤人的酸雾，都在这里。 */
public abstract class LabBlockEntity extends SynthesisBlockEntity implements ElectricEndpoint, ItemPort.Device, com.trtr.measure.Heated {
    private final com.trtr.electric.DeviceInsulation skin = new com.trtr.electric.DeviceInsulation(com.trtr.process.Insulation.Kind.HEATER);

    private final class Node implements com.trtr.electric.Insulated {
        @Override
        public com.trtr.electric.DeviceInsulation skin() {
            return skin;
        }

        @Override
        public double demandWatts() {
            return LabBlockEntity.this.watts();
        }

        @Override
        public void settled(ElectricSettlement.Result result, double ratio, double amperes) {
            LabBlockEntity.this.ratio = ratio;
            skin.settled(level, worldPosition, result, ratio);
        }
    }

    private final Node node = new Node();
    private final ElectricPort port = new ElectricPort(this, node);
    /** 电网给够了几成。 */
    protected double ratio;
    protected double temperature = Heat.AMBIENT_K;

    protected LabBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    /** 此刻要多少电，W；没活干报 0。 */
    protected abstract double watts();

    /** 里面有没有看得见的东西。 */
    protected boolean fitted() {
        return false;
    }

    /** 空手点在哪儿：有自己的旋钮的设备在这里认。返回 false 走通常的那条路。 */
    protected boolean touch(Player player, BlockHitResult hit) {
        return false;
    }

    public int analogSignal() {
        return 0;
    }

    /** 不接电网直接给电（测试用）。 */
    public void supply(double given) {
        ratio = given;
    }

    public double temperatureK() {
        return temperature;
    }

    protected boolean powered() {
        return watts() > 0 && ratio > 0;
    }

    @Override
    protected boolean showsRunning() {
        return powered();
    }

    /** 管式/钟罩式实验电炉壳体散热 W/K 与炉膛热容 J/K。 */
    private static final double SHELL_W_PER_K = 3.5;
    private static final double CHAMBER_J_PER_K = 100.0;

    /** 往 target 升温：焦耳输入 = 额定功率 × 供电比例，恒温器到设定温度收手；炉壁散热受保温层（{@link com.trtr.heat.Lagging}）影响。 */
    protected void heat(double target) {
        double around = Atmosphere.ambientK(level, worldPosition);
        double ua = SHELL_W_PER_K * com.trtr.heat.Lagging.bare(level, worldPosition, temperature);
        double decay = Math.exp(-ua / CHAMBER_J_PER_K);
        double available = powered() ? watts() * Math.min(1, ratio) : 0;
        if (temperature <= target) {
            double eq = around + available / ua;
            double next = eq + (temperature - eq) * decay;
            temperature = Math.min(target, next);
        } else {
            double next = around + (temperature - around) * decay;
            temperature = next < target && available >= ua * (target - around) ? target : next;
        }
    }

    // —— 危险 ——

    /** 这台设备冒出酸雾（氯硅烷、四氯化锗遇潮气，氢氟酸的蒸气）：三格内没戴滤罐面具的人挨呛。受 trtrGasHazards 控制。 */
    protected void acidFumes(String message) {
        if (!(level instanceof ServerLevel server) || !server.getGameRules().getBoolean(FluidModule.RULE_GAS_HAZARDS)) return;
        for (LivingEntity victim : server.getEntitiesOfClass(LivingEntity.class, new AABB(worldPosition).inflate(3),
                one -> one instanceof SettlerEntity || one instanceof Player player && !player.isCreative() && !player.isSpectator())) {
            if (Protection.reduces(victim, ProtectionRules.Hazard.ACID_GAS) >= 1) {
                if (victim instanceof Player player) Protection.wear(player, ProtectionRules.Hazard.ACID_GAS);
                continue;
            }
            victim.hurt(server.damageSources().magic(), Math.min(1.0F, victim.getHealth() - 1));
            if (victim instanceof Player player) player.displayClientMessage(Component.translatable(message), true);
        }
    }

    protected void release(Substance gas, double mol) {
        if (level instanceof ServerLevel server) Atmosphere.release(server, worldPosition, gas, mol);
    }

    /** 装着氯化物的设备被拆了：瓶子碎在地上，水解成一阵盐酸雾。 */
    protected void spillChlorides(double mol) {
        if (mol <= 1e-6) return;
        release(com.trtr.chem.FluidSubstances.HYDROCHLORIC_ACID, 3 * mol);
        release(TRTRSubstances.HYDROGEN, mol);
        acidFumes("message.trtr.chlorosilane_fumes");
    }

    /** 气流穿过去：kept 里的气留住半缸等着用，多出来的和别的气从出口走；返回留下的。 */
    protected com.trtr.chem.Mixture passing(com.trtr.chem.Mixture gas, Substance... kept) {
        com.trtr.chem.Mixture leaving = com.trtr.chem.Mixture.empty(Heat.AMBIENT_K);
        for (var part : gas.asMap().entrySet()) {
            boolean wanted = java.util.Arrays.asList(kept).contains(part.getKey());
            leaving = leaving.plus(part.getKey(), wanted ? Math.max(0, part.getValue() - BUFFER_MOL / 2 / kept.length) : 0.2 * part.getValue());
        }
        for (var part : leaving.asMap().entrySet()) gas = gas.plus(part.getKey(), -part.getValue());
        send(leaving);
        return gas;
    }

    // —— 电网 ——

    @Override
    public ElectricNode electricNode() {
        return node;
    }

    @Override
    public boolean ensureElectricJoined() {
        return port.join();
    }

    @Override
    public void refreshElectricLinks() {
        port.refresh();
    }

    @Override
    public void onLoad() {
        super.onLoad();
        port.join();
    }

    @Override
    public void setRemoved() {
        port.leave();
        super.setRemoved();
    }

    @Override
    public void onChunkUnloaded() {
        port.leave();
        super.onChunkUnloaded();
    }

    @Override
    public void setChanged() {
        super.setChanged();
        Looks.show(this, Looks.FITTED, fitted());
    }

    @Override
    public boolean insertItem(ItemStack one, boolean simulate) {
        return false;
    }

    /** 右键投料：手里有几件投几件。 */
    @Override
    public void use(Player player, net.minecraft.world.InteractionHand hand, ItemStack held) {
        int put = 0;
        while (!held.isEmpty() && insertItem(held.copyWithCount(1), false)) {
            held.consume(1, player);
            put++;
            if (player.isCreative() && put >= 16) break;
        }
        if (put > 0) sound(net.minecraft.sounds.SoundEvents.ITEM_FRAME_ADD_ITEM, 1.1F);
        player.displayClientMessage(status(), true);
    }

    /** 收不收这种东西，不看此刻装不装得下：客户端也问，它不知道设备里的情形。 */
    protected abstract boolean takes(ItemStack held);

    @Override
    public boolean wants(ItemStack held) {
        return takes(held);
    }

    protected static void saveStacks(CompoundTag tag, String key, java.util.List<ItemStack> stacks, HolderLookup.Provider registries) {
        net.minecraft.nbt.ListTag list = new net.minecraft.nbt.ListTag();
        for (ItemStack stack : stacks) if (!stack.isEmpty()) list.add(stack.save(registries));
        tag.put(key, list);
    }

    protected static void loadStacks(CompoundTag tag, String key, java.util.List<ItemStack> stacks, HolderLookup.Provider registries) {
        stacks.clear();
        net.minecraft.nbt.ListTag list = tag.getList(key, net.minecraft.nbt.Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            ItemStack stack = ItemStack.parseOptional(registries, list.getCompound(i));
            if (!stack.isEmpty()) stacks.add(stack);
        }
    }

    /** 往成品堆里放一件：能叠就叠。 */
    protected static void stow(java.util.List<ItemStack> out, ItemStack made) {
        for (ItemStack stack : out) {
            if (ItemStack.isSameItemSameComponents(stack, made)) {
                int moved = Math.min(made.getCount(), stack.getMaxStackSize() - stack.getCount());
                stack.grow(moved);
                made.shrink(moved);
            }
        }
        if (!made.isEmpty()) out.add(made);
    }

    /** 从成品堆里取至多 max 件。 */
    protected ItemStack unstow(java.util.List<ItemStack> out, int max, boolean simulate) {
        if (out.isEmpty() || max <= 0) return ItemStack.EMPTY;
        ItemStack first = out.getFirst();
        if (simulate) return first.copyWithCount(Math.min(max, first.getCount()));
        ItemStack taken = first.split(max);
        if (first.isEmpty()) out.removeFirst();
        setChanged();
        return taken;
    }

    protected void giveAll(Player player, java.util.List<ItemStack> out) {
        out.forEach(stack -> give(player, stack.copy()));
        out.clear();
        sound(net.minecraft.sounds.SoundEvents.ITEM_PICKUP, 1.0F);
        setChanged();
    }

    /** 点在侧面的左半边还是右半边（看着它的人的左右）。 */
    protected boolean rightHalf(BlockHitResult hit) {
        net.minecraft.world.phys.Vec3 at = hit.getLocation().subtract(worldPosition.getX(), worldPosition.getY(), worldPosition.getZ());
        return switch (hit.getDirection()) {
            case SOUTH -> at.x > 0.5;
            case NORTH -> at.x < 0.5;
            case EAST -> at.z < 0.5;
            default -> at.z > 0.5;
        };
    }

    protected static String kelvin(double value) {
        return String.format(java.util.Locale.ROOT, "%.0f", value);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putDouble("temperature", temperature);
        skin.save(tag);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        temperature = tag.contains("temperature") ? tag.getDouble("temperature") : Heat.AMBIENT_K;
        skin.load(tag);
    }

    /** 这些机器出厂带着测温表。 */
    protected Component furnaceDial() {
        return com.trtr.knowledge.Senses.dial(this, com.trtr.measure.Quantity.TEMPERATURE, temperature, 1500);
    }

    /** 测点：温度。 */
    @Override
    public double measuredK() {
        return temperature;
    }
}
