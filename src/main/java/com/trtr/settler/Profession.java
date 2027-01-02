package com.trtr.settler;

import java.util.Arrays;
import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/**
 * 一种职业（docs/021 职业表）：一个建在现有方块接口上的小状态机。状态不记在工人身上，
 * 每次都从世界的样子重新判断下一步做什么（{@link #plan}），所以存档、换人、被打断都不会卡住。
 *
 * <p>别的模块继承它并调用 {@link Professions#register}。
 */
public abstract class Profession {
    /** 工人随身带到这么多件就先回仓库交货。 */
    protected static final int CARRY_LIMIT = 32;

    private final String id;

    protected Profession(String id) {
        this.id = id;
    }

    /**
     * 一步工作：走到 target，花 playerTicks（玩家做这个动作的用时，工人按效率折算）后执行 action。
     * due 不是 0 的，是到那一刻（游戏刻）才做的事，和他手脚快慢无关；走过去的工夫也算在里面。
     */
    public record Task(BlockPos target, int playerTicks, long due, Runnable action) {
        public Task(BlockPos target, int playerTicks, Runnable action) {
            this(target, playerTicks, 0, action);
        }
    }

    public final String id() {
        return id;
    }

    public Component name() {
        return Component.translatable("profession.trtr." + id);
    }

    /** 这个方块是不是本职业的工位。 */
    public abstract boolean isWorkstation(ServerLevel level, BlockPos pos, BlockState state);

    /** 工位周围的工作半径（旗类职业用）。 */
    public int defaultRadius() {
        return 0;
    }

    /**
     * 聚落的主人是否亲手做成过这道工序（"带徒弟"）。默认看 {@link Mastery} 里的记录。
     */
    public boolean mastered(ServerLevel level, Settlement settlement) {
        return Mastery.has(level, settlement.owner(), id);
    }

    /**
     * "带徒弟"的凭据：主人背包里出现过这件东西，就算他亲手做成过这道工序（{@link Mastery} 每两秒看一次）。
     * 默认没有凭据物。
     */
    public boolean proof(ItemStack stack) {
        return false;
    }

    /** 夜里、下雨也照样干活（值班的）。 */
    public boolean roundTheClock() {
        return false;
    }

    /**
     * 手上的活撂不下：火烧着，料还在锅里、砧上。天黑了也做完这一炉再歇；没轮到动手就守在工位旁，不走开——
     * 鼓风断了料就凉，回火过了头刀就软。新的一炉天黑了不开。
     */
    public boolean busy(SettlerEntity worker, ServerLevel level, BlockPos station) {
        return false;
    }

    /** 一个工位要几个人才算不缺人。 */
    public int crew() {
        return 1;
    }

    /** 除了手艺，还有什么理由不能把人派到这个工位；没有返回 null。 */
    @Nullable
    public Component objection(ServerLevel level, Settlement settlement, BlockPos station) {
        return null;
    }

    /** 下一步做什么；没事可做返回 null。 */
    @Nullable
    public abstract Task plan(SettlerEntity worker, ServerLevel level, BlockPos station);

    /** 干活的时候手里拿着什么，给人看：工具在前，没有工具就是正搬着的东西。 */
    protected ItemStack inHand(SettlerEntity worker) {
        ItemStack tool = worker.findCarried(ItemStack::isDamageableItem);
        return tool.isEmpty() ? worker.findCarried(stack -> true) : tool;
    }

    /** 没事可做时隔多久（刻）再看一眼。守着火、踩着踏板的行当要看得勤。 */
    public int pause() {
        return 100;
    }

    /** 工人离开这个工位时清理（默认不用）。 */
    public void release(SettlerEntity worker) {}

    // ---- 各职业共用的两步：回仓库交货、去仓库取料

    /** 走到 store 跟前干一件事。箱子到了再看一遍：路上也许添了、拆了。 */
    protected static Task visit(Store store, Consumer<Store> work) {
        return new Task(store.flag(), 20, () -> work.accept(store.again()));
    }

    /** 第一处合意的；都不合意就是第一处。 */
    private static Store choose(List<Store> stores, Predicate<Store> wanted) {
        return stores.stream().filter(wanted).findFirst().orElse(stores.getFirst());
    }

    /** 把身上不属于 keep 的东西交进仓库，交给第一处有地方的；都满了就守着第一处。没有仓库或没有可交的返回 null。 */
    @Nullable
    protected static Task deposit(SettlerEntity worker, ServerLevel level, Predicate<ItemStack> keep) {
        List<Store> stores = worker.carried(keep.negate()) == 0 ? List.of() : worker.stores();
        return stores.isEmpty() ? null : visit(choose(stores, store -> worker.inventory().getItems().stream().anyMatch(stack -> !keep.test(stack) && store.takes(stack))),
                store -> worker.deposit(store, keep));
    }

