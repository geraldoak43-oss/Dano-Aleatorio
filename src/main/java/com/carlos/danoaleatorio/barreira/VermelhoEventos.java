package com.carlos.danoaleatorio.barreira;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.joml.Vector3f;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.network.PacketDistributor;

/**
 * O Vermelho (Cursed Technique Reversal: Red), repulsão.
 * Aperte R: uma bolinha vermelha surge na sua frente e cresce; depois ela dispara em linha reta,
 * destrói tudo no caminho e some depois de 16 blocos. Quem ela atravessa morre com um buraco no corpo.
 */
public class VermelhoEventos {
    private static final double DIST_CARGA = 4.0D;
    private static final double ALCANCE = 16.0D;
    private static final double VELOCIDADE = 0.8D;    // blocos por tique
    private static final double RAIO = 2.2D;
    private static final int TICKS_CARGA = 24;

    private static final DustParticleOptions VERMELHO = new DustParticleOptions(new Vector3f(1.0F, 0.04F, 0.04F), 2.2F);

    private static final Map<UUID, Disparo> ATIVOS = new HashMap<>();

    private static class Disparo {
        VermelhoEntidade bola;
        Vec3 pos, dir;
        int tempo;
        double andou;
        boolean lancado;
        final Set<Integer> atingidos = new HashSet<>();
    }

    public static void disparar(ServerPlayer p) {
        if (!p.isAlive() || p.isSpectator() || ATIVOS.containsKey(p.getUUID())) return;
        ATIVOS.put(p.getUUID(), new Disparo());
    }

    @SubscribeEvent
    public void aoSair(PlayerEvent.PlayerLoggedOutEvent ev) {
        Disparo d = ATIVOS.remove(ev.getEntity().getUUID());
        if (d != null && d.bola != null) d.bola.discard();
    }

    private static boolean podeAtingir(ServerPlayer p, Entity e) {
        return e.isAlive() && !e.isSpectator() && e != p
            && !(e instanceof Player) && !(e instanceof EnderDragon) && !(e instanceof AzulEntidade)
            && !BarreiraEventos.aliado(p, e);
    }

    @SubscribeEvent
    public void aoTiqueMundo(TickEvent.LevelTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || !(ev.level instanceof ServerLevel nivel) || ATIVOS.isEmpty()) return;

