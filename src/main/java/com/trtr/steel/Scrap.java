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
import net.minecraft.core.particles.DustParticleOptions;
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
        boolean tungsten = false;
        if (stream != Stream.NONE) {
            for (Sign sign : Sign.values()) {
                if (!sign.in(metal)) continue;
                tungsten |= sign == Sign.TUNGSTEN;
                seen.append(Component.translatable("message.trtr.spark.sign." + sign.key()));
            }
        }
        player.displayClientMessage(seen, true);
        level.playSound(null, wheel, SoundEvents.GRINDSTONE_USE, SoundSource.BLOCKS, 0.6F, 1.4F);
        if (stream == Stream.NONE) return true;
        Vec3 from = Vec3.atCenterOf(wheel).add(0, 0.5, 0), toward = player.getLookAngle();
        int color = tungsten ? 0xB03018 : stream.color;
        DustParticleOptions line = new DustParticleOptions(Vec3.fromRGB24(color).toVector3f(), 0.6F);
        double reach = stream == Stream.CAST || tungsten || Sign.CHROMIUM.in(metal) ? 0.7 : 1.5;
        for (int i = 1; i <= 12; i++) {
            Vec3 at = from.subtract(toward.scale(-reach * i / 12)).add(0, -0.05 * i * i / 12.0, 0);
            server.sendParticles(line, at.x, at.y, at.z, tungsten ? 1 : 2, 0.05, 0.05, 0.05, 0);
        }
        int bursts = switch (stream) {
            case FORKED -> 4;
            case BURSTING -> 16;
            case CAST -> 10;
            default -> 1;
        };
        Vec3 end = from.add(toward.scale(reach));
        server.sendParticles(ParticleTypes.ELECTRIC_SPARK, end.x, end.y, end.z, tungsten ? 1 : bursts, 0.15, 0.15, 0.15, 0.1);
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
