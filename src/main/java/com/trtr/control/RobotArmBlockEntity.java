package com.trtr.control;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.block.Served;
import com.trtr.component.Compositions;
import com.trtr.component.Weights;
import com.trtr.crafting.KnappingMenu;
import com.trtr.electric.ElectricBlockEntity;
import com.trtr.electric.Insulated;
import com.trtr.forge.Workpieces;
import com.trtr.integration.MachineHazards;
import com.trtr.network.ElectricSettlement;
import com.trtr.process.Manipulator;
import com.trtr.process.Manipulator.Grip;
import com.trtr.process.Manipulator.Pose;
import com.trtr.scene.SceneMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

/**
 * 机械手（docs/052）：拿示教盒一处一处点过去，它就照着一遍一遍做。取、放、按，走的都是玩家右键那一段代码；
 * 箱子、漏斗这些打开是界面的，走漏斗用的那个口子。取不到就等，放不下也等，所以和机床自己合得上拍。
 *
 * <p>它看不见。转身那一圈、伸出去那条线上多了一堵墙，就撞上去，夹具歪了，要人拿示教盒重新找正；多了一个人，就打在人身上。
 * 接到红石信号就停在原处：围栏的门、踏板接到这里。有多快、提得动多重见 {@link Manipulator}。
 */
public class RobotArmBlockEntity extends ElectricBlockEntity implements Insulated {
    public enum Kind { ROBOT_ARM }

    /** 到了那里做什么。 */
    public enum Act {
        GRAB, PUT, PRESS;

        static final Codec<Act> CODEC = Codec.STRING.xmap(name -> valueOf(name.toUpperCase(java.util.Locale.ROOT)), Act::key);

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /** 教过的一处：相对底座的位置、对着哪一面、做什么。 */
    public record Move(BlockPos offset, Direction face, Act act) {
        static final Codec<Move> CODEC = RecordCodecBuilder.create(instance -> instance.group(BlockPos.CODEC.fieldOf("at").forGetter(Move::offset),
                Direction.CODEC.fieldOf("face").forGetter(Move::face), Act.CODEC.fieldOf("act").forGetter(Move::act)).apply(instance, Move::new));

        /** 夹具要到的那一点，从肩膀算。 */
        Vec3 contact() {
            return Vec3.atLowerCornerOf(offset).add(0, 0.5 - Manipulator.PIVOT, 0).add(Vec3.atLowerCornerOf(face.getNormal()).scale(0.5));
        }

        Pose pose() {
            Vec3 at = contact();
            return Manipulator.to(at.x, at.y, at.z);
        }

        /** 伸得到，那一面也朝着它。 */
        boolean within() {
            return Manipulator.reaches(pose()) && contact().dot(Vec3.atLowerCornerOf(face.getNormal())) < -1e-3;
        }
    }

    public enum Fault {
        NONE, BLOCKED, STRUCK;

        String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    private static final GameProfile PROFILE = new GameProfile(UUID.fromString("5e771e12-7a1d-4c0f-9d3b-0a5e771e1201"), "[trtr-arm]");
    /** 一条两百公斤的臂以一米多每秒扫过来，为玩取：三颗心。 */
    private static final float BLOW = 6;

    private List<Move> moves = List.of();
    /** 正在教的；不在教是 null。 */
    @Nullable
    private List<Move> lesson;
    private int at;
    private Pose from = Pose.REST, to = Pose.REST;
    private double gone, needs;
    private boolean moving;
    /** 客户端：从哪一刻起走这一趟。 */
    private long started;
    private boolean paused = true;
    private ItemStack gripper = ItemStack.EMPTY;
    private final List<ItemStack> held = new ArrayList<>();
    private Fault fault = Fault.NONE;
    /** 此刻在等什么，是语言键的后缀。 */
    private String waits = "";

    public RobotArmBlockEntity(BlockPos pos, BlockState state) {
        super(ControlModule.ROBOT_ARM_ENTITY.get(), pos, state);
    }

    // ---- 客户端也看的

    public ItemStack inHand() {
        return held.isEmpty() ? ItemStack.EMPTY : held.getFirst();
    }

    @Nullable
    public Grip grip() {
        return GripperItem.of(gripper);
    }

    /** 此刻的姿态；partial 是这一刻走了几成。 */
    public Pose pose(float partial) {
        if (!moving || level == null) return moving ? from : to;
        double share = paused ? gone / needs : (gone + (level.getGameTime() - started + partial) / 20.0) / needs;
        return Manipulator.along(from, to, Math.min(share, (gone + 1.2) / needs));
    }

