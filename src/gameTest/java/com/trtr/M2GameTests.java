package com.trtr;

import java.util.UUID;
import com.mojang.authlib.GameProfile;
import com.trtr.block.CrucibleFurnaceBlock;
import com.trtr.block.KilnBlock;
import com.trtr.block.Looks;
import com.trtr.block.entity.CrucibleFurnaceBlockEntity;
import com.trtr.block.entity.KilnBlockEntity;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.crafting.KilnRecipes;
import com.trtr.process.ChargeLook;
import com.trtr.process.Ores;
import com.trtr.process.SensoryCues;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** M2 接线测试（docs/012）。数值规则由 JUnit 覆盖，这里验证方块、物品与规则的连接。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class M2GameTests {
    private static final BlockPos POS = new BlockPos(3, 2, 3);

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "M2-test"));
        player.setGameMode(GameType.SURVIVAL);
        player.getInventory().selected = 8; // keep the hand apart from where picked-up items land
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(POS.offset(0, 0, 2)));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    private static ItemStack of(Item item) {
        return item == null ? null : new ItemStack(item);
    }

    private static Mixture pureCopper(double mol) {
        return Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, mol);
    }

    private static KilnBlockEntity kiln(GameTestHelper helper) {
        helper.setBlock(POS, TRTRBlocks.KILN.get());
        return (KilnBlockEntity) helper.getBlockEntity(POS);
    }

    private static void run(net.minecraft.world.level.block.entity.BlockEntity entity, int seconds) {
        for (int i = 0; i < seconds; i++) {
            ((com.trtr.multiblock.FurnaceBlockEntity) entity).stepSecond();
        }
    }

    @GameTest(template = "empty")
    public static void kilnRoastsOreAnnealsHeadsAndDropsContents(GameTestHelper helper) {
        FakePlayer player = player(helper);
        KilnBlockEntity kiln = kiln(helper);
        kiln.insert(Compositions.with(TRTRItems.CRUSHED_ORE.get(), Ores.chalcocite()));
        ItemStack head = Compositions.with(TRTRItems.CastShape.AXE.head(), pureCopper(30));
        head.set(TRTRComponents.WORK_HARDENING.get(), 3);
        kiln.insert(head);
        kiln.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
        kiln.addFuel(com.trtr.process.FurnaceFuel.CHARCOAL);
        kiln.ignite();
        run(kiln, 100);
        Mixture roasted = Compositions.of(kiln.getItem(2)); // the lower shelf is filled first
        helper.assertTrue(!roasted.contains(TRTRSubstances.CHALCOCITE) && Math.abs(roasted.amountOf(TRTRSubstances.COPPER_OXIDE) - 8) < 1e-3,
                "Roasting must turn sulfide into oxide");
        helper.assertTrue(Compositions.workHardening(kiln.getItem(3)) == 0, "Annealing clears work hardening");
        helper.assertTrue(KilnRecipes.finished(kiln.getItem(2)), "Roasted ore is finished");
        player.gameMode.destroyBlock(helper.absolutePos(POS));
        helper.assertItemEntityPresent(TRTRItems.CRUSHED_ORE.get(), POS, 2);
        helper.assertItemEntityPresent(TRTRItems.CastShape.AXE.head(), POS, 2);
        helper.assertItemEntityPresent(TRTRItems.KILN.get(), POS, 2);
        helper.succeed();
    }

    /** 迁到通用炉窑模型以前的存档：炉温、燃料、烧着的那份、木柴灰、装的东西和进度原样读回来，并接着烧。 */
    @GameTest(template = "empty")
    public static void furnacesFromBeforeTheSharedModelLoad(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        helper.setBlock(POS, TRTRBlocks.KILN.get().defaultBlockState().setValue(KilnBlock.LIT, true));
        KilnBlockEntity kiln = (KilnBlockEntity) helper.getBlockEntity(POS);
        net.minecraft.nbt.CompoundTag old = oldFurnace(1100, 3, 2, "FIREWOOD", 25, 15);
        net.minecraft.world.ContainerHelper.saveAllItems(old, net.minecraft.core.NonNullList.of(ItemStack.EMPTY,
                new ItemStack(Items.CLAY_BALL, 7), ItemStack.EMPTY, ItemStack.EMPTY, ItemStack.EMPTY), registries);
        old.putIntArray("soak", new int[] {29, 0, 0, 0});
        kiln.loadWithComponents(old, registries);
        helper.assertTrue(kiln.isLit() && kiln.temperature() == 1100 && kiln.fuelCount() == 5 && kiln.furnace().burnLeft() == 25
                && kiln.ash() == 1, "The fire, the fuel and the ash are as they were");
        kiln.loadWithComponents(kiln.saveWithoutMetadata(registries), registries); // and once more in the new form
        run(kiln, 1);
        helper.assertTrue(kiln.getItem(0).is(Items.BRICK) && kiln.getItem(0).getCount() == 7, "One more second finishes the soak");
        var shown = helper.getBlockState(POS);
        helper.assertTrue(shown.getValue(Looks.HEAT) == SensoryCues.heatStep(kiln.temperature()) && shown.getValue(Looks.FUEL) == Looks.Fuel.WOOD
                && shown.getValue(Looks.ASH) && kiln.shown().get(0).is(Items.BRICK), "The block shows its heat, its fuel, its ash and the fired bricks: " + shown);
        helper.assertTrue(kiln.takeAsh().getCount() == 1 && kiln.furnace().burnLeft() == 24, "The same piece of firewood burns on");

        BlockPos cruciblePos = POS.east();
        helper.setBlock(cruciblePos, TRTRBlocks.CRUCIBLE_FURNACE.get().defaultBlockState().setValue(CrucibleFurnaceBlock.LIT, true));
        CrucibleFurnaceBlockEntity furnace = (CrucibleFurnaceBlockEntity) helper.getBlockEntity(cruciblePos);
        old = oldFurnace(1500, 0, 6, "CHARCOAL", 80, 0);
        old.put("crucible", com.trtr.component.MixtureNbt.write(pureCopper(30)));
        old.putInt("blast", 7);
        old.putInt("heats", 12);
        old.putBoolean("hot", true);
        furnace.loadWithComponents(old, registries);
        furnace.loadWithComponents(furnace.saveWithoutMetadata(registries), registries);
        helper.assertTrue(furnace.isLit() && furnace.temperature() == 1500 && furnace.fuelCount() == 6 && furnace.blastSeconds() == 7
                && furnace.heatsLeft() == 8, "The blast and the wear of the crucible are as they were");
        run(furnace, 1);
        helper.assertTrue(furnace.temperature() > 1500 && furnace.canCast(TRTRItems.CastShape.INGOT)
                && Math.abs(furnace.crucible().contents().totalMoles() - 30) < 1e-9, "The copper is still molten and all there");
        furnace.loadWithComponents(furnace.saveWithoutMetadata(registries), registries);
        ChargeLook sent = ChargeLook.decode(furnace.getUpdateTag(registries).getIntArray("look"));
        helper.assertTrue(Math.abs(furnace.crucible().onceMolten() - 30) < 1e-9 && sent.kind() == ChargeLook.Kind.MELT
                && helper.getBlockState(cruciblePos).getValue(Looks.HEAT) == SensoryCues.heatStep(furnace.temperature()),
                "That the copper has melted is saved, and the client is shown a melt");

        BlockPos hearthPos = POS.west();
        helper.setBlock(hearthPos, com.trtr.forge.ForgeModule.FORGE_HEARTH.get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.LIT, true));
        var hearth = (com.trtr.forge.ForgeHearthBlockEntity) helper.getBlockEntity(hearthPos);
        old = oldFurnace(1550, 0, 4, "CHARCOAL", 60, 0);
        old.putInt("blast", 9);
        old.putInt("hard_blast", 4);
        hearth.loadWithComponents(old, registries);
        run(hearth, 1);
        helper.assertTrue(hearth.isLit() && hearth.blastSeconds() == 8 && hearth.fuelCount() == 4
                && Math.abs(hearth.temperature() - 1550) < 20, "The blast goes on, the hearth is as hot as it was: " + hearth.temperature());
        helper.succeed();
    }

    private static net.minecraft.nbt.CompoundTag oldFurnace(double temperature, int firewood, int charcoal, String burning,
            int burnLeft, int woodBurnt) {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        tag.putDouble("temperature", temperature);
        tag.putInt("firewood", firewood);
        tag.putInt("charcoal", charcoal);
        tag.putString("burning", burning);
        tag.putInt("burn_left", burnLeft);
        tag.putInt("wood_burnt", woodBurnt);
        return tag;
    }
}
