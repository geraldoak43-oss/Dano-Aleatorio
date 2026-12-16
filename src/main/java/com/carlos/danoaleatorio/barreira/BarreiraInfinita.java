package com.carlos.danoaleatorio.barreira;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/**
 * Barreira Infinita (estilo "Infinito" do Gojo). Ligada/desligada com a tecla X.
 * Com ela ligada nada te machuca, projéteis param a 1 bloco de você e mobs não chegam perto:
 * se você andar contra um mob, ele é empurrado, e se não tiver pra onde ir, é esmagado.
 * Segurando C você invoca o Azul.
 */
@Mod(BarreiraInfinita.MODID)
public class BarreiraInfinita {
    public static final String MODID = "barreirainfinita";

    public static final DeferredRegister<EntityType<?>> ENTIDADES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, MODID);

    /** A esfera 3D do Azul. */
    public static final RegistryObject<EntityType<AzulEntidade>> AZUL = ENTIDADES.register("azul", () ->
        EntityType.Builder.<AzulEntidade>of(AzulEntidade::new, MobCategory.MISC)
            .sized(1.0F, 1.0F).noSave().fireImmune().clientTrackingRange(16).updateInterval(1)
            .build("azul"));

    /** A esfera 3D do Vermelho. */
    public static final RegistryObject<EntityType<VermelhoEntidade>> VERMELHO = ENTIDADES.register("vermelho", () ->
        EntityType.Builder.<VermelhoEntidade>of(VermelhoEntidade::new, MobCategory.MISC)
            .sized(1.0F, 1.0F).noSave().fireImmune().clientTrackingRange(16).updateInterval(1)
            .build("vermelho"));

    public BarreiraInfinita() {
        ENTIDADES.register(FMLJavaModLoadingContext.get().getModEventBus());
        Rede.registrar();
        MinecraftForge.EVENT_BUS.register(new BarreiraEventos());
        MinecraftForge.EVENT_BUS.register(new AzulEventos());
        MinecraftForge.EVENT_BUS.register(new VermelhoEventos());
    }
}
