package com.trtr.clay;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.trtr.chem.Element;
import com.trtr.chem.MaterialProperties;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.fit.Assembly;
import com.trtr.fluid.VesselKind;
import com.trtr.ironworks.Castings;
import com.trtr.lime.LimeModule;
import com.trtr.process.Fusing;
import com.trtr.process.Fusing.Fit;
import com.trtr.process.GlassRules;
import com.trtr.process.LimeRules.Glaze;
import com.trtr.process.MaterialCompatibility.Material;
import com.trtr.process.Soundness;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.core.component.DataComponents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.TagKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import org.jetbrains.annotations.Nullable;

/** 釉挂在坯上、搪瓷挂在铁上，合不合由 {@link Fusing} 定；裂了、剥了以后装东西是什么样，也在这里。 */
public final class Glazing {
    /** 能磨成搪瓷釉的玻璃器。 */
    public static final TagKey<Item> ENAMEL_GLASS = TagKey.create(Registries.ITEM, ResourceLocation.fromNamespaceAndPath(com.trtr.TRTR.MODID, "enamel_glass"));
    /** 搪瓷烧得上去的温度：八百二三十摄氏度，釉粉化开，铁还没塌。 */
    public static final double FUSES_K = 1100;
    /** 一层搪瓷经得起多少分的腐蚀（{@link com.trtr.process.Corrosion}）：碱慢慢啃，啃穿了露出铁。 */
    public static final int THICKNESS = 60;

