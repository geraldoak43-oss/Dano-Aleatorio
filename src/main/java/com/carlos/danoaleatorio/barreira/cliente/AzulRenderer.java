package com.carlos.danoaleatorio.barreira.cliente;

import com.carlos.danoaleatorio.barreira.AzulEntidade;
import com.carlos.danoaleatorio.barreira.BarreiraInfinita;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.resources.ResourceLocation;
import software.bernie.geckolib.model.DefaultedEntityGeoModel;
import software.bernie.geckolib.renderer.GeoEntityRenderer;

/** Desenha a esfera do Azul brilhando (aditivo, sempre iluminada). */
public class AzulRenderer extends GeoEntityRenderer<AzulEntidade> {
    public AzulRenderer(EntityRendererProvider.Context contexto) {
        super(contexto, new DefaultedEntityGeoModel<AzulEntidade>(new ResourceLocation(BarreiraInfinita.MODID, "azul"), false));
        this.shadowRadius = 0.0F;
    }

    @Override
    public void render(AzulEntidade entidade, float guinada, float parcial, PoseStack ps, MultiBufferSource buf, int luz) {
        float f = AzulCliente.surgir((entidade.tickCount + parcial) / AzulCliente.TICKS_SURGIR) * AzulCliente.TAMANHO;
        ps.pushPose();
        ps.translate(0.0D, 0.5D, 0.0D);       // cresce a partir do centro da bola
        ps.scale(f, f, f);
        ps.translate(0.0D, -0.5D, 0.0D);
        super.render(entidade, guinada, parcial, ps, buf, luz);
        ps.popPose();
    }

    @Override
    public RenderType getRenderType(AzulEntidade animatable, ResourceLocation textura, MultiBufferSource bufferSource, float parcial) {
        return RenderType.eyes(textura);
    }
}
