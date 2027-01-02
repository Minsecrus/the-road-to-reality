package com.trtr.heat;

import com.trtr.TRTRItems;
import com.trtr.block.Looks;
import com.trtr.bronze.BronzeModule;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.MixtureNbt;
import com.trtr.crafting.KnappingMenu;
import com.trtr.process.CharcoalHeap;
import com.trtr.process.WoodDrying;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 固定砖炭窑（docs/055 第 47 条）：用砖砌成的可反复装卸炭窑，容 4 柴堆（16 份木柴或 4 根原木），
 * 可埋至多 4 只空陶罐接木焦油。沿用 {@link CharcoalHeap} 同一套闷烧化学：关紧砖门即六面封严（0 开口），
 * 省掉每次拆封土；门敞着烧照样漏气白烧炭。
 */
public class CharcoalKilnBlockEntity extends BlockEntity {
    public static final int WOOD_PER_BATCH = 4;
    public static final int MAX_BATCHES = 4;
    public static final int MAX_WOOD = WOOD_PER_BATCH * MAX_BATCHES;
    public static final int MAX_JARS = MAX_BATCHES;
    /** 砖门敞开时相当于漏进两个开口的风。 */
    public static final int OPEN_DOOR_FACES = 2;

    private int wood;
    private int greenWood;
    private double waterKg;
    private int jars;
    private Mixture heap = Mixture.empty(Heat.AMBIENT_K);
    private int steps;
    private boolean burning;
    private int charcoal;
    private int tar;
    private int returnedJars;

    public CharcoalKilnBlockEntity(BlockPos pos, BlockState state) {
        super(HeatModule.CHARCOAL_KILN_ENTITY.get(), pos, state);
    }

    public int wood() { return wood; }
    public int jars() { return jars; }
    public int steps() { return steps; }
    public boolean burning() { return burning; }
    public int charcoal() { return charcoal; }
    public int tar() { return tar; }
    public int returnedJars() { return returnedJars; }
    public boolean hasProduct() { return charcoal > 0 || tar > 0 || returnedJars > 0; }
    public boolean hasLoad() { return wood > 0 || hasProduct(); }

    /** 装入木柴、湿木柴、柴堆或原木；烧着或还有未取出的炭时不收。返回装入了几份木柴当量。 */
    public int loadWood(ItemStack stack, Player player) {
        if (burning || hasProduct() || stack.isEmpty()) return 0;
        int space = MAX_WOOD - wood;
        if (space <= 0) return 0;
        if (stack.is(TRTRItems.FIREWOOD.get())) {
            int add = Math.min(space, player.isShiftKeyDown() ? stack.getCount() : 1);
            wood += add;
            stack.consume(add, player);
            setChanged();
            return add;
        }
        if (stack.is(HeatModule.GREEN_FIREWOOD.get())) {
            int add = Math.min(space, player.isShiftKeyDown() ? stack.getCount() : 1);
            wood += add;
            greenWood += add;
            waterKg += add * WoodDrying.WATER_KG;
            stack.consume(add, player);
            setChanged();
            return add;
        }
        if (stack.is(TRTRItems.FIREWOOD_STACK.get()) && space >= WOOD_PER_BATCH) {
            wood += WOOD_PER_BATCH;
            stack.consume(1, player);
            setChanged();
            return WOOD_PER_BATCH;
        }
        if (stack.is(ItemTags.LOGS) && space >= WOOD_PER_BATCH) {
            wood += WOOD_PER_BATCH;
            greenWood += WOOD_PER_BATCH;
            waterKg += WOOD_PER_BATCH * WoodDrying.WATER_KG;
            stack.consume(1, player);
            setChanged();
            return WOOD_PER_BATCH;
        }
        return 0;
    }

    /** 放一只空陶罐接焦油。 */
    public boolean loadJar(ItemStack stack, Player player) {
        if (burning || hasProduct() || jars >= MAX_JARS) return false;
        if (!stack.is(BronzeModule.JAR.get()) || com.trtr.bronze.JarItem.water(stack) != 0
                || stack.has(com.trtr.fluid.FluidModule.FLUID.get())) {
            return false;
        }
        jars++;
        stack.consume(1, player);
        setChanged();
        return true;
    }

    /** 点火开烧：至少装够一份柴堆（4 份木柴）。 */
    public boolean ignite() {
        if (burning || hasProduct() || wood < WOOD_PER_BATCH) return false;
        double batches = wood / (double) WOOD_PER_BATCH;
        heap = Mixture.of(CharcoalHeap.HEAP_TEMPERATURE_K, TRTRSubstances.CELLULOSE, CharcoalHeap.CELLULOSE_MOL * batches);
        steps = 0;
        burning = true;
        if (level != null) {
            BlockState state = getBlockState().setValue(CharcoalKilnBlock.LIT, true).setValue(CharcoalKilnBlock.LOADED, true);
            level.setBlock(worldPosition, state, Block.UPDATE_ALL);
            level.scheduleTick(worldPosition, state.getBlock(), CharcoalHeap.STEP_TICKS);
            level.playSound(null, worldPosition, SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.8F, 0.9F);
        }
        setChanged();
        return true;
    }

    /** 走一步闷烧（15 秒），由方块计划刻或测试调用。返回是否烧完。 */
    public boolean burnStep(boolean doorOpen) {
        if (!burning) return true;
        double batches = Math.max(1.0, wood / (double) WOOD_PER_BATCH);
        if (waterKg > 1e-9) {
            double gone = Math.min(waterKg, batches * CharcoalHeap.DRIED_PER_STEP_KG);
            waterKg -= gone;
            heap = CharcoalHeap.driedOut(heap, gone);
            setChanged();
            return false;
        }
        heap = CharcoalHeap.burnBatch(heap, batches, doorOpen ? OPEN_DOOR_FACES : 0);
        steps++;
        if (steps < CharcoalHeap.STEPS) {
            setChanged();
            return false;
        }
        finish();
        return true;
    }

