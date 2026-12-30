package com.trtr.dressing;

import java.util.ArrayList;
import java.util.List;
import com.trtr.TRTRComponents;
import com.trtr.TRTRItems;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.process.GrainSize;
import com.trtr.process.Roasting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * 焙烧垛（docs/019 焙烧）。规则在 process.Roasting：垛温 950 K，85% 烧透，粗粒 600 秒、越细越快，
 * 每 4 份矿要 1 份木柴引火，头顶要露天。烧的过程中 SO2 按秒匀着放出去（{@link Emissions}）。
 */
public class RoastHeapBlockEntity extends BlockEntity {
    public static final int FIREWOOD_CAPACITY = 8;

    private final List<ItemStack> ore = new ArrayList<>();
    private int firewood;
    private int secondsLeft;
    private int secondsTotal;
    private double sulfurDioxide;

    public RoastHeapBlockEntity(BlockPos pos, BlockState state) {
        super(DressingModule.ROAST_HEAP_ENTITY.get(), pos, state);
    }

    public static void serverTick(Level level, BlockPos pos, BlockState state, RoastHeapBlockEntity entity) {
        if (Math.floorMod(level.getGameTime() + pos.hashCode(), 20) == 0) {
            entity.stepSecond();
        }
    }

    /** 垛里能烧的东西：矿块和矿料。 */
    public static boolean roastable(ItemStack stack) {
        return (Grains.isChunk(stack) || Grains.isMaterial(stack)) && !Compositions.of(stack).isEmpty();
    }

    public boolean isLit() {
        return getBlockState().getValue(RoastHeapBlock.LIT);
    }

    public List<ItemStack> ore() {
        return ore;
    }

    public int oreCount() {
        return ore.stream().mapToInt(ItemStack::getCount).sum();
    }

    public int firewood() {
        return firewood;
    }

    public int secondsLeft() {
        return secondsLeft;
    }

    public boolean openToSky() {
        // 用高度图而不是天空光：光照是异步算的，高度图随方块变化立即更新。
        return level != null && level.getHeight(Heightmap.Types.MOTION_BLOCKING, worldPosition.getX(), worldPosition.getZ())
                <= worldPosition.getY() + 1;
    }

    /** 放一件矿。 */
    public boolean addOre(ItemStack stack) {
        if (isLit() || !roastable(stack) || oreCount() >= Roasting.HEAP_CAPACITY) return false;
        ItemStack one = stack.copyWithCount(1);
        for (ItemStack held : ore) {
            if (ItemStack.isSameItemSameComponents(held, one) && held.getCount() < held.getMaxStackSize()) {
                held.grow(1);
                setChanged();
                return true;
            }
        }
        ore.add(one);
        setChanged();
        return true;
    }

    public boolean addFirewood() {
        if (isLit() || firewood >= FIREWOOD_CAPACITY) return false;
        firewood++;
        setChanged();
        return true;
    }

    /** 点火。返回失败的原因（翻译键），成功返回 null。 */
    public String ignite() {
        if (isLit()) return "message.trtr.roast_heap_burning";
        if (ore.isEmpty()) return "message.trtr.roast_heap_empty";
        if (firewood < Roasting.heapFirewoodNeeded(oreCount())) return "message.trtr.roast_heap_needs_firewood";
        if (!openToSky()) return "message.trtr.roast_heap_needs_sky";
        GrainSize coarsest = GrainSize.FINE;
        sulfurDioxide = 0;
        for (ItemStack stack : ore) {
            GrainSize grain = Grains.isChunk(stack) ? GrainSize.COARSE : Grains.of(stack);
            if (coarsest.atOrFinerThan(grain)) coarsest = grain;
            sulfurDioxide += Roasting.heap(Compositions.of(stack)).sulfurDioxide() * stack.getCount();
        }
        secondsTotal = Roasting.heapSeconds(coarsest);
        secondsLeft = secondsTotal;
        firewood = 0;
        level.setBlock(worldPosition, getBlockState().setValue(RoastHeapBlock.LIT, true), 3);
        level.playSound(null, worldPosition, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.8F, 0.9F);
        setChanged();
        return null;
    }

