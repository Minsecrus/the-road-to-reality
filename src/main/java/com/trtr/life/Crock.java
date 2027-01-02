package com.trtr.life;

import com.trtr.block.Looks;
import com.trtr.crafting.KnappingMenu;
import com.trtr.fluid.Atmosphere;
import com.trtr.knowledge.KnowledgeModule;
import com.trtr.process.Culture;
import com.trtr.process.Saponification;
import com.trtr.process.Freshness;
import com.trtr.process.NotebookData.Stamp;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.ItemInteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * 酿缸（docs/020 发酵）：一口陶缸，酿酒、做奶酪都在它里面，规律在 {@link Culture}。
 *
 * <p>酒：一升水、两件大麦，缸下生火煮开（麦汁里的菌全死了，缸也烫干净了），撤火，投上一缸留下的酵母或者等空气里的野酵母，
 * 放着发。两三天到一个多星期，看有多凉。杂菌占了上风就成了醋。接满的拿玻璃瓶舀，剩下酒糟和一团酵母空手取。
 * 奶酪：四桶奶、一份盐，有上一缸的乳清就兑进去当老汤；奶不煮，所以缸要先烫：装一缸水烧开、倒掉。
 *
 * <p>用过的缸不洗就是脏的，下一缸起头就带着一万个杂菌。对着缸拿料签右键，这一缸出来的东西都系着这口缸、这一批的签。
 */
@net.neoforged.fml.common.EventBusSubscriber(modid = com.trtr.TRTR.MODID)
public final class Crock extends Block implements EntityBlock, Looks.Source {
    public enum Content implements StringRepresentable {
        EMPTY, WATER, MASH, ALE, VINEGAR, MILK, CHEESE, ROT, BRINE, PICKLE, SLIME;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final EnumProperty<Content> CONTENT = EnumProperty.create("content", Content.class);
    /** 一缸的水，份（一份 250 mL，一升）；大麦两件；奶四桶；腌菜四件。 */
    public static final int WATER = 4, BARLEY = 2, MILK = 4, GREENS = 4;
    /** 腌菜要多少盐：一缸一升卤水，盐按二到五个百分点，一份盐（{@code SodaRules.SALT_MOL}，58 g）合五个百分点。 */
    public static final int PICKLE_SALT = 1;
    /** 煮开这么多秒，麦汁、缸里的菌死光。 */
    public static final int BOIL_SECONDS = 20;
    private static final double BOILING_K = 373;
    /** 一缸酒舀两瓶，醋也是。 */
    public static final int BOTTLES = 2;
    /** 食物的钟：一游戏刻合现实的多少小时（一个游戏日当一天）。 */
    private static final double HOURS_PER_TICK = 24.0 / Freshness.TICKS_PER_DAY;
    private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 14, 14);

