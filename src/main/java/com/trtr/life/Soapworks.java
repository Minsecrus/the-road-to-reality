package com.trtr.life;

import java.util.function.Supplier;

import com.trtr.TRTR;
import com.trtr.TRTRItems;
import com.trtr.chem.Fats;
import com.trtr.chem.Heat;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.fluid.VesselBlockEntity;
import com.trtr.knowledge.Notebook;
import com.trtr.module.Module;
import com.trtr.process.Culture;
import com.trtr.process.Saponification;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;

/**
 * 制皂和肥皂的用处（docs/020「制皂」）。皂化的规律在 {@link Saponification}，物质在 {@link Fats}；
 * 做皂不另起炉灶，就在炻缸（{@code STONEWARE_VAT}）里：倒水，丢草木灰和石灰（苛化成钾碱液，共用的反应），
 * 或者丢纯碱和石灰（烧碱），再丢几件油脂，底下生火。
 *
 * <p>油脂要先化开才溶得进碱液，所以火非生不可；皂化每高十度快一倍，烧开的一锅四五个钟头。煮透了撒一把盐，
 * 皂粒结出来浮着，空手从缸里捞（容器本来就能空手刮底渣）。剩下的是下脚水：甘油、多余的碱、盐。
 *
 * <p>肥皂的用处走同一个"脏"：缸、手、伤口上的菌数就是 {@link Culture} 起头时的杂菌数。洗得越干净，
 * 下一缸酒、下一缸奶酪的杂菌就越少。居民的卫生归"人与货"，这里只给出接口 {@link Hygiene#germs}。
 */
@Module
@net.neoforged.fml.common.EventBusSubscriber(modid = TRTR.MODID)
public final class Soapworks {
    private static final DeferredRegister<AttachmentType<?>> ATTACHMENTS = DeferredRegister.create(NeoForgeRegistries.ATTACHMENT_TYPES, TRTR.MODID);

    /** 一块皂多少 mol：硬脂酸钠 0.125 mol 合 38 g，一块家做的皂；一件油脂皂化出六块。 */
    public static final double SOAP_MOL = 0.125;
    /** 一块皂多少克。洗一回用掉的皂超过一块，就要两块。 */
    public static final double SOAP_GRAMS = 38;

    public static final DeferredItem<Item> SOAP = TRTRItems.ITEMS.registerItem("soap", Item::new);

    /** 上回洗手是第几天（土地的钟）。没洗过的很久以前。 */
    public static final Supplier<AttachmentType<Double>> WASHED_DAY = ATTACHMENTS.register("washed_day",
            () -> AttachmentType.<Double>builder(() -> Hygiene.LONG_AGO).serialize(com.mojang.serialization.Codec.DOUBLE).build());

    /** 没记成分的一块皂：牛脂加烧碱做的硬皂。 */
    public static Mixture plain() {
        return Mixture.of(Heat.AMBIENT_K, Fats.SODIUM_STEARATE, SOAP_MOL);
    }

    /** 底渣里皂占了一多半，就刮得出皂来。 */
    private static boolean soapy(Mixture sediment) {
        return Fats.soapIn(sediment).totalMoles() > sediment.totalMoles() / 2;
    }

    /** 盐撒过了头：锅底有皂粒，却叫多出来的盐埋住了，空手刮出来的是杂晶不是肥皂。 */
    public static boolean oversalted(Mixture sediment) {
        return !Fats.soapIn(sediment).isEmpty()
                && sediment.amountOf(com.trtr.chem.FluidSubstances.SODIUM_CHLORIDE) > 1e-6
                && !soapy(sediment);
    }

    public static void init(IEventBus modBus) {
        ATTACHMENTS.register(modBus);
        Fats.bootstrap();
        Compositions.registerDefault(stack -> stack.is(SOAP.get()) ? plain() : null);
        VesselBlockEntity.registerSlow(Saponification::step);
        VesselBlockEntity.registerMixedForm(Soapworks::soapy, SOAP, SOAP_MOL, plain());
        Notebook.registerReactions(Saponification.all());
    }

    // ---- 这块皂好不好：只能看和尝

    /** 一块皂的样子：碱多了舌尖发辣，油多了手上发黏，配准了滑而不腻。 */
    public static String feel(ItemStack stack) {
        Mixture soap = Compositions.of(stack);
        return Saponification.caustic(soap) ? "caustic" : Saponification.greasy(soap) ? "greasy" : "good";
    }

    @net.neoforged.bus.api.SubscribeEvent
    public static void onTooltip(net.neoforged.neoforge.event.entity.player.ItemTooltipEvent event) {
        if (!event.getItemStack().is(SOAP.get())) return;
        event.getToolTip().add(Component.translatable("sense.trtr.soap." + feel(event.getItemStack())).withStyle(ChatFormatting.GRAY));
    }

