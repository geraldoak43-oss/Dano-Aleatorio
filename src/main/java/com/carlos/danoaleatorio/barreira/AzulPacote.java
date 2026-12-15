package com.carlos.danoaleatorio.barreira;

import java.util.UUID;
import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.network.NetworkEvent;

/** Servidor -> clientes: onde está o Azul de um jogador (ou que ele sumiu). */
public class AzulPacote {
    public final UUID dono;
    public final double x, y, z;
    public final boolean ativo;

    public AzulPacote(UUID dono, double x, double y, double z, boolean ativo) {
        this.dono = dono; this.x = x; this.y = y; this.z = z; this.ativo = ativo;
    }

    public static void escrever(AzulPacote p, FriendlyByteBuf buf) {
        buf.writeUUID(p.dono);
        buf.writeDouble(p.x); buf.writeDouble(p.y); buf.writeDouble(p.z);
        buf.writeBoolean(p.ativo);
    }

    public static AzulPacote ler(FriendlyByteBuf buf) {
        return new AzulPacote(buf.readUUID(), buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readBoolean());
    }

    public static void tratar(AzulPacote p, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> DistExecutor.unsafeRunWhenOn(Dist.CLIENT,
            () -> () -> com.carlos.danoaleatorio.barreira.cliente.AzulCliente.atualizarAzul(p.dono, p.x, p.y, p.z, p.ativo)));
        c.setPacketHandled(true);
    }
}
