package com.trtr.steel;

import com.trtr.chem.Element;
import com.trtr.chem.IronProperties;
import com.trtr.chem.LeadSilverSubstances;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.fit.Assembly;
import com.trtr.fluid.Atmosphere;
import com.trtr.forge.ForgeModule;
import com.trtr.forge.Workpieces;
import com.trtr.ironworks.IronworksModule;
import com.trtr.process.Plating;
import com.trtr.process.Residuals;
import com.trtr.process.Residuals.Pull;
import com.trtr.process.Residuals.Sign;
import com.trtr.process.Residuals.Stream;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** 废金属（docs/014 废钢）：一件东西里有什么金属，炉子收不收，磁铁和砂轮怎么看它。全从成分来，不另记等级。 */
public final class Scrap {
    /** 工具的耐久用掉这么几成，才当废铁收：好好的镐拿在手里点了炉子，不该就没了。 */
    private static final double WORN_OUT = 0.75;

    /**
     * 这一件里的金属，连镀层。没有成分记录、记着是用哪些零件拼的，就把零件加起来。用旧的工具磨掉了一些。
     * 一点金属也没有的返回空。
     */
    public static Mixture metal(ItemStack stack) {
        Mixture all = Compositions.of(stack);
        if (all.isEmpty()) all = Assembly.parts(stack).stream().map(Compositions::of).reduce(all, Mixture::plusAll);
        Mixture metal = IronProperties.metalPart(all).filter(substance -> substance.formula().atoms().size() == 1 || substance == com.trtr.chem.TRTRSubstances.byId("cementite")
                || substance == com.trtr.chem.TRTRSubstances.TROILITE);
        if (!metallic(metal, all)) return Mixture.empty(com.trtr.chem.Heat.AMBIENT_K);
        String coat = stack.get(com.trtr.electric.ElectricModule.PLATING.get());
        Plating.Metal plated = coat == null ? null : Plating.Metal.byId(coat);
        if (plated != null) all = all.plus(plated.metal(), Plating.COAT_MOL);
        return stack.isDamageableItem() ? all.scaled(1 - com.trtr.block.entity.CrucibleFurnaceBlockEntity.RECYCLE_WEAR_LOSS * stack.getDamageValue() / stack.getMaxDamage()) : all;
    }

    /** 大半是金属：矿石、渣、盐不算；光是碳、硫、硅的也不算。 */
    private static boolean metallic(Mixture metal, Mixture all) {
        double hard = metal.totalMass() * (100 - metal.weightPercent(Element.C) - metal.weightPercent(Element.S) - metal.weightPercent(Element.P) - metal.weightPercent(Element.SI)) / 100;
        return hard > 0.5 * all.totalMass();
    }

    /** 炼钢炉收的金属料，每件带进去的成分；不是金属料返回 null。矿石、石灰另算。 */
    @Nullable
    public static Mixture charge(ItemStack stack) {
        if (stack.isEmpty()) return null;
        Mixture iron = IronworksModule.ironCharge(stack);
        if (iron != null && !stack.has(com.trtr.electric.ElectricModule.PLATING.get())) return iron;
        if (iron == null && keeps(stack) != null) return null;
        Mixture metal = metal(stack);
        return metal.isEmpty() ? null : IronworksModule.freeCarbon(metal);
    }

    /** 大半是铁的料，转炉拿来当冷料的；铜锭、锡锭不算。不是返回 null。 */
    @Nullable
    public static Mixture ironCharge(ItemStack stack) {
        Mixture piece = charge(stack);
        return piece != null && IronProperties.metalWeightPercent(piece, Element.FE) >= 50 ? piece : null;
    }

    /** 池子还装不装得下这一件。容量按铁记；别的金属也占地方，留半成的余量给带进去的那一点。 */
    public static boolean fits(Mixture bath, Mixture piece, double capacityFeMol) {
        double iron = IronProperties.ironMol(bath) + IronProperties.ironMol(piece);
        return iron <= capacityFeMol + 1e-6 && iron + others(bath) + others(piece) <= 1.05 * capacityFeMol;
    }

