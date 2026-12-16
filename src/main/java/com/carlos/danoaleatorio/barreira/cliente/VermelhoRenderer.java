package com.carlos.danoaleatorio.barreira.cliente;

import com.carlos.danoaleatorio.barreira.BarreiraInfinita;
import com.carlos.danoaleatorio.barreira.VermelhoEntidade;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/**
 * O Vermelho como no anime: primeiro surge um risco vermelho, depois outro e outro, cruzando no mesmo ponto;
 * então aparece uma bolinha pequena e brilhante. No lançamento há um clarão e estilhaços pontudos voando.
 */
public class VermelhoRenderer extends GeoEntityRenderer<VermelhoEntidade> {
    private static final ResourceLocation TEXTURA = new ResourceLocation(BarreiraInfinita.MODID, "textures/entity/vermelho.png");
    private static final ResourceLocation RAIO = new ResourceLocation(BarreiraInfinita.MODID, "textures/effect/vermelho_raio.png");
    private static final ResourceLocation NUCLEO = new ResourceLocation(BarreiraInfinita.MODID, "textures/effect/vermelho_nucleo.png");
    private static final ResourceLocation ESTILHACO = new ResourceLocation(BarreiraInfinita.MODID, "textures/effect/vermelho_estilhaco.png");

    private static final float[] ANGULO = {18.0F, -32.0F, 72.0F, -62.0F, 48.0F, -8.0F};
    private static final float[] VEL = {0.5F, -0.6F, 0.4F, -0.5F, 0.6F, -0.4F};
    private static final float[] COMPR = {18.0F, 15.0F, 20.0F, 13.0F, 17.0F, 14.0F};
    private static final float[] INICIO = {0.0F, 4.0F, 8.0F, 12.0F, 15.0F, 18.0F};   // um risco depois do outro
    private static final float BOLA_INICIO = 17.0F;                                 // a bolinha surge depois dos primeiros riscos

    public VermelhoRenderer(EntityRendererProvider.Context contexto) {
        super(contexto, new DefaultedEntityGeoModel<VermelhoEntidade>(new ResourceLocation(BarreiraInfinita.MODID, "azul"), false) {
            @Override
            public ResourceLocation getTextureResource(VermelhoEntidade animatable) {
                return TEXTURA;
            }
        });
        this.shadowRadius = 0.0F;
    }

    private static void retangulo(VertexConsumer vc, PoseStack ps, float w, float h, int alfa) {
        Matrix4f m = ps.last().pose();
        Matrix3f n = ps.last().normal();
        float a = w / 2.0F, b = h / 2.0F;
        v(vc, m, n, -a, -b, 0, 1, alfa); v(vc, m, n, a, -b, 1, 1, alfa);
        v(vc, m, n, a, b, 1, 0, alfa);   v(vc, m, n, -a, b, 0, 0, alfa);
    }

    private static void v(VertexConsumer vc, Matrix4f m, Matrix3f n, float x, float y, float u, float vv, int a) {
        vc.vertex(m, x, y, 0.0F).color(255, 255, 255, a).uv(u, vv)
            .overlayCoords(OverlayTexture.NO_OVERLAY).uv2(LightTexture.FULL_BRIGHT).normal(n, 0.0F, 0.0F, 1.0F).endVertex();
    }

    private static float limitar(float x) {
        return Math.max(0.0F, Math.min(1.0F, x));
    }

    @Override
    public void render(VermelhoEntidade e, float guinada, float parcial, PoseStack ps, MultiBufferSource buf, int luz) {
        float t = e.tickCount + parcial;
        float bola = AzulCliente.surgir(limitar((t - BOLA_INICIO) / 10.0F));
        float depois = e.lancadoEm >= 0 ? (e.tickCount - e.lancadoEm) + parcial : -1.0F;

        // bolinha 3D bem pequena
        if (bola > 0.01F) {
            float esc = 0.3F * bola;
            ps.pushPose();
            ps.translate(0.0D, 0.5D, 0.0D);
            ps.scale(esc, esc, esc);
            ps.translate(0.0D, -0.5D, 0.0D);
            super.render(e, guinada, parcial, ps, buf, luz);
            ps.popPose();
        }

        ps.pushPose();
        ps.translate(0.0D, 0.5D, 0.0D);
        ps.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());

        // riscos finos: um depois do outro
        RenderType tr = RenderType.eyes(RAIO);
        VertexConsumer vr = buf.getBuffer(tr);
        for (int i = 0; i < ANGULO.length; i++) {
            float p = limitar((t - INICIO[i]) / 5.0F);
            if (p <= 0.0F) continue;
            ps.pushPose();
            ps.mulPose(Axis.ZP.rotationDegrees(ANGULO[i] + t * VEL[i]));
            retangulo(vr, ps, COMPR[i] * p, 0.7F, 255);
            ps.popPose();
        }
        end(buf, tr);

        // estilhaços pontudos
        RenderType te = RenderType.eyes(ESTILHACO);
        VertexConsumer ve = buf.getBuffer(te);
        if (bola > 0.5F) {
            for (int j = 0; j < 10; j++) {                         // sobem em volta da bola sem parar
                float fase = ((t * 0.09F + j * 0.1F) % 1.0F);
                ps.pushPose();
                ps.mulPose(Axis.ZP.rotationDegrees(j * 137.5F));
                ps.translate(0.5F + fase * 2.2F, 0.0F, 0.0F);
                retangulo(ve, ps, 0.9F * (1.0F - 0.5F * fase), 0.16F, (int) (230 * (1.0F - fase)));
                ps.popPose();
            }
        }
        if (depois >= 0.0F && depois < 10.0F) {                    // explosão de estilhaços no lançamento
            float q = depois / 10.0F;
            for (int j = 0; j < 16; j++) {
                float vel = 0.7F + 0.3F * ((j * 7) % 3) / 2.0F;
                ps.pushPose();
                ps.mulPose(Axis.ZP.rotationDegrees(j * 22.5F + 7.0F));
                ps.translate(0.4F + depois * 0.85F * vel, 0.0F, 0.0F);
                retangulo(ve, ps, 1.8F * (1.0F - 0.6F * q), 0.3F, (int) (255 * (1.0F - q)));
                ps.popPose();
            }
        }
        end(buf, te);

        // núcleo pequeno + clarão no lançamento
        RenderType tn = RenderType.eyes(NUCLEO);
        VertexConsumer vn = buf.getBuffer(tn);
        if (bola > 0.01F) {
            float pulso = 1.0F + 0.06F * (float) Math.sin(t * 1.3F);
            retangulo(vn, ps, 1.7F * bola * pulso, 1.7F * bola * pulso, 255);
        }
        if (depois >= 0.0F && depois < 4.0F) {
            float q = 1.0F - depois / 4.0F;
            retangulo(vn, ps, 6.0F * q + 1.0F, 6.0F * q + 1.0F, (int) (230 * q));
        }
        end(buf, tn);
        ps.popPose();
    }

    private static void end(MultiBufferSource buf, RenderType tipo) {
        if (buf instanceof MultiBufferSource.BufferSource bs) bs.endBatch(tipo);
    }

    @Override
    public RenderType getRenderType(VermelhoEntidade animatable, ResourceLocation textura, MultiBufferSource bufferSource, float parcial) {
        return RenderType.eyes(textura);
    }
}