    // ---- 洗

    /**
     * 手上的脏（{@link Culture} 的杂菌数，每毫升取对数）。洗一次干净，干一天活又脏回去。
     * 别的模块要居民、伤口的卫生，问 {@link #germs}，别自己另记一套。
     */
    public static final class Hygiene {
        static final double LONG_AGO = -1000;
        /** 洗一回手和胳膊用多少水，L。 */
        public static final double WASH_LITRES = 2;
        /** 刷一口缸连涮的水，L。 */
        public static final double CROCK_LITRES = 20;
        /** 打过肥皂的手：比烫过的缸还差一个数量级，手本来就带菌。 */
        public static final double WASHED = Culture.SCALDED + 1;
        /** 干这么多天活，手就脏回原样。 */
        public static final double DIRTY_IN_DAYS = 1;

        /** 上回洗手过了 days 天，手上这会儿有多少菌。玩家和居民共用同一条律。 */
        public static double germs(double daysSinceWashed) {
            return Math.clamp(WASHED + Math.max(0, daysSinceWashed) / DIRTY_IN_DAYS * (Culture.DIRTY - WASHED), WASHED, Culture.DIRTY);
        }

        /** 手上这会儿有多少菌：上回洗到现在，一天里从洗净涨回脏。 */
        public static double germs(net.minecraft.world.entity.player.Player player) {
            return germs(today(player.level()) - player.getData(WASHED_DAY.get()));
        }

        /** 洗干净了没有。 */
        public static boolean clean(double germs) {
            return germs <= (WASHED + Culture.DIRTY) / 2;
        }

        /** 洗了手。 */
        public static void washed(net.minecraft.world.entity.player.Player player) {
            player.setData(WASHED_DAY.get(), today(player.level()));
        }

        public static double today(net.minecraft.world.level.Level level) {
            return level.getDayTime() / (double) com.trtr.process.Freshness.TICKS_PER_DAY;
        }

        /** 这么多升这么硬的水，洗一回要几块皂。硬水先得把钙全夺下来才起泡，所以石灰岩地方洗一回要两块。 */
        public static int cakes(double litres, double hardness) {
            return Math.max(1, (int) Math.ceil(Saponification.soapGrams(litres, hardness) / SOAP_GRAMS));
        }

        private Hygiene() {}
    }

    /** 这口水有多硬（{@code water.Waters} 和 {@code WaterQuality} 的接口）：没有水的地方按一般的河水。 */
    public static double hardness(net.minecraft.server.level.ServerLevel level, net.minecraft.core.BlockPos pos) {
        com.trtr.chem.Solution here = com.trtr.water.Waters.sample(level, pos);
        return here.waterMb() <= 0 ? com.trtr.process.WaterQuality.usualHardness() : com.trtr.process.WaterQuality.hardness(here);
    }

    /**
     * 拿肥皂对着水右键：洗手。硬水里钙先把皂夺走结成垢，夺完了才起泡，所以同样洗一次，石灰岩地方的井水要多费几格皂
     * （{@link Saponification#soapGrams}）。
     */
    @net.neoforged.bus.api.SubscribeEvent
    public static void onWash(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.RightClickBlock event) {
        ItemStack held = event.getItemStack();
        if (!held.is(SOAP.get()) || !(event.getLevel() instanceof net.minecraft.server.level.ServerLevel level)) return;
        net.minecraft.core.BlockPos pos = event.getPos();
        if (!level.getFluidState(pos).is(net.minecraft.tags.FluidTags.WATER)) return;
        event.setCanceled(true);
        var player = event.getEntity();
        double hard = hardness(level, pos);
        boolean caustic = Saponification.caustic(Compositions.of(held));
        if (Saponification.greasy(Compositions.of(held))) {
            player.displayClientMessage(Component.translatable("message.trtr.soap_greasy"), true);
            return;
        }
        int cakes = Hygiene.cakes(Hygiene.WASH_LITRES, hard);
        if (held.getCount() < cakes) {
            player.displayClientMessage(Component.translatable("message.trtr.soap_hard_water", cakes), true);
            return;
        }
        held.consume(cakes, player);
        Hygiene.washed(player);
        if (caustic) {
            player.hurt(level.damageSources().generic(), CAUSTIC_HURT);
            player.displayClientMessage(Component.translatable("message.trtr.soap_caustic"), true);
        } else {
            player.displayClientMessage(Component.translatable("message.trtr.washed_hands"), true);
        }
        level.playSound(null, pos, net.minecraft.sounds.SoundEvents.BUCKET_FILL, net.minecraft.sounds.SoundSource.PLAYERS, 0.6F, 1.3F);
    }

    /** 碱多了的皂洗一次辣掉多少血。 */
    public static final float CAUSTIC_HURT = 1;

    private Soapworks() {}
}