    /** 簿子上怎么写他：名字和行当。 */
    private static Component signature(SettlerEntity worker) {
        Profession profession = worker.profession();
        return profession == null ? worker.getName().copy() : Component.translatable("message.trtr.claimed_by", worker.getName(), profession.name());
    }

    /**
     * 从第一处有的仓库领最多 count 件；哪处都没有返回 null。那里不够数，剩下的下一步再到别处去取。
     * 动身之前就在簿子上记到自己名下（{@link Stockroom}），路上别人拿不走。
     */
    @Nullable
    protected static Task fetch(SettlerEntity worker, ServerLevel level, Predicate<ItemStack> filter, int count) {
        Store found = count <= 0 ? null : worker.stores().stream().filter(store -> store.has(filter)).findFirst().orElse(null);
        if (found == null) return null;
        found.reserve(signature(worker), filter, count);
        return visit(found, store -> store.take(filter, count).forEach(worker::carry));
    }

    /** 一趟要带齐的一样东西：身上凑到 count 件为止。 */
    protected record Need(Predicate<ItemStack> what, int count) {
        public Need {} // jobs of other modules make them too

        public boolean met(SettlerEntity worker) {
            return worker.carried(what) >= count;
        }
    }

    private static List<Need> lacking(SettlerEntity worker, Need... needs) {
        return Arrays.stream(needs).filter(need -> !need.met(worker)).toList();
    }

    /** 身上加走得到的仓库里凑不凑得齐。 */
    protected static boolean available(SettlerEntity worker, ServerLevel level, Need... needs) {
        List<Need> lacking = lacking(worker, needs);
        List<Store> stores = lacking.isEmpty() ? List.of() : worker.stores();
        return lacking.stream().allMatch(need -> worker.carried(need.what()) + stores.stream().mapToInt(store -> store.count(need.what())).sum() >= need.count());
    }

    /** 把还差的都记到自己名下。 */
    private static void reserve(SettlerEntity worker, List<Need> lacking) {
        for (Need need : lacking) {
            int left = need.count() - worker.carried(need.what());
            for (Store store : worker.stores()) left -= left <= 0 ? 0 : store.reserve(signature(worker), need.what(), left);
        }
    }

    /**
     * 整份料都凑得齐就全记到自己名下，再一样一样去领；凑不齐一样也不留，免得各占一半、谁都开不了工。
     */
    protected static boolean kit(SettlerEntity worker, ServerLevel level, Need... needs) {
        if (!available(worker, level, needs)) return false;
        reserve(worker, lacking(worker, needs));
        return true;
    }

    /** 这样东西挂了常备牌，走得到的仓库里又已经够数：照订单做的歇手。 */
    protected static boolean enough(SettlerEntity worker, ItemStack product) {
        Settlement settlement = worker.settlement();
        return settlement != null && !product.isEmpty() && worker.stores().stream()
                .anyMatch(store -> settlement.stockroom().cards(store.site()).stream().anyMatch(card -> card.matches(product)) && store.shortOf(product) == 0);
    }

    /** 去仓库一趟：到第一处有他还缺的东西的，先交掉不属于 keep 的，再把 needs 里还差的带上；一处凑不齐，下一步再去别处。已经齐了返回 null。 */
    @Nullable
    protected static Task equip(SettlerEntity worker, ServerLevel level, Predicate<ItemStack> keep, Need... needs) {
        List<Need> lacking = lacking(worker, needs);
        List<Store> stores = lacking.isEmpty() ? List.of() : worker.stores();
        reserve(worker, lacking);
        return stores.isEmpty() ? null : visit(choose(stores, store -> lacking.stream().anyMatch(need -> store.has(need.what()))), store -> {
            worker.deposit(store, keep);
            for (Need need : lacking(worker, needs)) store.take(need.what(), need.count() - worker.carried(need.what())).forEach(worker::carry);
        });
    }

    // ---- 告诉主人为什么停了工

    private static final String TOLD = "told";

    /** 停工的原因（译文键，参数是他的名字）：同一个原因只说一次，直到 {@link #settled}。 */
    protected static void report(SettlerEntity worker, ServerLevel level, String key) {
        if (key.equals(worker.jobData().getString(TOLD))) return;
        worker.jobData().putString(TOLD, key);
        Settlement settlement = worker.settlement();
        if (settlement != null) Settlements.notify(level, settlement, Component.translatable(key, worker.getName()));
    }

    /** 上次报过的停工原因；没有返回空串。 */
    public static String reported(SettlerEntity worker) {
        return worker.jobData().getString(TOLD);
    }

    protected static void settled(SettlerEntity worker) {
        worker.jobData().remove(TOLD);
    }
}