    public List<Move> moves() {
        return moves;
    }

    public Fault fault() {
        return fault;
    }

    public int at() {
        return at;
    }

    // ---- 教

    public boolean teaching() {
        return lesson != null;
    }

    /** 示教盒点在机械手身上：歪了的先找正；没在教就开始教；正在教就教完了。返回说给他听的话。 */
    public Component pendant() {
        if (fault != Fault.NONE) {
            fault = Fault.NONE;
            waits = "";
            home();
            return Component.translatable("message.trtr.robot_arm.trued");
        }
        if (lesson == null) {
            lesson = new ArrayList<>();
            sync();
            return Component.translatable("message.trtr.robot_arm.teaching");
        }
        List<Move> taught = lesson;
        lesson = null;
        if (!taught.isEmpty()) {
            moves = List.copyOf(taught);
            at = 0;
            depart();
        }
        sync();
        return Component.translatable(taught.isEmpty() ? "message.trtr.robot_arm.kept" : "message.trtr.robot_arm.taught", moves.size());
    }

    /** 示教盒点在一处：头一处是取，下一处是放，轮着来；press 是空手按一下。 */
    public Component teach(BlockPos target, Direction face, boolean press) {
        if (lesson == null) return Component.translatable("message.trtr.robot_arm.not_teaching");
        Act last = null;
        for (Move move : lesson) if (move.act() != Act.PRESS) last = move.act();
        Move move = new Move(target.subtract(worldPosition), face, press ? Act.PRESS : last == Act.GRAB ? Act.PUT : Act.GRAB);
        if (!move.within()) return Component.translatable("message.trtr.robot_arm.out_of_reach");
        lesson.add(move);
        setChanged();
        return Component.translatable("message.trtr.robot_arm.step." + move.act().key(), lesson.size(), level.getBlockState(target).getBlock().getName());
    }

    /** 摆展架和游戏测试用。 */
    public void teach(List<Move> moves) {
        this.moves = List.copyOf(moves);
        at = 0;
        depart();
    }

    public void fit(ItemStack gripper) {
        this.gripper = gripper;
        sync();
    }

    // ---- 走

    /** 动身去第 at 处。 */
    private void depart() {
        if (moves.isEmpty()) return;
        from = pose(0);
        to = moves.get(at).pose();
        gone = 0;
        needs = Manipulator.seconds(from, to, held.stream().mapToDouble(Weights::kg).sum());
        moving = true;
        sync();
    }

    /** 收臂，回到原处。 */
    private void home() {
        from = to = new Pose(to.yaw(), 0, Manipulator.RETRACTED);
        moving = false;
        at = 0;
        depart();
    }

    private boolean idle() {
        return moves.isEmpty() || lesson != null || fault != Fault.NONE || gripper.isEmpty();
    }

    @Override
    public double demandWatts() {
        return idle() || !working() ? 0 : Manipulator.PUMP_WATTS + (moving ? Manipulator.MOVING_WATTS : 0);
    }

    @Override
    protected double strain(double ratio, double amperes) {
        return demandWatts() * ratio / (Manipulator.PUMP_WATTS + Manipulator.MOVING_WATTS);
    }

    @Override
    protected void work(ElectricSettlement.Result result, double ratio, double amperes) {
        if (!(level instanceof ServerLevel server)) return;
        boolean powered = energised() && accepts(result.supply()) && ratio > 0.5 && working();
        if (!powered && !held.isEmpty() && grip() != null && !grip().holdsWithoutPower()) spill(server, "let_go");
        boolean stands = idle() || !powered || server.hasNeighborSignal(worldPosition);
        if (stands != paused) {
            paused = stands;
            sync();
        }
        com.trtr.block.RunningState.show(this, !stands);
        if (idle()) return;
        if (stands) {
            waits = powered ? "signal" : "no_power";
            return;
        }
        if (moving) {
            double before = gone / needs;
            gone += ratio;
            if (!sweep(server, before, Math.min(1, gone / needs))) return;
            if (gone < needs) {
                sync();
                return;
            }
            moving = false;
            level.playSound(null, worldPosition, SoundEvents.PISTON_CONTRACT, SoundSource.BLOCKS, 0.25F, 1.5F);
        }
        act(server);
        setChanged();
    }