    public Crock(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(CONTENT, Content.EMPTY).setValue(Looks.RUNNING, false));
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(CONTENT, Looks.RUNNING);
    }

    @Override
    public BlockState look(BlockState state, BlockEntity entity) {
        return entity instanceof Pot pot ? state.setValue(CONTENT, pot.content).setValue(Looks.RUNNING, pot.working()) : state;
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return SHAPE;
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new Pot(pos, state);
    }

    @Override
    public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level.isClientSide() || type != LifeWorks.CROCK_ENTITY.get() ? null : (world, pos, at, entity) -> ((Pot) entity).tick((ServerLevel) world);
    }

    @Override
    protected ItemInteractionResult useItemOn(ItemStack stack, BlockState state, Level level, BlockPos pos, Player player, InteractionHand hand,
            BlockHitResult hit) {
        if (!(level.getBlockEntity(pos) instanceof Pot pot) || stack.isEmpty()) return ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
        if (level.isClientSide()) return ItemInteractionResult.SUCCESS;
        return pot.use((ServerLevel) level, player, hand, stack) ? ItemInteractionResult.CONSUME : ItemInteractionResult.PASS_TO_DEFAULT_BLOCK_INTERACTION;
    }

    @Override
    protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (level.isClientSide() || !(level.getBlockEntity(pos) instanceof Pot pot)) return InteractionResult.SUCCESS;
        pot.empty((ServerLevel) level, player);
        return InteractionResult.SUCCESS;
    }

    @Override
    protected float getShadeBrightness(BlockState state, BlockGetter level, BlockPos pos) {
        return com.trtr.block.OpenModel.SHADE;
    }

    /** 吃下带着杂菌的东西：轻的饿得快，重的恶心、没力气，最重的中毒。看不出来，只能凭签查是哪一缸。 */
    @net.neoforged.bus.api.SubscribeEvent
    public static void onEaten(net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent.Finish event) {
        int germs = event.getItem().getOrDefault(LifeWorks.GERMS.get(), 0);
        var eater = event.getEntity();
        if (germs <= 0 || eater.level().isClientSide()) return;
        int ticks = 20 * 60 * germs; // a minute of the food clock is an hour: sick for an hour or three
        eater.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.HUNGER, ticks, germs - 1));
        if (germs >= 2) eater.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.CONFUSION, ticks / 4));
        if (germs >= 2) eater.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WEAKNESS, ticks));
        if (germs >= 3) eater.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.POISON, 20 * 15));
    }

    /** 缸里的东西和这一缸的账。 */
    public static final class Pot extends BlockEntity {
        private Content content = Content.EMPTY;
        private int water, barley, milk, veg, bottles, boiled, number;
        private boolean salted, starter, pitched, dirty, labelled;
        /** 这一缸发到哪儿了；null 是还没起头。 */
        private Culture.Batch batch;
        private long at, started;

        public Pot(BlockPos pos, BlockState state) {
            super(LifeWorks.CROCK_ENTITY.get(), pos, state);
        }

        public Content content() {
            return content;
        }

        public Culture.Batch batch() {
            return batch;
        }

        public boolean dirty() {
            return dirty;
        }

        boolean working() {
            return batch != null && !batch.finished() && !batch.spoiled();
        }

        private Culture.Kind kind() {
            return switch (content) {
                case MILK, CHEESE, ROT -> Culture.CHEESE;
                // 缸口压住了不透气，霉长不起来；敞着的菜露在卤水面上，霉和产膜酵母占着空气的便宜。
                case BRINE, PICKLE, SLIME -> sealed() ? Culture.PICKLE : Culture.PICKLE_OPEN;
                default -> Culture.ALE;
            };
        }

        /** 缸口压住了没有：上面压着一块实心的（石头、木板、一块砖），菜就泡在卤水底下不透气。 */
        public boolean sealed() {
            return level != null && level.getBlockState(worldPosition.above()).isSolidRender(level, worldPosition.above());
        }

        boolean use(ServerLevel level, Player player, InteractionHand hand, ItemStack stack) {
            settle(level);
            boolean pail = com.trtr.fluid.WaterPails.full(stack);
            if ((content == Content.EMPTY || content == Content.WATER) && water < WATER && (pail || WaterVessels.holdsWater(stack))) {
                if (pail) {
                    player.setItemInHand(hand, com.trtr.fluid.WaterPails.emptied(stack));
                    water = WATER;
                } else if (WaterVessels.drain(player, hand)) water++;
                content = Content.WATER;
                boiled = 0;
            } else if (content == Content.WATER && water == WATER && barley < BARLEY && stack.is(LifeModule.BARLEY.get())) {
                int put = Math.min(BARLEY - barley, stack.getCount());
                stack.consume(put, player);
                barley += put;
                if (barley == BARLEY) content = Content.MASH;
                boiled = 0;
            } else if (content == Content.WATER && water == WATER && barley == 0 && veg < GREENS && stack.is(LifeWorks.PICKLING_GREENS)) {
                int put = Math.min(GREENS - veg, stack.getCount());
                stack.consume(put, player);
                veg += put;
                boiled = 0;
            } else if (content == Content.WATER && water == WATER && veg == GREENS && !salted && stack.is(LifeModule.SALT.get())
                    && stack.getCount() >= PICKLE_SALT) {
                stack.consume(PICKLE_SALT, player);
                salted = true;
                content = Content.BRINE;
                // 腌菜不接种：菜叶上本来就带着乳酸菌。手脏、缸脏带进来的杂菌照样算数。
                start(level, Culture.WILD, Math.max(dirty ? Culture.DIRTY : 2, Soapworks.Hygiene.germs(player)));
            } else if ((content == Content.EMPTY || content == Content.MILK) && batch == null && milk < MILK && MilkPails.isMilk(stack)
                    && !Perishables.spoiled(stack, level)) {
                player.setItemInHand(hand, stack.is(LifeGaps.WOODEN_MILK_BUCKET.get())
                        ? new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(
                                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(com.trtr.TRTR.MODID, "wooden_bucket")))
                        : new ItemStack(Items.BUCKET));
                milk++;
                content = Content.MILK;
            } else if (content == Content.MILK && batch == null && stack.is(LifeWorks.WHEY.get()) && !Perishables.spoiled(stack, level)) {
                stack.consume(1, player);
                starter = true;
            } else if (content == Content.MILK && batch == null && milk == MILK && stack.is(LifeModule.SALT.get())) {
                stack.consume(1, player);
                salted = true;
                start(level, starter ? Culture.PITCHED : Culture.WILD,
                        log(Culture.FRESH_MILK, Math.max(dirty ? Culture.DIRTY : Culture.SCALDED, Soapworks.Hygiene.germs(player))));
            } else if (content == Content.MASH && !pitched && stack.is(LifeWorks.YEAST.get()) && !Perishables.spoiled(stack, level)) {
                stack.consume(1, player);
                pitched = true;
                if (batch != null) batch = new Culture.Batch(Math.max(batch.good(), Culture.PITCHED), batch.bad(), batch.done());
            } else if ((content == Content.ALE && batch != null && batch.finished() || content == Content.VINEGAR) && bottles > 0
                    && stack.is(Items.GLASS_BOTTLE)) {
                stack.consume(1, player);
                bottles--;
                KnappingMenu.give(player, product(level, new ItemStack(content == Content.ALE ? LifeWorks.ALE.get() : LifeWorks.VINEGAR.get())));
                level.playSound(null, worldPosition, SoundEvents.BOTTLE_FILL, SoundSource.BLOCKS, 0.7F, 1.0F);
            } else if (dirty && stack.is(Soapworks.SOAP.get()) && !Saponification.greasy(com.trtr.component.Compositions.of(stack))) {
                // 刷缸：肥皂去掉的是同一个「脏」，和烫一遍一样，不用再烧一缸水（docs/020 制皂）。硬水里要多费一块皂。
                int cakes = Soapworks.Hygiene.cakes(Soapworks.Hygiene.CROCK_LITRES, Soapworks.hardness(level, worldPosition));
                if (stack.getCount() < cakes) {
                    player.displayClientMessage(net.minecraft.network.chat.Component.translatable("message.trtr.soap_hard_water", cakes), true);
                    return false;
                }
                stack.consume(cakes, player);
                dirty = false;
                level.playSound(null, worldPosition, SoundEvents.BUCKET_FILL, SoundSource.BLOCKS, 0.7F, 1.3F);
            } else if (stack.is(KnowledgeModule.SAMPLE_TAG.get()) && !labelled) {
                stack.consume(1, player);
                labelled = true;
            } else {
                return false;
            }
            setChanged();
            return true;
        }

        /** 空手：倒掉烫缸的水，取奶酪和乳清，取酒糟和酵母。 */
        void empty(ServerLevel level, Player player) {
            settle(level);
            if (content == Content.WATER && water == WATER && boiled >= BOIL_SECONDS) {
                dirty = false; // scalded, poured out
            } else if (content == Content.PICKLE || content == Content.SLIME) {
                if (content == Content.PICKLE) {
                    ItemStack pickles = product(level, new ItemStack(LifeWorks.PICKLES.get(), veg));
                    KnappingMenu.give(player, pickles);
                } else {
                    LifeBlocks.say(player, "crock_slime");
                }
                dirty = true;
            } else if (content == Content.CHEESE || content == Content.ROT) {
                ItemStack cheese = product(level, new ItemStack(LifeGaps.CHEESE.get()));
                if (content == Content.ROT) cheese.set(LifeModule.MADE_DAY.get(), Freshness.madeFrom(Freshness.Kind.SALTED, true, Perishables.today(level)));
                KnappingMenu.give(player, cheese);
                KnappingMenu.give(player, product(level, new ItemStack(LifeWorks.WHEY.get())));
                dirty = true;
            } else if ((content == Content.ALE || content == Content.VINEGAR) && bottles == 0) {
                KnappingMenu.give(player, new ItemStack(LifeWorks.SPENT_GRAIN.get()));
                if (content == Content.ALE) KnappingMenu.give(player, new ItemStack(LifeWorks.YEAST.get()));
                dirty = true;
            } else {
                if (content != Content.EMPTY) LifeBlocks.say(player, "crock_" + content.getSerializedName());
                return;
            }
            clear();
            setChanged();
        }

        private void clear() {
            content = Content.EMPTY;
            water = barley = milk = veg = bottles = boiled = 0;
            salted = starter = pitched = labelled = false;
            batch = null;
        }

        private static double log(double a, double b) {
            return Math.log10(Math.pow(10, a) + Math.pow(10, b));
        }

        private void start(ServerLevel level, double good, double bad) {
            batch = new Culture.Batch(good, bad, 0);
            at = started = level.getDayTime();
            number++;
        }

        /** 做出来的一件：杂菌带上，贴了签的系上这一批的签。 */
        private ItemStack product(ServerLevel level, ItemStack stack) {
            if (batch != null && batch.sickness() > 0) stack.set(LifeWorks.GERMS.get(), batch.sickness());
            if (labelled) stack.set(KnowledgeModule.SAMPLED.get(), new Stamp(started, level.dimension().location().toString(),
                    worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), "block.trtr.brewing_crock", number));
            Perishables.stamp(stack, level);
            return stack;
        }

        /** 从上次算到现在：缸里按这里一天的平均冷热发着。 */
        void settle(ServerLevel level) {
            long now = level.getDayTime();
            if (batch == null || now <= at) {
                at = now;
                return;
            }
            // Whole hours only, the rest kept for next time: looked at every second or once a week, it comes out the same.
            long hours = (long) Math.floor((now - at) * HOURS_PER_TICK);
            if (hours <= 0) return;
            batch = Culture.step(batch, kind(), Atmosphere.dailyK(level, worldPosition), hours);
            at += Math.round(hours / HOURS_PER_TICK);
            if (batch.spoiled()) {
                if (content == Content.ALE) {
                    content = Content.VINEGAR;
                    bottles = BOTTLES;
                } else if (content == Content.MILK) content = Content.ROT;
                else if (content == Content.BRINE) content = Content.SLIME;
            } else if (batch.finished() && content == Content.MILK) content = Content.CHEESE;
            else if (batch.finished() && content == Content.BRINE) content = Content.PICKLE;
            setChanged();
        }

        /** 每秒：底下的火煮开了没有；撤了火的麦汁开始发；隔一阵把发着的算一算，好换样子。 */
        void tick(ServerLevel level) {
            if (level.getGameTime() % 20 == Math.floorMod(worldPosition.asLong(), 20)) stepSecond(level);
        }

        /** 测试用：这一缸往前拨 ticks 刻，就像过了那么久没人看。 */
        public void backdate(long ticks) {
            at -= ticks;
            started -= ticks;
        }

        public void stepSecond(ServerLevel level) {
            stepSecondAt(level, com.trtr.heat.Fires.underK(level, worldPosition));
        }

        /** 一秒，底下的火是 fire 度（没有火是 NaN）。 */
        public void stepSecondAt(ServerLevel level, double fire) {
            boolean hot = !Double.isNaN(fire) && fire >= BOILING_K;
            if ((content == Content.WATER || content == Content.MASH) && water == WATER && hot && boiled < BOIL_SECONDS) {
                boiled++;
                if (boiled == BOIL_SECONDS) setChanged();
            }
            if (content == Content.MASH && !hot && batch == null) {
                // The wort is boiled or it is not: unboiled, whatever the water and the crock carried is in it.
                start(level, pitched ? Culture.PITCHED : Culture.WILD, boiled >= BOIL_SECONDS ? Culture.SCALDED : dirty ? Culture.DIRTY : 2);
                content = Content.ALE;
                bottles = BOTTLES;
                setChanged();
            }
            if (batch != null) {
                boolean was = working();
                settle(level);
                if (was != working()) setChanged();
            }
        }

        @Override
        public void setChanged() {
            super.setChanged();
            Looks.refresh(this);
        }

        @Override
        protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.saveAdditional(tag, registries);
            tag.putString("content", content.name());
            tag.putIntArray("counts", new int[] {water, barley, milk, bottles, boiled, number, veg});
            tag.putIntArray("flags", new int[] {salted ? 1 : 0, starter ? 1 : 0, pitched ? 1 : 0, dirty ? 1 : 0, labelled ? 1 : 0});
            if (batch != null) {
                tag.putDouble("good", batch.good());
                tag.putDouble("bad", batch.bad());
                tag.putDouble("done", batch.done());
            }
            tag.putLong("at", at);
            tag.putLong("started", started);
        }

        @Override
        protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
            super.loadAdditional(tag, registries);
            try {
                content = Content.valueOf(tag.getString("content"));
            } catch (IllegalArgumentException unknown) {
                content = Content.EMPTY;
            }
            int[] counts = tag.getIntArray("counts"), flags = tag.getIntArray("flags");
            if (counts.length >= 6) {
                water = counts[0];
                barley = counts[1];
                milk = counts[2];
                bottles = counts[3];
                boiled = counts[4];
                number = counts[5];
                veg = counts.length > 6 ? counts[6] : 0; // 旧存档里没有腌菜这一项
            }
            if (flags.length == 5) {
                salted = flags[0] == 1;
                starter = flags[1] == 1;
                pitched = flags[2] == 1;
                dirty = flags[3] == 1;
                labelled = flags[4] == 1;
            }
            batch = tag.contains("good") ? new Culture.Batch(tag.getDouble("good"), tag.getDouble("bad"), tag.getDouble("done")) : null;
            at = tag.getLong("at");
            started = tag.getLong("started");
        }
    }
}