    /** 一步 = 一秒。测试直接调用它。 */
    public void stepSecond() {
        if (level == null || level.isClientSide() || !isLit()) return;
        Emissions.release(level, worldPosition, TRTRSubstances.SULFUR_DIOXIDE.id(), sulfurDioxide / Math.max(1, secondsTotal));
        scorch();
        if (--secondsLeft > 0) {
            setChanged();
            return;
        }
        for (ItemStack stack : ore) {
            stack.set(TRTRComponents.COMPOSITION.get(), Composition.of(Roasting.heap(Compositions.of(stack)).solids()));
        }
        sulfurDioxide = 0;
        level.setBlock(worldPosition, getBlockState().setValue(RoastHeapBlock.LIT, false), 3);
        level.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.5F, 0.8F);
        setChanged();
    }

    /** 硫烟熏得到的半径；近处的土也熏酸了，草几乎长不回来。 */
    public static final int SCORCH_RADIUS = 6;
    private static final int BARREN_RADIUS = 3;
    /** 整垛放不出这么多 SO2 的（没有硫的矿）不伤地。 */
    private static final double SCORCH_MIN_MOL = 4;

    /**
     * 堆烧的垛方圆寸草不生（docs/019 焙烧）：每秒熏一格——花草庄稼枯死，树叶落尽，草皮成土，
     * 三格以内成砂土。烧完一垛大约整圈都熏过一遍。随污染的游戏规则开关。
     */
    private void scorch() {
        if (sulfurDioxide < SCORCH_MIN_MOL || !(level instanceof net.minecraft.server.level.ServerLevel server)
                || !com.trtr.environment.Pollution.enabled(level)) return;
        var random = level.getRandom();
        int dx = random.nextInt(2 * SCORCH_RADIUS + 1) - SCORCH_RADIUS;
        int dz = random.nextInt(2 * SCORCH_RADIUS + 1) - SCORCH_RADIUS;
        int distance = dx * dx + dz * dz;
        if (distance > SCORCH_RADIUS * SCORCH_RADIUS || !level.isLoaded(worldPosition.offset(dx, 0, dz))) return;
        BlockPos.MutableBlockPos cursor = worldPosition.offset(dx, SCORCH_RADIUS, dz).mutable();
        for (int step = 0; step <= SCORCH_RADIUS + 3; step++, cursor.move(0, -1, 0)) {
            BlockState state = level.getBlockState(cursor);
            if (state.isAir()) continue;
            if (state.is(net.minecraft.tags.BlockTags.LEAVES)) {
                server.destroyBlock(cursor, false);
                return;
            }
            if (state.getBlock() instanceof net.minecraft.world.level.block.BushBlock) {
                server.destroyBlock(cursor, false);
                continue;
            }
            if (state.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK) || state.is(net.minecraft.world.level.block.Blocks.PODZOL)
                    || state.is(net.minecraft.world.level.block.Blocks.DIRT)) {
                var bare = distance <= BARREN_RADIUS * BARREN_RADIUS ? net.minecraft.world.level.block.Blocks.COARSE_DIRT
                        : net.minecraft.world.level.block.Blocks.DIRT;
                if (!state.is(bare)) server.setBlockAndUpdate(cursor, bare.defaultBlockState());
            }
            return;
        }
    }

    public void use(Player player, ItemStack held) {
        if (held.is(TRTRItems.FIREWOOD.get())) {
            if (addFirewood()) held.shrink(1); else say(player, isLit() ? "message.trtr.roast_heap_burning" : "message.trtr.processor_full");
        } else if (RoastHeapBlock.isLighter(held)) {
            String problem = ignite();
            if (problem != null) say(player, problem);
        } else if (addOre(held)) {
            held.shrink(1);
        } else {
            say(player, isLit() ? "message.trtr.roast_heap_burning" : "message.trtr.processor_full");
        }
    }

    private static void say(Player player, String key) {
        player.displayClientMessage(Component.translatable(key), true);
    }

    /** 空手：烧着的时候看还要多久，否则把矿取走。 */
    public void takeOut(Player player) {
        if (isLit()) {
            player.displayClientMessage(Component.translatable("message.trtr.roast_heap_time", secondsLeft), true);
            return;
        }
        if (ore.isEmpty()) {
            player.displayClientMessage(Component.translatable("message.trtr.roast_heap_status", firewood), true);
            return;
        }
        ore.forEach(stack -> KnappingMenu.give(player, stack));
        ore.clear();
        setChanged();
    }

    public void dropContents() {
        if (level == null) return;
        for (ItemStack stack : ore) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), stack);
        }
        ore.clear();
        if (firewood > 0 && !isLit()) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(),
                    new ItemStack(TRTRItems.FIREWOOD.get(), firewood));
        }
        firewood = 0;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        for (ItemStack stack : ore) {
            if (!stack.isEmpty()) list.add(stack.save(registries));
        }
        tag.put("ore", list);
        tag.putInt("firewood", firewood);
        tag.putInt("seconds_left", secondsLeft);
        tag.putInt("seconds_total", secondsTotal);
        tag.putDouble("sulfur_dioxide", sulfurDioxide);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        ore.clear();
        ListTag list = tag.getList("ore", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            ItemStack stack = ItemStack.parseOptional(registries, list.getCompound(i));
            if (!stack.isEmpty()) ore.add(stack);
        }
        firewood = tag.getInt("firewood");
        secondsLeft = tag.getInt("seconds_left");
        secondsTotal = tag.getInt("seconds_total");
        sulfurDioxide = tag.getDouble("sulfur_dioxide");
    }
}
