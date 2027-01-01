package com.trtr.synthesis;

import com.trtr.chem.Heat;
import com.trtr.chem.IronProperties;
import com.trtr.chem.Mixture;
import com.trtr.chem.SynthesisReactions;
import com.trtr.component.Compositions;
import com.trtr.component.MixtureNbt;
import com.trtr.fluid.FluidItems;
import com.trtr.ordnance.WeldedRailBlock;
import com.trtr.process.Thermite;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;

/**
 * 铝热罐（docs/014 铝热法）。装进金属氧化物和铝粉（凡成分里有的物品都行），用含镁的物品引燃：
 * 一下子反应到底，熔融金属从罐底漏出。正下方是钢包就流进钢包，是铁轨就把轨缝焊成长轨（{@link WeldedRailBlock}），否则凝成一块铝热金属掉出来；
 * 氧化铝渣留在罐口，一并掉出。
 */
public class ThermitePotBlockEntity extends SynthesisBlockEntity {
    public static final double CAPACITY_MOL = 200;

    private Mixture charge = Mixture.empty(Heat.AMBIENT_K);
    /** 上一次点火焊上的铁轨格数。 */
    private int welded;

    public ThermitePotBlockEntity(BlockPos pos, BlockState state) {
        super(SynthesisModule.THERMITE_ENTITY.get(), pos, state);
    }

    public Mixture charge() {
        return charge;
    }

    public boolean add(Mixture added) {
        if (added.isEmpty() || charge.totalMoles() + added.totalMoles() > CAPACITY_MOL + 1e-9) {
            return false;
        }
        charge = charge.plusAll(added);
        setChanged();
        return true;
    }

    /** 引燃。返回点没点着；点着后罐里清空。 */
    public boolean ignite() {
        if (level == null || !Thermite.ignitable(charge)) {
            return false;
        }
        Thermite.Fired[] out = new Thermite.Fired[1];
        welded = 0;
        com.trtr.integration.ReactionWatch.step(this, () -> out[0] = Thermite.fire(charge));
        Thermite.Fired fired = out[0];
        charge = Mixture.empty(Heat.AMBIENT_K);
        if (level.getBlockEntity(worldPosition.below()) instanceof LadleBlockEntity ladle) {
            ladle.pour(fired.metal(), SynthesisReactions.THERMITE_K);
        } else if ((welded = WeldedRailBlock.weld(level, worldPosition.below(), IronProperties.ironMol(fired.metal()))) > 0) {
            // The iron froze in the joints.
        } else {
            drop(com.trtr.forge.Workpieces.hot(Compositions.with(SynthesisModule.THERMITE_REGULUS.get(), fired.metal().atTemperature(Heat.AMBIENT_K)),
                    com.trtr.chem.MaterialProperties.liquidus(fired.metal()), level, worldPosition));
        }
        if (!fired.slag().isEmpty()) {
            drop(FluidItems.crystals(fired.slag().atTemperature(Heat.AMBIENT_K)));
        }
        sound(SoundEvents.FIRECHARGE_USE, 0.6F);
        if (level instanceof ServerLevel server) {
            server.sendParticles(ParticleTypes.LAVA, worldPosition.getX() + 0.5, worldPosition.getY() + 1.0,
                    worldPosition.getZ() + 0.5, 20, 0.3, 0.3, 0.3, 0.1);
            server.sendParticles(ParticleTypes.FLASH, worldPosition.getX() + 0.5, worldPosition.getY() + 1.2,
                    worldPosition.getZ() + 0.5, 1, 0, 0, 0, 0);
        }
        setChanged();
        return true;
    }

    @Override
    public void stepSecond() {
    }

    @Override
    public boolean wants(ItemStack held) {
        return !solidsOf(held).isEmpty();
    }

    @Override
    public void use(Player player, InteractionHand hand, ItemStack held) {
        Mixture solids = solidsOf(held);
        // Magnesium lights the pot, except where it is itself the reducer and there is not yet enough of it (uranium).
        if (Thermite.ignites(solids) && !com.trtr.chem.Uranium.wantsMagnesium(charge)) {
            if (ignite()) {
                held.consume(1, player);
                if (welded > 0) player.displayClientMessage(Component.translatable("message.trtr.rails_welded", welded), true);
                return;
            }
        } else if (add(solids)) {
            held.consume(1, player);
            sound(SoundEvents.SAND_PLACE, 1.0F);
        }
        player.displayClientMessage(status(), true);
    }

    @Override
    public void dropContents() {
        if (!charge.isEmpty()) {
            drop(FluidItems.crystals(charge));
        }
    }

    @Override
    public Component status() {
        return top(Component.translatable("message.trtr.thermite_pot", number(charge.totalMoles()),
                Component.translatable(Thermite.ignitable(charge) ? "message.trtr.thermite_ready" : "message.trtr.thermite_not_ready")),
                charge);
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.put("charge", MixtureNbt.write(charge));
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        charge = MixtureNbt.read(tag.getCompound("charge"));
    }
}