        for (Map.Entry<UUID, Disparo> en : new ArrayList<>(ATIVOS.entrySet())) {
            if (!(nivel.getPlayerByUUID(en.getKey()) instanceof ServerPlayer p)) continue;
            Disparo d = en.getValue();
            if (!p.isAlive()) {
                if (d.bola != null) d.bola.discard();
                ATIVOS.remove(en.getKey());
                continue;
            }
            d.tempo++;

            if (!d.lancado) {
                // carregando: a bolinha vermelha surge na sua frente e cresce
                Vec3 alvo = p.getEyePosition().add(p.getLookAngle().scale(DIST_CARGA));
                d.pos = (d.pos == null) ? alvo : d.pos.add(alvo.subtract(d.pos).scale(0.6D));
                manter(nivel, d);
                for (int i = 0; i < 3; i++) {
                    double ang = nivel.random.nextDouble() * Math.PI * 2.0D;
                    double y = nivel.random.nextDouble() * 2.0D - 1.0D;
                    double rr = Math.sqrt(1.0D - y * y);
                    Vec3 v = new Vec3(Math.cos(ang) * rr, y, Math.sin(ang) * rr);
                    Vec3 q = d.pos.add(v.scale(2.6D));
                    nivel.sendParticles(VERMELHO, q.x, q.y, q.z, 0, -v.x, -v.y, -v.z, 0.3D);
                }
                if (d.tempo == 1) nivel.playSound(null, d.pos.x, d.pos.y, d.pos.z, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 2.0F, 0.5F);
                if (d.tempo == TICKS_CARGA) {
                    d.lancado = true;
                    d.dir = p.getLookAngle().normalize();
                    nivel.sendParticles(ParticleTypes.FLASH, d.pos.x, d.pos.y, d.pos.z, 1, 0, 0, 0, 0);
                    nivel.playSound(null, d.pos.x, d.pos.y, d.pos.z, SoundEvents.WARDEN_SONIC_BOOM, SoundSource.PLAYERS, 2.5F, 1.2F);
                    nivel.playSound(null, d.pos.x, d.pos.y, d.pos.z, SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.PLAYERS, 1.5F, 1.6F);
                }
            } else {
                d.pos = d.pos.add(d.dir.scale(VELOCIDADE));
                d.andou += VELOCIDADE;
                manter(nivel, d);
                destruirBlocos(nivel, p, d);
                atingirEntidades(nivel, p, d);
                // rastro vermelho
                for (int i = 0; i < 8; i++) {
                    Vec3 q = d.pos.subtract(d.dir.scale(i * 0.5D));
                    nivel.sendParticles(VERMELHO, q.x, q.y, q.z, 1, 0.6D, 0.6D, 0.6D, 0.0D);
                }
                nivel.sendParticles(ParticleTypes.LARGE_SMOKE, d.pos.x, d.pos.y, d.pos.z, 3, 0.8D, 0.8D, 0.8D, 0.02D);
                if (d.tempo % 3 == 0) nivel.playSound(null, d.pos.x, d.pos.y, d.pos.z, SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 1.5F, 0.5F);

                if (d.andou >= ALCANCE) {
                    fim(nivel, d.pos);
                    if (d.bola != null) d.bola.discard();
                    ATIVOS.remove(en.getKey());
                }
            }
        }
    }

    private static void manter(ServerLevel nivel, Disparo d) {
        if (d.bola == null || d.bola.isRemoved() || d.bola.level() != nivel) {
            d.bola = new VermelhoEntidade(BarreiraInfinita.VERMELHO.get(), nivel);
            d.bola.manter(d.pos);
            nivel.addFreshEntity(d.bola);
        } else {
            d.bola.manter(d.pos);
        }
    }

    private static void destruirBlocos(ServerLevel nivel, ServerPlayer p, Disparo d) {
        BlockPos base = BlockPos.containing(d.pos);
        Vec3 corpo = p.position().add(0.0D, 0.9D, 0.0D);
        int r = (int) Math.ceil(RAIO) + 1;
        for (int x = -r; x <= r; x++) {
            for (int y = -r; y <= r; y++) {
                for (int z = -r; z <= r; z++) {
                    BlockPos bp = base.offset(x, y, z);
                    Vec3 bc = Vec3.atCenterOf(bp);
                    if (bc.distanceToSqr(d.pos) > (RAIO + 0.3D) * (RAIO + 0.3D)) continue;
                    BlockState st = nivel.getBlockState(bp);
                    if (st.isAir() || !nivel.isInWorldBounds(bp)) continue;
                    if (bc.distanceToSqr(corpo) < 1.6D * 1.6D) continue;     // não come o chão sob os seus pés

                    BlockEntity be = nivel.getBlockEntity(bp);
                    if (be instanceof Clearable limpavel) limpavel.clearContent();
                    nivel.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);

                    Vec3 fora = bc.subtract(d.pos);
                    fora = fora.lengthSqr() < 1.0E-4D ? d.dir : fora.normalize();
                    Vec3 v = fora.scale(0.8D).add(d.dir.scale(0.7D)).normalize();
                    final Vec3 centro = bc;
                    Rede.CANAL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                        centro.x, centro.y, centro.z, 128.0D, nivel.dimension())),
                        new BlocoRepelidoPacote(Block.getId(st), bp, (float) v.x, (float) v.y, (float) v.z));
                }
            }
        }
    }

    private static void atingirEntidades(ServerLevel nivel, ServerPlayer p, Disparo d) {
        AABB caixa = new AABB(d.pos.x - RAIO, d.pos.y - RAIO, d.pos.z - RAIO, d.pos.x + RAIO, d.pos.y + RAIO, d.pos.z + RAIO).inflate(1.0D);
        for (Entity e : nivel.getEntitiesOfClass(Entity.class, caixa, x -> podeAtingir(p, x))) {
            if (d.atingidos.contains(e.getId())) continue;
            Vec3 ce = e.position().add(0.0D, e.getBbHeight() / 2.0D, 0.0D);
            if (ce.distanceTo(d.pos) > RAIO + e.getBbWidth() / 2.0D) continue;
            d.atingidos.add(e.getId());

            if (e instanceof LivingEntity viv) {
                // ponto onde a bola passa pelo corpo: o buraco
                double t = ce.subtract(d.pos).dot(d.dir);
                Vec3 pt = d.pos.add(d.dir.scale(t));
                Vec3 rel = pt.subtract(e.position());
                double oy = Math.min(e.getBbHeight() * 0.9D, Math.max(e.getBbHeight() * 0.2D, rel.y));
                final Entity alvo = e;
                Rede.CANAL.send(PacketDistributor.NEAR.with(() -> new PacketDistributor.TargetPoint(
                    pt.x, pt.y, pt.z, 128.0D, nivel.dimension())),
                    new BuracoPacote(alvo.getId(), (float) rel.x, (float) oy, (float) rel.z, pt.x, pt.y, pt.z));
                nivel.sendParticles(VERMELHO, pt.x, pt.y, pt.z, 30, 0.5D, 0.5D, 0.5D, 0.0D);
                nivel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()),
                    pt.x, pt.y, pt.z, 40, 0.4D, 0.4D, 0.4D, 0.4D);
                nivel.playSound(null, pt.x, pt.y, pt.z, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.PLAYERS, 1.5F, 0.6F);
                viv.setDeltaMovement(d.dir.scale(1.0D).add(0.0D, 0.25D, 0.0D));
                viv.hurtMarked = true;
                viv.hurt(nivel.damageSources().genericKill(), Float.MAX_VALUE);
            } else {
                e.discard();
            }
        }
    }

    /** No fim dos 16 blocos: um estouro vermelho com fumaça. */
    private static void fim(ServerLevel nivel, Vec3 c) {
        nivel.sendParticles(ParticleTypes.FLASH, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        nivel.sendParticles(ParticleTypes.EXPLOSION_EMITTER, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        nivel.sendParticles(VERMELHO, c.x, c.y, c.z, 60, 1.5D, 1.5D, 1.5D, 0.0D);
        nivel.sendParticles(ParticleTypes.LARGE_SMOKE, c.x, c.y, c.z, 50, 1.5D, 1.5D, 1.5D, 0.08D);
        nivel.sendParticles(ParticleTypes.CLOUD, c.x, c.y, c.z, 40, 1.5D, 1.5D, 1.5D, 0.1D);
        nivel.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 3.0F, 0.7F);
    }
}
