package com.trtr.life;

import com.trtr.TRTR;
import com.trtr.crafting.KnappingMenu;
import com.trtr.process.ChronicLoad;
import com.trtr.process.ProtectionRules.Hazard;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.TickTask;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShearsItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.BabyEntitySpawnEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/** {@link LifeGaps} 的事件接线。 */
@EventBusSubscriber(modid = TRTR.MODID)
public final class LifeGapEvents {
    /** 打草掉新作物种子的概率。 */
    public static final float SEED_CHANCE = 0.05F;
    public static final int COLD_CHECK_TICKS = 100;

    private static void add(BlockDropsEvent event, Item item) {
        BlockPos pos = event.getPos();
        event.getDrops().add(new ItemEntity(event.getLevel(), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, new ItemStack(item)));
    }

    /** 打草得种子：湿地、河边是稻，暖区是棉，其余是黍、油菜、芝麻、甜菜。铁帽、红土里挖得到赭石。 */
    @SubscribeEvent
    public static void onDrops(BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof Player player) || player.isCreative()) return;
        ServerLevel level = event.getLevel();
        BlockState state = event.getState();
        String id = BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath();
        if ((id.equals("gossan") || id.equals("laterite")) && level.random.nextFloat() < 0.25F) {
            add(event, LifeModule.OCHRE.get());
        }
        boolean grass = state.is(Blocks.SHORT_GRASS) || state.is(Blocks.TALL_GRASS) || state.is(Blocks.FERN) || state.is(Blocks.LARGE_FERN);
        if (!grass || event.getTool().getItem() instanceof ShearsItem || level.random.nextFloat() >= SEED_CHANCE) return;
        var biome = level.getBiome(event.getPos());
        if (biome.is(BiomeTags.IS_RIVER) || biome.is(net.neoforged.neoforge.common.Tags.Biomes.IS_SWAMP) || biome.is(BiomeTags.IS_JUNGLE)) {
            add(event, LifeGaps.RICE.get());
        } else if (LifeGaps.CottonCropBlock.warm(level, event.getPos()) && level.random.nextBoolean()) {
            add(event, LifeGaps.COTTON_SEEDS.get());
        } else {
            Item[] seeds = {LifeGaps.MILLET.get(), LifeGaps.RAPESEED.get(), LifeGaps.SESAME.get(), LifeGaps.SUGAR_BEET.get()};
            add(event, seeds[level.random.nextInt(seeds.length)]);
        }
    }

    /** 圈里有盐块：这一对牲畜的繁殖冷却减半（原版在事件之后才写 6000，所以推到下一刻改）。 */
    @SubscribeEvent
    public static void onBaby(BabyEntitySpawnEvent event) {
        Mob a = event.getParentA(), b = event.getParentB();
        if (!(a.level() instanceof ServerLevel level) || !(a instanceof Animal first) || !(b instanceof Animal second)) return;
        int r = LifeGaps.SALT_LICK_RANGE;
        boolean lick = false;
        for (BlockPos pos : BlockPos.betweenClosed(a.blockPosition().offset(-r, -2, -r), a.blockPosition().offset(r, 2, r))) {
            if (level.getBlockState(pos).is(LifeGaps.SALT_LICK.get())) {
                lick = true;
                break;
            }
        }
        if (!lick) return;
        var server = level.getServer();
        server.tell(new TickTask(server.getTickCount() + 1, () -> {
            if (first.isAlive() && first.getAge() > LifeGaps.SALTED_BREEDING_COOLDOWN) first.setAge(LifeGaps.SALTED_BREEDING_COOLDOWN);
            if (second.isAlive() && second.getAge() > LifeGaps.SALTED_BREEDING_COOLDOWN) second.setAge(LifeGaps.SALTED_BREEDING_COOLDOWN);
        }));
    }

    private static boolean warmlyDressed(Player player) {
        for (EquipmentSlot slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            ItemStack worn = player.getItemBySlot(slot);
            if (worn.is(Items.LEATHER_HELMET) || worn.is(Items.LEATHER_CHESTPLATE) || worn.is(Items.LEATHER_LEGGINGS)
                    || worn.is(Items.LEATHER_BOOTS) || worn.is(LifeModule.THICK_BOOTS.get())) {
                return true;
            }
        }
        return false;
    }

    /** 寒冷群系减速（docs/020 衣与防护）：露天站在会下雪的地方而没穿皮衣皮靴，走得慢；穿一件就免。 */
    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        Player player = event.getEntity();
        if (player.level().isClientSide() || player.tickCount % COLD_CHECK_TICKS != 0 || player.isCreative() || player.isSpectator()) return;
        BlockPos pos = player.blockPosition();
        if (com.trtr.compat.api.Climate.isFreezing(player.level(), pos) && player.level().canSeeSky(pos) && !warmlyDressed(player)) {
            player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, COLD_CHECK_TICKS + 20, 0, true, false));
        }
    }

    /** 吃完封存的肉还缸；铅釉的缸溶出铅。 */
    @SubscribeEvent
    public static void onEaten(LivingEntityUseItemEvent.Finish event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !event.getItem().is(LifeGaps.POTTED_MEAT.get())) return;
        String glaze = event.getItem().get(com.trtr.lime.LimeModule.GLAZE.get());
        ItemStack crock = new ItemStack(com.trtr.lime.LimeModule.CROCK.get());
        if (glaze != null) crock.set(com.trtr.lime.LimeModule.GLAZE.get(), glaze);
        com.trtr.process.Fusing.Fit fit = com.trtr.clay.Glazing.fit(event.getItem());
        com.trtr.clay.Clays.with(crock, com.trtr.clay.Clays.body(event.getItem()));
        KnappingMenu.give(player, crock);
        if ("lead".equals(glaze)) {
            com.trtr.leadsilver.Toxicity.add(player, ChronicLoad.Kind.LEAD, LifeGaps.LEAD_PER_POTTED_MEAL * (fit == com.trtr.process.Fusing.Fit.SOUND ? 1 : 3)); // the fat gets in behind a broken glaze
        }
    }

    /** 织石棉布扬起的粉尘：没戴口罩的咳一阵（虚弱一分钟）。 */
    @SubscribeEvent
    public static void onCrafted(PlayerEvent.ItemCraftedEvent event) {
        Player player = event.getEntity();
        if (player.level().isClientSide() || !event.getCrafting().is(LifeGaps.ASBESTOS_CLOTH.get())) return;
        if (Protection.reduces(player, Hazard.DUST) <= 0) {
            player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 1200, 0));
            player.displayClientMessage(Component.translatable("message.trtr.asbestos_dust"), true);
        } else {
            Protection.wear(player, Hazard.DUST);
        }
    }

    private LifeGapEvents() {}
}
