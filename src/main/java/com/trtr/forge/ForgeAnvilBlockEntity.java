package com.trtr.forge;

import java.util.List;

import com.trtr.TRTRItems;
import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.IronProperties.Treatment;
import com.trtr.chem.Mixture;
import com.trtr.component.Compositions;
import com.trtr.forge.ForgeComponents.Stock;
import com.trtr.process.Carburising.Profile;
import com.trtr.process.ForgeHeat;
import com.trtr.process.Forging;
import com.trtr.process.Forging.Outcome;
import com.trtr.process.Forging.Product;
import com.trtr.process.Forging.State;
import com.trtr.process.Forging.Strike;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 砧（docs/013 锻打）：砧面上放一件工件，锤击按 process.Forging 的规则改变它。
 * 石砧每 50 锤有一半概率开裂；铁砧不坏。
 * <p>
 * 架在砧上方的水力锻锤（{@link com.trtr.power.HammerTarget}）只干力气活：把焊合温度的铁坯锤实、切条，
 * 把码好的一摞锻合，一锤挤渣 45%。成形仍然是手艺，锻锤不碰；工件凉出焊合温度它就空转，不占功率。
 */
public class ForgeAnvilBlockEntity extends BlockEntity implements com.trtr.power.HammerTarget {
    private ItemStack piece = ItemStack.EMPTY;
    private int strikes;

    public ForgeAnvilBlockEntity(BlockPos pos, BlockState state) {
        super(ForgeModule.ANVIL_ENTITY.get(), pos, state);
    }

    public ItemStack piece() {
        return piece;
    }

    public boolean isStone() {
        return getBlockState().getBlock() instanceof ForgeAnvilBlock anvil && anvil.isStone();
    }

    private long now() {
        return level == null ? 0 : level.getGameTime();
    }

    private void changed() {
        setChanged();
        if (level != null && getBlockState().getValue(ForgeAnvilBlock.OCCUPIED) == piece.isEmpty()) {
            level.setBlock(worldPosition, getBlockState().setValue(ForgeAnvilBlock.OCCUPIED, !piece.isEmpty()), 3);
        }
    }

    /** 两条（摞）铁条能否码成一摞：都还没成形，总数不超过 6 条。 */
    private static boolean canPile(ItemStack below, ItemStack above) {
        return Workpieces.isBar(below) && Workpieces.isBar(above) && below.getCount() == 1 && above.getCount() == 1
                && Workpieces.state(below).isZero() && Workpieces.state(above).isZero()
                && Workpieces.stock(below).bars() + Workpieces.stock(above).bars() <= Forging.MAX_STOCK;
    }

    /** 码成一摞：物料相加，含碳按条数平均，温度取低的；还没锻合。 */
    private static ItemStack pile(ItemStack below, ItemStack above, long gameTime, double ambientK) {
        int lower = Workpieces.stock(below).bars();
        int upper = Workpieces.stock(above).bars();
        ItemStack pile = new ItemStack(ForgeModule.WROUGHT_IRON_BAR.get());
        Mixture sum = Compositions.of(below).plusAll(Compositions.of(above));
        Workpieces.setComposition(pile, sum);
        Workpieces.setSlag(pile, IronProperties.slagPercent(sum));
        if (below.has(ForgeComponents.CARBON.get()) || above.has(ForgeComponents.CARBON.get())) {
            Profile a = Workpieces.carbon(below);
            Profile b = Workpieces.carbon(above);
            Workpieces.setCarbon(pile, new Profile((a.surface() * lower + b.surface() * upper) / (lower + upper),
                    (a.core() * lower + b.core() * upper) / (lower + upper), a.blister() || b.blister()));
        }
        Workpieces.setStock(pile, new Stock(lower + upper, true));
        Workpieces.setTemperature(pile, Math.min(Workpieces.temperature(below, gameTime), Workpieces.temperature(above, gameTime)), gameTime, ambientK);
        return pile;
    }

    /** 放上一件（只收单件）。砧上已有铁条时，再放铁条是码摞。放不下返回 false。 */
    public boolean place(ItemStack one) {
        if (one.isEmpty() || one.getCount() != 1) {
            return false;
        }
        if (piece.isEmpty()) {
            piece = one;
        } else if (canPile(piece, one)) {
            piece = pile(piece, one, now(), com.trtr.fluid.Atmosphere.ambientK(level, worldPosition));
        } else {
            return false;
        }
        changed();
        return true;
    }

    public ItemStack take() {
        ItemStack taken = piece;
        piece = ItemStack.EMPTY;
        changed();
        return taken;
    }

