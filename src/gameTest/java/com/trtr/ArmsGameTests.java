package com.trtr;

import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.trtr.arms.ArmsModule;
import com.trtr.arms.ChainsawItem;
import com.trtr.arms.RepairMenu;
import com.trtr.arms.SteelStock;
import com.trtr.arms.SuitItem;
import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties.Quench;
import com.trtr.chem.Mixture;
import com.trtr.chem.Oils;
import com.trtr.chem.SynthesisSubstances;
import com.trtr.chem.TRTRSubstances;
import com.trtr.component.Compositions;
import com.trtr.electric.ElectricFurnaceBlockEntity;
import com.trtr.fluid.FluidItems;
import com.trtr.forge.ForgeAnvilBlockEntity;
import com.trtr.forge.ForgeComponents;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.ToolKind;
import com.trtr.forge.Workpieces;
import com.trtr.process.ArmsRules;
import com.trtr.process.Forging;
import com.trtr.process.Forging.Strike;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.EnchantedBookItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.RecipeType;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.EnchantmentInstance;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** 兵器、盔甲和更好的工具（docs/047）：从条料到手里的剑，从甲片到挨的打，硬质合金、插板和油锯。 */
@GameTestHolder(TRTR.MODID)
@PrefixGameTestTemplate(false)
public class ArmsGameTests {
    private static final BlockPos AT = new BlockPos(3, 2, 3);

    private static FakePlayer player(GameTestHelper helper) {
        FakePlayer player = new FakePlayer(helper.getLevel(), new GameProfile(UUID.randomUUID(), "arms-test"));
        player.setGameMode(GameType.SURVIVAL);
        Vec3 origin = Vec3.atCenterOf(helper.absolutePos(AT.above()));
        player.setPos(origin.x, origin.y, origin.z);
        return player;
    }

    private static ItemStack craft(GameTestHelper helper, int width, ItemStack... grid) {
        CraftingInput input = CraftingInput.of(width, grid.length / width, List.of(grid));
        var matches = helper.getLevel().getRecipeManager().getAllRecipesFor(RecipeType.CRAFTING).stream()
                .filter(holder -> holder.id().getNamespace().equals(TRTR.MODID) && holder.value().matches(input, helper.getLevel())).toList();
        helper.assertTrue(matches.size() == 1, matches.size() + " recipes for " + List.of(grid));
        return matches.getFirst().value().assemble(input, helper.getLevel().registryAccess());
    }

    private static double attribute(ItemStack stack, net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> attribute, EquipmentSlot slot, double base) {
        double[] value = {base};
        stack.forEachModifier(slot, (held, modifier) -> {
            if (held.equals(attribute)) value[0] += modifier.amount();
        });
        return value[0];
    }

    private static net.minecraft.core.Holder<Enchantment> enchantment(GameTestHelper helper, net.minecraft.resources.ResourceKey<Enchantment> key) {
        return helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(key);
    }

