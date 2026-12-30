package com.trtr.knowledge;

import java.util.List;

import com.trtr.process.Describing;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ServerLevelData;

/** 气压计（docs/022 三：玻璃管 + 汞，天气预报）。右键：汞柱在降就是五分钟内要下雨，在升就是雨快停了。 */
public class BarometerItem extends Item {
    public BarometerItem(Properties properties) {
        super(properties);
    }

    /** 这个世界此刻的读数（语言键后缀）。 */
    public static String reading(ServerLevel level) {
        if (!level.dimensionType().hasSkyLight() || !(level.getLevelData() instanceof ServerLevelData data)) return "steady";
        int until = data.getClearWeatherTime() > 0 ? data.getClearWeatherTime() : data.getRainTime();
        return Describing.barometer(level.isRaining(), until);
    }

    @Override
    public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer server) {
            String key = "message.trtr.knowledge.barometer." + reading(server.serverLevel());
            server.displayClientMessage(Component.translatable(key), true);
            Notebook.reading(server, "barometer", key);
        }
        return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("tooltip.trtr.knowledge.barometer").withStyle(ChatFormatting.GRAY));
    }
}
