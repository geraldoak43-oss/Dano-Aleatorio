package com.carlos.danoaleatorio.barreira;

import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Servidor -> clientes: um mob está sendo sugado pelo Azul (ele estica e afina na direção do centro). */
public class SugadoPacote {
    public final int id;
    public final float cx, cy, cz, distInicial;

    public SugadoPacote(int id, float cx, float cy, float cz, float distInicial) {
        this.id = id; this.cx = cx; this.cy = cy; this.cz = cz; this.distInicial = distInicial;
    }

    public static void escrever(SugadoPacote p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.id);
        buf.writeFloat(p.cx); buf.writeFloat(p.cy); buf.writeFloat(p.cz); buf.writeFloat(p.distInicial);
    }

    public static SugadoPacote ler(FriendlyByteBuf buf) {
        return new SugadoPacote(buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat());
    }

    public static void tratar(SugadoPacote p, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
            () -> () -> com.carlos.danoaleatorio.barreira.cliente.AzulCliente.marcarSugado(p.id, p.cx, p.cy, p.cz, p.distInicial)));
        c.setPacketHandled(true);
    }
}
