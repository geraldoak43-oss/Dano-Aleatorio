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

/** A bolinha vermelha: esfera 3D brilhante com feixes vermelhos cruzando, como no anime. */
public class VermelhoRenderer extends GeoEntityRenderer<VermelhoEntidade> {
    private static final ResourceLocation TEXTURA = new ResourceLocation(BarreiraInfinita.MODID, "textures/entity/vermelho.png");
    private static final ResourceLocation RAIO = new ResourceLocation(BarreiraInfinita.MODID, "textures/effect/vermelho_raio.png");
    private static final ResourceLocation NUCLEO = new ResourceLocation(BarreiraInfinita.MODID, "textures/effect/vermelho_nucleo.png");

    private static final float[] ANGULO = {18.0F, -32.0F, 72.0F, -62.0F, 48.0F};
    private static final float[] VEL = {0.9F, -1.2F, 0.7F, -0.8F, 1.1F};
    private static final float[] COMPR = {20.0F, 16.0F, 22.0F, 14.0F, 18.0F};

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

    @Override
    public void render(VermelhoEntidade e, float guinada, float parcial, PoseStack ps, MultiBufferSource buf, int luz) {
        float f = AzulCliente.surgir((e.tickCount + parcial) / 22.0F);
        float tempo = e.tickCount + parcial;
        float pulso = 1.0F + 0.05F * (float) Math.sin(tempo * 1.1F);

        // esfera 3D
        ps.pushPose();
        ps.translate(0.0D, 0.5D, 0.0D);
        ps.scale(f * 1.25F * pulso, f * 1.25F * pulso, f * 1.25F * pulso);
        ps.translate(0.0D, -0.5D, 0.0D);
        super.render(e, guinada, parcial, ps, buf, luz);
        ps.popPose();

        // feixes vermelhos que cruzam a bola (sempre virados para a câmera) e o núcleo
        ps.pushPose();
        ps.translate(0.0D, 0.5D, 0.0D);
        ps.mulPose(Minecraft.getInstance().gameRenderer.getMainCamera().rotation());

        RenderType tr = RenderType.eyes(RAIO);
        VertexConsumer vr = buf.getBuffer(tr);
        for (int i = 0; i < ANGULO.length; i++) {
            ps.pushPose();
            ps.mulPose(Axis.ZP.rotationDegrees(ANGULO[i] + tempo * VEL[i]));
            retangulo(vr, ps, COMPR[i] * f, 1.1F * f, 255);
            ps.popPose();
        }
        if (buf instanceof MultiBufferSource.BufferSource bs) bs.endBatch(tr);

        RenderType tn = RenderType.eyes(NUCLEO);
        VertexConsumer vn = buf.getBuffer(tn);
        retangulo(vn, ps, 6.5F * f * pulso, 6.5F * f * pulso, 190);
        retangulo(vn, ps, 2.2F * f * pulso, 2.2F * f * pulso, 255);
        if (buf instanceof MultiBufferSource.BufferSource bs2) bs2.endBatch(tn);
        ps.popPose();
    }

    @Override
    public RenderType getRenderType(VermelhoEntidade animatable, ResourceLocation textura, MultiBufferSource bufferSource, float parcial) {
        return RenderType.eyes(textura);
    }
}
