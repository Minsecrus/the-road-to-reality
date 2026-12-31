package com.trtr.arms;

import com.trtr.forge.ForgeModule;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/** 空着的铁砧空手右键：原版铁砧的界面，修理、上附魔书、改名（ADR-008）。锻出来的铁砧不会砸坏。 */
public final class RepairMenu extends AnvilMenu {
    public RepairMenu(int id, Inventory inventory, ContainerLevelAccess access) {
        super(id, inventory, access);
    }

    public static void open(Player player, Level level, BlockPos pos) {
        player.openMenu(new SimpleMenuProvider((id, inventory, opener) -> new RepairMenu(id, inventory, ContainerLevelAccess.create(level, pos)),
                Component.translatable("container.repair")));
    }

    @Override
    protected boolean isValidBlock(BlockState state) {
        return state.is(ForgeModule.IRON_ANVIL.get());
    }
}
