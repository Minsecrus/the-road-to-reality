package com.trtr.mixin;

import com.trtr.fit.Assembly;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.ShapedRecipe;
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** 拼好一台机器，记下它是用哪些零件拼的；捏好一件坯，记下它是什么泥。写在合成里，玩家、工人、自动合成器、数据包的配方走的都是这一处。 */
@Mixin({ShapedRecipe.class, ShapelessRecipe.class})
abstract class AssembledRecipeMixin {
    @Inject(method = "assemble(Lnet/minecraft/world/item/crafting/CraftingInput;Lnet/minecraft/core/HolderLookup$Provider;)Lnet/minecraft/world/item/ItemStack;",
            at = @At("RETURN"))
    private void trtr$recordParts(CraftingInput input, HolderLookup.Provider registries, CallbackInfoReturnable<ItemStack> info) {
        com.trtr.clay.Clays.shape(info.getReturnValue(), input);
        com.trtr.steel.Scrap.canned(info.getReturnValue(), input);
        com.trtr.clay.Glazing.mix(info.getReturnValue(), input);
        com.trtr.haulage.SteamLocomotive.sprung(info.getReturnValue(), input);
        Assembly.record(info.getReturnValue(), input);
    }
}