    /** 从几成扫到几成，路上有没有东西。撞上了返回 false。 */
    private boolean sweep(ServerLevel server, double before, double after) {
        Vec3 shoulder = Vec3.atBottomCenterOf(worldPosition).add(0, Manipulator.PIVOT, 0);
        BlockPos leaving = worldPosition.offset(moves.get(Math.floorMod(at - 1, moves.size())).offset()), going = worldPosition.offset(moves.get(at).offset());
        int steps = (int) Math.ceil((after - before) * needs * 12) + 1;
        AABB swept = null;
        for (int k = 1; k <= steps; k++) {
            double share = before + (after - before) * k / steps;
            Pose pose = Manipulator.along(from, to, share);
            int leg = Manipulator.leg(from, to, share);
            for (double along : new double[] {0.7, 1}) {
                double[] tip = pose.tip(along);
                Vec3 there = shoulder.add(tip[0], tip[1], tip[2]);
                BlockPos cell = BlockPos.containing(there);
                swept = swept == null ? AABB.ofSize(there, 0.5, 0.5, 0.5) : swept.minmax(AABB.ofSize(there, 0.5, 0.5, 0.5));
                if (cell.equals(worldPosition) || leg == 0 && cell.equals(leaving) || leg == 2 && cell.equals(going)) continue;
                BlockState state = server.getBlockState(cell);
                if (!server.isLoaded(cell) || state.getCollisionShape(server, cell).isEmpty()) continue;
                gone = share * needs;
                stop(Fault.BLOCKED);
                server.playSound(null, cell, SoundEvents.ANVIL_LAND, SoundSource.BLOCKS, 0.6F, 0.8F);
                spill(server, "");
                return false;
            }
        }
        if (swept == null || !MachineHazards.enabled(server)) return true;
        // The box round an arc takes in more than the arm does: only those the tip itself comes near are struck.
        for (LivingEntity body : server.getEntitiesOfClass(LivingEntity.class, swept, LivingEntity::isAlive)) {
            for (int k = 0; k <= steps; k++) {
                Pose pose = Manipulator.along(from, to, before + (after - before) * k / steps);
                double[] tip = pose.tip(1);
                if (!body.getBoundingBox().intersects(AABB.ofSize(shoulder.add(tip[0], tip[1], tip[2]), 0.5, 0.5, 0.5))) continue;
                body.hurt(server.damageSources().generic(), BLOW);
                body.push(Math.cos(pose.yaw()) * 0.6, 0.2, -Math.sin(pose.yaw()) * 0.6);
                if (body instanceof Player player) player.displayClientMessage(Component.translatable("message.trtr.robot_arm.struck_you"), true);
                stop(Fault.STRUCK);
                return false;
            }
        }
        return true;
    }

    private void stop(Fault why) {
        fault = why;
        sync();
    }

    /** 手里的全掉在地上。 */
    private void spill(ServerLevel server, String why) {
        double[] tip = pose(0).tip(1);
        Vec3 there = Vec3.atBottomCenterOf(worldPosition).add(tip[0], tip[1] + Manipulator.PIVOT, tip[2]);
        for (ItemStack stack : held) server.addFreshEntity(new ItemEntity(server, there.x, there.y, there.z, stack, 0, 0, 0));
        held.clear();
        if (!why.isEmpty()) waits = why;
        sync();
    }

    // ---- 做

    private void act(ServerLevel server) {
        Move move = moves.get(at);
        BlockPos pos = worldPosition.offset(move.offset());
        if (!server.isLoaded(pos)) return;
        boolean done = switch (move.act()) {
            case GRAB -> !held.isEmpty() || grab(server, pos, move.face());
            case PUT -> put(server, pos, move.face());
            case PRESS -> {
                FakePlayer hand = hand(server);
                SceneMenu.useInWorld(hand, ItemStack.EMPTY, pos, move.face());
                collect(hand);
                yield true;
            }
        };
        if (!done) return;
        waits = "";
        at = (at + 1) % moves.size();
        depart();
    }

    /** 打开是界面的，它不会点格子：走漏斗那个口子。 */
    private static boolean opens(ServerLevel server, BlockPos pos) {
        return server.getBlockEntity(pos) instanceof Container || server.getBlockState(pos).getMenuProvider(server, pos) != null;
    }