    private static final java.util.Set<Element> DISSOLVED = java.util.Set.of(Element.FE, Element.C, Element.SI, Element.P, Element.S, Element.MN, Element.V);

    private static double others(Mixture metal) {
        return IronProperties.metalPart(metal).filter(substance -> substance.formula().atoms().size() == 1 && java.util.Collections.disjoint(substance.formula().atoms().keySet(), DISSOLVED)).totalMoles();
    }

    /** 为什么不当废铁收（语言键后缀）：机器要先拆开，工具还好用。收的返回 null。 */
    @Nullable
    private static String keeps(ItemStack stack) {
        if (stack.getItem() instanceof BlockItem && !Assembly.parts(stack).isEmpty()) return "take_apart";
        return stack.isDamageableItem() && stack.getDamageValue() < WORN_OUT * stack.getMaxDamage() ? "still_good" : null;
    }

    /** 拿着机器、还好用的工具来喂炉子：不收，该说的话。别的返回 null。 */
    @Nullable
    public static Component refusal(ItemStack stack) {
        String why = IronworksModule.ironCharge(stack) == null ? keeps(stack) : null;
        return why == null || IronProperties.ironMol(metal(stack)) < 1 ? null : Component.translatable("message.trtr.scrap." + why);
    }

    /** 池子里的锌沸腾着跑掉（{@link com.trtr.process.Steelmaking#zincFume}，熔池自己的一秒里已经扣了），出来烧成一股白烟。 */
    public static void smoke(@Nullable Level level, BlockPos pos, double zinc) {
        if (zinc > 0 && level instanceof ServerLevel server) {
            Atmosphere.release(server, pos, LeadSilverSubstances.ZINC_OXIDE, zinc);
            server.sendParticles(ParticleTypes.WHITE_ASH, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 30, 0.6, 0.8, 0.6, 0.02);
            server.sendParticles(ParticleTypes.CLOUD, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0.02);
        }
    }

    /** 一埚、一池里的锌跑掉一秒的份，冒一股白烟；返回剩下的。 */
    public static Mixture fume(@Nullable Level level, BlockPos pos, Mixture bath) {
        double zinc = com.trtr.process.Steelmaking.zincFume(bath);
        smoke(level, pos, zinc);
        return zinc <= 0 ? bath : bath.plus(LeadSilverSubstances.ZINC, -zinc);
    }

    // ---- 分拣

    /** 看着、碰着、蹭着分得出来的几堆。分不出来的（含铜的钢）不在这里，也没有第五堆。 */
    public enum Pile {
        /** 吸得牢，火花里没有合金的记号：平炉随便吃。 */
        IRON,
        /** 吸得牢，火花上有记号：留给坩埚钢炉、电弧炉。 */
        ALLOY,
        /** 面上看得见镀层：先退锡、退锌。 */
        COATED,
        /** 不吸的：铜、锡、铝，和不锈钢、高锰钢。 */
        OTHER
    }

    public static Pile pile(ItemStack stack) {
        Mixture metal = metal(stack);
        if (Residuals.pull(metal) != Pull.STRONG) return Pile.OTHER;
        if (stack.has(com.trtr.electric.ElectricModule.PLATING.get()) || stack.is(com.trtr.life.Provisions.TINPLATE.get()) || stack.is(com.trtr.life.Provisions.TIN_CAN.get())) return Pile.COATED;
        for (Sign sign : Sign.values()) if (sign.in(metal)) return Pile.ALLOY;
        return Pile.IRON;
    }

    /** 摆在仓库里等着分的：标签 trtr:scrap 里的碎铁、碎铜，和用废了的铁器。贴着哪一炉标签的钢样不算，那是主人留着看的。 */
    public static boolean isRefuse(ItemStack stack) {
        if (stack.isEmpty() || stack.has(com.trtr.knowledge.KnowledgeModule.SAMPLED.get())) return false;
        if (stack.is(SteelModule.SCRAP)) return !stack.is(com.trtr.TRTRItems.CRUDE_COPPER.get()) || stack.has(net.minecraft.core.component.DataComponents.ITEM_NAME);
        return stack.isDamageableItem() && keeps(stack) == null && charge(stack) != null;
    }

