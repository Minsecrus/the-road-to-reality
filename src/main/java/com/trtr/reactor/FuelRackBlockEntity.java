package com.trtr.reactor;

import com.trtr.block.Looks;
import com.trtr.crafting.KnappingMenu;
import com.trtr.ironworks.Device;
import com.trtr.process.PileRules;
import com.trtr.radiation.Contamination;
import com.trtr.radiation.RadiationField;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 装燃料的架子：水下的贮存架和干式贮存罐是同一个东西，差在要不要水、肯不肯收热的。
 * 架子泡在水里，三米水就挡住射线、带走热；晾在空气里，新出堆的棒会烧破自己的壳。
 * 罐是厚钢壁灌混凝土，只收凉透了的，装满以后埋进岩石里，不用再管。
 */
public class FuelRackBlockEntity extends BlockEntity implements Device {
    private final List<ItemStack> slugs = new ArrayList<>();

    public FuelRackBlockEntity(BlockPos pos, BlockState state) {
        super(ReactorModule.FUEL_RACK_ENTITY.get(), pos, state);
    }

    public boolean cask() {
        return getBlockState().is(ReactorModule.FUEL_CASK.get());
    }

    public int capacity() {
        return cask() ? ReactorModule.CASK_SLUGS : ReactorModule.RACK_SLUGS;
    }

    public List<ItemStack> slugs() {
        return slugs;
    }

    /** 收下一根。罐不收还热着的。 */
    public boolean add(ItemStack slug) {
        if (level == null || slugs.size() >= capacity() || !Fuel.isSlug(slug) || cask() && !cool(slug)) return false;
        slugs.add(slug.copyWithCount(1));
        if (cask() && Fuel.of(slug).burned() > 0) com.trtr.integration.ProgressLinks.near(level, worldPosition, "nuclear/storage");
        setChanged();
        return true;
    }

    private boolean cool(ItemStack slug) {
        return Fuel.of(slug).burned() <= 0 || Fuel.days(slug, level.getGameTime()) >= PileRules.POND_DAYS;
    }

    /** 泡在水里：自己这格有水，上面还有一格。 */
    public boolean submerged() {
        return getBlockState().getFluidState().is(FluidTags.WATER) && level.getFluidState(worldPosition.above()).is(FluidTags.WATER);
    }

    public double strength() {
        double total = 0;
        long now = level.getGameTime();
        for (ItemStack slug : slugs) total += Fuel.strength(slug, now);
        return cask() ? total * PileRules.CASK_LEAK : total;
    }

    @Override
    public void stepSecond() {
        if (!(level instanceof ServerLevel server) || slugs.isEmpty()) return;
        double strength = strength();
        if (server.getGameTime() % 40 < 20) RadiationField.report(server, worldPosition, strength, 60);
        Looks.show(this, FuelRackBlock.GLOW, !cask() && strength > 5);
        if (cask() || submerged()) return;
        for (int i = 0; i < slugs.size(); i++) {
            ItemStack slug = slugs.get(i);
            Fuel fuel = Fuel.of(slug);
            if (!fuel.burst() && !cool(slug) && server.random.nextInt(600) == 0) {
                slugs.set(i, new Fuel(fuel.inspected(), fuel.burned(), fuel.since(), true).on(slug.copy()));
                Contamination.scatter(server, worldPosition, 2 + 6 * fuel.burned() / PileRules.SLUG_LIFE, 3);
                setChanged();
            }
        }
    }

    /** 有凉透的，旁边也有罐收。 */
    public boolean canUnload() {
        if (cask() || slugs.stream().noneMatch(slug -> Fuel.of(slug).burned() > 0 && cool(slug))) return false;
        for (BlockPos near : BlockPos.betweenClosed(worldPosition.offset(-3, -1, -3), worldPosition.offset(3, 3, 3))) {
            if (level.isLoaded(near) && level.getBlockEntity(near) instanceof FuelRackBlockEntity other && other.cask() && other.slugs.size() < other.capacity()) return true;
        }
        return false;
    }

