package com.carlos.danoaleatorio.barreira.cliente;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import com.carlos.danoaleatorio.barreira.BarreiraInfinita;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Lado do jogador do Azul: esfera 3D com riscos girando, blocos sendo sugados e mobs esticando. */
public final class AzulCliente {
    private static final ResourceLocation RISCO = new ResourceLocation(BarreiraInfinita.MODID, "textures/effect/azul_risco.png");
    private static final ResourceLocation NUCLEO = new ResourceLocation(BarreiraInfinita.MODID, "textures/effect/azul_nucleo.png");

    private static final float ESC = 1.9F * 1.35F;   // tamanho dos riscos
    public static final float TAMANHO = 1.35F;   // tamanho geral do Azul
    public static final float TICKS_SURGIR = 22.0F;
    private static final int N_RISCOS = 16;
    private static final Quaternionf[] BASE = new Quaternionf[N_RISCOS];
    private static final float[] VEL = new float[N_RISCOS];
    private static final float[] TAM = new float[N_RISCOS];

    static {
        Random r = new Random(1234L);
        for (int i = 0; i < N_RISCOS; i++) {
            BASE[i] = new Quaternionf().rotationXYZ(r.nextFloat() * 6.2832F, r.nextFloat() * 6.2832F, r.nextFloat() * 6.2832F);
            VEL[i] = (0.12F + r.nextFloat() * 0.2F) * (r.nextBoolean() ? 1 : -1);
            TAM[i] = 2.3F + r.nextFloat() * 1.1F;
        }
    }

    /** dono -> {x anterior, y, z, x atual, y, z, tick da última atualização} */
    private static final Map<UUID, double[]> AZUIS = new HashMap<>();
    /** id do mob -> {cx, cy, cz, distância inicial, tick da última atualização} */
    private static final Map<Integer, float[]> SUGADOS = new HashMap<>();

    private static final class BlocoSug {
        BlockState estado; BlockPos pos; float cx, cy, cz; long inicio; boolean repelir;
    }
    private static final int DURACAO_BLOCO = 14;
    private static final int DURACAO_REP = 14;
    private static final List<BlocoSug> BLOCOS = new ArrayList<>();

    private AzulCliente() {}

