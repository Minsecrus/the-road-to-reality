package com.trtr.ironworks;

import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.component.MixtureNbt;
import com.trtr.crafting.KnappingMenu;
import com.trtr.knowledge.Milestones;
import com.trtr.process.CastIron;
import com.trtr.process.CastIron.Casting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 铸床（docs/014 出铁、铸铁）：砂地上的一格沟槽。从出铁口外一格接一格地铺，就是砂沟。
 * 空着的铸床是锭模，接一锭生铁；放上砂型就按砂型的铁量接铁水，凝固后空手取出铸件，砂箱退回来，砂型没了。
 */
public class SandBedBlockEntity extends BlockEntity implements Device {
    private Casting mold;
    private Mixture metal = Mixture.empty(Heat.AMBIENT_K);
    private long castTick;

    public SandBedBlockEntity(BlockPos pos, BlockState state) {
        super(IronworksModule.SAND_BED_ENTITY.get(), pos, state);
    }

    public Casting casting() {
        return mold == null ? Casting.PIG : mold;
    }

    public boolean hasMold() {
        return mold != null;
    }

    public boolean filled() {
        return !metal.isEmpty();
    }

    public Mixture metal() {
        return metal;
    }

    /** 放上一个砂型；铸床里有东西时放不上。 */
    public boolean setMold(Casting casting) {
        if (mold != null || filled() || casting == null || casting == Casting.PIG) {
            return false;
        }
        mold = casting;
        setChanged();
        return true;
    }

    /** 接铁水：够浇满这一格才接。返回接走的铁量，mol。 */
    public double accept(Mixture hotMetal, double temperatureK, long gameTime) {
        double wanted = casting().ironMol();
        if (filled() || IronProperties.ironMol(hotMetal) < wanted - 1e-6) {
            return 0;
        }
        metal = CastIron.portion(hotMetal, wanted).atTemperature(Heat.AMBIENT_K);
        castTick = gameTime;
        setChanged();
        if (level != null) DeviceBlock.setLit(level, worldPosition, true);
        return wanted;
    }

    public boolean solid() {
        return level == null || level.getGameTime() - castTick >= CastIron.SOLIDIFY_SECONDS * 20L;
    }

    /** 取出铸件；还没凝固或是空的返回空。 */
    public ItemStack takeOut() {
        if (!filled() || !solid()) {
            return ItemStack.EMPTY;
        }
        ItemStack result = IronworksModule.castItem(casting(), metal);
        metal = Mixture.empty(Heat.AMBIENT_K);
        mold = null;
        setChanged();
        if (level != null) DeviceBlock.setLit(level, worldPosition, false);
        return result;
    }

    @Override
    public boolean wants(ItemStack held) {
        return held.is(IronworksModule.SAND_MOLD.get());
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (setMold(IronworksModule.moldKind(held))) {
            held.consume(1, player);
        }
        useStatus(player);
    }

    @Override
    public void useEmpty(Player player) {
        boolean hadMold = mold != null;
        ItemStack taken = takeOut();
        if (!taken.isEmpty()) {
            KnappingMenu.give(player, taken);
            if (hadMold) {
                KnappingMenu.give(player, new ItemStack(IronworksModule.MOLDING_FLASK.get()));
                if (level instanceof ServerLevel server) {
                    Milestones.awardNear(server, worldPosition, 16, "steam/flowing_iron");
                }
            }
        }
        useStatus(player);
    }

    private void useStatus(Player player) {
        player.displayClientMessage(Component.translatable(
                !filled() ? "message.trtr.sand_bed.empty" : solid() ? "message.trtr.sand_bed.solid" : "message.trtr.sand_bed.hot",
                Component.translatable("casting.trtr." + casting().key())), true);
    }

    @Override
    public void dropContents() {
        if (level == null) return;
        if (filled()) {
            net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(),
                    IronworksModule.castItem(casting(), metal));
        }
        if (mold != null) {
            net.minecraft.world.Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(),
                    new ItemStack(IronworksModule.MOLDING_FLASK.get()));
        }
        metal = Mixture.empty(Heat.AMBIENT_K);
        mold = null;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (mold != null) tag.putString("mold", mold.key());
        tag.put("metal", MixtureNbt.write(metal));
        tag.putLong("cast_tick", castTick);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        mold = tag.contains("mold") ? Casting.byKey(tag.getString("mold")) : null;
        metal = MixtureNbt.read(tag.getCompound("metal"));
        castTick = tag.getLong("cast_tick");
    }

    /** 状态变了就把外观属性对上（docs/033）；只在档位变化时写方块。 */
    @Override
    public void setChanged() {
        super.setChanged();
        com.trtr.block.Looks.refresh(this);
    }
}
