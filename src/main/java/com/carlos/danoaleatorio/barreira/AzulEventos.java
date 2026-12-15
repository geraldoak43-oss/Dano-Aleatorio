package com.carlos.danoaleatorio.barreira;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Clearable;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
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
 * O Azul (Cursed Technique Lapse: Blue), livre.
 * Segurando C, uma esfera azul aparece na frente do jogador. Blocos perto dela são puxados e somem,
 * e mobs que chegam perto são sugados (esticam e afinam até sumir). Soltar C desliga o Azul.
 */
public class AzulEventos {
    private static final double DISTANCIA = 8.0D;        // quão longe, na sua frente, o Azul fica
    private static final double RAIO_BLOCOS = 7.0D;      // blocos dentro desse raio são puxados
    private static final double RAIO_MOBS = 10.0D;        // mobs dentro desse raio são sugados
    private static final double ZONA_JOGADOR = 2.5D;     // não puxa blocos colados em você
    private static final int BLOCOS_POR_TIQUE = 14;
    private static final int TENTATIVAS_POR_TIQUE = 160;

    private static final Map<UUID, Azul> AZUIS = new HashMap<>();

    private static class Sugado {
        float distInicial;
        boolean semGravidade, fisica, invulneravel;
    }

    private static class Azul {
        Vec3 pos;
        int tempo;
        final Map<Integer, Sugado> mobs = new HashMap<>();
        AzulEntidade bola;
    }

    // ------------------------------------------------------------------ tecla C
    public static void tratarAcao(ServerPlayer p, int acao) {
        UUID id = p.getUUID();
        if (acao == 1) {
            if (p.isAlive() && !p.isSpectator()) AZUIS.putIfAbsent(id, new Azul());
        } else if (acao == 2) {
            desligar(p);
        }
    }

    @SubscribeEvent
    public void aoSair(PlayerEvent.PlayerLoggedOutEvent ev) {
        if (ev.getEntity() instanceof ServerPlayer p) desligar(p);
    }

