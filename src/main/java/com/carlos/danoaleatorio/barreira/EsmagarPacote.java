package com.carlos.danoaleatorio.barreira;

import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Servidor avisa os jogadores que um mob está sendo esmagado (ele fica achatado na tela). */
public class EsmagarPacote {
    public final int idEntidade;
    public final int duracao;

    public EsmagarPacote(int idEntidade, int duracao) {
        this.idEntidade = idEntidade;
        this.duracao = duracao;
    }

    public static void escrever(EsmagarPacote p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.idEntidade);
        buf.writeVarInt(p.duracao);
    }

    public static EsmagarPacote ler(FriendlyByteBuf buf) {
        return new EsmagarPacote(buf.readVarInt(), buf.readVarInt());
    }

    public static void tratar(EsmagarPacote p, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
            () -> () -> com.carlos.danoaleatorio.barreira.cliente.BarreiraCliente.marcarEsmagado(p.idEntidade, p.duracao)));
        c.setPacketHandled(true);
    }
}
