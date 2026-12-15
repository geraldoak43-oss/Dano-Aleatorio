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
    public final float nx;
    public final float nz;
    public final int modo;   // 0 = espremido, 1 = esticado (Azul)

    public EsmagarPacote(int idEntidade, int duracao, float nx, float nz, int modo) {
        this.idEntidade = idEntidade;
        this.duracao = duracao;
        this.nx = nx;
        this.nz = nz;
        this.modo = modo;
    }

    public static void escrever(EsmagarPacote p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.idEntidade);
        buf.writeVarInt(p.duracao);
        buf.writeFloat(p.nx);
        buf.writeFloat(p.nz);
        buf.writeVarInt(p.modo);
    }

    public static EsmagarPacote ler(FriendlyByteBuf buf) {
        return new EsmagarPacote(buf.readVarInt(), buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readVarInt());
    }

    public static void tratar(EsmagarPacote p, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
            () -> () -> com.carlos.danoaleatorio.barreira.cliente.BarreiraCliente.marcarEsmagado(p.idEntidade, p.duracao, p.nx, p.nz, p.modo)));
        c.setPacketHandled(true);
    }
}