    private static void desligar(ServerPlayer p) {
        Azul a = AZUIS.remove(p.getUUID());
        if (a == null) return;
        ServerLevel nivel = p.serverLevel();
        if (a.bola != null) a.bola.discard();
        for (Map.Entry<Integer, Sugado> en : a.mobs.entrySet()) {
            Entity e = nivel.getEntity(en.getKey());
            if (e != null) restaurar(e, en.getValue());
        }
        Rede.CANAL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p),
            new AzulPacote(p.getUUID(), 0, 0, 0, false));
    }

    private static void restaurar(Entity e, Sugado s) {
        e.setNoGravity(s.semGravidade);
        e.noPhysics = s.fisica;
        e.setInvulnerable(s.invulneravel);
        e.setDeltaMovement(Vec3.ZERO);
        e.hurtMarked = true;
    }

    /** Tudo é sugado, menos você, jogadores, o Ender Dragon, a esfera e seus pets. */
    private static boolean podeSugar(ServerPlayer p, Entity e) {
        return e.isAlive() && !e.isSpectator() && e != p
            && !(e instanceof Player) && !(e instanceof EnderDragon) && !(e instanceof AzulEntidade)
            && !e.isPassenger() && !e.isVehicle()
            && !BarreiraEventos.aliado(p, e);
    }

    // ------------------------------------------------------------------ ritmo do jogo
    @SubscribeEvent
    public void aoTiqueMundo(TickEvent.LevelTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || !(ev.level instanceof ServerLevel nivel) || AZUIS.isEmpty()) return;

        for (Map.Entry<UUID, Azul> en : new ArrayList<>(AZUIS.entrySet())) {
            if (!(nivel.getPlayerByUUID(en.getKey()) instanceof ServerPlayer p)) continue;
            Azul a = en.getValue();
            if (!p.isAlive() || p.isSpectator()) { desligar(p); continue; }
            a.tempo++;

            // posição do Azul: na sua frente, seguindo a mira com um pouquinho de atraso
            Vec3 olhos = p.getEyePosition();
            Vec3 alvo = olhos.add(p.getLookAngle().scale(DISTANCIA));
            a.pos = (a.pos == null) ? alvo : a.pos.add(alvo.subtract(a.pos).scale(0.5D));
            Vec3 c = a.pos;
            if (a.bola == null || a.bola.isRemoved() || a.bola.level() != nivel) {
                a.bola = new AzulEntidade(BarreiraInfinita.AZUL.get(), nivel);
                a.bola.manter(c);
                nivel.addFreshEntity(a.bola);
            } else {
                a.bola.manter(c);
            }
            Rede.CANAL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p),
                new AzulPacote(p.getUUID(), c.x, c.y, c.z, true));

            puxarBlocos(nivel, p, c);
            sugarMobs(nivel, p, a, c);

            // faíscas entrando e som
            for (int i = 0; i < 3; i++) {
                double ang = nivel.random.nextDouble() * Math.PI * 2.0D;
                double y = nivel.random.nextDouble() * 2.0D - 1.0D;
                double rr = Math.sqrt(1.0D - y * y);
                Vec3 d = new Vec3(Math.cos(ang) * rr, y, Math.sin(ang) * rr);
                Vec3 q = c.add(d.scale(2.8D));
                nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, q.x, q.y, q.z, 0, -d.x, -d.y, -d.z, 0.35D);
            }
            if (a.tempo % 12 == 1) nivel.playSound(null, c.x, c.y, c.z, SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 1.6F, 1.9F);
            if (a.tempo == 1) nivel.playSound(null, c.x, c.y, c.z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 2.0F, 0.6F);
        }
    }

    private static void puxarBlocos(ServerLevel nivel, ServerPlayer p, Vec3 c) {
        int feitos = 0;
        Vec3 corpo = p.position().add(0.0D, 0.9D, 0.0D);
        Vec3 olhos = p.getEyePosition();
        for (int i = 0; i < TENTATIVAS_POR_TIQUE && feitos < BLOCOS_POR_TIQUE; i++) {
            double ang = nivel.random.nextDouble() * Math.PI * 2.0D;
            double y = nivel.random.nextDouble() * 2.0D - 1.0D;
            double rr = Math.sqrt(1.0D - y * y);
            double r = RAIO_BLOCOS * Math.cbrt(nivel.random.nextDouble());
            Vec3 pt = c.add(Math.cos(ang) * rr * r, y * r, Math.sin(ang) * rr * r);
            BlockPos bp = BlockPos.containing(pt);
            BlockState st = nivel.getBlockState(bp);
            if (st.isAir() || !nivel.isInWorldBounds(bp)) continue;
            Vec3 bc = Vec3.atCenterOf(bp);
            if (bc.distanceToSqr(olhos) < ZONA_JOGADOR * ZONA_JOGADOR || bc.distanceToSqr(corpo) < ZONA_JOGADOR * ZONA_JOGADOR) continue;

            BlockEntity be = nivel.getBlockEntity(bp);
            if (be instanceof Clearable limpavel) limpavel.clearContent();   // baús etc. somem junto, sem soltar itens
            nivel.setBlock(bp, Blocks.AIR.defaultBlockState(), 3);
            feitos++;
            Rede.CANAL.send(PacketDistributor.TRACKING_ENTITY_AND_SELF.with(() -> p),
                new BlocoSugadoPacote(Block.getId(st), bp, (float) c.x, (float) c.y, (float) c.z));
        }
    }

    private static void sugarMobs(ServerLevel nivel, ServerPlayer p, Azul a, Vec3 c) {
        // novos mobs que chegaram perto
        AABB caixa = new AABB(c.x - RAIO_MOBS, c.y - RAIO_MOBS, c.z - RAIO_MOBS, c.x + RAIO_MOBS, c.y + RAIO_MOBS, c.z + RAIO_MOBS);
        for (Entity e : nivel.getEntitiesOfClass(Entity.class, caixa, x -> podeSugar(p, x))) {
            if (a.mobs.containsKey(e.getId())) continue;
            Vec3 ce = e.position().add(0.0D, e.getBbHeight() / 2.0D, 0.0D);
            if (ce.distanceTo(c) > RAIO_MOBS) continue;
            Sugado s = new Sugado();
            s.distInicial = (float) Math.max(1.0D, ce.distanceTo(c));
            s.semGravidade = e.isNoGravity();
            s.fisica = e.noPhysics;
            s.invulneravel = e.isInvulnerable();
            e.setNoGravity(true);
            e.noPhysics = true;
            e.setInvulnerable(true);
            a.mobs.put(e.getId(), s);
        }

        // puxa os que já estão sendo sugados
        Iterator<Map.Entry<Integer, Sugado>> it = a.mobs.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<Integer, Sugado> en = it.next();
            Entity e = nivel.getEntity(en.getKey());
            if (e == null || !e.isAlive()) { it.remove(); continue; }
            Sugado s = en.getValue();
            Vec3 ce = e.position().add(0.0D, e.getBbHeight() / 2.0D, 0.0D);
            Vec3 d = c.subtract(ce);
            double dist = d.length();
            if (dist < 0.8D) {
                fimDoMob(nivel, ce);
                e.discard();
                it.remove();
                continue;
            }
            double passo = Math.min(dist, 0.12D + (1.0D - Math.min(1.0D, dist / s.distInicial)) * 0.4D);
            Vec3 novo = e.position().add(d.normalize().scale(passo));
            e.setPos(novo.x, novo.y, novo.z);
            e.setDeltaMovement(Vec3.ZERO);
            e.fallDistance = 0.0F;
            e.hurtMarked = true;
            if (e instanceof Mob m) {
                m.getNavigation().stop();
                m.setTarget(null);
            }
            if (e instanceof LivingEntity) Rede.CANAL.send(PacketDistributor.TRACKING_ENTITY.with(() -> e),
                new SugadoPacote(e.getId(), (float) c.x, (float) c.y, (float) c.z, s.distInicial));
        }
    }

    /** O mob foi totalmente sugado: um estalo azul no centro. */
    private static void fimDoMob(ServerLevel nivel, Vec3 c) {
        nivel.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 8, 0.2D, 0.2D, 0.2D, 0.08D);
        for (int i = 0; i < 16; i++) {
            double a = i * (Math.PI * 2.0D / 16.0D);
            nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 0, Math.cos(a), 0.0D, Math.sin(a), 0.6D);
        }
        nivel.playSound(null, c.x, c.y, c.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8F, 2.0F);
    }
}
