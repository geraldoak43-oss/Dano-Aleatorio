package com.carlos.danoaleatorio.barreira;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

/** Canal de rede: tecla X (cliente -> servidor) e efeito de esmagamento (servidor -> cliente). */
public final class Rede {
    private static final String VERSAO = "1";
    public static final SimpleChannel CANAL = NetworkRegistry.newSimpleChannel(
        new ResourceLocation(BarreiraInfinita.MODID, "principal"), () -> VERSAO, VERSAO::equals, VERSAO::equals);

    private Rede() {}

    public static void registrar() {
        CANAL.registerMessage(0, AlternarPacote.class, AlternarPacote::escrever, AlternarPacote::ler, AlternarPacote::tratar);
        CANAL.registerMessage(1, EsmagarPacote.class, EsmagarPacote::escrever, EsmagarPacote::ler, EsmagarPacote::tratar);
        CANAL.registerMessage(2, HabilidadePacote.class, HabilidadePacote::escrever, HabilidadePacote::ler, HabilidadePacote::tratar);
        CANAL.registerMessage(3, AzulPacote.class, AzulPacote::escrever, AzulPacote::ler, AzulPacote::tratar);
        CANAL.registerMessage(4, SugadoPacote.class, SugadoPacote::escrever, SugadoPacote::ler, SugadoPacote::tratar);
        CANAL.registerMessage(5, BlocoSugadoPacote.class, BlocoSugadoPacote::escrever, BlocoSugadoPacote::ler, BlocoSugadoPacote::tratar);
        CANAL.registerMessage(6, BlocoRepelidoPacote.class, BlocoRepelidoPacote::escrever, BlocoRepelidoPacote::ler, BlocoRepelidoPacote::tratar);
        CANAL.registerMessage(7, BuracoPacote.class, BuracoPacote::escrever, BuracoPacote::ler, BuracoPacote::tratar);
    }
}
