package com.carlos.danoaleatorio.barreira;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.Level;

/** A esfera 3D do Vermelho (mesmo modelo do Azul, outra textura e outros efeitos). */
public class VermelhoEntidade extends AzulEntidade {
    public VermelhoEntidade(EntityType<? extends VermelhoEntidade> tipo, Level mundo) {
        super(tipo, mundo);
    }
}
