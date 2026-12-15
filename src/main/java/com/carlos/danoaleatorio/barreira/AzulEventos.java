package com.carlos.danoaleatorio.barreira;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.network.PacketDistributor;
import org.joml.Vector3f;

/**
 * Habilidades do "Azul" (Cursed Technique Lapse: Blue), do Gojo.
 *  - Tecla C (segurar): carrega a esfera. Soltar: lança. Ao parar, ela converge tudo pro centro.
 *  - Habilidade 2, "Passo Azul" (aperta C): a atração te puxa em alta velocidade na direção que você olha.
 *  - Tecla V: troca de habilidade.
 */
public class AzulEventos {
    static final String HAB = "azul_habilidade";
    private static final int CARGA_MAX = 60;           // 3 segundos
    private static final int RECARGA_PASSO = 60;       // 3 segundos
    private static final int RECARGA_AZUL = 100;       // 5 segundos (+ até 5 s conforme a carga)

    private static final DustParticleOptions AZUL = new DustParticleOptions(new Vector3f(0.10F, 0.42F, 1.0F), 1.9F);
    private static final DustParticleOptions AZUL_CLARO = new DustParticleOptions(new Vector3f(0.65F, 0.88F, 1.0F), 1.2F);

    private static final Map<UUID, Long> CARREGANDO = new HashMap<>();   // início da carga (tick do mundo)
    private static final Map<UUID, Long> PRONTO = new HashMap<>();       // tick em que a habilidade libera
    private static final Map<UUID, Passo> PASSOS = new HashMap<>();
    private static final List<Orbe> ORBES = new ArrayList<>();

    private static class Passo {
        final Vec3 dir;
        int ticks = 7;
        final Set<Integer> atingidos = new HashSet<>();
        Passo(Vec3 dir) { this.dir = dir; }
    }

    private static class Orbe {
        ServerLevel nivel;
        UUID dono;
        Vec3 pos;
        Vec3 vel;
        float carga;          // 0..1
        double alcance;       // até onde voa
        double voado;
        int fase;             // 0 = voando, 1 = puxando
        int puxar;            // quanto tempo puxa (ticks)
        double raio;          // alcance da atração
        int idade;
    }

