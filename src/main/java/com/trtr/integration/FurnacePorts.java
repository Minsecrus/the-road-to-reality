package com.trtr.integration;

import com.trtr.block.entity.SmallFurnaceBlockEntity;
import com.trtr.bloomery.BloomeryModule;
import com.trtr.crafting.KilnRecipes;
import com.trtr.fluid.ItemPort;
import com.trtr.ironworks.BlastFurnaceBlockEntity;
import com.trtr.ironworks.IronworksModule;
import com.trtr.leadsilver.CupellationHearthBlockEntity;
import com.trtr.leadsilver.LeadSilverModule;
import com.trtr.module.Module;
import com.trtr.multiblock.FurnaceBlockEntity;
import com.trtr.process.Cupellation;
import com.trtr.process.FurnaceFuel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.capabilities.RegisterCapabilitiesEvent;

/**
 * 炉窑一族的漏斗口（docs/035 第 4 节第 3 条：这一族原来只认玩家右键）。
 * 进料走玩家右键同一段装料规则（charge / insert / addFuel），燃料按各炉自己认的燃料表；
 * 出料只给设计上"拿出来不需要手艺"的成品：陶窑的烧成品、焦炉的焦炭、灰吹炉吹完的银扣。
 *
 * <p>simulate 的约定：必须回答"此刻装不装得下"。漏斗（NeoForge 的 VanillaInventoryCodeHooks.insertStack）先 simulate，
 * 答应了就把那一件交出去，不看真正 insert 的返回值——答应了又装不下，那一件就没了。取料同理：漏斗一次只记一件，
 * 多给的也没了，所以 extractItem 不能超过 max。
 *
 * <p>留给手的步骤（设计使然）：高炉出铁出渣（按时捅开出铁口是玩法，docs/014"不按时出铁烧坏风口"）；
 * 块炼炉掏铁坯（开炉门夹海绵铁是手艺）；坩埚炉浇铸（选范是玩家的决定）；搅炼炉的搅拌与出团（搅棒是手艺）；
 * 平炉取样与出钢（看成分是手艺）；锻炉放取工件（位置与火候是锻造玩法）。点火也留给手：
 * 无人值守点火烧坏高炉风口是设计里的事故；点着的炉子由漏斗续燃料就不熄。
 */
@Module
public final class FurnacePorts {
    public static void init(IEventBus modBus) {
        modBus.addListener(RegisterCapabilitiesEvent.class, FurnacePorts::register);
    }