    public void dropContents() {
        if (level != null && !piece.isEmpty()) {
            Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), piece);
            piece = ItemStack.EMPTY;
        }
    }

    /** 一锤的结果：消息键，以及这一锤是否真的落下（落下才磨损锤和砧）。 */
    public record Blow(String key, boolean landed) {}

    /** 锤一下。返回发生了什么；同时把结果显示给玩家。 */
    public Blow strike(Player player, ItemStack hammer, InteractionHand hand, Strike strike) {
        if (level == null) {
            return new Blow("anvil_empty", false);
        }
        Blow blow;
        ForgeHeat.Zone zoneBefore = ForgeHeat.Zone.COLD;
        if (piece.isEmpty()) {
            blow = new Blow("anvil_empty", false);
        } else if (piece.getCount() != 1) {
            blow = new Blow("one_at_a_time", false);
        } else {
            ForgeHeat.Zone zone = Workpieces.zone(piece, now());
            zoneBefore = zone;
            blow = strike == Strike.FINISH ? finish(zone) : hit(zone, strike, level.getRandom(), Forging.EXPEL_PER_STRIKE);
            if (blow.key().equals("folded") && folds(piece) >= ForgeComponents.MAX_FOLDS
                    && Workpieces.family(piece) == com.trtr.chem.IronProperties.Family.STEEL
                    && player instanceof net.minecraft.server.level.ServerPlayer smith) {
                // 同一块钢折叠锻打了八次：进度树"百炼"
                com.trtr.knowledge.Milestones.award(smith, com.trtr.knowledge.Milestones.HUNDRED_FOLDS);
            }
        }
        Component message = Component.translatable("message.trtr.forge." + blow.key());
        if (!blow.landed()) {
            player.displayClientMessage(message, true);
            return blow;
        }
        boolean stoneHammer = hammer.is(TRTRItems.STONE_HAMMER.get());
        hammer.hurtAndBreak(stoneHammer ? Forging.STONE_HAMMER_WEAR : 1, player, LivingEntity.getSlotForHand(hand));
        level.playSound(null, worldPosition, isStone() ? SoundEvents.STONE_BREAK : SoundEvents.ANVIL_PLACE, SoundSource.BLOCKS,
                0.5F, 1.4F);
        sparks(zoneBefore);
        if (zoneBefore == ForgeHeat.Zone.WELD || zoneBefore == ForgeHeat.Zone.BURNING) com.trtr.life.Protection.hotWork(player);
        if (wearAnvil(level.getRandom().nextDouble())) {
            player.displayClientMessage(Component.translatable("message.trtr.forge.anvil_cracked"), true);
            return new Blow("anvil_cracked", true);
        }
        changed();
        player.displayClientMessage(piece.isEmpty() ? message
                : Component.translatable("message.trtr.forge.struck", message, describe()), true);
        return blow;
    }

    /** 砧挨了一锤：石砧每满 50 锤掷一次（roll < 0.5 开裂，砧碎，工件掉在原地）。返回砧是否碎了。 */
    public boolean wearAnvil(double roll) {
        strikes++;
        if (isStone() && Forging.stoneAnvilCracks(strikes, roll) && level != null) {
            level.destroyBlock(worldPosition, false);
            return true;
        }
        return false;
    }

    /** 焊合温度下一锤溅出火星，过烧的更多（docs/013 工件温度表）。只是粒子。 */
    private void sparks(ForgeHeat.Zone zone) {
        if (level instanceof net.minecraft.server.level.ServerLevel server
                && (zone == ForgeHeat.Zone.WELD || zone == ForgeHeat.Zone.BURNING)) {
            server.sendParticles(net.minecraft.core.particles.ParticleTypes.LAVA, worldPosition.getX() + 0.5,
                    worldPosition.getY() + 1.05, worldPosition.getZ() + 0.5, zone == ForgeHeat.Zone.BURNING ? 8 : 3,
                    0.15, 0.05, 0.15, 0.0);
        }
    }

    // —— 水力锻锤（power.HammerTarget）——

    /** 锻锤有没有活干：单件的铁坯，或码好还没锻合的一摞，而且在焊合温度。 */
    @Override
    public boolean wantsBlows() {
        if (level == null || piece.isEmpty() || piece.getCount() != 1) {
            return false;
        }
        boolean heavyWork = Workpieces.isBloom(piece) || (Workpieces.isBar(piece) && Workpieces.stock(piece).loose());
        return heavyWork && Workpieces.zone(piece, now()) == ForgeHeat.Zone.WELD;
    }

    /** 锻锤落一锤：与手锤同一套规则，挤渣的比例按力度取（两倍于手锤时 45%）。 */
    @Override
    public void strike(double force) {
        if (!wantsBlows()) {
            return;
        }
        lastPowerBlow = hit(ForgeHeat.Zone.WELD, Strike.DRAW, level.getRandom(), Forging.expelFraction(force));
        sparks(ForgeHeat.Zone.WELD);
        if (!wearAnvil(level.getRandom().nextDouble())) {
            changed();
        }
    }

    private Blow lastPowerBlow;

    /** 锻锤上一锤的结果（测试、状态提示用）；还没落过锤是 null。 */
    public Blow lastPowerBlow() {
        return lastPowerBlow;
    }

    /** 砧上工件的现状：状态、渣量、火色。 */
    public Component describe() {
        State state = Workpieces.state(piece);
        return Component.translatable("message.trtr.forge.piece_state", piece.getHoverName(), state.length(), state.section(),
                state.bend(), state.holes(), String.format(java.util.Locale.ROOT, "%.1f", Workpieces.slag(piece)),
                Component.translatable("fire.trtr." + Heat.FireColor.of(Workpieces.temperature(piece, now())).key()));
    }

    private Blow hit(ForgeHeat.Zone zone, Strike strike, RandomSource random, double expel) {
        boolean hot = zone == ForgeHeat.Zone.FORGE || zone == ForgeHeat.Zone.WELD;
        Stock stock = Workpieces.stock(piece);
        if (Workpieces.isBar(piece) && stock.loose()) {
            if (zone == ForgeHeat.Zone.BURNING) {
                piece = Workpieces.scrap(piece);
                return new Blow("crumbled", true);
            }
            if (zone != ForgeHeat.Zone.WELD) {
                return new Blow("pile_needs_weld_heat", false);
            }
            Workpieces.setStock(piece, new Stock(stock.bars(), false));
            Workpieces.setSlag(piece, Workpieces.slag(piece) * (1 - expel));
            return new Blow("welded", true);
        }
        if (hot && random.nextDouble() < Workpieces.hotShortness(piece)) {
            piece = Workpieces.scrap(piece);
            return new Blow("hot_short", true);
        }
        if (hot && piece.has(ForgeComponents.WEAR.get())) {
            // A worn edge or a dented plate drawn out again: as good as new, but soft until it is quenched.
            piece.remove(ForgeComponents.WEAR.get());
            Workpieces.setTreatment(piece, Treatment.NONE);
            Workpieces.setWorkHardening(piece, 0);
            return new Blow("reforged", true);
        }
        boolean shapeable = Workpieces.isStock(piece);
        double slag = Workpieces.slag(piece);
        Outcome outcome = Forging.strike(zone, shapeable ? Workpieces.state(piece) : State.ZERO, slag,
                Compositions.workHardening(piece), strike, expel);
        switch (outcome.effect()) {
            case CRACKED:
                piece = Workpieces.scrap(piece);
                return new Blow("cracked", true);
            case CRUMBLED:
                piece = Workpieces.scrap(piece);
                return new Blow("crumbled", true);
            case HARDENED:
                Workpieces.setWorkHardening(piece, outcome.workHardening());
                return new Blow("hardened", true);
            case FOLDED:
                fold(outcome.slagPercent());
                return new Blow(cutBloomIfClean() ? "bloom_to_bars" : "folded", true);
            default:
                break;
        }
        if (shapeable) {
            Workpieces.setState(piece, outcome.state());
        }
        if (outcome.slagPercent() != slag) {
            Workpieces.setSlag(piece, outcome.slagPercent());
        }
        Workpieces.setWorkHardening(piece, 0);
        Workpieces.setTreatment(piece, Treatment.NONE);
        if (cutBloomIfClean()) {
            return new Blow("bloom_to_bars", true);
        }
        if (!shapeable) {
            return new Blow(zone == ForgeHeat.Zone.WELD ? "slag_expelled" : "no_change", true);
        }
        return new Blow(strike.key(), true);
    }

    /** 折叠锻打：渣减半、含碳均匀化、形状归零；成形的工具头折回成坯料。 */
    private void fold(double slagPercent) {
        Product product = Workpieces.productOf(piece);
        if (product != null && product.stock() == Forging.Stock.BAR && product.count() == 1 && product != Product.PLATE
                && Workpieces.itemOf(product) instanceof HotItem) {
            ItemStack bar = Workpieces.convert(piece, ForgeModule.WROUGHT_IRON_BAR.get(), 1);
            Workpieces.setStock(bar, new Stock(product.bars(), false));
            piece = bar;
        }
        Workpieces.setState(piece, State.ZERO);
        Workpieces.setSlag(piece, slagPercent);
        Profile profile = Workpieces.carbon(piece);
        if (piece.has(ForgeComponents.CARBON.get())) {
            Workpieces.setCarbon(piece, profile.folded());
        }
        Workpieces.setWorkHardening(piece, 0);
        Workpieces.setTreatment(piece, Treatment.NONE);
        piece.set(ForgeComponents.FOLDS.get(), Math.min(ForgeComponents.MAX_FOLDS, folds(piece) + 1));
    }

    /** 这块料折叠锻打过几次。 */
    public static int folds(ItemStack piece) {
        Integer folds = piece.get(ForgeComponents.FOLDS.get());
        return folds == null ? 0 : folds;
    }

    /** 铁坯的渣打到 2% 以下：切成熟铁条，每条 10 mol 金属；不足一条的零头成碎铁掉在砧旁。 */
    private boolean cutBloomIfClean() {
        if (!Workpieces.isBloom(piece) || Workpieces.slag(piece) >= Forging.BAR_SLAG_PERCENT) {
            return false;
        }
        Mixture all = Compositions.of(piece);
        double iron = IronProperties.ironMol(all);
        int count = Forging.barsFrom(iron);
        if (count == 0) {
            piece = Workpieces.scrap(piece);
            return true;
        }
        double slag = Workpieces.slag(piece);
        ItemStack bars = Workpieces.convert(piece, ForgeModule.WROUGHT_IRON_BAR.get(), 1);
        Workpieces.setComposition(bars, all.scaled(Forging.BAR_MOL / iron));
        Workpieces.setSlag(bars, slag);
        bars.setCount(count);
        double left = iron - count * Forging.BAR_MOL;
        if (left > 0.05 && level != null) {
            ItemStack rest = Workpieces.convert(piece, ForgeModule.IRON_SCRAP.get(), 1);
            Workpieces.setComposition(rest, all.scaled(left / iron));
            rest.remove(ForgeComponents.SLAG.get());
            rest.remove(ForgeComponents.CARBON.get());
            Containers.dropItemStack(level, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0, worldPosition.getZ() + 0.5, rest);
        }
        piece = bars;
        return true;
    }

    /** 定形：状态与成品表吻合则成形；已成形的刀头再定形改成凿头（同一目标状态的成品轮换）。 */
    private Blow finish(ForgeHeat.Zone zone) {
        ToolKind head = ToolKind.ofHead(piece);
        Product product;
        if (head != null) {
            product = head.product().alternative();
            if (product == head.product()) {
                return new Blow("nothing_to_finish", false);
            }
        } else if (Workpieces.isStock(piece)) {
            Stock stock = Workpieces.stock(piece);
            if (stock.loose()) {
                return new Blow("pile_needs_weld_heat", false);
            }
            boolean plate = Workpieces.isPlate(piece);
            List<Product> matches = Forging.matching(plate ? Forging.Stock.PLATE : Forging.Stock.BAR,
                    plate ? 1 : stock.bars(), Workpieces.state(piece));
            if (matches.isEmpty()) {
                return new Blow("no_shape", false);
            }
            product = matches.getFirst();
        } else {
            return new Blow("nothing_to_finish", false);
        }
        if (zone == ForgeHeat.Zone.COLD) {
            return new Blow("too_cold_to_finish", false);
        }
        if (zone == ForgeHeat.Zone.BURNING) {
            piece = Workpieces.scrap(piece);
            return new Blow("crumbled", true);
        }
        if (product.needsWeld() && zone != ForgeHeat.Zone.WELD) {
            return new Blow("finish_needs_weld_heat", false);
        }
        Item item = Workpieces.itemOf(product);
        if (item instanceof HotItem) {
            ItemStack result = Workpieces.convert(piece, item, product.count());
            result.remove(ForgeComponents.TREATMENT.get());
            piece = result;
        } else {
            piece = Compositions.with(item, Compositions.of(piece).scaled(1.0 / product.count())).copyWithCount(product.count());
        }
        return new Blow("finished", true);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!piece.isEmpty()) {
            tag.put("piece", piece.save(registries));
        }
        tag.putInt("strikes", strikes);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        piece = tag.contains("piece") ? ItemStack.parseOptional(registries, tag.getCompound("piece")) : ItemStack.EMPTY;
        strikes = tag.getInt("strikes");
    }
}
