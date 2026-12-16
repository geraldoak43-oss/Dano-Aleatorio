package com.carlos.danoaleatorio.barreira;

import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** A bolinha do Vermelho. Guarda se já foi lançada (para os efeitos do lançamento). */
public class VermelhoEntidade extends AzulEntidade {
    private static final EntityDataAccessor<Integer> FASE = SynchedEntityData.defineId(VermelhoEntidade.class, EntityDataSerializers.INT);

    /** Só no cliente: tique (tickCount) em que o lançamento foi percebido; -1 se ainda não lançou. */
    public int lancadoEm = -1;

    public VermelhoEntidade(EntityType<? extends VermelhoEntidade> tipo, Level mundo) {
        super(tipo, mundo);
    }

    @Override
    protected void defineSynchedData() {
        super.defineSynchedData();
        this.entityData.define(FASE, 0);
    }

    public void lancar() {
        this.entityData.set(FASE, 1);
    }

    @Override
    public void tick() {
        super.tick();
        if (this.level().isClientSide && this.lancadoEm < 0 && this.entityData.get(FASE) == 1) this.lancadoEm = this.tickCount;
    }
}