    /** 隔着水用长钩把凉透的棒一根根挪进旁边三格内的罐里。返回挪了几根。 */
    public int moveToCasks() {
        int moved = 0;
        for (BlockPos near : BlockPos.betweenClosed(worldPosition.offset(-3, -1, -3), worldPosition.offset(3, 3, 3))) {
            if (!level.isLoaded(near) || !(level.getBlockEntity(near) instanceof FuelRackBlockEntity other) || !other.cask()) continue;
            for (int i = slugs.size() - 1; i >= 0; i--) {
                if (other.add(slugs.get(i))) {
                    slugs.remove(i);
                    moved++;
                }
            }
        }
        if (moved > 0) setChanged();
        return moved;
    }

    @Override
    public boolean wants(ItemStack held) {
        return Fuel.isSlug(held);
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (add(held)) held.consume(1, player);
        else if (cask() && !cool(held)) {
            player.displayClientMessage(Component.translatable("message.trtr.fuel_cask.hot", (int) Math.ceil(PileRules.POND_DAYS - Fuel.days(held, level.getGameTime()))), true);
            return;
        }
        player.displayClientMessage(status(), true);
    }

    /** 空手：把凉透的挪进旁边的罐，再报数；潜行空手取出最早放进来的一根。 */
    @Override
    public void useEmpty(Player player) {
        if (player.isShiftKeyDown() && !slugs.isEmpty()) {
            KnappingMenu.give(player, slugs.removeFirst());
            setChanged();
            return;
        }
        int moved = cask() ? 0 : moveToCasks();
        player.displayClientMessage(moved > 0 ? Component.translatable("message.trtr.fuel_rack.moved", moved) : status(), true);
    }

    public Component status() {
        long now = level.getGameTime();
        double youngest = slugs.stream().filter(slug -> Fuel.of(slug).burned() > 0).mapToDouble(slug -> Fuel.days(slug, now)).min().orElse(-1);
        if (cask()) return Component.translatable("message.trtr.fuel_cask", slugs.size(), capacity(), com.trtr.radiation.RadiationModule.rate(strength()));
        if (youngest < 0) return Component.translatable("message.trtr.fuel_rack.empty", slugs.size(), capacity());
        return Component.translatable(submerged() ? youngest >= PileRules.POND_DAYS ? "message.trtr.fuel_rack.cool" : "message.trtr.fuel_rack" : "message.trtr.fuel_rack.dry",
                slugs.size(), capacity(), (int) Math.ceil(Math.max(0, PileRules.POND_DAYS - youngest)));
    }

    @Override
    public void dropContents() {
        if (level == null || cask()) return; // a cask is carried with its load: the loot table copies it
        for (ItemStack slug : slugs) Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), slug);
        slugs.clear();
    }

    @Override
    public void setChanged() {
        super.setChanged();
        Looks.refresh(this);
    }

    @Override
    protected void applyImplicitComponents(DataComponentInput input) {
        super.applyImplicitComponents(input);
        slugs.clear();
        input.getOrDefault(ReactorModule.LOAD.get(), ItemContainerContents.EMPTY).nonEmptyStream().forEach(slugs::add);
    }

    @Override
    protected void collectImplicitComponents(net.minecraft.core.component.DataComponentMap.Builder components) {
        super.collectImplicitComponents(components);
        if (cask() && !slugs.isEmpty()) components.set(ReactorModule.LOAD.get(), ItemContainerContents.fromItems(slugs));
    }

    @Override
    public void removeComponentsFromTag(CompoundTag tag) {
        tag.remove("slugs");
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        ListTag list = new ListTag();
        for (ItemStack slug : slugs) list.add(slug.save(registries));
        tag.put("slugs", list);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        slugs.clear();
        for (Tag each : tag.getList("slugs", Tag.TAG_COMPOUND)) ItemStack.parse(registries, each).ifPresent(slugs::add);
    }
}
