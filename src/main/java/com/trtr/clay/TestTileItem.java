package com.trtr.clay;

import com.trtr.process.ClayBody;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;

/**
 * 试片（docs/055 第 48 条）：一小块泥，和要做的器同一团。晾干了看裂不裂，烧成了看颜色和气孔，蘸一下水看渗不渗，
 * 几片摆在一起比，再决定大件用哪种泥。上了釉的试片还看得出釉和坯合不合：开片、剥釉都在面上。
 * 数字不写出来，裂纹和气孔就画在片子上。
 */
public class TestTileItem extends Item {
    public TestTileItem(Properties properties) {
        super(properties);
    }

    /** 裂成什么样：0 没裂，1 有细纹，2 裂开，3 碎成几块。按同样的泥手捏一只罐子裂掉的机会。 */
    public static int cracks(ItemStack tile) {
        double torn = Clays.body(tile).cracks();
        return torn <= 0 ? 0 : torn < 0.25 ? 1 : torn < 0.6 ? 2 : 3;
    }

    /**
     * 第几张图，除以 100：没上釉的是三倍裂纹加气孔，上了釉的从 50 排起，三倍裂纹加釉的样子（合、开片、剥了）。
     */
    public static float look(ItemStack tile) {
        com.trtr.process.Fusing.Fit fit = Glazing.fit(tile);
        return (cracks(tile) * 3 + (fit == null ? pores(tile) : 50 + fit.ordinal())) / 100F;
    }

    /** 釉的颜色：灰釉青，铅釉蜜黄，盐釉灰白；没上釉的那一层是气孔，原样画。 */
    public static int glazeColor(ItemStack tile) {
        com.trtr.process.LimeRules.Glaze glaze = com.trtr.lime.LimeModule.glazeOf(tile);
        return glaze == null ? -1 : 0xFF000000 | switch (glaze) {
            case ASH -> 0xA0AC80;
            case LEAD -> 0xDE9C36;
            case SALT -> 0xB0B2B8;
        };
    }

    /** 有多少孔：0 密实，1 平常，2 疏松。 */
    public static int pores(ItemStack tile) {
        double seeps = Clays.body(tile).seepage();
        return seeps < 0.6 ? 0 : seeps < 2.5 ? 1 : 2;
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        ItemStack tile = player.getItemInHand(hand);
        var hit = getPlayerPOVHitResult(level, player, ClipContext.Fluid.SOURCE_ONLY);
        if (hit.getType() != HitResult.Type.BLOCK || !level.getFluidState(hit.getBlockPos()).is(FluidTags.WATER)) return InteractionResultHolder.pass(tile);
        if (!level.isClientSide()) {
            level.playSound(null, player.blockPosition(), SoundEvents.POINTED_DRIPSTONE_DRIP_WATER, SoundSource.PLAYERS, 1, 1 - 0.2F * pores(tile));
            com.trtr.process.Fusing.Fit fit = Glazing.fit(tile);
            player.displayClientMessage(Component.translatable("message.trtr.test_tile." + (fit == null ? "drinks_" + pores(tile) : "glaze_" + fit.key())), true);
        }
        return InteractionResultHolder.sidedSuccess(tile, level.isClientSide());
    }

    /** 烧成什么颜色由黏土定；没烧的都是灰褐的湿泥色、干了发白。 */
    public static int color(ItemStack tile, boolean fired, boolean wet) {
        ClayBody body = Clays.body(tile);
        return fired ? body.clay().color : wet ? 0x8A7A68 : 0xB8A892;
    }
}