    /**
     * 铁壳上的一层搪瓷。glass、shell 是玻璃和铁壳的膨胀，1e-6/K；seamed 铁板里有夹层，烧的时候里头的气把瓷顶起来；left 还剩多厚。
     */
    public record Enamel(double glass, double shell, boolean seamed, int left) {
        public static final Codec<Enamel> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.DOUBLE.fieldOf("glass").forGetter(Enamel::glass), Codec.DOUBLE.fieldOf("shell").forGetter(Enamel::shell),
                Codec.BOOL.optionalFieldOf("seamed", false).forGetter(Enamel::seamed), Codec.INT.optionalFieldOf("left", THICKNESS).forGetter(Enamel::left)).apply(instance, Enamel::new));

        public Fit fit() {
            return seamed || left <= 0 ? Fit.FLAKED : Fusing.coat(glass, shell);
        }

        public boolean sound() {
            return fit() == Fit.SOUND;
        }

        public Enamel eaten(int points) {
            return new Enamel(glass, shell, seamed, Math.max(0, left - points));
        }
    }

    // ---- 釉

    @Nullable
    private static Glaze glaze(ItemStack stack) {
        return stack.is(com.trtr.fluid.FluidModule.item(VesselKind.GLAZED_JAR)) || stack.is(com.trtr.fluid.FluidModule.UNFIRED_GLAZED_JAR.get()) ? Glaze.ASH : LimeModule.glazeOf(stack);
    }

    /** 这件上了釉的陶器，釉和坯合不合；没上釉返回 null。没烧的说的是烧成以后。 */
    @Nullable
    public static Fit fit(ItemStack stack) {
        Glaze glaze = glaze(stack);
        return glaze == null ? null : Fusing.glaze(glaze, Clays.body(stack));
    }

    // ---- 容器的壁

    /** 玻璃曲颈甑的壁材：含硼不少于 1%（重量）为硼硅玻璃，否则为普通玻璃。 */
    public static Material glassWall(Mixture glass) {
        return glass.weightPercent(Element.B) >= 1.0 ? Material.BOROSILICATE : Material.GLASS;
    }

    /** 此刻贴着液体的是什么：搪瓷剥了露出铁，釉裂了的罐子和素陶一样渗，玻璃曲颈甑按成分定普通玻璃或硼硅玻璃。 */
    public static Material wall(VesselKind kind, DataComponentMap components) {
        if (kind == VesselKind.ENAMELLED_TANK) {
            Enamel enamel = components.get(ClayModule.ENAMEL.get());
            return enamel == null || enamel.sound() ? kind.material() : Material.IRON;
        }
        if (kind == VesselKind.RETORT) {
            com.trtr.component.Composition comp = components.get(com.trtr.TRTRComponents.COMPOSITION.get());
            if (comp != null) {
                Mixture mix = comp.toMixture();
                if (mix.weightPercent(Element.SI) > 0) return glassWall(mix);
            }
        }
        return kind == VesselKind.GLAZED_JAR && jar(components) != Fit.SOUND ? Material.EARTHENWARE : kind.material();
    }

    /** 釉陶罐的釉。 */
    public static Fit jar(DataComponentMap components) {
        com.trtr.process.ClayBody body = components.get(ClayModule.BODY.get());
        return body == null ? Fit.SOUND : Fusing.glaze(Glaze.ASH, body);
    }

    /** 渗水是平常素陶的几倍。 */
    public static double seepage(VesselKind kind, DataComponentMap components) {
        double body = components.getOrDefault(ClayModule.BODY.get(), com.trtr.process.ClayBody.USUAL).seepage();
        return kind == VesselKind.GLAZED_JAR ? body * Fusing.leaks(jar(components)) : body;
    }

    // ---- 搪瓷

    /** 合成的时候把玻璃的成分交给釉浆，把釉浆和铁罐的交给没烧的搪瓷罐。 */
    public static void mix(ItemStack made, CraftingInput input) {
        if (made.is(ClayModule.ENAMEL_SLIP.get())) {
            for (ItemStack stack : input.items()) {
                if (stack.is(ENAMEL_GLASS) && stack.has(com.trtr.TRTRComponents.COMPOSITION.get())) {
                    made.set(com.trtr.TRTRComponents.COMPOSITION.get(), com.trtr.component.Composition.of(Compositions.of(stack).scaled(1.0 / made.getCount())));
                }
            }
        } else if (made.is(ClayModule.UNFIRED_ENAMELLED_TANK.get())) {
            double glass = 0, shell = 12;
            int slips = 0;
            boolean seamed = false;
            for (ItemStack stack : input.items()) {
                if (stack.is(ClayModule.ENAMEL_SLIP.get())) {
                    glass += glassOf(stack);
                    slips++;
                } else if (!stack.isEmpty()) {
                    Enamel old = stack.get(ClayModule.ENAMEL.get());
                    if (old != null) {
                        shell = old.shell();
                        seamed = old.seamed();
                        continue;
                    }
                    shell = shell(stack);
                    seamed = Assembly.parts(stack).stream().anyMatch(plate -> Castings.flaw(plate).voids() >= Soundness.SOUND);
                }
            }
            made.set(ClayModule.ENAMEL.get(), new Enamel(tenths(slips == 0 ? Fusing.glass(GlassRules.GlassType.POTASH_LIME) : glass / slips), tenths(shell), seamed, THICKNESS));
        } else if (made.is(com.trtr.fluid.FluidModule.item(VesselKind.RETORT))) {
            for (ItemStack stack : input.items()) {
                if (stack.is(LimeModule.GLASS_RETORT.get()) && stack.has(com.trtr.TRTRComponents.COMPOSITION.get())) {
                    made.set(com.trtr.TRTRComponents.COMPOSITION.get(), stack.get(com.trtr.TRTRComponents.COMPOSITION.get()));
                    break;
                }
            }
        }
    }

    private static double tenths(double value) {
        return Math.round(value * 10) / 10.0;
    }

    /** 釉浆里那种玻璃的膨胀。 */
    public static double glassOf(ItemStack slip) {
        Mixture glass = Compositions.of(slip);
        return glass.isEmpty() || glass.weightPercent(Element.SI) <= 0 ? Fusing.glass(GlassRules.GlassType.POTASH_LIME) : MaterialProperties.glassExpansion(glass);
    }

    /** 罐壳的膨胀：拼罐子的铁板。没记用料的是普通的铁。 */
    private static double shell(ItemStack tank) {
        Mixture plates = Assembly.parts(tank).stream().map(Compositions::of).reduce(Mixture.empty(com.trtr.chem.Heat.AMBIENT_K), Mixture::plusAll);
        return plates.weightPercent(Element.FE) < 50 ? MaterialProperties.expansion(Element.FE) : MaterialProperties.expansion(plates);
    }

    /** 陶窑规则：搪瓷罐。 */
    static ItemStack fired(ItemStack raw, double temperatureK) {
        if (temperatureK < FUSES_K) return null;
        ItemStack done = new ItemStack(com.trtr.fluid.FluidModule.item(VesselKind.ENAMELLED_TANK), raw.getCount());
        Enamel enamel = raw.get(ClayModule.ENAMEL.get());
        if (enamel != null) done.set(ClayModule.ENAMEL.get(), enamel);
        if (raw.has(DataComponents.CUSTOM_NAME)) done.set(DataComponents.CUSTOM_NAME, raw.get(DataComponents.CUSTOM_NAME));
        return done;
    }

    private Glazing() {}
}