    private void finish() {
        int pieces = CharcoalHeap.charcoalPieces(CharcoalHeap.finish(heap));
        int filledTar = Math.min(jars, pieces / CharcoalHeap.TAR_MIN_PIECES);
        charcoal += pieces;
        tar += filledTar;
        returnedJars += jars - filledTar;
        wood = 0;
        greenWood = 0;
        waterKg = 0;
        jars = 0;
        steps = 0;
        burning = false;
        heap = Mixture.empty(Heat.AMBIENT_K);
        if (level != null) {
            BlockState state = getBlockState().setValue(CharcoalKilnBlock.LIT, false).setValue(CharcoalKilnBlock.LOADED, hasLoad());
            level.setBlock(worldPosition, state, Block.UPDATE_ALL);
            level.playSound(null, worldPosition, SoundEvents.FIRE_EXTINGUISH, SoundSource.BLOCKS, 0.6F, 0.8F);
            if (level instanceof ServerLevel server) {
                server.sendParticles(ParticleTypes.LARGE_SMOKE, worldPosition.getX() + 0.5, worldPosition.getY() + 1.05,
                        worldPosition.getZ() + 0.5, pieces > 0 ? 5 : 12, 0.25, 0.15, 0.25, 0.02);
            }
        }
        setChanged();
    }

    /** 取出全部成品（木炭、木焦油、多余空罐）；返回是否取出了东西。 */
    public boolean unloadProducts(Player player) {
        if (!hasProduct()) return false;
        if (charcoal > 0) {
            KnappingMenu.give(player, new ItemStack(Items.CHARCOAL, charcoal));
            charcoal = 0;
        }
        if (tar > 0) {
            KnappingMenu.give(player, new ItemStack(BronzeModule.WOOD_TAR.get(), tar));
            tar = 0;
        }
        if (returnedJars > 0) {
            KnappingMenu.give(player, new ItemStack(BronzeModule.JAR.get(), returnedJars));
            returnedJars = 0;
        }
        setChanged();
        return true;
    }

    /** 未点火时把装进去的生柴和空罐原样退出来。 */
    public boolean unloadRaw(Player player) {
        if (burning || (wood == 0 && jars == 0)) return false;
        int dry = Math.max(0, wood - greenWood);
        if (dry > 0) KnappingMenu.give(player, new ItemStack(TRTRItems.FIREWOOD.get(), dry));
        if (greenWood > 0) KnappingMenu.give(player, new ItemStack(HeatModule.GREEN_FIREWOOD.get(), greenWood));
        if (jars > 0) KnappingMenu.give(player, new ItemStack(BronzeModule.JAR.get(), jars));
        wood = greenWood = jars = 0;
        waterKg = 0;
        setChanged();
        return true;
    }

    public void dropContents() {
        if (level == null) return;
        double x = worldPosition.getX() + 0.5, y = worldPosition.getY() + 0.5, z = worldPosition.getZ() + 0.5;
        if (!burning && wood > 0) {
            int dry = Math.max(0, wood - greenWood);
            if (dry > 0) Containers.dropItemStack(level, x, y, z, new ItemStack(TRTRItems.FIREWOOD.get(), dry));
            if (greenWood > 0) Containers.dropItemStack(level, x, y, z, new ItemStack(HeatModule.GREEN_FIREWOOD.get(), greenWood));
        }
        if (charcoal > 0) Containers.dropItemStack(level, x, y, z, new ItemStack(Items.CHARCOAL, charcoal));
        if (tar > 0) Containers.dropItemStack(level, x, y, z, new ItemStack(BronzeModule.WOOD_TAR.get(), tar));
        int emptyJars = jars + returnedJars;
        if (emptyJars > 0) Containers.dropItemStack(level, x, y, z, new ItemStack(BronzeModule.JAR.get(), emptyJars));
    }

    public Component status() {
        if (burning) {
            boolean open = getBlockState().getValue(CharcoalKilnBlock.OPEN);
            return Component.translatable(open ? "message.trtr.charcoal_kiln.burning_open" : "message.trtr.charcoal_kiln.burning",
                    steps, CharcoalHeap.STEPS, wood);
        }
        if (hasProduct()) {
            return Component.translatable("message.trtr.charcoal_kiln.done", charcoal, tar);
        }
        return Component.translatable("message.trtr.charcoal_kiln.idle", wood, MAX_WOOD, jars, MAX_JARS);
    }

    @Override
    public void setChanged() {
        super.setChanged();
        Looks.refresh(this);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("wood", wood);
        tag.putInt("green_wood", greenWood);
        if (waterKg > 0) tag.putDouble("water", waterKg);
        tag.putInt("jars", jars);
        if (!heap.isEmpty()) tag.put("heap", MixtureNbt.write(heap));
        tag.putInt("steps", steps);
        tag.putBoolean("burning", burning);
        tag.putInt("charcoal", charcoal);
        tag.putInt("tar", tar);
        tag.putInt("returned_jars", returnedJars);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        wood = tag.getInt("wood");
        greenWood = tag.getInt("green_wood");
        waterKg = tag.getDouble("water");
        jars = tag.getInt("jars");
        heap = tag.contains("heap") ? MixtureNbt.read(tag.getCompound("heap")) : Mixture.empty(Heat.AMBIENT_K);
        steps = tag.getInt("steps");
        burning = tag.getBoolean("burning");
        charcoal = tag.getInt("charcoal");
        tar = tag.getInt("tar");
        returnedJars = tag.getInt("returned_jars");
    }
}
