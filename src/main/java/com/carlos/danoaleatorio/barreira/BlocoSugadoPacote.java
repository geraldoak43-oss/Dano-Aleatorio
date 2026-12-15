package com.carlos.danoaleatorio.barreira;

import java.util.function.Supplier;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Servidor -> clientes: um bloco foi puxado pelo Azul (anima o bloco sendo sugado). */
public class BlocoSugadoPacote {
    public final int estado;
    public final BlockPos pos;
    public final float cx, cy, cz;

    public BlocoSugadoPacote(int estado, BlockPos pos, float cx, float cy, float cz) {
        this.estado = estado; this.pos = pos; this.cx = cx; this.cy = cy; this.cz = cz;
    }

    public static void escrever(BlocoSugadoPacote p, FriendlyByteBuf buf) {
        buf.writeVarInt(p.estado);
        buf.writeBlockPos(p.pos);
        buf.writeFloat(p.cx); buf.writeFloat(p.cy); buf.writeFloat(p.cz);
    }

    public static BlocoSugadoPacote ler(FriendlyByteBuf buf) {
        return new BlocoSugadoPacote(buf.readVarInt(), buf.readBlockPos(), buf.readFloat(), buf.readFloat(), buf.readFloat());
    }

    public static void tratar(BlocoSugadoPacote p, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
            () -> () -> com.carlos.danoaleatorio.barreira.cliente.AzulCliente.blocoSugado(p.estado, p.pos, p.cx, p.cy, p.cz)));
        c.setPacketHandled(true);
    }
}
