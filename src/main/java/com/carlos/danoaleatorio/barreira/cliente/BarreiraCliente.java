package com.carlos.danoaleatorio.barreira.cliente;

import java.util.HashMap;
import java.util.Map;

import org.lwjgl.glfw.GLFW;

import com.carlos.danoaleatorio.barreira.AlternarPacote;
import com.carlos.danoaleatorio.barreira.BarreiraInfinita;
import com.carlos.danoaleatorio.barreira.Rede;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Lado do jogador: tecla X e o efeito do mob achatado. */
public final class BarreiraCliente {
    public static final KeyMapping TECLA = new KeyMapping(
        "key.barreirainfinita.alternar", GLFW.GLFW_KEY_X, "key.categories.barreirainfinita");

    /** id da entidade -> tick do jogo em que o achatamento termina */
    private static final Map<Integer, Long> ESMAGADOS = new HashMap<>();

    private BarreiraCliente() {}

    public static void marcarEsmagado(int id, int duracao) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        ESMAGADOS.put(id, mc.level.getGameTime() + duracao);
    }

    @Mod.EventBusSubscriber(modid = BarreiraInfinita.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class NoMod {
        @SubscribeEvent
        public static void teclas(RegisterKeyMappingsEvent ev) {
            ev.register(TECLA);
        }
    }

    @Mod.EventBusSubscriber(modid = BarreiraInfinita.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class NoJogo {
        @SubscribeEvent
        public static void tique(TickEvent.ClientTickEvent ev) {
            if (ev.phase != TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            while (TECLA.consumeClick()) {
                if (mc.player != null && mc.screen == null) {
                    Rede.CANAL.sendToServer(new AlternarPacote());
                }
            }
            if (mc.level != null && !ESMAGADOS.isEmpty()) {
                long agora = mc.level.getGameTime();
                ESMAGADOS.values().removeIf(fim -> fim < agora);
            }
        }

        @SubscribeEvent
        public static void desenhar(RenderLivingEvent.Pre<?, ?> ev) {
            if (ESMAGADOS.isEmpty()) return;
            if (ESMAGADOS.containsKey(ev.getEntity().getId())) {
                // achatado no chão: largo e baixo
                ev.getPoseStack().scale(1.3F, 0.55F, 1.3F);
            }
        }
    }
}
