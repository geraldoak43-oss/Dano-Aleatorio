package com.carlos.danoaleatorio.barreira;

import java.util.function.Supplier;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Servidor -> clientes: um bloco foi estilhaçado pelo Vermelho e voa para longe (repulsão). */
public class BlocoRepelidoPacote {
    public final int estado;
    public final BlockPos pos;
    public final float dx, dy, dz;

    public BlocoRepelidoPacote(int estado, BlockPos pos, float dx, float dy, float dz) {
        this.estado = estado; this.pos = pos; this.dx = dx; this.dy = dy; this.dz = dz;
    }

    public static void escrever(BlocoRepelidoPacote p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.estado);
        buf.writeBlockPos(p.pos);
        buf.writeFloat(p.dx); buf.writeFloat(p.dy); buf.writeFloat(p.dz);
    }

    public static BlocoRepelidoPacote ler(FriendlyByteBuf buf) {
        return new BlocoRepelidoPacote(buf.readVarInt(), buf.readBlockPos(), buf.readFloat(), buf.readFloat(), buf.readFloat());
    }

    public static void tratar(BlocoRepelidoPacote p, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
            () -> () -> com.carlos.danoaleatorio.barreira.cliente.AzulCliente.blocoRepelido(p.estado, p.pos, p.dx, p.dy, p.dz)));
        c.setPacketHandled(true);
    }
}
