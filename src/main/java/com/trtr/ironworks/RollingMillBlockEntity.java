package com.trtr.ironworks;

import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.Workpieces;
import com.trtr.knowledge.Milestones;
import com.trtr.power.MechanicalBlockEntity;
import com.trtr.process.MechanicalPower;
import com.trtr.process.Rolling;
import com.trtr.process.Rolling.Product;
import com.trtr.rockbreak.RockBreakModule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 轧机（docs/014 轧制）：3 kW，3 秒 1 件。装两根铸铁轧辊，喂进烧热的钢条，轧成板、角钢、管、工字梁、钢轨。
 * 空手：有成品先取成品，再退坯料；都没有时换孔型。
 */
public class RollingMillBlockEntity extends MechanicalBlockEntity implements com.trtr.steel.HotStock {
    private ItemStack input = ItemStack.EMPTY;
    private ItemStack output = ItemStack.EMPTY;
    private Product product = Product.PLATE;
    private final java.util.List<ItemStack> rolls = new java.util.ArrayList<>();
    private double progress;

    public RollingMillBlockEntity(BlockPos pos, BlockState state) {
        super(IronworksModule.ROLLING_MILL_ENTITY.get(), pos, state);
    }

    /** 用这种坯料轧这样产品，得到哪件物品。大梁按材质分两种，其余只看孔型。 */
    public static Item itemOf(Product product, ItemStack bar) {
        return switch (product) {
            case PLATE -> ForgeModule.IRON_PLATE.get();
            case PIPE -> ForgeModule.IRON_PIPE.get();
            case ANGLE -> IronworksModule.ANGLE_IRON.get();
            case BEAM -> IronworksModule.I_BEAM.get();
            case RAIL -> IronworksModule.STEEL_RAIL.get();
            case GIRDER -> Rolling.steelGirder(Workpieces.carbon(bar).mean(), Workpieces.slag(bar))
                    ? RockBreakModule.STEEL_GIRDER_ITEM.get() : RockBreakModule.IRON_GIRDER_ITEM.get();
        };
    }

    public Product product() {
        return product;
    }

    public void setProduct(Product product) {
        this.product = product;
        progress = 0;
        setChanged();
    }

    public int rolls() {
        return rolls.size();
    }

    public ItemStack input() {
        return input;
    }

    public ItemStack output() {
        return output;
    }

    public Rolling.Refusal refusal() {
        if (input.isEmpty()) return Rolling.Refusal.TOO_FEW;
        return Rolling.check(product, input.getCount(), Workpieces.temperature(input, level.getGameTime()),
                Workpieces.slag(input), Castings.flaw(input).shrink() / 10.0, rolls());
    }

    private boolean canWork() {
        return level != null && refusal() == Rolling.Refusal.NONE && !blocked();
    }

    /** 出料口还占着：满了，或者是成分不同的另一批，混在一起就说不清了。 */
    private boolean blocked() {
        return !output.isEmpty() && (output.getCount() + product.count() > output.getMaxStackSize() || !sameMetal(output, rolled()));
    }

    /** 同一种东西、同一个成分，只是冷热不同。 */
    private static boolean sameMetal(ItemStack there, ItemStack made) {
        ItemStack warm = there.copy();
        ItemStack fresh = made.copy();
        warm.remove(com.trtr.forge.ForgeComponents.TEMPERATURE.get());
        fresh.remove(com.trtr.forge.ForgeComponents.TEMPERATURE.get());
        return ItemStack.isSameItemSameComponents(warm, fresh);
    }

    /** 眼下这几根坯料轧一道出什么，带着它们全部的金属。 */
    private ItemStack rolled() {
        ItemStack piece = input.copyWithCount(1);
        Workpieces.setComposition(piece, Compositions.of(input).scaled(product.bars()));
        Item made = itemOf(product, input);
        // 大梁是方块，只记成分：砌进去由区块记着，拆下来还是这根（component.LaidMaterials）
        return product == Product.GIRDER ? Compositions.with(made, Compositions.of(piece)).copyWithCount(product.count())
                : Workpieces.convert(piece, made, product.count());
    }

    /** 一道轧下去的金属越多越费劲：轧梁要轧板的两三倍。 */
    @Override
    public double demandWatts() {
        return canWork() ? Rolling.WATTS * product.bars() : 0;
    }

    @Override
    protected void work(double ratio) {
        if (ratio <= 0 || !canWork()) return;
        double[] step = MechanicalPower.advance(progress, ratio, Rolling.SECONDS);
        progress = step[0];
        for (int i = 0; i < (int) step[1] && canWork(); i++) {
            ItemStack rolled = rolled();
            input.shrink(product.bars());
            if (output.isEmpty()) output = rolled; else output.grow(rolled.getCount());
            breakRolls();
            if (level instanceof ServerLevel server) {
                Milestones.awardNear(server, worldPosition, 16, "steam/rolling");
                if (product == Product.RAIL) Milestones.awardNear(server, worldPosition, 16, "steam/railway");
            }
        }
        if (!canWork()) progress = 0;
        level.playSound(null, worldPosition, SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS, 0.2F, 0.6F + (float) ratio * 0.3F);
        setChanged();
    }

