package com.trtr.showcase;

import static com.trtr.showcase.Rigs.add;
import static net.minecraft.core.Direction.UP;

import com.trtr.TRTRItems.CastShape;
import com.trtr.arms.ArmsModule;
import com.trtr.arms.ChainsawItem;
import com.trtr.arms.SteelStock;
import com.trtr.arms.SuitItem;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.crafting.ToolAssemblyRecipe;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.forge.IronToolAssemblyRecipe;
import com.trtr.forge.ToolKind;
import com.trtr.process.ArmsRules;
import com.trtr.process.Forging;
import com.trtr.vacuum.SinteringBottleBlockEntity;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.registries.DeferredItem;

/** Arms and armour in the knowledge hall (docs/047): every suit on a stand, the weapons in order of their edge, and the shop that sinters carbide and ceramic plates. */
final class ArmsRigs {
    /** Ten per cent tin, hammered as far as it goes. */
    private static ItemStack bronze(CastShape shape) {
        Mixture metal = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 18.9).plus(TRTRSubstances.TIN, 1.1);
        return shape.tool() == null ? Compositions.with(shape.head(), metal) : ToolAssemblyRecipe.finish(new ItemStack(shape.tool()), metal, 5);
    }

    static ItemStack forged(ToolKind kind, String grade) {
        return IronToolAssemblyRecipe.finish(new ItemStack(kind.tool()), SteelStock.treated(kind.head(), grade, 2 * Forging.BAR_MOL));
    }

    static ItemStack saw() {
        ItemStack saw = new ItemStack(ArmsModule.CHAINSAW.get());
        ChainsawItem.setFuel(saw, Mixture.of(Heat.AMBIENT_K, Oils.OCTANE, ArmsRules.SAW_TANK_MB * Oils.OCTANE.density() / Oils.OCTANE.molarMass()));
        return saw;
    }

    private static void stand(Rig rig, int x, List<DeferredItem<SuitItem>> suit, ItemStack weapon, ItemStack other) {
        rig.set(x, 0, 3, "minecraft:smooth_stone_slab");
        ArmorStand stand = EntityType.ARMOR_STAND.create(rig.stage.level);
        CompoundTag tag = new CompoundTag();
        tag.putBoolean("ShowArms", true);
        stand.readAdditionalSaveData(tag);
        var at = rig.p(x, 0, 3);
        float yaw = rig.stage.side > 0 ? 180 : 0; // towards the street
        stand.moveTo(at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, yaw, 0);
        stand.addTag(Stage.TAG);
        stand.addTag(rig.stage.hallTag());
        for (var piece : suit) stand.setItemSlot(piece.get().getEquipmentSlot(), new ItemStack(piece.get()));
        stand.setItemSlot(EquipmentSlot.MAINHAND, weapon);
        stand.setItemSlot(EquipmentSlot.OFFHAND, other);
        rig.stage.level.addFreshEntity(stand);
        rig.stage.label(at.getX() + 0.5, at.getY() + 2.95, at.getZ() + 0.5, 0.45F, 0x90101418, Component.translatable("showcase.trtr.suit." + suit.getFirst().get().suit().key()));
    }

    static void register() {
        add(Hall.KNOWLEDGE, "armoury", 15, 7, rig -> {
            ItemStack shield = new ItemStack(ArmsModule.SHIELD.get());
            ItemStack bow = forged(ToolKind.CROSSBOW, "steel"), compound = new ItemStack(ArmsModule.COMPOUND_CROSSBOW.get());
            stand(rig, 1, ArmsModule.QUILTED, forged(ToolKind.SPEAR, "steel"), ItemStack.EMPTY);
            stand(rig, 3, ArmsModule.BRONZE, bronze(CastShape.SWORD), ItemStack.EMPTY);
            stand(rig, 5, ArmsModule.MAIL, bow, ItemStack.EMPTY);
            stand(rig, 7, ArmsModule.PLATE, forged(ToolKind.SWORD, "steel"), shield);
            stand(rig, 9, ArmsModule.NYLON, saw(), ItemStack.EMPTY);
            stand(rig, 11, ArmsModule.COMPOSITE, compound, ItemStack.EMPTY);
            rig.check(rig.stage.level.getEntitiesOfClass(ArmorStand.class, rig.stage.bounds()).size() >= 6, "the armour stands are missing");
            // Softest to hardest edge, on the side the visitor comes from; the numbers are on the items.
            rig.chain(1, rig.stage.side > 0 ? 1 : 5, bronze(CastShape.SWORD), forged(ToolKind.SWORD, "wrought"), forged(ToolKind.SWORD, "steel"), forged(ToolKind.SWORD, "spring"), forged(ToolKind.SWORD, "high_speed"),
                    new ItemStack(ArmsModule.CARBIDE_SWORD.get()), forged(ToolKind.AXE, "high_speed"), forged(ToolKind.SHOVEL, "manganese"), forged(ToolKind.HOE, "alloy"),
                    new ItemStack(ArmsModule.CARBIDE_PICKAXE.get()));
            rig.supply(forged(ToolKind.SWORD, "spring"), forged(ToolKind.SPEAR, "steel"), shield, compound, new ItemStack(net.minecraft.world.item.Items.ARROW, 64), saw(),
                    forged(ToolKind.HOE, "alloy"), forged(ToolKind.SHOVEL, "manganese"), new ItemStack(ArmsModule.CARBIDE_PICKAXE.get()));
        });
        add(Hall.KNOWLEDGE, "carbide_shop", 12, 7, rig -> {
            // The turbine turns one alternator; the busbar lies in a trench under the bottle and the furnace, which are far too much for a wire.
            rig.turbine(1, 1, 5);
            rig.set(1, 0, 2, "gearbox");
            rig.set(1, 0, 3, "alternator[facing=north]");
            rig.wire(1, -1, 3, "busbar");
            for (int x = 1; x <= 6; x++) rig.wire(x, -1, 4, "busbar");
            rig.set(3, 0, 4, "sintering_bottle[facing=south]");
            SinteringBottleBlockEntity bottle = rig.be(3, 0, 4);
            bottle.receiveGas(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.HYDROGEN, 10));
            rig.use(3, 0, 4, rig.stack("carbide_blank"), UP);
            rig.check(!bottle.bar().isEmpty(), "the bottle did not take the carbide");
            rig.set(6, 0, 4, "resistance_furnace");
            ElectricFurnaceBlockEntity furnace = rig.be(6, 0, 4);
            for (int n = 0; n < 8; n++) rig.use(6, 0, 4, rig.stack("green_ceramic_plate"), UP);
            furnace.setOn(true);
            rig.check(!furnace.inputs().isEmpty(), "the furnace did not take the plates");
            rig.chain(1, 6, rig.solid(com.trtr.chem.SynthesisSubstances.TUNGSTEN, 5), rig.solid(com.trtr.chem.ArmsChemistry.TUNGSTEN_CARBIDE, 5), rig.stack("carbide_blank"), rig.stack("carbide_tip"),
                    rig.stack("carbide_pickaxe"));
            rig.chain(7, 6, "green_ceramic_plate", "ceramic_plate", "plate_vest", "raw_ceramic_bushing", "ceramic_bushing");
            rig.supply(rig.solid(com.trtr.chem.ArmsChemistry.TUNGSTEN_CARBIDE, 5));
            for (String part : new String[] {"carbide_blank", "green_ceramic_plate", "raw_ceramic_bushing"}) rig.supply(part, 8);
            rig.supply("pressing_mold", 1);
        });
    }

    private ArmsRigs() {}
}