    /** 弹簧钢锭 → 条料 → 码两条锻合 → 剑条 → 油淬 → 回火到紫 → 装柄；附魔台、铁砧上的书；用旧了拆开重锻。 */
    @GameTest(template = "empty")
    public static void aSpringSteelSwordIsForgedEnchantedAndForgedAgain(GameTestHelper helper) {
        FakePlayer player = player(helper);
        helper.setBlock(AT, ForgeModule.IRON_ANVIL.get());
        ForgeAnvilBlockEntity anvil = (ForgeAnvilBlockEntity) helper.getBlockEntity(AT);
        long now = helper.getLevel().getGameTime();
        ItemStack ingot = Compositions.with(com.trtr.synthesis.SynthesisModule.ALLOY_STEEL_INGOT.get(), com.trtr.chem.ArmsChemistry.steel("spring", Forging.BAR_MOL));
        ItemStack bar = Workpieces.stockFrom(ingot);
        Workpieces.setTemperature(bar, 1440, now);
        ItemStack hammer = new ItemStack(ToolKind.HAMMER.tool());
        helper.assertTrue(anvil.place(bar.copy()) && anvil.place(bar.copy()), "Two bars pile up");
        anvil.strike(player, hammer, InteractionHand.MAIN_HAND, Strike.DRAW);
        Workpieces.setTemperature(anvil.piece(), 1300, now);
        for (int n = 0; n < 3; n++) anvil.strike(player, hammer, InteractionHand.MAIN_HAND, Strike.DRAW);
        anvil.strike(player, hammer, InteractionHand.MAIN_HAND, Strike.FINISH);
        ItemStack blade = anvil.take();
        helper.assertTrue(blade.is(ToolKind.SWORD.head()), "Three drawing blows make a blade: " + blade);
        blade = Workpieces.quench(blade, Quench.OIL, now, RandomSource.create(1)).stack();
        double brittle = Workpieces.toughness(blade, false);
        while (Workpieces.treatment(blade).temperK() < 550) blade = Workpieces.heatStep(blade, 1300, now, 293);
        blade.remove(ForgeComponents.TEMPERATURE.get());
        helper.assertTrue(brittle < 0.4 && Workpieces.toughness(blade, false) > 0.8, "Tempering takes the brittleness out");

        ItemStack rope = new ItemStack(TRTRItems.ROPE.get()), stick = new ItemStack(Items.STICK);
        ItemStack sword = craft(helper, 2, blade, ItemStack.EMPTY, rope, stick);
        double damage = attribute(sword, Attributes.ATTACK_DAMAGE, EquipmentSlot.MAINHAND, 1);
        helper.assertTrue(damage >= 10.5 && sword.getMaxDamage() > 3900, "Spring steel: " + damage + " damage, " + sword.getMaxDamage() + " uses");

        // The enchanting table finds something for it, and vanilla decides what.
        var sharp = enchantment(helper, Enchantments.SHARPNESS);
        helper.assertTrue(sword.isEnchantable() && !EnchantmentHelper.selectEnchantment(RandomSource.create(3), sword, 30,
                helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT).listElements().map(holder -> (net.minecraft.core.Holder<Enchantment>) holder)).isEmpty(),
                "The table has nothing for the sword");
        ItemStack[] dug = {new ItemStack(ToolKind.PICKAXE.tool()), new ItemStack(TRTRItems.FLINT_AXE.get()), new ItemStack(ArmsModule.CARBIDE_PICKAXE.get())};
        for (ItemStack tool : dug) helper.assertTrue(tool.isEnchantable() && tool.supportsEnchantment(enchantment(helper, Enchantments.EFFICIENCY)), "Efficiency fits " + tool);
        helper.assertTrue(new ItemStack(ToolKind.CROSSBOW.tool()).supportsEnchantment(enchantment(helper, Enchantments.QUICK_CHARGE))
                && new ItemStack(ArmsModule.PLATE.get(1).get()).supportsEnchantment(enchantment(helper, Enchantments.PROTECTION)), "Crossbows and armour take their own");

