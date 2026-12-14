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

    /** id da entidade -> {tick em que começou a achatar, tick em que termina} */
    private static final Map<Integer, long[]> ESMAGADOS = new HashMap<>();

    private BarreiraCliente() {}

    public static void marcarEsmagado(int id, int duracao) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long agora = mc.level.getGameTime();
        long[] atual = ESMAGADOS.get(id);
        long inicio = (atual != null && atual[1] >= agora) ? atual[0] : agora;   // continua a transição se já estava achatando
        ESMAGADOS.put(id, new long[] {inicio, agora + duracao});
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
                ESMAGADOS.values().removeIf(v -> v[1] < agora);
            }
        }

        @SubscribeEvent
        public static void desenhar(RenderLivingEvent.Pre<?, ?> ev) {
            if (ESMAGADOS.isEmpty()) return;
            long[] v = ESMAGADOS.get(ev.getEntity().getId());
            if (v != null) {
                // vai ficando achatado em ~8 ticks e vira uma panqueca: bem largo e fininho
                long agora = Minecraft.getInstance().level.getGameTime();
                float t = Math.min(1.0F, (agora - v[0] + ev.getPartialTick()) / 8.0F);
                float largura = 1.0F + 0.7F * t;
                float altura = 1.0F - 0.88F * t;
                ev.getPoseStack().scale(largura, altura, largura);
            }
        }
    }
}
