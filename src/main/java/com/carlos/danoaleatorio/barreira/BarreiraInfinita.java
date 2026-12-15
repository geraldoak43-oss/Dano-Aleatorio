package com.carlos.danoaleatorio.barreira;

import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;

/**
 * Barreira Infinita (estilo "Infinito" do Gojo). Ligada/desligada com a tecla X.
 * Com ela ligada nada te machuca, projéteis param a 1 bloco de você e mobs não chegam perto:
 * se você andar contra um mob, ele é empurrado, e se não tiver pra onde ir, é esmagado.
 */
@Mod(BarreiraInfinita.MODID)
public class BarreiraInfinita {
    public static final String MODID = "barreirainfinita";

    public BarreiraInfinita() {
        Rede.registrar();
        MinecraftForge.EVENT_BUS.register(new BarreiraEventos());
        MinecraftForge.EVENT_BUS.register(new AzulEventos());
    }
}
