package com.carlos.danoaleatorio.barreira.cliente;

import com.carlos.danoaleatorio.barreira.AzulEntidade;
import com.carlos.danoaleatorio.barreira.BarreiraInfinita;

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
    public RenderType getRenderType(AzulEntidade animatable, ResourceLocation textura, MultiBufferSource bufferSource, float parcial) {
        return RenderType.eyes(textura);
    }
}
