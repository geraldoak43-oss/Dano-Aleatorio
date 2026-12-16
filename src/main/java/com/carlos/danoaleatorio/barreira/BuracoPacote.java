package com.carlos.danoaleatorio.barreira;

import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Servidor -> clientes: o Vermelho atravessou um mob (aparece um buraco nele). */
public class BuracoPacote {
    public final int id;
    public final float ox, oy, oz;      // posição do buraco relativa ao mob
    public final double ax, ay, az;     // posição absoluta (se o mob já sumiu)

    public BuracoPacote(int id, float ox, float oy, float oz, double ax, double ay, double az) {
        this.id = id; this.ox = ox; this.oy = oy; this.oz = oz; this.ax = ax; this.ay = ay; this.az = az;
    }

    public static void escrever(BuracoPacote p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.id);
        buf.writeFloat(p.ox); buf.writeFloat(p.oy); buf.writeFloat(p.oz);
        buf.writeDouble(p.ax); buf.writeDouble(p.ay); buf.writeDouble(p.az);
    }

    public static BuracoPacote ler(FriendlyByteBuf buf) {
        return new BuracoPacote(buf.readVarInt(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
            buf.readDouble(), buf.readDouble(), buf.readDouble());
    }

    public static void tratar(BuracoPacote p, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
            () -> () -> com.carlos.danoaleatorio.barreira.cliente.VermelhoCliente.buraco(p.id, p.ox, p.oy, p.oz, p.ax, p.ay, p.az)));
        c.setPacketHandled(true);
    }
}
