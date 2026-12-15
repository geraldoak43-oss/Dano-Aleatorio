package com.carlos.danoaleatorio.barreira;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.network.NetworkHooks;
import software.bernie.geckolib.animatable.GeoEntity;
import software.bernie.geckolib.core.animatable.instance.AnimatableInstanceCache;
import software.bernie.geckolib.core.animation.AnimatableManager;
import software.bernie.geckolib.core.animation.AnimationController;
import software.bernie.geckolib.core.animation.RawAnimation;
import software.bernie.geckolib.util.GeckoLibUtil;

/** A esfera 3D do Azul (modelo GeckoLib). Só existe enquanto o jogador segura C. */
public class AzulEntidade extends Entity implements GeoEntity {
    private static final RawAnimation GIRAR = RawAnimation.begin().thenLoop("animation.azul.girar");
    private final AnimatableInstanceCache cache = GeckoLibUtil.createInstanceCache(this);
    private int vida = 10;

    public AzulEntidade(EntityType<? extends AzulEntidade> tipo, Level mundo) {
        super(tipo, mundo);
        this.noPhysics = true;
    }

    /** O servidor chama isso todo tique enquanto o Azul está ligado. */
    public void manter(Vec3 centro) {
        this.setPos(centro.x, centro.y - 0.5D, centro.z);
        this.vida = 10;
    }

    @Override
    public void tick() {
        super.tick();
        if (!this.level().isClientSide && --this.vida <= 0) this.discard();
    }

    @Override
    public boolean isNoGravity() {
        return true;
    }

    @Override
    protected void defineSynchedData() {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public Packet<ClientGamePacketListener> getAddEntityPacket() {
        return NetworkHooks.getEntitySpawningPacket(this);
    }

    @Override
    public void registerControllers(AnimatableManager.ControllerRegistrar controladores) {
        controladores.add(new AnimationController<>(this, "girar", 0, estado -> estado.setAndContinue(GIRAR)));
    }

    @Override
    public AnimatableInstanceCache getAnimatableInstanceCache() {
        return cache;
    }
}