    private boolean grab(ServerLevel server, BlockPos pos, Direction face) {
        IItemHandler port = server.getCapability(Capabilities.ItemHandler.BLOCK, pos, face);
        if (!opens(server, pos)) {
            if (server.getBlockEntity(pos) instanceof Served device && !device.ready()) return waits("nothing_there");
            FakePlayer hand = hand(server);
            SceneMenu.useInWorld(hand, ItemStack.EMPTY, pos, face);
            collect(hand);
            if (!held.isEmpty()) {
                drops(server);
                return !held.isEmpty();
            }
        }
        if (port == null) return waits("nothing_there");
        String refused = "nothing_there";
        for (int slot = 0; slot < port.getSlots(); slot++) {
            ItemStack one = port.extractItem(slot, 1, true);
            if (one.isEmpty()) continue;
            refused = refuses(one);
            if (refused != null) continue;
            held.add(port.extractItem(slot, 1, false));
            return true;
        }
        return waits(refused);
    }

    private boolean waits(String why) {
        waits = why;
        return false;
    }

    /** 这件东西这种夹具抓不抓得住；抓得住返回 null。 */
    @Nullable
    private String refuses(ItemStack stack) {
        Grip grip = grip();
        double kelvin = Workpieces.temperature(stack, level.getGameTime());
        if (kelvin > grip.hottest) return grip == Grip.SUCTION ? "too_hot" : "no_grip";
        if (grip == Grip.SUCTION && !stack.is(ControlModule.FLAT)) return "no_grip";
        if (grip == Grip.MAGNET && Compositions.of(stack).weightPercent(com.trtr.chem.Element.FE) < 50) return "no_grip";
        return Weights.kg(stack) > grip.kg ? "too_heavy" : null;
    }

    /** 已经到了手里才发现抓不住的，掉在当地：抓不住的种类，和加起来超过力气的那些。 */
    private void drops(ServerLevel server) {
        List<ItemStack> lost = new ArrayList<>();
        double kg = 0;
        for (ItemStack stack : List.copyOf(held)) {
            String why = refuses(stack);
            if (why == null && kg + Weights.kg(stack) <= grip().kg) {
                kg += Weights.kg(stack);
                continue;
            }
            waits = why == null ? "too_heavy" : why;
            held.remove(stack);
            lost.add(stack);
        }
        double[] tip = to.tip(1);
        Vec3 there = Vec3.atBottomCenterOf(worldPosition).add(tip[0], tip[1] + Manipulator.PIVOT, tip[2]);
        for (ItemStack stack : lost) server.addFreshEntity(new ItemEntity(server, there.x, there.y + 0.2, there.z, stack, 0, 0, 0));
    }

    private boolean put(ServerLevel server, BlockPos pos, Direction face) {
        if (held.isEmpty()) return true;
        List<ItemStack> carried = List.copyOf(held);
        held.clear();
        boolean taken = false;
        for (ItemStack stack : carried) {
            int before = stack.getCount();
            if (!opens(server, pos)) {
                FakePlayer hand = hand(server);
                SceneMenu.useInWorld(hand, stack, pos, face);
                collect(hand); // what came out in exchange stays in the gripper
            }
            IItemHandler port = stack.isEmpty() || stack.getCount() < before ? null : server.getCapability(Capabilities.ItemHandler.BLOCK, pos, face);
            for (int slot = 0; port != null && slot < port.getSlots() && !stack.isEmpty(); slot++) {
                ItemStack left = port.insertItem(slot, stack.copy(), false);
                stack.setCount(left.getCount());
            }
            taken |= stack.getCount() < before;
            if (!stack.isEmpty()) held.add(stack);
        }
        return taken && held.stream().noneMatch(carried::contains) || waits("not_taken");
    }

    private FakePlayer hand(ServerLevel server) {
        FakePlayer hand = FakePlayerFactory.get(server, PROFILE);
        hand.setGameMode(GameType.SURVIVAL);
        hand.setPos(worldPosition.getX() + 0.5, worldPosition.getY(), worldPosition.getZ() + 0.5);
        hand.setShiftKeyDown(false);
        hand.getInventory().clearContent();
        hand.getInventory().selected = 0;
        return hand;
    }

    private void collect(FakePlayer hand) {
        for (int slot = 0; slot < hand.getInventory().getContainerSize(); slot++) {
            ItemStack stack = hand.getInventory().removeItemNoUpdate(slot);
            if (!stack.isEmpty()) held.add(stack);
        }
    }

    // ---- 手

