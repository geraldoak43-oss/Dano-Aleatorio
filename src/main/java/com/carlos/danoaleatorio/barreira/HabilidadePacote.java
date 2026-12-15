package com.carlos.danoaleatorio.barreira;

import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/** Cliente -> servidor: 0 = trocar habilidade, 1 = apertou a tecla, 2 = soltou a tecla. */
public class HabilidadePacote {
    public final int acao;

    public HabilidadePacote(int acao) {
        this.acao = acao;
    }

    public static void escrever(HabilidadePacote p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.acao);
    }

    public static HabilidadePacote ler(FriendlyByteBuf buf) {
        return new HabilidadePacote(buf.readVarInt());
    }

    public static void tratar(HabilidadePacote p, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> {
            ServerPlayer jogador = c.getSender();
            if (jogador != null) AzulEventos.tratarAcao(jogador, p.acao);
        });
        c.setPacketHandled(true);
    }
}
