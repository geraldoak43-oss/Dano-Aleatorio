package com.carlos.danoaleatorio.barreira.cliente;

import com.carlos.danoaleatorio.barreira.BarreiraInfinita;

import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = BarreiraInfinita.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class AzulRegistro {
    private AzulRegistro() {}

    @SubscribeEvent
    public static void renderers(EntityRenderersEvent.RegisterRenderers ev) {
        ev.registerEntityRenderer(BarreiraInfinita.AZUL.get(), AzulRenderer::new);
        ev.registerEntityRenderer(BarreiraInfinita.VERMELHO.get(), VermelhoRenderer::new);
    }
}