    /** 拿磁铁碰一碰：牢、轻轻地、一点不吸。不是金属返回 false。 */
    public static boolean touch(Level level, Player player, ItemStack piece) {
        Mixture metal = metal(piece);
        if (metal.isEmpty()) return false;
        if (level.isClientSide()) return true;
        Pull pull = Residuals.pull(metal);
        player.displayClientMessage(Component.translatable("message.trtr.magnet." + pull.key()), true);
        level.playSound(null, player.blockPosition(), pull == Pull.NONE ? SoundEvents.WOOL_PLACE : SoundEvents.CHAIN_PLACE, SoundSource.PLAYERS, 0.5F, pull == Pull.STRONG ? 1.4F : 1);
        return true;
    }

    /** 在砂轮上蹭一下：主火花看碳，线上的记号看合金。 */
    public static boolean spark(Level level, BlockPos wheel, Player player, ItemStack piece) {
        Mixture metal = metal(piece);
        if (metal.isEmpty()) return false;
        if (!(level instanceof ServerLevel server)) return true;
        Stream stream = Residuals.stream(metal);
        MutableComponent seen = Component.translatable("message.trtr.spark." + stream.key());
        java.util.Set<Sign> signs = java.util.EnumSet.noneOf(Sign.class);
        if (stream != Stream.NONE) {
            for (Sign sign : Sign.values()) {
                if (!sign.in(metal)) continue;
                signs.add(sign);
                seen.append(Component.translatable("message.trtr.spark.sign." + sign.key()));
            }
        }
        player.displayClientMessage(seen, true);
        if (!(player instanceof net.neoforged.neoforge.common.util.FakePlayer)) com.trtr.settler.Mastery.grant(server, player.getUUID(), ScrapSorterJob.ID);
        level.playSound(null, wheel, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.6F, 1.4F);
        if (stream == Stream.NONE) return true;
        // Off the near rim and away to the right, a little towards whoever holds the piece: the whole length is in his sight.
        Vec3 facing = Vec3.atCenterOf(wheel).subtract(player.position()).multiply(1, 0, 1);
        facing = facing.lengthSqr() < 1e-4 ? new Vec3(0, 0, -1) : facing.normalize();
        Vec3 right = new Vec3(-facing.z, 0, facing.x), away = right.scale(0.94).subtract(facing.scale(0.34));
        Vec3 from = Vec3.atCenterOf(wheel).add(0, 0.3, 0).subtract(facing.scale(0.45)).add(right.scale(0.1));
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayersTrackingChunk(server, new net.minecraft.world.level.ChunkPos(wheel),
                SparkPayload.of(from, Math.atan2(away.z, away.x), stream, signs));
        return true;
    }

    // ---- 镀锡铁

    /** 铁板蘸了锡：铁还是那块铁，多了一层锡。做成罐头盒也是。 */
    public static ItemStack tinned(ItemStack plate, ItemStack made, Mixture tin) {
        return Compositions.with(made.getItem(), Compositions.of(plate).plusAll(tin.atTemperature(com.trtr.chem.Heat.AMBIENT_K))).copyWithCount(made.getCount());
    }

    /** 合成的时候把镀锡铁的成分交给罐头盒：几张板分成几只。 */
    public static void canned(ItemStack made, net.minecraft.world.item.crafting.CraftingInput input) {
        if (!made.is(com.trtr.life.Provisions.TIN_CAN.get())) return;
        Mixture plates = input.items().stream().filter(stack -> stack.has(com.trtr.TRTRComponents.COMPOSITION.get()) && stack.is(com.trtr.life.Provisions.TINPLATE.get()))
                .map(Compositions::of).reduce(Mixture.empty(com.trtr.chem.Heat.AMBIENT_K), Mixture::plusAll);
        if (!plates.isEmpty()) made.set(com.trtr.TRTRComponents.COMPOSITION.get(), com.trtr.component.Composition.of(plates.scaled(1.0 / made.getCount())));
    }