    /** 每轧一道，里头有空洞的轧辊可能就断在这一下：断成两截碎铁，掉在地上。 */
    private void breakRolls() {
        for (var each = rolls.iterator(); each.hasNext(); ) {
            ItemStack roll = each.next();
            if (level.getRandom().nextDouble() >= com.trtr.process.Soundness.rollBreaks(Castings.flaw(roll).voids())) continue;
            each.remove();
            drop(IronworksModule.chips(Compositions.of(roll)));
            level.playSound(null, worldPosition, SoundEvents.ANVIL_DESTROY, SoundSource.BLOCKS, 1, 0.5F);
        }
    }

    /** 喂料；返回收下的根数。 */
    @Override
    public int insert(ItemStack stack) {
        if (!Workpieces.isBar(stack) || !output.isEmpty() && !output.is(itemOf(product, stack))) return 0;
        if (!input.isEmpty() && !sameMetal(input, stack)) return 0;
        int moved = Math.min(stack.getCount(), 64 - input.getCount());
        if (moved <= 0) return 0;
        if (input.isEmpty()) {
            input = stack.copyWithCount(moved);
        } else { // laid in one pile they come to one heat
            if (level != null && !ItemStack.isSameItemSameComponents(input, stack)) {
                double mean = (input.getCount() * Workpieces.temperature(input, level.getGameTime()) + moved * Workpieces.temperature(stack, level.getGameTime())) / (input.getCount() + moved);
                Workpieces.setTemperature(input, mean, level.getGameTime(), com.trtr.fluid.Atmosphere.ambientK(level, worldPosition));
            }
            input.grow(moved);
        }
        stack.shrink(moved);
        setChanged();
        return moved;
    }

    public boolean addRoll(ItemStack roll) {
        if (rolls() >= Rolling.ROLLS) return false;
        rolls.add(roll.copyWithCount(1));
        setChanged();
        return true;
    }

    public ItemStack takeOutput() {
        ItemStack taken = output;
        output = ItemStack.EMPTY;
        setChanged();
        return taken;
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(IronworksModule.MILL_ROLL.get()) || Workpieces.isBar(held);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (held.is(IronworksModule.MILL_ROLL.get())) {
            if (addRoll(held)) held.consume(1, player);
        } else {
            insert(held);
        }
        player.displayClientMessage(millStatus(), true);
    }

    @Override
    public void useEmpty(Player player) {
        if (!output.isEmpty()) {
            KnappingMenu.give(player, takeOutput());
        } else if (!input.isEmpty()) {
            KnappingMenu.give(player, input);
            input = ItemStack.EMPTY;
            setChanged();
        } else {
            setProduct(product.next());
        }
        player.displayClientMessage(millStatus(), true);
    }

    public Component millStatus() {
        Rolling.Refusal refusal = input.isEmpty() ? Rolling.Refusal.NONE : refusal();
        return Component.translatable("message.trtr.rolling_mill.status",
                Component.translatable("rolling.trtr." + product.key()), rolls(), input.getCount(), output.getCount(),
                Component.translatable("message.trtr.rolling_mill." + (refusal == Rolling.Refusal.NONE && !input.isEmpty() && blocked() ? "blocked"
                        : refusal.name().toLowerCase(java.util.Locale.ROOT))));
    }

    @Override
    public void dropContents() {
        drop(input);
        drop(output);
        rolls.forEach(this::drop);
        input = ItemStack.EMPTY;
        output = ItemStack.EMPTY;
        rolls.clear();
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!input.isEmpty()) tag.put("input", input.save(registries));
        if (!output.isEmpty()) tag.put("output", output.save(registries));
        tag.putString("product", product.key());
        net.minecraft.nbt.ListTag fitted = new net.minecraft.nbt.ListTag();
        rolls.forEach(roll -> fitted.add(roll.save(registries)));
        tag.put("roll_items", fitted);
        tag.putDouble("progress", progress);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        input = tag.contains("input") ? ItemStack.parseOptional(registries, tag.getCompound("input")) : ItemStack.EMPTY;
        output = tag.contains("output") ? ItemStack.parseOptional(registries, tag.getCompound("output")) : ItemStack.EMPTY;
        product = Product.PLATE;
        for (Product candidate : Product.values()) {
            if (candidate.key().equals(tag.getString("product"))) product = candidate;
        }
        rolls.clear();
        for (net.minecraft.nbt.Tag roll : tag.getList("roll_items", net.minecraft.nbt.Tag.TAG_COMPOUND)) ItemStack.parse(registries, roll).ifPresent(rolls::add);
        for (int old = tag.getInt("rolls"); old > 0; old--) rolls.add(new ItemStack(IronworksModule.MILL_ROLL.get())); // saved when they were only counted
        progress = tag.getDouble("progress");
    }
}
