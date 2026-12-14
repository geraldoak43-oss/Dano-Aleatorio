package com.carlos.danoaleatorio.barreira;

import java.util.function.Supplier;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.network.NetworkEvent;

/** Enviado quando o jogador aperta X. */
public class AlternarPacote {
    public AlternarPacote() {}

    public static void escrever(AlternarPacote p, FriendlyByteBuf buf) {}

    public static AlternarPacote ler(FriendlyByteBuf buf) {
        return new AlternarPacote();
    }

    public static void tratar(AlternarPacote p, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context c = ctx.get();
        c.enqueueWork(() -> {
            ServerPlayer jogador = c.getSender();
            if (jogador != null) BarreiraEventos.alternar(jogador);
        });
        c.setPacketHandled(true);
    }
}
