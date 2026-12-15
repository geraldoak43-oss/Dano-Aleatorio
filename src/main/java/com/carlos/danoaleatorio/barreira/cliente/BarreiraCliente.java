package com.carlos.danoaleatorio.barreira.cliente;

import java.util.HashMap;
import java.util.Map;

import org.lwjgl.glfw.GLFW;

import com.carlos.danoaleatorio.barreira.AlternarPacote;
import com.carlos.danoaleatorio.barreira.BarreiraInfinita;
import com.carlos.danoaleatorio.barreira.HabilidadePacote;
import com.carlos.danoaleatorio.barreira.Rede;

import com.mojang.math.Axis;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.InputEvent;
import net.minecraftforge.client.event.RegisterKeyMappingsEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Lado do jogador: tecla X e o efeito do mob achatado. */
public final class BarreiraCliente {
    public static final KeyMapping TECLA = new KeyMapping(
        "key.barreirainfinita.alternar", GLFW.GLFW_KEY_X, "key.categories.barreirainfinita");

    public static final KeyMapping TECLA_HABILIDADE = new KeyMapping(
        "key.barreirainfinita.habilidade", GLFW.GLFW_KEY_C, "key.categories.barreirainfinita");
    private static boolean segurando;

    /** id da entidade -> {tick em que começou, tick em que termina, direção x, direção z, modo} */
    private static final Map<Integer, float[]> ESMAGADOS = new HashMap<>();

    private BarreiraCliente() {}

    public static void marcarEsmagado(int id, int duracao, float nx, float nz, int modo) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        long agora = mc.level.getGameTime();
        float[] atual = ESMAGADOS.get(id);
        long inicio = (atual != null && atual[1] >= agora) ? (long) atual[0] : agora;   // continua a transição se já estava sendo espremido
        ESMAGADOS.put(id, new float[] {inicio, agora + duracao, nx, nz, modo});
    }

    @Mod.EventBusSubscriber(modid = BarreiraInfinita.MODID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class NoMod {
        @SubscribeEvent
        public static void teclas(RegisterKeyMappingsEvent ev) {
            ev.register(TECLA);
            ev.register(TECLA_HABILIDADE);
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
            // habilidades: C segura/solta, V troca
            while (TECLA_HABILIDADE.consumeClick()) { /* só limpa o clique */ }
            boolean baixo = TECLA_HABILIDADE.isDown() && mc.player != null && mc.screen == null;
            if (baixo && !segurando) {
                segurando = true;
                Rede.CANAL.sendToServer(new HabilidadePacote(1));
            } else if (!baixo && segurando) {
                segurando = false;
                Rede.CANAL.sendToServer(new HabilidadePacote(2));
            }
            if (mc.level != null && !ESMAGADOS.isEmpty()) {
                long agora = mc.level.getGameTime();
                ESMAGADOS.values().removeIf(v -> v[1] < agora);
            }
        }

        @SubscribeEvent
        public static void clique(InputEvent.InteractionKeyMappingTriggered ev) {
            // segurando C o botão esquerdo vira "apagar com o Azul" (e não bate em nada)
            if (ev.isAttack() && TECLA_HABILIDADE.isDown()) {
                ev.setCanceled(true);
                ev.setSwingHand(false);
                Rede.CANAL.sendToServer(new HabilidadePacote(3));
            }
        }

        @SubscribeEvent
        public static void desenhar(RenderLivingEvent.Pre<?, ?> ev) {
            if (ESMAGADOS.isEmpty()) return;
            float[] v = ESMAGADOS.get(ev.getEntity().getId());
            if (v != null && v[4] == 2.0F) {
                // Azul apagando o mob: encolhe cada vez mais rápido até sumir
                long agora = Minecraft.getInstance().level.getGameTime();
                float total = Math.max(1.0F, v[1] - v[0]);
                float t = Math.min(1.0F, Math.max(0.0F, (agora - v[0] + ev.getPartialTick()) / total));
                float esc = Math.max(0.001F, 1.0F - (float) Math.pow(t, 1.5D));
                ev.getPoseStack().scale(esc, esc, esc);
                return;
            }
            if (v != null) {
                // espremido de lado entre você e a parede: fica fino na direção da prensa e mais largo/alto no resto
                long agora = Minecraft.getInstance().level.getGameTime();
                float t = Math.min(1.0F, (agora - v[0] + ev.getPartialTick()) / 8.0F);
                float fino, lado, alto;
                if (v[4] == 1.0F) {                  // Azul: esticado em direção ao centro (espaguetificação)
                    fino = 1.0F + 1.1F * t;
                    lado = 1.0F - 0.5F * t;
                    alto = 1.0F - 0.25F * t;
                } else {                             // esmagado na parede: fino na direção da prensa
                    fino = 1.0F - 0.85F * t;
                    lado = 1.0F + 0.6F * t;
                    alto = 1.0F + 0.12F * t;
                }
                float graus = (float) Math.toDegrees(Math.atan2(-v[3], v[2]));
                ev.getPoseStack().mulPose(Axis.YP.rotationDegrees(graus));
                ev.getPoseStack().scale(fino, alto, lado);
                ev.getPoseStack().mulPose(Axis.YP.rotationDegrees(-graus));
            }
        }
    }
}