    // ---------------------------------------------------------------- pacotes
    public static void atualizarAzul(UUID dono, double x, double y, double z, boolean ativo) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        if (!ativo) { AZUIS.remove(dono); return; }
        long agora = mc.level.getGameTime();
        double[] a = AZUIS.get(dono);
        if (a == null) {
            AZUIS.put(dono, new double[] {x, y, z, x, y, z, agora, agora});
        } else {
            a[0] = a[3]; a[1] = a[4]; a[2] = a[5];
            a[3] = x; a[4] = y; a[5] = z; a[6] = agora;
        }
    }

    public static void marcarSugado(int id, float cx, float cy, float cz, float distInicial) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        SUGADOS.put(id, new float[] {cx, cy, cz, distInicial, mc.level.getGameTime()});
    }

    public static void blocoSugado(int estadoId, BlockPos pos, float cx, float cy, float cz) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        BlocoSug b = new BlocoSug();
        b.estado = Block.stateById(estadoId);
        b.pos = pos; b.cx = cx; b.cy = cy; b.cz = cz;
        b.inicio = mc.level.getGameTime();
        if (BLOCOS.size() < 900) BLOCOS.add(b);
    }

    /** Bloco estilhaçado pelo Vermelho: voa para longe girando e encolhe. (cx,cy,cz = direção) */
    public static void blocoRepelido(int estadoId, BlockPos pos, float dx, float dy, float dz) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        BlocoSug b = new BlocoSug();
        b.estado = Block.stateById(estadoId);
        b.pos = pos; b.cx = dx; b.cy = dy; b.cz = dz; b.repelir = true;
        b.inicio = mc.level.getGameTime();
        if (BLOCOS.size() < 900) BLOCOS.add(b);
    }

    // ---------------------------------------------------------------- desenho
    private static void vert(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float u, float v, int a) {
        vc.vertex(m, x, y, 0.0F).color(255, 255, 255, a).uv(u, v)
            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(n, 0.0F, 0.0F, 1.0F).endVertex();
    }

    /** Quadrado de textura nos dois lados (aditivo). */
    private static void quad(VertexConsumer vc, PoseStack ps, float s, int alfa) {
        Matrix4f m = ps.last().pose();
        Matrix3f n = ps.last().normal();
        float h = s / 2.0F;
        vert(vc, m, n, -h, -h, 0, 1, alfa); vert(vc, m, n, h, -h, 1, 1, alfa);
        vert(vc, m, n, h, h, 1, 0, alfa);   vert(vc, m, n, -h, h, 0, 0, alfa);
        vert(vc, m, n, -h, h, 0, 0, alfa);  vert(vc, m, n, h, h, 1, 0, alfa);
        vert(vc, m, n, h, -h, 1, 1, alfa);  vert(vc, m, n, -h, -h, 0, 1, alfa);
    }

    @Mod.EventBusSubscriber(modid = BarreiraInfinita.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
    public static final class NoJogo {
        @SubscribeEvent
        public static void mundo(RenderLevelStageEvent ev) {
            if (ev.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) return;
            if (AZUIS.isEmpty() && BLOCOS.isEmpty()) return;

            PoseStack ps = ev.getPoseStack();
            Vec3 cam = ev.getCamera().getPosition();
            float parcial = ev.getPartialTick();
            long agora = mc.level.getGameTime();
            float tempo = agora + parcial;
            MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();

            // ---- blocos sendo sugados
            Iterator<BlocoSug> ib = BLOCOS.iterator();
            while (ib.hasNext()) {
                BlocoSug b = ib.next();
                float p = (agora - b.inicio + parcial) / (b.repelir ? DURACAO_REP : DURACAO_BLOCO);
                if (p >= 1.0F) { ib.remove(); continue; }
                if (p < 0.0F) p = 0.0F;
                if (b.estado.getRenderShape() != RenderShape.MODEL) continue;
                double ix = b.pos.getX() + 0.5D, iy = b.pos.getY() + 0.5D, iz = b.pos.getZ() + 0.5D;
                if (b.repelir) {
                    float e2 = 1.0F - (1.0F - p) * (1.0F - p);
                    ps.pushPose();
                    ps.translate(ix + b.cx * e2 * 5.0D - cam.x, iy + b.cy * e2 * 5.0D - 2.0D * p * p - cam.y, iz + b.cz * e2 * 5.0D - cam.z);
                    ps.mulPose(Axis.YP.rotationDegrees(p * 420.0F));
                    ps.mulPose(Axis.XP.rotationDegrees(p * 300.0F));
                    float sc = Math.max(0.02F, 1.0F - p * p);
                    ps.scale(sc, sc, sc);
                    ps.translate(-0.5D, -0.5D, -0.5D);
                    mc.getBlockRenderer().renderSingleBlock(b.estado, ps, buf, LightTexture.FULL_BRIGHT, OverlayTexture.NO_OVERLAY);
                    ps.popPose();
                    continue;
                }
                double dx = b.cx - ix, dy = b.cy - iy, dz = b.cz - iz;
                double len = Math.sqrt(dx * dx + dy * dy + dz * dz);
                if (len < 0.01D) continue;
                float e = p * p;
                ps.pushPose();
                ps.translate(ix + dx * e - cam.x, iy + dy * e - cam.y, iz + dz * e - cam.z);
                ps.mulPose(new Quaternionf().rotationTo(0.0F, 1.0F, 0.0F, (float) (dx / len), (float) (dy / len), (float) (dz / len)));
                ps.scale(fino(p), comprimento(p), fino(p));
                ps.translate(-0.5D, -0.5D, -0.5D);
                int luz = LevelRenderer.getLightColor(mc.level, b.pos);
                mc.getBlockRenderer().renderSingleBlock(b.estado, ps, buf, luz, OverlayTexture.NO_OVERLAY);
                ps.popPose();
            }
            buf.endBatch();

            // ---- esferas azuis
            Iterator<Map.Entry<UUID, double[]>> ia = AZUIS.entrySet().iterator();
            while (ia.hasNext()) {
                double[] a = ia.next().getValue();
                if (agora - (long) a[6] > 4) { ia.remove(); continue; }
                double x = a[0] + (a[3] - a[0]) * parcial, y = a[1] + (a[4] - a[1]) * parcial, z = a[2] + (a[5] - a[2]) * parcial;
                float pulso = (1.0F + 0.06F * (float) Math.sin(tempo * 0.8F)) * surgir((agora - (long) a[7] + parcial) / TICKS_SURGIR);

                ps.pushPose();
                ps.translate(x - cam.x, y - cam.y, z - cam.z);
                ps.mulPose(Axis.YP.rotation(tempo * 0.03F));

                RenderType tr = RenderType.eyes(RISCO);
                VertexConsumer vc = buf.getBuffer(tr);
                for (int i = 0; i < N_RISCOS; i++) {
                    ps.pushPose();
                    ps.mulPose(BASE[i]);
                    ps.mulPose(Axis.ZP.rotation(tempo * VEL[i]));
                    float s = TAM[i] * pulso * ESC;
                    ps.translate(0.25D * s, 0.0D, 0.0D);
                    quad(vc, ps, s, 255);
                    ps.popPose();
                }
                buf.endBatch(tr);

                RenderType tn = RenderType.eyes(NUCLEO);
                VertexConsumer vn = buf.getBuffer(tn);
                ps.mulPose(ev.getCamera().rotation());
                quad(vn, ps, 8.0F * pulso * TAMANHO, 150);
                quad(vn, ps, 3.6F * pulso * TAMANHO, 255);
                quad(vn, ps, 1.5F * pulso * TAMANHO, 255);
                buf.endBatch(tn);
                ps.popPose();
            }
        }

        @SubscribeEvent
        public static void mob(RenderLivingEvent.Pre<?, ?> ev) {
            if (SUGADOS.isEmpty()) return;
            LivingEntity e = ev.getEntity();
            float[] v = SUGADOS.get(e.getId());
            if (v == null) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || mc.level.getGameTime() - (long) v[4] > 5) { SUGADOS.remove(e.getId()); return; }
            double h = e.getBbHeight() / 2.0D;
            Vec3 c = e.getPosition(ev.getPartialTick()).add(0.0D, h, 0.0D);
            double dx = v[0] - c.x, dy = v[1] - c.y, dz = v[2] - c.z;
            double dist = Math.sqrt(dx * dx + dy * dy + dz * dz);
            if (dist < 0.05D) return;
            float p = (float) Math.min(1.0D, Math.max(0.0D, 1.0D - dist / Math.max(1.0F, v[3])));
            PoseStack ps = ev.getPoseStack();
            Quaternionf q = new Quaternionf().rotationTo(0.0F, 1.0F, 0.0F, (float) (dx / dist), (float) (dy / dist), (float) (dz / dist));
            ps.translate(0.0D, h, 0.0D);
            ps.mulPose(q);
            ps.scale(fino(p), comprimento(p), fino(p));
            ps.mulPose(new Quaternionf(q).conjugate());
            ps.translate(0.0D, -h, 0.0D);
        }

        @SubscribeEvent
        public static void limpar(net.minecraftforge.event.TickEvent.ClientTickEvent ev) {
            if (ev.phase != net.minecraftforge.event.TickEvent.Phase.END) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null) {
                AZUIS.clear(); SUGADOS.clear(); BLOCOS.clear();
            }
        }
    }

    /** Animação de surgimento: começa pequeno e cresce com um leve estouro até o tamanho final. */
    public static float surgir(float t) {
        if (t >= 1.0F) return 1.0F;
        if (t <= 0.0F) return 0.0F;
        float c1 = 1.70158F, c3 = c1 + 1.0F, u = t - 1.0F;
        return 1.0F + c3 * u * u * u + c1 * u * u;
    }

    /** Fica fino (largura) conforme é puxado: o "~•" do Carlos. */
    private static float fino(float p) {
        return Math.max(0.03F, (float) Math.pow(1.0F - p, 1.25D));
    }

    /** Estica na direção do centro e, no fim, some. */
    private static float comprimento(float p) {
        float estica = 1.0F + 3.0F * Math.min(1.0F, p / 0.8F);
        float sumir = 1.0F;
        if (p > 0.8F) {
            float t = (p - 0.8F) / 0.2F;
            sumir = Math.max(0.02F, 1.0F - t * t * (3.0F - 2.0F * t));
        }
        return estica * sumir;
    }
}