    // =====================================================================================
    //  Teclas
    // =====================================================================================
    public static void tratarAcao(ServerPlayer p, int acao) {
        ServerLevel nivel = p.serverLevel();
        long agora = nivel.getGameTime();
        UUID id = p.getUUID();
        int hab = p.getPersistentData().getInt(HAB);

        if (acao == 0) {                                   // trocar
            hab = 1 - hab;
            p.getPersistentData().putInt(HAB, hab);
            p.displayClientMessage(Component.literal("§bHabilidade: §f§l" + (hab == 0 ? "Azul (esfera)" : "Passo Azul")), true);
            nivel.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 1.6F);
        } else if (acao == 1) {                            // apertou
            if (!p.isAlive() || p.isSpectator()) return;
            long pronto = PRONTO.getOrDefault(id, 0L);
            if (agora < pronto) {
                p.displayClientMessage(Component.literal("§9Recarregando... §f" + String.format("%.1f", (pronto - agora) / 20.0D) + "s"), true);
                return;
            }
            if (hab == 0) CARREGANDO.put(id, agora); else passoAzul(p, nivel, agora);
        } else if (acao == 2) {                            // soltou
            Long inicio = CARREGANDO.remove(id);
            if (inicio != null && p.isAlive()) lancar(p, nivel, (int) Math.min(CARGA_MAX, agora - inicio));
        }
    }

    @SubscribeEvent
    public void aoSair(PlayerEvent.PlayerLoggedOutEvent ev) {
        UUID id = ev.getEntity().getUUID();
        CARREGANDO.remove(id);
        PASSOS.remove(id);
    }

    // =====================================================================================
    //  Desenhos de partículas
    // =====================================================================================
    /** Esfera de pontos (espiral de Fibonacci) girando. */
    private static void esfera(ServerLevel nivel, Vec3 c, double r, int n, double giro, ParticleOptions part) {
        double ouro = Math.PI * (3.0D - Math.sqrt(5.0D));
        for (int i = 0; i < n; i++) {
            double y = 1.0D - 2.0D * (i + 0.5D) / n;
            double rr = Math.sqrt(1.0D - y * y);
            double a = i * ouro + giro;
            nivel.sendParticles(part, c.x + Math.cos(a) * rr * r, c.y + y * r, c.z + Math.sin(a) * rr * r, 1, 0, 0, 0, 0);
        }
    }

    /** Faíscas que nascem longe e correm pro centro (a convergência). */
    private static void entrada(ServerLevel nivel, Vec3 c, double raio, int n, double vel) {
        for (int i = 0; i < n; i++) {
            double ang = nivel.random.nextDouble() * Math.PI * 2.0D;
            double y = nivel.random.nextDouble() * 2.0D - 1.0D;
            double rr = Math.sqrt(1.0D - y * y);
            double dist = raio * (0.55D + nivel.random.nextDouble() * 0.45D);
            Vec3 d = new Vec3(Math.cos(ang) * rr, y, Math.sin(ang) * rr);
            Vec3 p = c.add(d.scale(dist));
            nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, p.x, p.y, p.z, 0, -d.x, -d.y, -d.z, vel);
        }
    }

    private static void anelEntrando(ServerLevel nivel, Vec3 c, double raio, int n, double vel) {
        for (int i = 0; i < n; i++) {
            double a = i * (Math.PI * 2.0D / n);
            nivel.sendParticles(ParticleTypes.END_ROD, c.x + Math.cos(a) * raio, c.y, c.z + Math.sin(a) * raio,
                0, -Math.cos(a), 0.0D, -Math.sin(a), vel);
        }
    }

    // =====================================================================================
    //  Azul (esfera)
    // =====================================================================================
    private static void lancar(ServerPlayer p, ServerLevel nivel, int carga) {
        float frac = carga / (float) CARGA_MAX;
        Orbe o = new Orbe();
        Vec3 olhar = p.getLookAngle();
        o.nivel = nivel;
        o.dono = p.getUUID();
        o.pos = p.getEyePosition().add(olhar.scale(1.8D)).add(0, -0.2D, 0);
        o.vel = olhar.scale(0.8D);
        o.carga = frac;
        o.alcance = 14.0D + 12.0D * frac;
        o.puxar = 50 + (int) (80 * frac);
        o.raio = 6.0D + 6.0D * frac;
        ORBES.add(o);
        PRONTO.put(p.getUUID(), nivel.getGameTime() + RECARGA_AZUL + (long) (100 * frac));
        nivel.playSound(null, o.pos.x, o.pos.y, o.pos.z, SoundEvents.ILLUSIONER_CAST_SPELL, SoundSource.PLAYERS, 1.2F, 0.7F);
        nivel.playSound(null, o.pos.x, o.pos.y, o.pos.z, SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 0.6F, 1.6F);
    }

    private void carregar(ServerLevel nivel, ServerPlayer p, long inicio, long agora) {
        int carga = (int) Math.min(CARGA_MAX, agora - inicio);
        float frac = carga / (float) CARGA_MAX;
        Vec3 c = p.getEyePosition().add(p.getLookAngle().scale(1.8D)).add(0, -0.2D, 0);
        double r = 0.22D + 0.5D * frac;
        esfera(nivel, c, r, 10 + (int) (14 * frac), agora * 0.25D, AZUL);
        esfera(nivel, c, r * 0.55D, 5, -agora * 0.4D, AZUL_CLARO);
        nivel.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 1, 0.02D, 0.02D, 0.02D, 0.0D);
        entrada(nivel, c, 1.6D + 1.4D * frac, 2 + (int) (3 * frac), 0.22D);
        if (carga >= CARGA_MAX && agora % 10 == 0) anelEntrando(nivel, c, 2.2D, 24, 0.12D);
        if (agora % 8 == 0) {
            nivel.playSound(null, c.x, c.y, c.z, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 0.7F, 0.5F + 1.2F * frac);
        }
        if (agora % 2 == 0) {
            int n = Math.round(frac * 10);
            String barra = "▮".repeat(n) + "▯".repeat(10 - n);
            String nome = carga >= CARGA_MAX ? "§b§lAZUL MÁXIMO" : "§bAzul";
            p.displayClientMessage(Component.literal(nome + " §7[§9" + barra + "§7]"), true);
        }
    }

    private void tiqueOrbe(Orbe o) {
        ServerLevel nivel = o.nivel;
        o.idade++;
        Player dono = nivel.getPlayerByUUID(o.dono);

        if (o.fase == 0) {
            Vec3 prox = o.pos.add(o.vel);
            BlockPos bp = BlockPos.containing(prox);
            boolean bloco = !nivel.getBlockState(bp).getCollisionShape(nivel, bp).isEmpty();
            boolean alvo = !nivel.getEntitiesOfClass(LivingEntity.class, new AABB(prox, prox).inflate(1.0D),
                e -> e.isAlive() && !e.getUUID().equals(o.dono) && !e.isSpectator() && !(dono != null && BarreiraEventos.aliado(dono, e))).isEmpty();
            o.voado += o.vel.length();
            esfera(nivel, o.pos, 0.35D + 0.35D * o.carga, 14, o.idade * 0.5D, AZUL);
            nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, o.pos.x, o.pos.y, o.pos.z, 3, 0.2D, 0.2D, 0.2D, 0.05D);
            nivel.sendParticles(AZUL_CLARO, o.pos.x - o.vel.x, o.pos.y - o.vel.y, o.pos.z - o.vel.z, 2, 0.1D, 0.1D, 0.1D, 0.0D);
            if (bloco || alvo || o.voado >= o.alcance) {
                o.fase = 1;
                o.idade = 0;
                nivel.playSound(null, o.pos.x, o.pos.y, o.pos.z, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 1.5F, 0.6F);
                nivel.sendParticles(ParticleTypes.SONIC_BOOM, o.pos.x, o.pos.y, o.pos.z, 1, 0, 0, 0, 0);
            } else {
                o.pos = prox;
            }
            return;
        }

        // ---------- fase 2: convergência ----------
        Vec3 c = o.pos;
        double raio = o.raio;

        // visual: núcleo, braços em espiral, entrada de faíscas, ondas
        double rn = 0.45D + 0.5D * o.carga;
        esfera(nivel, c, rn, 16, o.idade * 0.35D, AZUL);
        esfera(nivel, c, rn * 0.6D, 8, -o.idade * 0.5D, AZUL_CLARO);
        nivel.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 2, 0.05D, 0.05D, 0.05D, 0.02D);
        for (int k = 0; k < 3; k++) {
            double fase = (o.idade * 0.45D + k * 7.0D) % (raio * 0.7D);
            double rr = raio * 0.7D - fase;
            double ang = o.idade * 0.3D + k * (Math.PI * 2.0D / 3.0D) + rr * 0.6D;
            double inclina = 0.35D * Math.sin(o.idade * 0.05D);
            nivel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME,
                c.x + Math.cos(ang) * rr, c.y + Math.sin(ang) * rr * inclina, c.z + Math.sin(ang) * rr, 1, 0, 0, 0, 0);
        }
        entrada(nivel, c, raio, 6 + (int) (6 * o.carga), 0.35D);
        if (o.idade % 14 == 0) anelEntrando(nivel, c, raio, 40, 0.3D);
        if (o.idade % 10 == 0) nivel.playSound(null, c.x, c.y, c.z, SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 2.0F, 1.7F);
        if (o.idade % 24 == 0) nivel.playSound(null, c.x, c.y, c.z, SoundEvents.PORTAL_AMBIENT, SoundSource.PLAYERS, 1.2F, 0.5F);

        // atração
        double nucleo = 1.8D + o.carga;
        List<Entity> alvos = nivel.getEntities((Entity) null, new AABB(c, c).inflate(raio), e ->
            e.isAlive() && !e.getUUID().equals(o.dono) && !e.isSpectator()
            && !(e instanceof Player jp && jp.isCreative())
            && !(dono != null && BarreiraEventos.aliado(dono, e)));
        for (Entity e : alvos) {
            Vec3 ate = c.subtract(e.position().add(0, e.getBbHeight() / 2.0D, 0));
            double d = ate.length();
            if (d < 1.0E-3D || d > raio) continue;
            Vec3 dir = ate.scale(1.0D / d);
            double f = 1.0D - d / raio;
            double g = 0.12D + 0.55D * f + 0.35D * o.carga * f;
            Vec3 nova;
            if (d < 1.0D) nova = dir.scale(d * 0.4D);                         // grudado no núcleo
            else nova = e.getDeltaMovement().scale(0.55D).add(dir.scale(g)).add(0, 0.04D, 0);
            if (nova.length() > 1.7D) nova = nova.normalize().scale(1.7D);
            e.setDeltaMovement(nova);
            e.hurtMarked = true;
            e.fallDistance = 0.0F;

            if (e instanceof LivingEntity vivo) {
                if (d < raio * 0.6D && o.idade % 3 == 0) {                      // esticando em direção ao centro
                    Rede.CANAL.send(PacketDistributor.TRACKING_ENTITY.with(() -> vivo),
                        new EsmagarPacote(vivo.getId(), 6, (float) dir.x, (float) dir.z, 1));
                }
                if (d < nucleo && o.idade % 5 == 0) {
                    vivo.invulnerableTime = 0;
                    if (dono != null) vivo.setLastHurtByMob(dono);
                    vivo.hurt(vivo.damageSources().magic(), 2.0F + 5.0F * (float) o.carga);
                    nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, vivo.getX(), vivo.getY() + vivo.getBbHeight() / 2.0D, vivo.getZ(), 8, 0.3D, 0.3D, 0.3D, 0.3D);
                    nivel.playSound(null, vivo.getX(), vivo.getY(), vivo.getZ(), SoundEvents.TURTLE_EGG_CRACK, SoundSource.PLAYERS, 0.8F, 0.5F);
                }
            }
        }

        // o centro arranca blocos fracos (só se o jogo permitir que mobs destruam blocos)
        if (o.idade % 2 == 0 && nivel.getGameRules().getBoolean(GameRules.RULE_MOBGRIEFING)) {
            double rb = 1.8D + 1.8D * o.carga;
            for (int i = 0; i < 6; i++) {
                Vec3 q = c.add((nivel.random.nextDouble() * 2 - 1) * rb, (nivel.random.nextDouble() * 2 - 1) * rb, (nivel.random.nextDouble() * 2 - 1) * rb);
                if (q.distanceTo(c) > rb) continue;
                BlockPos bp = BlockPos.containing(q);
                BlockState st = nivel.getBlockState(bp);
                float dureza = st.getDestroySpeed(nivel, bp);
                if (!st.isAir() && st.getFluidState().isEmpty() && dureza >= 0.0F && dureza <= 3.5F && nivel.getBlockEntity(bp) == null) {
                    nivel.destroyBlock(bp, false);
                }
            }
        }

        if (o.idade >= o.puxar) {
            colapso(nivel, o, dono);
            o.fase = 2;
        }
    }

    /** Fim do Azul: tudo é comprimido e, de repente, a pressão se solta. */
    private void colapso(ServerLevel nivel, Orbe o, Player dono) {
        Vec3 c = o.pos;
        nivel.sendParticles(ParticleTypes.SONIC_BOOM, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        nivel.sendParticles(ParticleTypes.EXPLOSION, c.x, c.y, c.z, 2, 0.4D, 0.4D, 0.4D, 0.0D);
        nivel.sendParticles(ParticleTypes.FLASH, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        for (int i = 0; i < 60; i++) {
            double a = i * (Math.PI * 2.0D / 60.0D);
            double inc = (nivel.random.nextDouble() - 0.5D) * 0.6D;
            nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 0, Math.cos(a), inc, Math.sin(a), 0.9D);
            nivel.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, c.x, c.y, c.z, 0, Math.cos(a), inc, Math.sin(a), 0.45D);
        }
        esfera(nivel, c, 1.2D, 40, 0.0D, AZUL);
        nivel.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1.2F, 1.6F);
        nivel.playSound(null, c.x, c.y, c.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.8F, 1.8F);

        double alcance = o.raio * 0.7D;
        List<Entity> perto = nivel.getEntities((Entity) null, new AABB(c, c).inflate(alcance), e ->
            e.isAlive() && !e.getUUID().equals(o.dono) && !e.isSpectator()
            && !(e instanceof net.minecraft.world.entity.item.ItemEntity)
            && !(e instanceof net.minecraft.world.entity.ExperienceOrb)
            && !(e instanceof Player jp && jp.isCreative())
            && !(dono != null && BarreiraEventos.aliado(dono, e)));
        for (Entity e : perto) {
            Vec3 de = e.position().subtract(c);
            double d = Math.max(0.5D, de.length());
            Vec3 dir = de.scale(1.0D / d);
            e.setDeltaMovement(dir.scale(1.3D).add(0, 0.45D, 0));
            e.hurtMarked = true;
            if (e instanceof LivingEntity vivo) {
                vivo.invulnerableTime = 0;
                if (dono != null) vivo.setLastHurtByMob(dono);
                vivo.hurt(vivo.damageSources().magic(), 4.0F + 6.0F * (float) o.carga);
            }
        }
    }

    // =====================================================================================
    //  Passo Azul
    // =====================================================================================
    private static void passoAzul(ServerPlayer p, ServerLevel nivel, long agora) {
        PASSOS.put(p.getUUID(), new Passo(p.getLookAngle()));
        PRONTO.put(p.getUUID(), agora + RECARGA_PASSO);
        Vec3 c = p.position().add(0, p.getBbHeight() / 2.0D, 0);
        esfera(nivel, c, 1.1D, 30, 0.0D, AZUL);
        anelEntrando(nivel, c, 2.0D, 24, 0.25D);
        nivel.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.0F, 0.5F);
        nivel.playSound(null, p.getX(), p.getY(), p.getZ(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 0.7F, 1.8F);
    }

    private void tiquePasso(ServerLevel nivel, ServerPlayer p, Passo s) {
        s.ticks--;
        Vec3 v = s.dir.scale(2.3D);
        boolean bateu = !nivel.noCollision(p, p.getBoundingBox().move(v.scale(0.6D)));
        if (bateu) s.ticks = 0;
        p.setDeltaMovement(bateu ? s.dir.scale(0.1D) : v);
        p.hurtMarked = true;
        p.fallDistance = 0.0F;

        Vec3 c = p.position().add(0, p.getBbHeight() / 2.0D, 0);
        for (int i = 0; i < 5; i++) {
            Vec3 q = c.subtract(s.dir.scale(i * 0.6D));
            nivel.sendParticles(AZUL, q.x, q.y, q.z, 3, 0.25D, 0.4D, 0.25D, 0.0D);
            nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, q.x, q.y, q.z, 2, 0.2D, 0.4D, 0.2D, 0.05D);
        }
        nivel.sendParticles(ParticleTypes.CLOUD, c.x, c.y, c.z, 3, 0.3D, 0.4D, 0.3D, 0.02D);

        // quem estiver no caminho leva uma pancada de caminhão
        List<LivingEntity> alvos = nivel.getEntitiesOfClass(LivingEntity.class, p.getBoundingBox().inflate(1.5D),
            e -> e.isAlive() && e != p && !e.isSpectator() && !s.atingidos.contains(e.getId()) && !BarreiraEventos.aliado(p, e));
        for (LivingEntity e : alvos) {
            s.atingidos.add(e.getId());
            e.invulnerableTime = 0;
            e.hurt(p.damageSources().playerAttack(p), 14.0F);
            e.setDeltaMovement(s.dir.scale(1.8D).add(0, 0.5D, 0));
            e.hurtMarked = true;
            nivel.sendParticles(ParticleTypes.SONIC_BOOM, e.getX(), e.getY() + e.getBbHeight() / 2.0D, e.getZ(), 1, 0, 0, 0, 0);
            nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, e.getX(), e.getY() + e.getBbHeight() / 2.0D, e.getZ(), 25, 0.3D, 0.4D, 0.3D, 0.5D);
            nivel.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 1.2F, 0.6F);
            nivel.playSound(null, e.getX(), e.getY(), e.getZ(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.5F, 1.8F);
        }
        if (s.ticks <= 0) {
            p.setDeltaMovement(s.dir.scale(0.25D));
            p.hurtMarked = true;
        }
    }

    // =====================================================================================
    //  Ritmo do jogo
    // =====================================================================================
    @SubscribeEvent
    public void aoTiqueMundo(TickEvent.LevelTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || !(ev.level instanceof ServerLevel nivel)) return;
        long agora = nivel.getGameTime();

        // carregando
        if (!CARREGANDO.isEmpty()) {
            for (Map.Entry<UUID, Long> en : new ArrayList<>(CARREGANDO.entrySet())) {
                Player j = nivel.getPlayerByUUID(en.getKey());
                if (!(j instanceof ServerPlayer p)) continue;
                if (!p.isAlive() || p.isSpectator()) { CARREGANDO.remove(en.getKey()); continue; }
                carregar(nivel, p, en.getValue(), agora);
            }
        }
        // passo azul
        if (!PASSOS.isEmpty()) {
            Iterator<Map.Entry<UUID, Passo>> it = PASSOS.entrySet().iterator();
            while (it.hasNext()) {
                Map.Entry<UUID, Passo> en = it.next();
                Player j = nivel.getPlayerByUUID(en.getKey());
                if (!(j instanceof ServerPlayer p)) continue;
                if (!p.isAlive()) { it.remove(); continue; }
                tiquePasso(nivel, p, en.getValue());
                if (en.getValue().ticks <= 0) it.remove();
            }
        }
        // esferas
        if (!ORBES.isEmpty()) {
            Iterator<Orbe> it = ORBES.iterator();
            while (it.hasNext()) {
                Orbe o = it.next();
                if (o.nivel != nivel) continue;
                tiqueOrbe(o);
                if (o.fase == 2) it.remove();
            }
        }
    }
}
