package com.trtr.vacuum;

import com.trtr.component.Compositions;
import com.trtr.crafting.KnappingMenu;
import com.trtr.electric.ElectricBlock;
import com.trtr.integration.ProgressLinks;
import com.trtr.settler.SettlerEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Containers;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import org.jetbrains.annotations.Nullable;

/** 荧光屏：钨酸钙（白钨矿）涂在硬纸板上，X 射线打上去发蓝白光（爱迪生 1896）。屏前可以挂一件东西，也可以站一个人。 */
public class FluoroscopeBlockEntity extends BlockEntity implements ElectricBlock.Handler, VacuumDeviceBlock.Stepper {
    /** 离屏这么近的人看得见影子。 */
    private static final double VIEW = 8;

    private ItemStack subject = ItemStack.EMPTY;
    private Component last = Component.empty();
    private long litUntil;

    public FluoroscopeBlockEntity(BlockPos pos, BlockState state) {
        super(VacuumModule.FLUOROSCOPE_ENTITY.get(), pos, state);
    }

    /** 屏的背面（涂层那面）朝着射线来的方向；人在 FACING 那一面看。 */
    boolean faces(Direction towardsTube) {
        return getBlockState().getValue(ElectricBlock.FACING) == towardsTube.getOpposite();
    }

    public ItemStack subject() { return subject; }
    /** 上一次看到的影子（测试用）。 */
    public Component lastImage() { return last; }

    void image(ServerLevel level, XRays.Beam beam, @Nullable LivingEntity patient) {
        if (patient instanceof SettlerEntity settler) {
            boolean broken = settler.offWorkDays() > 0;
            boolean set = XRays.setBones(settler);
            if (set || !broken || last.equals(Component.empty())) {
                last = Component.translatable(set ? "message.trtr.xray.bone_set" : broken ? "message.trtr.xray.bone_broken" : "message.trtr.xray.bones",
                        settler.getName(), settler.offWorkDays());
            }
        } else if (patient != null) {
            last = Component.translatable("message.trtr.xray.bones", patient.getName(), 0);
        } else if (!subject.isEmpty()) {
            XRayRules.View view = XRayRules.through(Compositions.of(subject), beam.kilovolts());
            last = Compositions.of(subject).isEmpty() ? Component.translatable("message.trtr.xray.faint", subject.getHoverName())
                    : view.heavy() < 0.5 && view.passed() < 0.002 ? Component.translatable("message.trtr.xray.black", subject.getHoverName())
                    : Component.translatable(view.heavy() < 0.005 ? "message.trtr.xray.plain" : view.heavy() < 0.5 ? "message.trtr.xray.specks"
                            : "message.trtr.xray.heavy", subject.getHoverName(), Math.round(100 * view.passed()), Math.round(100 * view.heavy()));
        } else {
            last = Component.translatable("message.trtr.xray.blank");
        }
        litUntil = level.getGameTime() + 30;
        VacuumDeviceBlock.show(this, 1);
        for (ServerPlayer player : level.players()) {
            if (player.position().closerThan(worldPosition.getCenter(), VIEW)) player.displayClientMessage(last, true);
        }
        ProgressLinks.near(level, worldPosition, "electric/xray");
    }

    @Override
    public void stepSecond() {
        if (level.getGameTime() > litUntil) VacuumDeviceBlock.show(this, 0);
    }

    @Override
    public boolean wants(ItemStack held) {
        return true;
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        if (!subject.isEmpty()) KnappingMenu.give(player, subject);
        subject = held.copyWithCount(1);
        held.consume(1, player);
        last = Component.empty();
        setChanged();
        player.displayClientMessage(status(), true);
    }

    @Override
    public void useEmpty(Player player) {
        if (!subject.isEmpty()) {
            KnappingMenu.give(player, subject);
            subject = ItemStack.EMPTY;
            setChanged();
        }
        player.displayClientMessage(status(), true);
    }

    public Component status() {
        return subject.isEmpty() ? Component.translatable("message.trtr.fluoroscope.empty")
                : Component.translatable("message.trtr.fluoroscope.holds", subject.getHoverName());
    }

    @Override
    public void dropContents() {
        Containers.dropItemStack(level, worldPosition.getX(), worldPosition.getY(), worldPosition.getZ(), subject);
        subject = ItemStack.EMPTY;
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        if (!subject.isEmpty()) tag.put("subject", subject.save(registries));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        subject = ItemStack.parseOptional(registries, tag.getCompound("subject"));
    }
}