        // The book goes on at the iron anvil; the same steel mends, iron does not.
        RepairMenu menu = new RepairMenu(1, player.getInventory(), ContainerLevelAccess.create(helper.getLevel(), helper.absolutePos(AT)));
        menu.getSlot(AnvilMenu.INPUT_SLOT).set(sword.copy());
        menu.getSlot(AnvilMenu.ADDITIONAL_SLOT).set(EnchantedBookItem.createForEnchantment(new EnchantmentInstance(sharp, 3)));
        ItemStack worn = menu.getSlot(AnvilMenu.RESULT_SLOT).getItem().copy();
        helper.assertTrue(menu.stillValid(player) && EnchantmentHelper.getItemEnchantmentLevel(sharp, worn) == 3, "The anvil puts the book on the sword: " + worn);
        worn.setDamageValue(2000);
        helper.assertTrue(worn.getItem().isValidRepairItem(worn, ingot) && !worn.getItem().isValidRepairItem(worn, new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get())),
                "Mended with spring steel, not with iron");

        // Knocked apart, struck once at heat, quenched again: whole, and the enchantment still on it.
        ItemStack loose = craft(helper, 2, hammer, worn);
        helper.assertTrue(loose.is(ToolKind.SWORD.head()) && loose.getOrDefault(ForgeComponents.WEAR.get(), 0F) > 0.4F, "The hammer frees the worn blade");
        ItemStack rehafted = craft(helper, 2, loose.copy(), ItemStack.EMPTY, rope, stick);
        helper.assertTrue(Math.abs(rehafted.getDamageValue() - 2000) < 5, "Putting it back unforged mends nothing: " + rehafted.getDamageValue());
        Workpieces.setTemperature(loose, 1300, now);
        anvil.place(loose);
        anvil.strike(player, hammer, InteractionHand.MAIN_HAND, Strike.DRAW);
        ItemStack mended = Workpieces.quench(anvil.take(), Quench.OIL, now, RandomSource.create(1)).stack();
        ItemStack again = craft(helper, 2, mended, ItemStack.EMPTY, rope, stick);
        helper.assertTrue(again.getDamageValue() == 0 && EnchantmentHelper.getItemEnchantmentLevel(sharp, again) == 3, "Forged again it is whole and still sharp: " + again.getComponents());
        helper.succeed();
    }

    private static float struck(LivingEntity victim, net.minecraft.world.damagesource.DamageSource source, float amount) {
        victim.setHealth(victim.getMaxHealth());
        victim.invulnerableTime = 0;
        victim.hurt(source, amount);
        return victim.getMaxHealth() - victim.getHealth();
    }

    /** 青铜片冷锻拼甲、拉丝编甲、锻片拼甲：好坏跟着料走；穿上以后挨打、走路都算得出来，混穿的不占便宜。 */
    @GameTest(template = "empty")
    public static void armourIsAsGoodAsItsMetal(GameTestHelper helper) {
        ItemStack leather = new ItemStack(Items.LEATHER), tanned = new ItemStack(com.trtr.life.LifeModule.TANNED_LEATHER.get()), nails = new ItemStack(ForgeModule.IRON_NAILS.get());
        Mixture tin = Mixture.of(Heat.AMBIENT_K, TRTRSubstances.COPPER, 18.9).plus(TRTRSubstances.TIN, 1.1);
        ItemStack soft = Compositions.with(TRTRItems.CastShape.PLATE.head(), tin), hard = soft.copy();
        hard.set(TRTRComponents.WORK_HARDENING.get(), 5);
        ItemStack bronze = craft(helper, 2, hard, hard.copy(), leather, leather), dented = craft(helper, 2, hard, soft, leather, leather);
        double full = attribute(bronze, Attributes.ARMOR, EquipmentSlot.CHEST, 0);
        helper.assertTrue(full == 5 && attribute(dented, Attributes.ARMOR, EquipmentSlot.CHEST, 0) < full, "Bronze: " + full + ", as good as its softest plate");

        ItemStack drawPlate = new ItemStack(com.trtr.electric.ElectricModule.DRAW_PLATE.get());
        ItemStack wire = craft(helper, 2, new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get()), new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get()), new ItemStack(com.trtr.life.LifeModule.TALLOW.get()), drawPlate);
        helper.assertTrue(wire.getCount() == 6, "Two bars draw six coils");
        ItemStack coil = wire.copyWithCount(1), mail = craft(helper, 3, coil, nails, coil, coil, ItemStack.EMPTY, coil);
        helper.assertTrue(attribute(mail, Attributes.ARMOR, EquipmentSlot.HEAD, 0) == 2, "Cold-drawn iron mail is full mail");

        ItemStack[] iron = new ItemStack[2];
        String[] grades = {"steel", "wrought"};
        for (int i = 0; i < 2; i++) {
            ItemStack plate = SteelStock.treated(ArmsModule.BREASTPLATE.get(), grades[i], 20);
            iron[i] = craft(helper, 2, plate, plate.copy(), tanned, nails);
        }
        helper.assertTrue(attribute(iron[0], Attributes.ARMOR, EquipmentSlot.CHEST, 0) == 8 && attribute(iron[1], Attributes.ARMOR, EquipmentSlot.CHEST, 0) < 6
                && iron[0].getMaxDamage() > 1.4 * iron[1].getMaxDamage(), "Quenched steel against bare iron: " + iron[0].getMaxDamage() + ", " + iron[1].getMaxDamage());

        // A husk bare, in plate, and in the ceramic suit, hit with the same blow, the same arrow and the same fire.
        LivingEntity husk = helper.spawnWithNoFreeWill(EntityType.HUSK, AT);
        husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        husk.getAttribute(Attributes.ARMOR).setBaseValue(0);
        var blow = helper.getLevel().damageSources().generic();
        var hit = helper.getLevel().damageSources().mobAttack(husk);
        var blast = helper.getLevel().damageSources().explosion(null, null);
        float[] taken = new float[4];
        double[] speed = new double[2];
        for (int round = 0; round < 2; round++) {
            for (int i = 0; i < 4; i++) {
                ItemStack piece = new ItemStack((round == 0 ? ArmsModule.PLATE : ArmsModule.COMPOSITE).get(i).get());
                husk.setItemSlot(((SuitItem) piece.getItem()).getEquipmentSlot(), piece);
            }
            husk.tick(); // the attributes of what is worn are taken up once a tick
            taken[2 * round] = struck(husk, hit, 20);
            taken[2 * round + 1] = struck(husk, blast, 20);
            speed[round] = husk.getAttributeValue(Attributes.MOVEMENT_SPEED) / husk.getAttributeBaseValue(Attributes.MOVEMENT_SPEED);
        }
        helper.assertTrue(Math.abs(husk.getAttributeValue(Attributes.ARMOR) - 20) < 1e-6 && Math.abs(husk.getAttributeValue(Attributes.ARMOR_TOUGHNESS) - 16) < 1e-6, "20 armour, 16 toughness");
        helper.assertTrue(Math.abs(speed[0] - 0.92) < 1e-3 && Math.abs(speed[1] - 0.97) < 1e-3, "Plate slows by 8%, the modern suit by 3%: " + speed[0] + ", " + speed[1]);
        helper.assertTrue(taken[2] < 0.75 * taken[0] && taken[3] < 0.5 * taken[1] && taken[3] < 0.7 * taken[2], "Blow and blast, plate then ceramic: " + java.util.Arrays.toString(taken));
        helper.assertTrue(struck(husk, blow, 5) == 5, "What passes armour passes this one too");
        husk.discard();
        helper.succeed();
    }

    /** 钨粉渗碳、压坯、氢里烧结、钎焊成镐；碳化硅板烧成；油锯放倒一棵树，合金钢锄头锄出三乘三。 */
    @GameTest(template = "empty")
    public static void carbideCeramicSawAndHoe(GameTestHelper helper) {
        FakePlayer player = player(helper);
        // carbide powder: tungsten and soot under hydrogen in a blown fire
        Mixture settled = new com.trtr.chem.ReactionRegistry().register(com.trtr.chem.ArmsChemistry.TUNGSTEN_CARBURISATION)
                .settle(Mixture.of(1450, SynthesisSubstances.TUNGSTEN, 2).plus(TRTRSubstances.CARBON, 2.05));
        ItemStack mold = new ItemStack(com.trtr.vacuum.VacuumModule.PRESSING_MOLD.get());
        ItemStack blanks = craft(helper, 3, FluidItems.crystals(settled.atTemperature(Heat.AMBIENT_K)), FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, SynthesisSubstances.NICKEL, 0.3)), mold);
        helper.assertTrue(blanks.is(ArmsModule.CARBIDE_BLANK.get()) && blanks.getCount() == 2, "Powder and nickel press into two blanks");
        helper.setBlock(AT, com.trtr.vacuum.VacuumModule.SINTERING_BOTTLE.get());
        var bottle = (com.trtr.vacuum.SinteringBottleBlockEntity) helper.getBlockEntity(AT);
        bottle.receiveGas(Mixture.of(Heat.AMBIENT_K, TRTRSubstances.HYDROGEN, 10));
        helper.assertTrue(bottle.insertItem(blanks.copyWithCount(1), false) && bottle.demandWatts() == ArmsModule.CARBIDE_SINTER_WATTS, "The bottle takes the blank");
        // plates of carborundum in the resistance furnace, power given directly
        helper.setBlock(AT.east(), com.trtr.electric.ElectricModule.RESISTANCE_FURNACE.get());
        ElectricFurnaceBlockEntity furnace = (ElectricFurnaceBlockEntity) helper.getBlockEntity(AT.east());
        helper.assertTrue(furnace.insert(new ItemStack(ArmsModule.GREEN_CERAMIC_PLATE.get())) && furnace.insert(new ItemStack(ArmsModule.GREEN_CERAMIC_PLATE.get())), "It takes the green plates");
        furnace.setOn(true);
        for (int second = 0; second < 900 && furnace.outputs().isEmpty(); second++) {
            furnace.supply(1);
            furnace.stepSecond();
        }
        helper.assertTrue(!furnace.outputs().isEmpty() && furnace.outputs().getFirst().is(ArmsModule.CERAMIC_PLATE.get()) && furnace.outputs().getFirst().getCount() == 2, "Two plates fired: " + furnace.outputs());
        // and the same furnace sinters PTFE resin into sheet, two of resin to one
        helper.setBlock(AT.east(), Blocks.AIR);
        helper.setBlock(AT.east(), com.trtr.electric.ElectricModule.RESISTANCE_FURNACE.get());
        ElectricFurnaceBlockEntity sinter = (ElectricFurnaceBlockEntity) helper.getBlockEntity(AT.east());
        for (int n = 0; n < 6; n++) helper.assertTrue(sinter.insert(new ItemStack(com.trtr.polymer.PolymerModule.PTFE_RESIN.get())), "It takes PTFE resin, piece " + n);
        sinter.setOn(true);
        for (int second = 0; second < 900 && sinter.outputs().isEmpty(); second++) {
            sinter.supply(1);
            sinter.stepSecond();
        }
        helper.assertTrue(!sinter.outputs().isEmpty() && sinter.outputs().getFirst().is(com.trtr.polymer.PolymerModule.PTFE_SHEET.get())
                && sinter.outputs().getFirst().getCount() == 3, "Six of resin sinter to three sheets: " + sinter.outputs());

        ItemStack tip = new ItemStack(ArmsModule.CARBIDE_TIP.get()), brass = new ItemStack(com.trtr.leadsilver.LeadSilverModule.BRASS_INGOT.get());
        ItemStack head = SteelStock.treated(ToolKind.PICKAXE.head(), "steel", 30), none = ItemStack.EMPTY;
        ItemStack pick = craft(helper, 3, tip, head, tip, brass, new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(ArmsModule.id("borax"))), brass, none, new ItemStack(Items.STICK), none);
        helper.assertTrue(pick.is(ArmsModule.CARBIDE_PICKAXE.get()) && pick.getMaxDamage() == 8000 && com.trtr.mining.RockHardness.ofTool(pick) == 9.5, "The pick: " + pick);

        // a five-high oak, sawn at the foot; the leaves stay for the wind
        BlockPos foot = new BlockPos(1, 2, 5);
        helper.setBlock(foot.below(), Blocks.DIRT);
        for (int y = 0; y < 5; y++) helper.setBlock(foot.above(y), Blocks.OAK_LOG);
        helper.setBlock(foot.above(4).east(), Blocks.OAK_LEAVES);
        ItemStack saw = new ItemStack(ArmsModule.CHAINSAW.get());
        ChainsawItem.setFuel(saw, Mixture.of(Heat.AMBIENT_K, Oils.OCTANE, 100 * Oils.OCTANE.density() / Oils.OCTANE.molarMass()));
        player.setItemInHand(InteractionHand.MAIN_HAND, saw);
        player.gameMode.destroyBlock(helper.absolutePos(foot));
        for (int y = 0; y < 5; y++) helper.assertBlockPresent(Blocks.AIR, foot.above(y));
        helper.assertTrue(Math.abs(ChainsawItem.fuelMb(player.getMainHandItem()) - (100 - 5 * ArmsRules.SAW_MB_PER_LOG)) < 1, "Five logs, fifty millilitres: " + ChainsawItem.fuelMb(player.getMainHandItem()));
        ChainsawItem.setFuel(saw, Mixture.empty(Heat.AMBIENT_K));
        helper.assertTrue(saw.getDestroySpeed(Blocks.OAK_LOG.defaultBlockState()) == 1, "Dry, it cuts nothing");

        BlockPos field = new BlockPos(5, 1, 1);
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) helper.setBlock(field.offset(x, 0, z), Blocks.DIRT);
        ItemStack hoe = com.trtr.forge.IronToolAssemblyRecipe.finish(new ItemStack(ToolKind.HOE.tool()), SteelStock.treated(ToolKind.HOE.head(), "alloy", 20));
        player.setItemInHand(InteractionHand.MAIN_HAND, hoe);
        BlockPos centre = helper.absolutePos(field);
        hoe.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, new BlockHitResult(Vec3.atCenterOf(centre).add(0, 0.5, 0), Direction.UP, centre, false)));
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) helper.assertBlockPresent(Blocks.FARMLAND, field.offset(x, 0, z));
        helper.assertTrue(hoe.getDamageValue() == 9, "Nine squares, nine points of wear");
        helper.succeed();
    }

    /** 工业陶瓷：氧化铝与碳化硅压坯在电阻炉烧结为耐磨轴套，瓷瓶坯同炉可烧；刚玉和碳化硅同为磨床磨料。 */
    @GameTest(template = "empty")
    public static void industrialCeramicsPressSinterAndGrind(GameTestHelper helper) {
        ItemStack mold = new ItemStack(com.trtr.vacuum.VacuumModule.PRESSING_MOLD.get());
        ItemStack aluminaGrit = FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, com.trtr.chem.ElectricSubstances.ALUMINA, 5));
        ItemStack sicGrit = FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, com.trtr.chem.LateChemSubstances.SILICON_CARBIDE, 5));
        ItemStack rawAl = craft(helper, 3, aluminaGrit.copy(), new ItemStack(Items.CLAY_BALL), mold);
        helper.assertTrue(rawAl.is(ArmsModule.RAW_CERAMIC_BUSHING.get())
                && Compositions.of(rawAl).amountOf(com.trtr.chem.ElectricSubstances.ALUMINA) >= 3.9, "Alumina green bushing carries alumina");
        ItemStack rawSic = craft(helper, 3,
                FluidItems.crystals(Mixture.of(Heat.AMBIENT_K, com.trtr.chem.IronworksChemistry.SILICON, 2)),
                sicGrit.copy(), new ItemStack(com.trtr.polymer.PolymerModule.CARBON_BLACK.get()),
                new ItemStack(com.trtr.organic.OrganicModule.BAKELITE_RESIN.get()), new ItemStack(Items.CLAY_BALL), mold);
        helper.assertTrue(rawSic.is(ArmsModule.RAW_CERAMIC_BUSHING.get())
                && Compositions.of(rawSic).amountOf(com.trtr.chem.LateChemSubstances.SILICON_CARBIDE) >= 3.9, "SiC green bushing carries SiC");

        helper.setBlock(AT, com.trtr.electric.ElectricModule.RESISTANCE_FURNACE.get());
        ElectricFurnaceBlockEntity furnace = (ElectricFurnaceBlockEntity) helper.getBlockEntity(AT);
        helper.assertTrue(furnace.insert(rawAl), "Furnace accepts alumina bushing blank");
        furnace.setOn(true);
        for (int s = 0; s < 900 && furnace.outputs().isEmpty(); s++) {
            furnace.supply(1);
            furnace.stepSecond();
        }
        ItemStack alBushing = furnace.outputs().getFirst();
        helper.assertTrue(alBushing.is(ArmsModule.CERAMIC_BUSHING.get())
                && com.trtr.fit.Parts.feature(alBushing) == com.trtr.fit.Parts.Feature.SEAT
                && alBushing.is(com.trtr.power.Journal.SHELLS)
                && com.trtr.fit.Parts.hardness(alBushing) >= 15.0, "Sintered alumina bushing: hardness " + com.trtr.fit.Parts.hardness(alBushing));

        helper.setBlock(AT.east(), com.trtr.electric.ElectricModule.RESISTANCE_FURNACE.get());
        ElectricFurnaceBlockEntity sicFurnace = (ElectricFurnaceBlockEntity) helper.getBlockEntity(AT.east());
        helper.assertTrue(sicFurnace.insert(rawSic), "Furnace accepts SiC bushing blank");
        sicFurnace.setOn(true);
        for (int s = 0; s < 900 && sicFurnace.outputs().isEmpty(); s++) {
            sicFurnace.supply(1);
            sicFurnace.stepSecond();
        }
        ItemStack sicBushing = sicFurnace.outputs().getFirst();
        helper.assertTrue(sicBushing.is(ArmsModule.CERAMIC_BUSHING.get())
                && com.trtr.fit.Parts.hardness(sicBushing) > com.trtr.fit.Parts.hardness(alBushing),
                "SiC bushing (" + com.trtr.fit.Parts.hardness(sicBushing) + ") harder than alumina (" + com.trtr.fit.Parts.hardness(alBushing) + ")");

        // 瓷瓶坯也能用同一台电阻炉烧结。
        helper.setBlock(AT.west(), com.trtr.electric.ElectricModule.RESISTANCE_FURNACE.get());
        ElectricFurnaceBlockEntity porcelain = (ElectricFurnaceBlockEntity) helper.getBlockEntity(AT.west());
        helper.assertTrue(porcelain.insert(new ItemStack(com.trtr.electric.ElectricModule.RAW_PORCELAIN_INSULATOR.get())), "Same furnace accepts porcelain insulator");
        porcelain.setOn(true);
        for (int s = 0; s < 900 && porcelain.outputs().isEmpty(); s++) {
            porcelain.supply(1);
            porcelain.stepSecond();
        }
        helper.assertTrue(!porcelain.outputs().isEmpty() && porcelain.outputs().getFirst().is(com.trtr.electric.ElectricModule.PORCELAIN_INSULATOR.get()), "Porcelain insulator fired");

        // 磨床既认刚玉（氧化铝）也认碳化硅。
        helper.setBlock(AT.south(), com.trtr.ironworks.IronworksModule.GRINDER.get());
        com.trtr.ironworks.MachineToolBlockEntity grinder = (com.trtr.ironworks.MachineToolBlockEntity) helper.getBlockEntity(AT.south());
        helper.assertTrue(grinder.isCutter(aluminaGrit) && grinder.isCutter(sicGrit), "Grinder accepts both alumina and SiC grit");
        grinder.installCutter(aluminaGrit.copy());
        double alSpeed = grinder.cuttingSpeed();
        grinder.installCutter(sicGrit.copy());
        double sicSpeed = grinder.cuttingSpeed();
        helper.assertTrue(Math.abs(alSpeed - com.trtr.ironworks.MachineToolBlockEntity.ALUMINA_SPEED) < 1e-6
                && Math.abs(sicSpeed - com.trtr.ironworks.MachineToolBlockEntity.CARBORUNDUM_SPEED) < 1e-6,
                "Grinding speeds: alumina " + alSpeed + ", SiC " + sicSpeed);
        helper.succeed();
    }
}