    private static void register(RegisterCapabilitiesEvent event) {
        // 陶窑：坯体、焙烧料和燃料进；烧成的（KilnRecipes.finished）从下面接走。
        port(event, com.trtr.TRTRBlockEntities.KILN.get(), kiln -> new ItemPort.Device() {
            @Override
            public boolean insertItem(ItemStack one, boolean simulate) {
                var fuel = SmallFurnaceBlockEntity.smallFuelOf(one);
                if (fuel != null) {
                    if (kiln.fuelCount() >= SmallFurnaceBlockEntity.FUEL_CAPACITY) return false;
                    if (!simulate) kiln.addFuel(fuel);
                    return true;
                }
                if (!KilnRecipes.accepts(one)) return false;
                return simulate ? kiln.hasRoomFor(one) : kiln.insert(one) > 0;
            }

            @Override
            public ItemStack extractItem(int max, boolean simulate) {
                for (int slot = 0; slot < com.trtr.block.entity.KilnBlockEntity.SLOTS; slot++) {
                    ItemStack present = kiln.getItem(slot);
                    // Glowing bricks would crack for a hopper as they do in the hand: it waits for the kiln to cool.
                    if (!present.isEmpty() && kiln.finished(present) && !kiln.cracksIfTaken(slot)) {
                        return simulate ? present.copyWithCount(Math.min(max, present.getCount())) : kiln.takeOut(slot, max);
                    }
                }
                return ItemStack.EMPTY;
            }
        });
        // 坩埚炉：炉料和燃料进；浇铸留给手。
        port(event, com.trtr.TRTRBlockEntities.CRUCIBLE_FURNACE.get(), furnace -> (one, simulate) -> {
            var fuel = SmallFurnaceBlockEntity.smallFuelOf(one);
            if (fuel != null) {
                if (furnace.fuelCount() >= SmallFurnaceBlockEntity.FUEL_CAPACITY) return false;
                if (!simulate) furnace.addFuel(fuel);
                return true;
            }
            if (!com.trtr.block.entity.CrucibleFurnaceBlockEntity.chargeable(one)) return false;
            return simulate ? furnace.wouldCharge(one) : furnace.charge(one.copyWithCount(1));
        });
        // 块炼炉：矿、炭、熔剂走玩家同一条 charge；出铁坯留给手。
        port(event, BloomeryModule.BLOOMERY_ENTITY.get(), bloomery -> (one, simulate) -> {
            return simulate ? bloomery.wouldCharge(one) : bloomery.charge(one.copyWithCount(1));
        });
        // 鼓风炉（炉缸核心）：矿、焦、石灰石按 chargeKind 入料柱；出铁出渣留给手。
        port(event, IronworksModule.BLAST_FURNACE_ENTITY.get(), furnace -> (one, simulate) -> {
            int kind = furnace.refusedFuel(one) == null ? BlastFurnaceBlockEntity.chargeKind(one) : -1;
            if (kind < 0) return false;
            var piece = com.trtr.component.Compositions.of(one);
            return simulate ? furnace.wouldCharge(piece, kind) : furnace.charge(piece, kind);
        });
        // 锻炉：只收燃料（工件的位置与火候是锻造玩法）。
        port(event, com.trtr.forge.ForgeModule.FORGE_HEARTH_ENTITY.get(), hearth -> (one, simulate) -> {
            var fuel = SmallFurnaceBlockEntity.smallFuelOf(one);
            if (fuel == null || hearth.fuelCount() >= SmallFurnaceBlockEntity.FUEL_CAPACITY) return false;
            if (!simulate) hearth.addFuel(fuel);
            return true;
        });
        // 灰吹炉：粗铅、灰皿和燃料进；吹完的银扣（连同用过的灰皿）从下面接走。
        port(event, LeadSilverModule.CUPELLATION_HEARTH_ENTITY.get(), hearth -> new ItemPort.Device() {
            @Override
            public boolean insertItem(ItemStack one, boolean simulate) {
                FurnaceFuel fuel = FurnaceBlockEntity.fuelOf(one);
                if (fuel != null) {
                    if (simulate) return hearth.fuelCount() < hearth.params().fuelCapacity();
                    return hearth.addFuel(fuel);
                }
                if (!hearth.accepts(one) || one.getItem() instanceof net.minecraft.world.item.ShovelItem) return false;
                if (simulate) return hearth.wouldCharge(one);
                ItemStack copy = one.copyWithCount(1);
                return hearth.useItem(copy, null, null);
            }

            @Override
            public ItemStack extractItem(int max, boolean simulate) {
                if (!hearth.hasCupel() || hearth.metal().isEmpty() || !Cupellation.finished(hearth.metal())) {
                    return ItemStack.EMPTY;
                }
                if (simulate) {
                    return com.trtr.component.Compositions.with(LeadSilverModule.SILVER_BUTTON.get(),
                            hearth.metal().atTemperature(com.trtr.chem.Heat.AMBIENT_K));
                }
                var all = hearth.takeAll();
                // 银扣给漏斗；灰皿等其余的掉在炉前（漏斗一次一件）。
                for (int i = 1; i < all.size(); i++) {
                    net.minecraft.world.Containers.dropItemStack(hearth.getLevel(), hearth.getBlockPos().getX(),
                            hearth.getBlockPos().getY() + 1, hearth.getBlockPos().getZ(), all.get(i));
                }
                return all.isEmpty() ? ItemStack.EMPTY : all.get(0);
            }
        });
        // 搅炼炉：生铁和燃料进；搅拌与出团留给手。
        port(event, IronworksModule.PUDDLING_FURNACE_ENTITY.get(), furnace -> (one, simulate) -> {
            FurnaceFuel fuel = FurnaceBlockEntity.fuelOf(one);
            if (fuel != null) {
                if (simulate) return furnace.fuelCount() < furnace.params().fuelCapacity();
                return furnace.addFuel(fuel);
            }
            if (!IronworksModule.isPig(one)) return false;
            var pig = IronworksModule.freeCarbon(com.trtr.component.Compositions.of(one));
            return simulate ? furnace.wouldCharge(pig) : furnace.charge(pig);
        });
        // 平炉：铁料、矿石、石灰和燃料进；出钢留给手。
        port(event, IronworksModule.OPEN_HEARTH_ENTITY.get(), hearth -> (one, simulate) -> {
            FurnaceFuel fuel = FurnaceBlockEntity.fuelOf(one);
            if (fuel != null) {
                if (simulate) return hearth.fuelCount() < hearth.params().fuelCapacity();
                return hearth.addFuel(fuel);
            }
            return simulate ? hearth.wouldCharge(one) : hearth.charge(one.copyWithCount(1));
        });
        // 焦炉：煤进（蜂窝、副产共用一个实体类型）；闷好的焦炭从下面接走。
        port(event, IronworksModule.COKE_OVEN_ENTITY.get(), oven -> new ItemPort.Device() {
            @Override
            public boolean insertItem(ItemStack one, boolean simulate) {
                FurnaceFuel fuel = FurnaceBlockEntity.fuelOf(one);
                if (fuel == null) return false;
                return simulate ? oven.wouldTake(fuel) : oven.addFuel(fuel);
            }

            @Override
            public ItemStack extractItem(int max, boolean simulate) {
                return oven.takeCoke(max, simulate);
            }
        });
        // 追加（docs/035 收尾轮：烧燃料的炉子用漏斗续燃料）：玻璃炉、退火炉只收燃料（配合料、挑料、器皿留给手）；
        // 锅炉收燃料，炉子点着时收下的热值进火箱，冷炉也能先备好（无烟煤照旧只上已经烧着的火）。
        port(event, com.trtr.lime.LimeModule.GLASS_FURNACE_ENTITY.get(), FurnacePorts::fuelOnly);
        port(event, com.trtr.lime.LimeModule.ANNEALING_OVEN_ENTITY.get(), FurnacePorts::fuelOnly);
        port(event, IronworksModule.BOILER_ENTITY.get(), boiler -> (one, simulate) -> {
            FurnaceFuel fuel = FurnaceBlockEntity.fuelOf(one);
            if (fuel == null || (!boiler.boiler().lit() && FurnaceFuel.kindlingK(fuel) > 0)
                    || boiler.boiler().fuelJoules() >= BOILER_FUEL_CAP_JOULES) {
                return false;
            }
            if (!simulate) {
                boiler.boiler().addFuel(com.trtr.process.IronworksFuels.joules(fuel));
                boiler.setChanged();
            }
            return true;
        });
    }

    /** 锅炉火箱里攒到这么多热值就不再收（十来块煤），免得漏斗把一整箱煤都倒进去。 */
    public static final double BOILER_FUEL_CAP_JOULES = 40e6;

    private static ItemPort.Device fuelOnly(FurnaceBlockEntity furnace) {
        return (one, simulate) -> {
            FurnaceFuel fuel = FurnaceBlockEntity.fuelOf(one);
            if (fuel == null) return false;
            if (simulate) return furnace.fuelCount() < furnace.params().fuelCapacity();
            return furnace.addFuel(fuel);
        };
    }

    private interface Adapter<T extends BlockEntity> {
        ItemPort.Device of(T entity);
    }

    private static <T extends BlockEntity> void port(RegisterCapabilitiesEvent event, BlockEntityType<T> type, Adapter<T> adapter) {
        event.registerBlockEntity(Capabilities.ItemHandler.BLOCK, type, (entity, side) -> new ItemPort(adapter.of(entity)));
    }

    private FurnacePorts() {}
}