    /** 换夹具。 */
    @Override
    public boolean wants(ItemStack held) {
        return held.getItem() instanceof GripperItem;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack stack) {
        if (level instanceof ServerLevel server && !held.isEmpty()) spill(server, "");
        ItemStack old = gripper;
        fit(stack.copyWithCount(1));
        stack.consume(1, player);
        if (!old.isEmpty()) KnappingMenu.give(player, old);
        level.playSound(null, worldPosition, SoundEvents.CHAIN_PLACE, SoundSource.BLOCKS, 0.7F, 0.8F);
        player.displayClientMessage(status(), true);
    }

    @Override
    public Component status() {
        if (fault != Fault.NONE) return Component.translatable("message.trtr.robot_arm.fault." + fault.key());
        if (lesson != null) return Component.translatable("message.trtr.robot_arm.teaching");
        if (gripper.isEmpty()) return Component.translatable("message.trtr.robot_arm.no_gripper");
        if (moves.isEmpty()) return Component.translatable("message.trtr.robot_arm.untaught");
        Component step = Component.translatable("message.trtr.robot_arm.at", at + 1, moves.size(), Component.translatable("message.trtr.robot_arm.act." + moves.get(at).act().key()),
                level.getBlockState(worldPosition.offset(moves.get(at).offset())).getBlock().getName());
        return waits.isEmpty() ? step : Component.empty().append(step).append(Component.translatable("message.trtr.robot_arm.waits." + waits));
    }

    /** 比较器：出了毛病是 15，平时是走到第几处。 */
    @Override
    public int analogSignal() {
        return fault != Fault.NONE ? 15 : Math.min(14, moves.isEmpty() ? 0 : at + 1);
    }

    @Override
    public void dropContents() {
        if (!(level instanceof ServerLevel server)) return;
        if (!gripper.isEmpty()) Block.popResource(server, worldPosition, gripper);
        held.forEach(stack -> Block.popResource(server, worldPosition, stack));
        gripper = ItemStack.EMPTY;
        held.clear();
    }

    // ---- 存档和同步

    private void sync() {
        started = level == null ? 0 : level.getGameTime();
        setChanged();
        if (level != null && !level.isClientSide()) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
    }

    private static void write(CompoundTag tag, String key, Pose pose) {
        tag.putDouble(key + "_yaw", pose.yaw());
        tag.putDouble(key + "_pitch", pose.pitch());
        tag.putDouble(key + "_length", pose.length());
    }

    private static Pose read(CompoundTag tag, String key) {
        return tag.contains(key + "_length") ? new Pose(tag.getDouble(key + "_yaw"), tag.getDouble(key + "_pitch"), tag.getDouble(key + "_length")) : Pose.REST;
    }

    private void shown(CompoundTag tag, HolderLookup.Provider registries) {
        write(tag, "from", from);
        write(tag, "to", to);
        tag.putDouble("gone", gone);
        tag.putDouble("needs", needs);
        tag.putBoolean("moving", moving);
        tag.putBoolean("paused", paused);
        tag.putLong("started", started);
        tag.put("gripper", gripper.saveOptional(registries));
        ListTag carried = new ListTag();
        held.forEach(stack -> carried.add(stack.save(registries)));
        tag.put("held", carried);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        shown(tag, registries);
        Move.CODEC.listOf().encodeStart(NbtOps.INSTANCE, moves).result().ifPresent(saved -> tag.put("moves", saved));
        tag.putInt("at", at);
        tag.putString("fault", fault.name());
        tag.putString("waits", waits);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        from = read(tag, "from");
        to = read(tag, "to");
        gone = tag.getDouble("gone");
        needs = Math.max(0.05, tag.getDouble("needs"));
        moving = tag.getBoolean("moving");
        paused = tag.getBoolean("paused");
        started = tag.getLong("started");
        gripper = ItemStack.parseOptional(registries, tag.getCompound("gripper"));
        held.clear();
        for (Tag stack : tag.getList("held", Tag.TAG_COMPOUND)) ItemStack.parse(registries, stack).ifPresent(held::add);
        if (!tag.contains("moves")) return; // what the client is told is only what it has to draw
        moves = Move.CODEC.listOf().parse(NbtOps.INSTANCE, tag.get("moves")).result().orElse(List.of());
        at = moves.isEmpty() ? 0 : Math.floorMod(tag.getInt("at"), moves.size());
        for (Fault option : Fault.values()) if (option.name().equals(tag.getString("fault"))) fault = option;
        waits = tag.getString("waits");
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        CompoundTag tag = super.getUpdateTag(registries);
        shown(tag, registries);
        return tag;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }
}