    /** 没有记录的镀锡铁（旧存档的）：一块铁板，一层锡。 */
    @Nullable
    static Mixture usualTinplate(ItemStack stack) {
        double plates = stack.is(com.trtr.life.Provisions.TINPLATE.get()) ? 1 : stack.is(com.trtr.life.Provisions.TIN_CAN.get()) ? 1 / 3.0 : 0;
        return plates == 0 ? null : Workpieces.wroughtIron(10 * plates).plus(com.trtr.chem.TRTRSubstances.TIN, com.trtr.life.Provisions.TIN_PER_DIP * plates);
    }

    /** 热碱水要这么浓（mol/L）、这么热才咬得动锡。 */
    private static final double CAUSTIC = 1, CAUSTIC_K = 340;

    /**
     * 退锡：镀锡铁在热烧碱里煮，锡化成锡酸钠进水里，铁不动（二十世纪初收罐头盒的厂子）。水里的锡加酸沉出来，是能下炉的氧化锡。
     * 返回要对玩家说的话；这不是镀锡铁、这不是装着碱的容器返回 null。
     */
    @Nullable
    public static Component detin(Player player, com.trtr.fluid.VesselBlockEntity vessel, ItemStack held) {
        if (!held.is(com.trtr.life.Provisions.TINPLATE.get()) && !held.is(com.trtr.life.Provisions.TIN_CAN.get())) return null;
        com.trtr.chem.Solution liquor = vessel.solution();
        double lye = liquor.solutes().amountOf(com.trtr.chem.FluidSubstances.SODIUM_HYDROXIDE);
        if (lye <= 0) return null;
        if (liquor.concentration(com.trtr.chem.FluidSubstances.SODIUM_HYDROXIDE) < CAUSTIC) return Component.translatable("message.trtr.detin.weak");
        if (liquor.temperatureK() < CAUSTIC_K) return Component.translatable("message.trtr.detin.cold");
        Mixture piece = Compositions.of(held);
        double tin = piece.amountOf(com.trtr.chem.TRTRSubstances.TIN);
        int count = tin <= 0 ? 0 : Math.min(held.getCount(), (int) Math.floor(lye / (2 * tin) + 1e-9));
        if (count <= 0) return Component.translatable("message.trtr.detin.weak");
        ItemStack bare = new ItemStack(held.is(com.trtr.life.Provisions.TINPLATE.get()) ? ForgeModule.IRON_PLATE.get() : ForgeModule.IRON_SCRAP.get(), count);
        Workpieces.setComposition(bare, piece.plus(com.trtr.chem.TRTRSubstances.TIN, -tin));
        held.shrink(count);
        com.trtr.crafting.KnappingMenu.give(player, bare);
        double gone = tin * count;
        vessel.setSolution(liquor.withSolutes(liquor.solutes().plus(com.trtr.chem.FluidSubstances.SODIUM_HYDROXIDE, -2 * gone).plus(com.trtr.chem.TinChemistry.SODIUM_STANNATE, gone)));
        if (vessel.getLevel() instanceof ServerLevel server) {
            Atmosphere.release(server, vessel.getBlockPos(), com.trtr.chem.TRTRSubstances.HYDROGEN, 2 * gone);
            com.trtr.integration.ReactionWatch.near(server, vessel.getBlockPos(), com.trtr.chem.TinChemistry.DETINNING);
            server.playSound(null, vessel.getBlockPos(), SoundEvents.BUBBLE_COLUMN_UPWARDS_AMBIENT, SoundSource.BLOCKS, 0.8F, 1.2F);
        }
        return Component.translatable("message.trtr.detin.done", count);
    }

    private Scrap() {}
}
