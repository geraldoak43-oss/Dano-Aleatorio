package com.carlos.danoaleatorio;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Cada golpe corpo a corpo do jogador causa um dano sorteado de 1 a 1.000,
 * não importa a arma. O sorteio vale para o dano final (depois da armadura do alvo),
 * então o número sorteado é exatamente o que tira da vida do alvo.
 */
@Mod(DanoAleatorio.MODID)
public class DanoAleatorio {
    public static final String MODID = "danoaleatorio";
    public static final int DANO_MINIMO = 1;
    public static final int DANO_MAXIMO = 1000;

    public DanoAleatorio() {
        MinecraftForge.EVENT_BUS.register(this);
    }

    @SubscribeEvent
    public void aoCausarDano(LivingDamageEvent ev) {
        LivingEntity alvo = ev.getEntity();
        if (alvo.level().isClientSide()) return;

        // Só golpe corpo a corpo de um jogador: quem causou e quem bateu de fato são o mesmo
        // (flechas, tridentes, explosões etc. têm "causador direto" diferente do jogador).
        if (!(ev.getSource().getEntity() instanceof ServerPlayer jogador)) return;
        if (ev.getSource().getDirectEntity() != jogador) return;
        if (alvo == jogador) return;
        // Só golpes de ataque (não dano de fogo/espinhos etc. com o jogador como causador)
        if (!ev.getSource().is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK)) return;

        int dano = DANO_MINIMO + alvo.getRandom().nextInt(DANO_MAXIMO - DANO_MINIMO + 1);
        ev.setAmount(dano);
        jogador.displayClientMessage(Component.literal("§6Dano: §c" + dano), true);
    }
}
