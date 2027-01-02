package com.trtr.scene;

import com.trtr.block.FirewoodStackBlock;
import com.trtr.fluid.Atmosphere;
import com.trtr.ironworks.BoilerBlockEntity;
import com.trtr.ironworks.DeviceBlock;
import com.trtr.ironworks.IronworksModule;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.BoilerTrial;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 锅炉界面的服务端一半。炉排：燃料左键整摞添、右键一件，Shift 点格子正好添到火不比水先完；火把点火。锅身：倒水、投纯碱。
 * 四件附件点在各自的位置上装。除了添煤的件数，每一下都是照世界里的样子右键锅炉。
 * 状态就是锅炉的存档标签加几样旁边的事，客户端照着它读回一口一样的锅。
 */
public final class BoilerMenu extends SceneMenu {
    public static final int WATER = 0, GRATE = 1, VALVE = 2, DIAL = 3, GLASS = 4, PUMP = 5, STEAM = 6, LEFT = 7;

    private final BlockPos pos;
    /** 客户端照着状态读回来的锅炉；服务端不用。 */
    private final BoilerBlockEntity copy;
    private int version, refusals, refused;

    public BoilerMenu(int id, Inventory inventory, RegistryFriendlyByteBuf opening) {
        this(id, inventory, opening.readBlockPos());
    }

    public BoilerMenu(int id, Inventory inventory, BlockPos pos) {
        super(ShaftModule.BOILER.get(), id, inventory);
        this.pos = pos.immutable();
        BlockState state = player.level().getBlockState(pos);
        copy = new BoilerBlockEntity(this.pos, state.getBlock() instanceof com.trtr.ironworks.LookBlocks.Boiler ? state : IronworksModule.COPPER_BOILER.get().defaultBlockState());
        copy.setLevel(player.level());
    }

    public static void open(Player player, BlockPos pos) {
        ServerPlayer server = viewer(player);
        if (server != null) {
            server.openMenu(new SimpleMenuProvider((id, inventory, who) -> new BoilerMenu(id, inventory, pos), player.level().getBlockState(pos).getBlock().getName()),
                    opening -> opening.writeBlockPos(pos));
        }
    }

    private BoilerBlockEntity real() {
        return player.level().getBlockEntity(pos) instanceof BoilerBlockEntity boiler ? boiler : null;
    }

    @Override
    public boolean stillValid(Player who) {
        return real() != null && who.canInteractWithBlock(pos, 4);
    }

    // ---- 状态

    @Override
    protected CompoundTag describe() {
        BoilerBlockEntity boiler = real();
        if (boiler == null) return state();
        CompoundTag tag = boiler.saveWithoutMetadata(player.level().registryAccess());
        tag.putInt("ambient", (int) Math.round(Atmosphere.ambientK(player.level(), pos)));
        tag.putDouble("drawn", boiler.boiler().drawnJoules());
        tag.putDouble("returned", boiler.boiler().returnedMb());
        tag.putDouble("blown", boiler.boiler().blownMol());
        tag.putDouble("vented", boiler.boiler().vented());
        tag.putBoolean("bad_water", boiler.badWater());
        tag.putInt("refusals", refusals);
        tag.putInt("refused", refused);
        return tag;
    }

    @Override
    protected void stateChanged() {
        copy.loadWithComponents(state(), player.level().registryAccess());
        copy.boiler().recallDraw(state().getDouble("drawn"), state().getDouble("returned"));
        copy.boiler().recallDraught(state().getDouble("blown"));
        version++;
    }

    /** 状态换过几次：客户端的试算跟着它重算。 */
    public int version() {
        return version;
    }

    public BoilerBlockEntity boiler() {
        return copy;
    }

    public double ambientK() {
        return state().getInt("ambient");
    }

    /** 安全阀此刻在放汽。 */
    public boolean venting() {
        return state().getDouble("vented") > 0;
    }

    public boolean badWater() {
        return state().getBoolean("bad_water");
    }

    public int refusals() {
        return state().getInt("refusals");
    }

    public int refused() {
        return state().getInt("refused");
    }

    /** 给水泵跟得上：水不会少。 */
    private static boolean fed(BoilerBlockEntity boiler, boolean badWater) {
        return boiler.hasFeedPump() && !badWater;
    }

    public boolean fed() {
        return fed(copy, badWater());
    }

    // ---- 动作

    private BoilerBlockEntity workable(ServerPlayer who) {
        return who.getAbilities().mayBuild && who.serverLevel().mayInteract(who, pos) ? real() : null;
    }

    private void refuse(int part) {
        refusals++;
        refused = part;
    }

    /** 这件东西用在锅炉的哪个部位；用不上是 −1。 */
    public static int partFor(ItemStack stack, BoilerBlockEntity boiler) {
        if (stack.isEmpty()) return -1;
        if (FurnaceBlockEntity.fuelOf(stack) != null || FirewoodStackBlock.isTorch(stack)) return GRATE;
        if (stack.is(IronworksModule.SAFETY_VALVE.get())) return VALVE;
        if (stack.is(IronworksModule.PRESSURE_GAUGE.get())) return DIAL;
        if (stack.is(IronworksModule.WATER_GAUGE.get())) return GLASS;
        if (stack.is(IronworksModule.BOILER_FEED_PUMP.get())) return PUMP;
        return boiler.wants(stack) ? WATER : -1;
    }

    @Override
    public void act(ServerPlayer who, ScenePayloads.Act act) {
        BoilerBlockEntity boiler = workable(who);
        if (boiler == null) return;
        ItemStack held = getCarried();
        if (act.part() == GRATE && held.isEmpty()) {
            ItemStack torch = find(FirewoodStackBlock::isTorch);
            if (!boiler.boiler().lit() && boiler.boiler().fuelJoules() > 0 && !torch.isEmpty()) use(who, torch); else refuse(GRATE);
        } else if (partFor(held, boiler) == act.part()) {
            if (FurnaceBlockEntity.fuelOf(held) != null) stoke(who, boiler, held, act.button() == 1 ? 1 : held.getCount()); else use(who, held);
        }
    }

    @Override
    protected boolean claims(ItemStack stack) {
        BoilerBlockEntity boiler = real();
        return boiler != null && boiler.wants(stack);
    }

    @Override
    protected int feed(ServerPlayer who, ItemStack stack) {
        BoilerBlockEntity boiler = workable(who);
        if (boiler == null || !boiler.wants(stack)) return 0;
        var fuel = FurnaceBlockEntity.fuelOf(stack);
        if (fuel != null) {
            return stoke(who, boiler, stack, BoilerTrial.fuelFor(boiler.boiler(), Atmosphere.ambientK(who.level(), pos), fed(boiler, boiler.badWater()), fuel, stack.getCount()));
        }
        int before = stack.getCount();
        use(who, stack);
        return before - stack.getCount();
    }

    private int stoke(ServerPlayer who, BoilerBlockEntity boiler, ItemStack stack, int count) {
        int added = boiler.stoke(who, stack, count);
        if (added == 0) refuse(GRATE);
        return added;
    }

    private void use(ServerPlayer who, ItemStack stack) {
        useInWorld(who, stack, pos, who.serverLevel().getBlockState(pos).getValue(DeviceBlock.FACING));
    }
}
