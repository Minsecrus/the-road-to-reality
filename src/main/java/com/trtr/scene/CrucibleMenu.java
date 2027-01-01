package com.trtr.scene;

import com.trtr.TRTRBlocks;
import com.trtr.TRTRItems;
import com.trtr.TRTRMenus;
import com.trtr.block.BellowsBlock;
import com.trtr.block.CrucibleFurnaceBlock;
import com.trtr.block.FirewoodStackBlock;
import com.trtr.block.entity.CastingDies;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.block.entity.SmallFurnaceBlockEntity;
import com.trtr.knowledge.Watchers;
import com.trtr.life.Protection;
import com.trtr.process.CharcoalHeap;
import com.trtr.process.ChargeSheetRules.Kind;
import com.trtr.process.Crucible;
import com.trtr.process.CrucibleTrial;
import com.trtr.process.FurnaceFuel;
import com.trtr.process.FurnaceParams;
import com.trtr.settler.ChargeSheets;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * 坩埚炉界面的服务端一半（docs/056 第三步）。每个动作都落到 {@link CrucibleFurnaceBlockEntity} 上世界里右键走的同一个方法，
 * 这里只管手里拿着什么、点了哪里。状态就是炉子的存档标签加几样世界里的事，客户端照着它读回一座一样的炉子（{@link #furnace()}）。
 */
public final class CrucibleMenu extends SceneMenu {
    /** 部件号。三只范是 DIE、DIE + 1、DIE + 2。 */
    public static final int BELLOWS = 0, LID = 1, POT = 2, COALS = 3, ASH = 4, SCALE = 5, DIE = 6;

    private final BlockPos pos;
    /** 客户端照着状态读回来的炉子；服务端不用。 */
    private final CrucibleFurnaceBlockEntity copy;
    private int version;
    /** 这个玩家刚才那一下没做成，毛病出在哪个部位；每次加一，客户端看见变了就闪一下。 */
    private int refusals, refusedPart, refusedDie = -1;

    /** 客户端。 */
    public CrucibleMenu(int id, Inventory inventory, RegistryFriendlyByteBuf opening) {
        this(id, inventory, opening.readBlockPos());
    }

    public CrucibleMenu(int id, Inventory inventory, BlockPos pos) {
        super(TRTRMenus.CRUCIBLE.get(), id, inventory);
        this.pos = pos.immutable();
        BlockState state = player.level().getBlockState(pos);
        copy = new CrucibleFurnaceBlockEntity(this.pos, state.is(TRTRBlocks.CRUCIBLE_FURNACE.get()) ? state
                : TRTRBlocks.CRUCIBLE_FURNACE.get().defaultBlockState());
        copy.setLevel(player.level());
    }

    public static void open(Player player, BlockPos pos) {
        if (player instanceof ServerPlayer server) {
            server.openMenu(new SimpleMenuProvider((id, inventory, who) -> new CrucibleMenu(id, inventory, pos),
                    Component.translatable("block.trtr.crucible_furnace")), opening -> opening.writeBlockPos(pos));
        }
    }

    @Override
    public boolean stillValid(Player who) {
        return samePack(who) && stillValid(ContainerLevelAccess.create(who.level(), pos), who, TRTRBlocks.CRUCIBLE_FURNACE.get());
    }

    // ---- 状态

    private CrucibleFurnaceBlockEntity real() {
        return player.level().getBlockEntity(pos) instanceof CrucibleFurnaceBlockEntity furnace ? furnace : null;
    }

    /** 出风口对着这座炉子的皮风箱在哪里，没有返回 null。 */
    private BlockPos bellows() {
        for (Direction side : Direction.Plane.HORIZONTAL) {
            BlockPos at = pos.relative(side);
            BlockState state = player.level().getBlockState(at);
            if (state.getBlock() instanceof BellowsBlock && state.getValue(BellowsBlock.FACING) == side.getOpposite()) return at;
        }
        return null;
    }

    @Override
    protected CompoundTag describe() {
        CrucibleFurnaceBlockEntity furnace = real();
        if (furnace == null) return state();
        CompoundTag tag = furnace.saveWithoutMetadata(player.level().registryAccess());
        tag.putBoolean("open", furnace.lidOpen());
        tag.putBoolean("bellows", bellows() != null);
        // Worded here because it depends on the instruments the viewer carries.
        tag.putString("fire", Component.Serializer.toJson(furnace.fireColorText(), player.level().registryAccess()));
        tag.putInt("refusals", refusals);
        tag.putInt("refused_part", refusedPart);
        tag.putInt("refused_die", refusedDie);
        return tag;
    }

    @Override
    protected void stateChanged() {
        copy.loadWithComponents(state(), player.level().registryAccess());
        version++;
    }

    /** 状态换过几次：客户端的试算跟着它重算。 */
    public int version() {
        return version;
    }

    public CrucibleFurnaceBlockEntity furnace() {
        return copy;
    }

    public boolean lidOpen() {
        return state().getBoolean("open");
    }

    public boolean hasBellows() {
        return state().getBoolean("bellows");
    }

    public Component fireText() {
        Component text = state().contains("fire") ? Component.Serializer.fromJson(state().getString("fire"), player.level().registryAccess()) : null;
        return text == null ? Component.empty() : text;
    }

    public int refusals() {
        return state().getInt("refusals");
    }

    public int refusedPart() {
        return state().getInt("refused_part");
    }

    /** 浇不满的那只范，没有是 −1。 */
    public int refusedDie() {
        return state().getInt("refused_die");
    }

    /** 炉子下一步用的参数：装着风门就算上风门。 */
    public static FurnaceParams params(CrucibleFurnaceBlockEntity furnace) {
        double air = furnace.air();
        return air == 1 ? furnace.params() : furnace.params().toBuilder().damper(air).build();
    }

    // ---- 动作

    private void refuse(int part) {
        refuse(part, -1);
    }

    private void refuse(int part, int die) {
        refusals++;
        refusedPart = part;
        refusedDie = die;
    }

    private void sound(SoundEvent sound, float volume, float pitch) {
        player.level().playSound(null, pos, sound, SoundSource.BLOCKS, volume, pitch);
    }

    /** 录着配料单的时候记一笔。 */
    private void note(ServerPlayer who, Kind kind, String item) {
        ChargeSheets.note(who.serverLevel(), pos, who, kind, item);
    }

    private static String id(ItemStack stack) {
        return BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
    }

    private CrucibleFurnaceBlockEntity workable(ServerPlayer who) {
        return who.getAbilities().mayBuild && who.serverLevel().mayInteract(who, pos) ? real() : null;
    }

    @Override
    public void act(ServerPlayer who, ScenePayloads.Act act) {
        CrucibleFurnaceBlockEntity furnace = workable(who);
        if (furnace == null) return;
        ItemStack held = getCarried();
        boolean one = act.button() == 1;
        switch (act.part()) {
            case BELLOWS -> pump(who);
            case LID -> {
                BlockState state = who.serverLevel().getBlockState(pos);
                who.serverLevel().setBlock(pos, state.cycle(CrucibleFurnaceBlock.OPEN), 3);
                sound(SoundEvents.DECORATED_POT_PLACE, 0.7F, state.getValue(CrucibleFurnaceBlock.OPEN) ? 0.8F : 1.1F);
                note(who, Kind.LID, "");
            }
            case POT -> {
                if (held.getItem() instanceof ShovelItem) skim(who, furnace, held);
                else if (!held.isEmpty()) charge(who, furnace, held, one ? 1 : held.getCount());
            }
            case COALS -> {
                if (held.isEmpty() ? carries(FirewoodStackBlock::isTorch) : FirewoodStackBlock.isTorch(held)) light(who, furnace);
                else if (!held.isEmpty()) stoke(who, furnace, held, one ? 1 : held.getCount());
            }
            case ASH -> {
                ItemStack ash = furnace.takeAsh();
                if (!ash.isEmpty()) {
                    sound(SoundEvents.SAND_BREAK, 0.6F, 1.0F);
                    give(who, ash);
                }
            }
            default -> {
                int index = act.part() - DIE;
                if (index >= 0 && index < CastingDies.COUNT) die(who, furnace, index, held, one, act.shift());
            }
        }
    }

    @Override
    protected boolean claims(ItemStack stack) {
        return SmallFurnaceBlockEntity.smallFuelOf(stack) != null || CrucibleFurnaceBlockEntity.chargeable(stack)
                || TRTRItems.CastShape.ofMold(stack) != null || FirewoodStackBlock.isTorch(stack);
    }

    @Override
    protected int feed(ServerPlayer who, ItemStack stack) {
        CrucibleFurnaceBlockEntity furnace = workable(who);
        if (furnace == null) return 0;
        if (FirewoodStackBlock.isTorch(stack)) {
            light(who, furnace);
            return 0;
        }
        if (TRTRItems.CastShape.ofMold(stack) != null) {
            for (int i = 0; i < CastingDies.COUNT; i++) {
                if (furnace.dies().get(i).shape() == null) {
                    furnace.dies().place(i, stack.split(1));
                    furnace.setChanged();
                    sound(SoundEvents.DECORATED_POT_PLACE, 0.6F, 1.2F);
                    return 1;
                }
            }
            return 0;
        }
        boolean fuel = SmallFurnaceBlockEntity.smallFuelOf(stack) != null;
        // Charcoal goes where it is short: into the pot while the ore wants it and the lid is off, else under it.
        if (fuel && !(stack.is(Items.CHARCOAL) && furnace.lidOpen() && reductant(furnace) > 0)) {
            CrucibleTrial.Plan plan = CrucibleTrial.plan(furnace.furnace(), params(furnace));
            return stoke(who, furnace, stack, plan.fuel() == SmallFurnaceBlockEntity.smallFuelOf(stack) ? Math.max(1, plan.fuelShort()) : 1);
        }
        if (stack.is(TRTRItems.CRUCIBLE.get()) || CrucibleFurnaceBlockEntity.chargeable(stack)) return charge(who, furnace, stack, stack.getCount());
        return 0;
    }

    private static int reductant(CrucibleFurnaceBlockEntity furnace) {
        return (int) Math.round(Crucible.reductantRoom(furnace.crucible().contents()) / CharcoalHeap.CHARCOAL_PIECE_MOL);
    }

    private void pump(ServerPlayer who) {
        BlockPos at = bellows();
        if (at == null || !who.serverLevel().mayInteract(who, at)) return;
        BlockState state = who.serverLevel().getBlockState(at);
        ChargeSheets.notePump(who.serverLevel(), at, state, who);
        // The same press as a right click on the bellows in the world.
        state.useWithoutItem(who.serverLevel(), who, new BlockHitResult(Vec3.atCenterOf(at), Direction.UP, at, false));
    }

    private void light(ServerPlayer who, CrucibleFurnaceBlockEntity furnace) {
        if (furnace.isLit()) return;
        if (!furnace.ignite()) {
            refuse(COALS);
            return;
        }
        sound(SoundEvents.FLINTANDSTEEL_USE, 0.8F, 1.0F);
        note(who, Kind.LIGHT, "");
    }

    private int stoke(ServerPlayer who, CrucibleFurnaceBlockEntity furnace, ItemStack stack, int wanted) {
        FurnaceFuel fuel = SmallFurnaceBlockEntity.smallFuelOf(stack);
        if (fuel == null) return 0;
        String id = id(stack);
        int added = 0;
        for (int most = Math.min(wanted, stack.getCount()); added < most && furnace.addFuel(fuel); added++) {
            stack.consume(1, who);
            note(who, Kind.FUEL, id);
        }
        if (added > 0) sound(SoundEvents.WOOD_PLACE, 0.6F, 1.0F); else refuse(COALS);
        return added;
    }

    private int charge(ServerPlayer who, CrucibleFurnaceBlockEntity furnace, ItemStack stack, int wanted) {
        if (furnace.cracked()) {
            if (!stack.is(TRTRItems.CRUCIBLE.get())) {
                refuse(POT);
                return 0;
            }
            give(who, furnace.replaceCrucible());
            stack.consume(1, who);
            sound(SoundEvents.DECORATED_POT_PLACE, 0.8F, 1.0F);
            return 1;
        }
        if (!CrucibleFurnaceBlockEntity.chargeable(stack)) return 0;
        if (!furnace.lidOpen()) {
            refuse(LID);
            return 0;
        }
        // A handful of charcoal is measured out to what the ore still wants; the rest stays in the hand.
        int most = Math.min(stack.getCount(), stack.is(Items.CHARCOAL) ? Math.min(wanted, Math.max(1, reductant(furnace))) : wanted);
        String id = id(stack);
        int added = 0;
        for (; added < most; added++) {
            ItemStack piece = stack.copyWithCount(1);
            Watchers.charging(who, furnace, piece);
            if (!furnace.charge(piece)) break;
            stack.consume(1, who);
            if (TRTRItems.CastShape.ofTool(piece) != null && !who.hasInfiniteMaterials()) give(who, new ItemStack(Items.STICK));
            note(who, Kind.CHARGE, id);
        }
        if (added > 0) sound(SoundEvents.GRAVEL_PLACE, 0.6F, 1.1F); else refuse(POT);
        return added;
    }

    private void skim(ServerPlayer who, CrucibleFurnaceBlockEntity furnace, ItemStack shovel) {
        if (!furnace.lidOpen() || furnace.cracked()) {
            refuse(furnace.lidOpen() ? POT : LID);
            return;
        }
        ItemStack slag = furnace.skim();
        if (slag.isEmpty()) return;
        shovel.hurtAndBreak(1, who.serverLevel(), who, item -> sound(SoundEvents.ITEM_BREAK, 0.8F, 1.0F));
        give(who, slag);
        sound(SoundEvents.GRAVEL_BREAK, 0.7F, 0.8F);
        note(who, Kind.SKIM, "");
    }

    /** 拿着范点：放上或换下。空手点：有铸件就取，没有就浇；右键或 Shift 把空范收回来。 */
    private void die(ServerPlayer who, CrucibleFurnaceBlockEntity furnace, int index, ItemStack held, boolean second, boolean shift) {
        CastingDies.Die die = furnace.dies().get(index);
        if (!held.isEmpty()) {
            if (TRTRItems.CastShape.ofMold(held) == null) return;
            ItemStack before = furnace.dies().place(index, held);
            if (before == null) {
                refuse(DIE + index);
                return;
            }
            setCarried(before);
            furnace.setChanged();
            sound(SoundEvents.DECORATED_POT_PLACE, 0.6F, 1.2F);
        } else if (!die.casting().isEmpty()) {
            ItemStack casting = furnace.dies().takeCasting(index);
            if (casting.isEmpty()) {
                refuse(DIE + index);
                return;
            }
            give(who, casting);
            furnace.setChanged();
            sound(SoundEvents.DECORATED_POT_HIT, 0.6F, 1.2F);
        } else if (die.mold().isEmpty()) {
            return;
        } else if (second || shift) {
            ItemStack mold = furnace.dies().place(index, ItemStack.EMPTY);
            if (shift) give(who, mold); else setCarried(mold);
            furnace.setChanged();
        } else {
            pour(who, furnace, index, die.shape());
        }
    }

    private void pour(ServerPlayer who, CrucibleFurnaceBlockEntity furnace, int index, TRTRItems.CastShape shape) {
        if (!furnace.lidOpen()) {
            refuse(LID);
        } else if (furnace.cracked() || furnace.crucible().metal().isEmpty()) {
            refuse(POT);
        } else if (!furnace.crucible().molten(furnace.temperature())) {
            refuse(bellows() != null ? BELLOWS : COALS);
        } else if (!furnace.castInto(index, who.serverLevel(), who, () -> sound(SoundEvents.DECORATED_POT_SHATTER, 0.8F, 1.0F))) {
            refuse(POT, index);
        } else {
            sound(SoundEvents.BUCKET_EMPTY_LAVA, 0.7F, 1.2F);
            Protection.hotWork(who);
            note(who, Kind.CAST, shape.key());
        }
    }
}
