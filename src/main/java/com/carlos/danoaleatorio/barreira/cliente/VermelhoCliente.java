package com.carlos.danoaleatorio.barreira.cliente;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.carlos.danoaleatorio.barreira.BarreiraInfinita;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/** Buracos que o Vermelho abre nos mobs que ele atravessa. */
public final class VermelhoCliente {
    private static final ResourceLocation BURACO = new ResourceLocation(BarreiraInfinita.MODID, "textures/effect/vermelho_buraco.png");
    private static final int DURACAO = 36;

    private static final class Buraco {
        int id; float ox, oy, oz; double ax, ay, az; long inicio;
    }
    private static final List<Buraco> BURACOS = new ArrayList<>();

    private VermelhoCliente() {}

    public static void buraco(int id, float ox, float oy, float oz, double ax, double ay, double az) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        Buraco b = new Buraco();
        b.id = id; b.ox = ox; b.oy = oy; b.oz = oz; b.ax = ax; b.ay = ay; b.az = az;
        b.inicio = mc.level.getGameTime();
        if (BURACOS.size() < 100) BURACOS.add(b);
    }

    @Mod.EventBusSubscriber(modid = BarreiraInfinita.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class NoJogo {
        @SubscribeEvent
        public static void mundo(RenderLevelStageEvent ev) {
            if (ev.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
            if (BURACOS.isEmpty()) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) { BURACOS.clear(); return; }
            PoseStack ps = ev.getPoseStack();
            Vec3 cam = ev.getCamera().getPosition();
            float parcial = ev.getPartialTick();
            long agora = mc.level.getGameTime();
            MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();

            Iterator<Buraco> it = BURACOS.iterator();
            while (it.hasNext()) {
                Buraco b = it.next();
                float idade = agora - b.inicio + parcial;
                if (idade >= DURACAO) { it.remove(); continue; }
                Entity e = mc.level.getEntity(b.id);
                double x = b.ax, y = b.ay, z = b.az;
                float tam = 1.4F;
                if (e != null) {
                    Vec3 pe = e.getPosition(parcial);
                    x = pe.x + b.ox; y = pe.y + b.oy; z = pe.z + b.oz;
                    tam = Math.max(0.8F, Math.min(2.0F, e.getBbWidth() * 1.3F));
                }
                float cresce = Math.min(1.0F, idade / 4.0F);
                int alfa = idade > DURACAO - 10 ? (int) (255 * (DURACAO - idade) / 10.0F) : 255;
                ps.pushPose();
                ps.translate(x - cam.x, y - cam.y, z - cam.z);
                ps.mulPose(ev.getCamera().rotation());
                VertexConsumer vc = buf.getBuffer(RenderType.entityTranslucentEmissive(BURACO));
                Matrix4f m = ps.last().pose();
                Matrix3f n = ps.last().normal();
                float h = tam * cresce / 2.0F;
                ponto(vc, m, n, -h, -h, 0, 1, alfa); ponto(vc, m, n, h, -h, 1, 1, alfa);
                ponto(vc, m, n, h, h, 1, 0, alfa);   ponto(vc, m, n, -h, h, 0, 0, alfa);
                ps.popPose();
            }
            buf.endBatch();
        }

        @SubscribeEvent
        public static void limpar(net.minecraftforge.event.TickEvent.ClientTickEvent ev) {
            if (Minecraft.getInstance().level == null) BURACOS.clear();
        }

        private static void ponto(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float u, float v, int a) {
            vc.vertex(m, x, y, 0.0F).color(255, 255, 255, a).uv(u, v)
                .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(n, 0.0F, 0.0F, 1.0F).endVertex();
        }
    }
}
