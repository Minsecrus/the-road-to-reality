package com.trtr.fluid;

import com.trtr.TRTR;
import com.trtr.TRTRComponents;
import com.trtr.chem.AlloySteel;
import com.trtr.chem.Element;
import com.trtr.chem.Mixture;
import com.trtr.component.Composition;
import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.forge.ForgeAnvilBlock;
import com.trtr.item.HammerItem;
import com.trtr.process.Corrosion;
import com.trtr.process.MaterialCompatibility.Material;
import com.trtr.upkeep.Fault;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * 补漏（docs/017 耐蚀）：壁被吃薄、蚀穿的金属容器放空以后，一手拿锤、一手拿同样的金属，铆一块上去。
 * 壁上少了多少就补多少，用剩的边角还给人。陶的、玻璃的补不了。
 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class Patching {
    /** 会被里面的东西吃穿的容器。 */
    public interface Walled extends com.trtr.upkeep.Serviced {
        Material wall();

        int integrity();

        /** 里面空了。 */
        boolean drained();

        /** 补上 points 点。 */
        void mend(int points);

        /** 壁吃薄了一半，就该补一块；陶的、玻璃的补不了，不说。 */
        @Override
        @org.jetbrains.annotations.Nullable
        default Fault due() {
            if (integrity() > Corrosion.FULL_INTEGRITY / 2 || !metallic(wall()) || !(this instanceof net.minecraft.world.level.block.entity.BlockEntity vessel)) return null;
            Fault.Spare plate = new Fault.Spare(stack -> alike(wall(), Compositions.of(stack)), sample(wall()), 1);
            return Fault.of(vessel, integrity() <= 0 ? "vessel.through" : "vessel.thin", "patch",
                    integrity() <= 0 ? Fault.Urgency.STOPPED : integrity() <= Corrosion.FULL_INTEGRITY / 4 ? Fault.Urgency.BAD : Fault.Urgency.SOON,
                    drained() ? Fault.First.NOTHING : Fault.First.DRAIN, 500, java.util.List.of(plate, com.trtr.upkeep.Upkeep.hammer()),
                    who -> who.click(vessel.getBlockPos(), net.minecraft.core.Direction.UP, com.trtr.power.Journal::isHammer, plate.part(), false));
        }
    }

    private static ItemStack sample(Material wall) {
        return new ItemStack(switch (wall) {
            case COPPER -> net.minecraft.world.item.Items.COPPER_INGOT;
            case LEAD -> com.trtr.leadsilver.LeadSilverModule.LEAD_SHEET.get();
            default -> com.trtr.forge.ForgeModule.IRON_PLATE.get();
        });
    }

    @SubscribeEvent
    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        Level level = event.getLevel();
        Player player = event.getEntity();
        ItemStack hammer = event.getItemStack();
        if (event.getHand() != InteractionHand.MAIN_HAND || !(hammer.getItem() instanceof HammerItem || ForgeAnvilBlock.isHammer(hammer))
                || !(level.getBlockEntity(event.getPos()) instanceof Walled vessel) || !level.mayInteract(player, event.getPos())) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(level.isClientSide()));
        if (level.isClientSide()) return;
        String refusal = patch(player, vessel, player.getOffhandItem());
        if (refusal == null) level.playSound(null, event.getPos(), SoundEvents.ANVIL_USE, SoundSource.BLOCKS, 0.6F, 1.3F);
        player.displayClientMessage(Component.translatable("message.trtr.patch." + (refusal == null ? "done" : refusal)), true);
    }

    /** 补一次；补不了返回原因（语言键后缀）。 */
    private static String patch(Player player, Walled vessel, ItemStack metal) {
        int missing = Corrosion.FULL_INTEGRITY - vessel.integrity();
        if (missing <= 0) return "sound";
        if (!metallic(vessel.wall())) return "not_metal";
        if (!vessel.drained()) return "drain_first";
        Mixture plate = Compositions.of(metal);
        if (metal.isEmpty() || !alike(vessel.wall(), plate)) return "wrong_metal";
        int points = (int) Math.min(missing, plate.totalMoles() / Corrosion.WALL_MOL_PER_POINT);
        if (points <= 0) return "wrong_metal";
        vessel.mend(points);
        ItemStack offcut = metal.split(1);
        Mixture left = plate.scaled(1 - points * Corrosion.WALL_MOL_PER_POINT / plate.totalMoles());
        offcut.set(TRTRComponents.COMPOSITION.get(), Composition.of(left));
        if (left.totalMoles() > 1e-3) KnappingMenu.give(player, offcut);
        return null;
    }

    private static boolean metallic(Material wall) {
        return switch (wall) {
            case COPPER, LEAD, IRON, CAST_IRON, STAINLESS, GALVANIZED -> true;
            default -> false;
        };
    }

    /** 补丁和壁是不是一种金属：不锈钢上铆一块铁，铁先烂。 */
    private static boolean alike(Material wall, Mixture plate) {
        return switch (wall) {
            case COPPER -> plate.weightPercent(Element.CU) >= 50;
            case LEAD -> plate.weightPercent(Element.PB) >= 50;
            case STAINLESS -> AlloySteel.isStainless(plate);
            default -> plate.weightPercent(Element.FE) >= 50;
        };
    }

    private Patching() {}
}
