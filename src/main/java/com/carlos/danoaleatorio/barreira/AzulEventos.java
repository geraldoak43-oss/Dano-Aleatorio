package com.carlos.danoaleatorio.barreira;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.scores.PlayerTeam;
import net.minecraft.world.scores.Scoreboard;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.network.PacketDistributor;
import org.joml.Vector3f;

/**
 * O Azul (Cursed Technique Lapse: Blue), controlado.
 *  - Segurar C: mira e agarra o mob que você está olhando. Ele fica flutuando na sua frente, dentro do Azul.
 *  - Com o mob agarrado, botão esquerdo do mouse: o Azul encolhe o mob até ele sumir.
 *  - Soltar C: solta o mob.
 * Não tem tempo de recarga.
 */
public class AzulEventos {
    private static final double ALCANCE = 18.0D;          // até onde dá pra agarrar
    private static final double DISTANCIA_SEGURAR = 3.4D;  // onde o mob fica, na sua frente
    private static final int TICKS_ENCOLHER = 36;          // ~1,8 s até sumir

    private static final DustParticleOptions AZUL = new DustParticleOptions(new Vector3f(0.08F, 0.38F, 1.0F), 0.9F);
    private static final DustParticleOptions AZUL_CLARO = new DustParticleOptions(new Vector3f(0.55F, 0.9F, 1.0F), 0.8F);
    private static final DustParticleOptions BRANCO = new DustParticleOptions(new Vector3f(0.92F, 1.0F, 1.0F), 2.2F);

    private static final Map<UUID, Aperto> APERTOS = new HashMap<>();

    private static class Aperto {
        int fase;                 // 0 = procurando, 1 = agarrado, 2 = encolhendo
        int idAlvo = -1;
        int tempo;                // ticks na fase atual
        boolean semGravidade, fisica, invulneravel, brilho;   // como o mob era antes
    }

    // =====================================================================================
    //  Teclas (chegam por pacote): 1 = apertou C, 2 = soltou C, 3 = botão esquerdo
    // =====================================================================================
    public static void tratarAcao(ServerPlayer p, int acao) {
        UUID id = p.getUUID();
        ServerLevel nivel = p.serverLevel();
        if (acao == 1) {
            if (!p.isAlive() || p.isSpectator()) return;
            APERTOS.putIfAbsent(id, new Aperto());
        } else if (acao == 2) {
            Aperto a = APERTOS.get(id);
            if (a != null && a.fase < 2) {
                soltar(nivel, a);
                APERTOS.remove(id);
            }
        } else if (acao == 3) {
            Aperto a = APERTOS.get(id);
            if (a != null && a.fase == 1) {
                Entity alvo = nivel.getEntity(a.idAlvo);
                if (alvo == null || !alvo.isAlive()) return;
                a.fase = 2;
                a.tempo = 0;
                Rede.CANAL.send(PacketDistributor.TRACKING_ENTITY.with(() -> alvo),
                    new EsmagarPacote(alvo.getId(), TICKS_ENCOLHER, 0.0F, 0.0F, 2));
                nivel.playSound(null, alvo.getX(), alvo.getY(), alvo.getZ(), SoundEvents.WARDEN_SONIC_CHARGE, SoundSource.PLAYERS, 1.2F, 1.4F);
            }
        }
    }

    @SubscribeEvent
    public void aoSair(PlayerEvent.PlayerLoggedOutEvent ev) {
        if (!(ev.getEntity() instanceof ServerPlayer p)) return;
        Aperto a = APERTOS.remove(p.getUUID());
        if (a != null) soltar(p.serverLevel(), a);
    }

    // =====================================================================================
    //  Segurar / soltar
    // =====================================================================================
    private static PlayerTeam equipeAzul(ServerLevel nivel) {
        Scoreboard sb = nivel.getScoreboard();
        PlayerTeam t = sb.getPlayerTeam("bi_azul");
        if (t == null) {
            t = sb.addPlayerTeam("bi_azul");
            t.setColor(ChatFormatting.AQUA);
        }
        return t;
    }

    private static void agarrar(ServerLevel nivel, Aperto a, Entity alvo) {
        a.fase = 1;
        a.tempo = 0;
        a.idAlvo = alvo.getId();
        a.semGravidade = alvo.isNoGravity();
        a.fisica = alvo.noPhysics;
        a.invulneravel = alvo.isInvulnerable();
        a.brilho = alvo.hasGlowingTag();
        alvo.setNoGravity(true);
        alvo.noPhysics = true;
        alvo.setInvulnerable(true);
        alvo.setGlowingTag(true);
        nivel.getScoreboard().addPlayerToTeam(alvo.getStringUUID(), equipeAzul(nivel));
        nivel.playSound(null, alvo.getX(), alvo.getY(), alvo.getZ(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.5F, 0.7F);
        nivel.playSound(null, alvo.getX(), alvo.getY(), alvo.getZ(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.6F, 0.5F);
    }

    private static void soltar(ServerLevel nivel, Aperto a) {
        if (a.idAlvo < 0) return;
        Entity alvo = nivel.getEntity(a.idAlvo);
        if (alvo == null) return;
        alvo.setNoGravity(a.semGravidade);
        alvo.noPhysics = a.fisica;
        alvo.setInvulnerable(a.invulneravel);
        alvo.setGlowingTag(a.brilho);
        Scoreboard sb = nivel.getScoreboard();
        PlayerTeam t = sb.getPlayerTeam("bi_azul");
        if (t != null && sb.getPlayersTeam(alvo.getStringUUID()) == t) sb.removePlayerFromTeam(alvo.getStringUUID(), t);
        alvo.setDeltaMovement(alvo.getDeltaMovement().scale(0.3D));
        alvo.hurtMarked = true;
    }

    private static boolean podeAgarrar(ServerPlayer p, Entity e) {
        return e instanceof LivingEntity && e.isAlive() && !e.isSpectator() && e != p
            && !(e instanceof Player) && !(e instanceof EnderDragon)
            && !e.isPassenger() && !e.isVehicle()
            && !BarreiraEventos.aliado(p, e);
    }

    // =====================================================================================
    //  Desenho do Azul (partículas)
    // =====================================================================================
    /** Arcos finos de energia girando em volta do núcleo, cada um num plano diferente. */
    private static void arcos(ServerLevel nivel, Vec3 c, double raio, long t, double vel, int n) {
        for (int k = 0; k < n; k++) {
            double base = t * vel + k * (Math.PI * 2.0D / n);
            double inc = 0.8D + k * 0.75D;
            double plano = k * 1.3D + t * 0.012D;
            double r = raio * (0.75D + 0.25D * ((k % 3) / 2.0D));
            double ci = Math.cos(inc), si = Math.sin(inc), cp = Math.cos(plano), sp = Math.sin(plano);
            for (int i = 0; i < 9; i++) {
                double a = base + i * 0.12D;
                double x = Math.cos(a) * r, z = Math.sin(a) * r;
                double y2 = -z * si, z2 = z * ci;
                double x3 = x * cp + z2 * sp, z3 = -x * sp + z2 * cp;
                if (i == 8) {
                    nivel.sendParticles(ParticleTypes.END_ROD, c.x + x3, c.y + y2, c.z + z3, 1, 0, 0, 0, 0);
                } else {
                    nivel.sendParticles(i > 5 ? AZUL_CLARO : AZUL, c.x + x3, c.y + y2, c.z + z3, 1, 0, 0, 0, 0);
                }
            }
        }
    }

    /** Estilhaços (pedaços de bloco) girando em volta e sendo sugados. */
    private static void estilhacos(ServerLevel nivel, Vec3 c, int n, double raioMin, double raioMax, double vel, BlockState estado) {
        BlockParticleOption p = new BlockParticleOption(ParticleTypes.BLOCK, estado);
        for (int i = 0; i < n; i++) {
            double a = nivel.random.nextDouble() * Math.PI * 2.0D;
            double r = raioMin + nivel.random.nextDouble() * (raioMax - raioMin);
            double y = (nivel.random.nextDouble() - 0.5D) * r;
            nivel.sendParticles(p, c.x + Math.cos(a) * r, c.y + y, c.z + Math.sin(a) * r,
                0, -Math.sin(a) * 0.8D - Math.cos(a) * 0.4D, 0.15D, Math.cos(a) * 0.8D - Math.sin(a) * 0.4D, vel);
        }
    }

    private static void nucleo(ServerLevel nivel, Vec3 c, long t, double escala) {
        nivel.sendParticles(BRANCO, c.x, c.y, c.z, 2, 0.12D * escala, 0.12D * escala, 0.12D * escala, 0.0D);
        nivel.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 3, 0.15D * escala, 0.15D * escala, 0.15D * escala, 0.01D);
        nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 3, 0.3D * escala, 0.3D * escala, 0.3D * escala, 0.05D);
    }

    private static void faiscasEntrando(ServerLevel nivel, Vec3 c, double raio, int n, double vel) {
        for (int i = 0; i < n; i++) {
            double ang = nivel.random.nextDouble() * Math.PI * 2.0D;
            double y = nivel.random.nextDouble() * 2.0D - 1.0D;
            double rr = Math.sqrt(1.0D - y * y);
            Vec3 d = new Vec3(Math.cos(ang) * rr, y, Math.sin(ang) * rr);
            Vec3 q = c.add(d.scale(raio * (0.6D + nivel.random.nextDouble() * 0.4D)));
            nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, q.x, q.y, q.z, 0, -d.x, -d.y, -d.z, vel);
        }
    }

    // =====================================================================================
    //  Ritmo do jogo
    // =====================================================================================
    @SubscribeEvent
    public void aoTiqueMundo(TickEvent.LevelTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || !(ev.level instanceof ServerLevel nivel) || APERTOS.isEmpty()) return;
        long agora = nivel.getGameTime();

        Iterator<Map.Entry<UUID, Aperto>> it = new ArrayList<>(APERTOS.entrySet()).iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Aperto> en = it.next();
            Player j = nivel.getPlayerByUUID(en.getKey());
            if (!(j instanceof ServerPlayer p)) continue;
            Aperto a = en.getValue();
            if (!p.isAlive() || p.isSpectator()) {
                soltar(nivel, a);
                APERTOS.remove(en.getKey());
                continue;
            }
            a.tempo++;
            Vec3 olhos = p.getEyePosition();
            Vec3 olhar = p.getLookAngle();

            if (a.fase == 0) {
                // procurando: uma esfera pequena na mira e o mob que estiver ali é agarrado
                Vec3 ponta = olhos.add(olhar.scale(ALCANCE));
                EntityHitResult acerto = ProjectileUtil.getEntityHitResult(nivel, p, olhos, ponta,
                    p.getBoundingBox().expandTowards(olhar.scale(ALCANCE)).inflate(1.0D), e -> podeAgarrar(p, e));
                Vec3 mira = olhos.add(olhar.scale(2.6D));
                nucleo(nivel, mira, agora, 0.3D);
                arcos(nivel, mira, 0.45D, agora, 0.35D, 3);
                faiscasEntrando(nivel, mira, 1.4D, 2, 0.15D);
                if (a.tempo % 2 == 0) p.displayClientMessage(Component.literal("§bAzul §7- mire em um mob"), true);
                if (acerto != null) agarrar(nivel, a, acerto.getEntity());
                continue;
            }

            Entity alvo = nivel.getEntity(a.idAlvo);
            if (alvo == null || !alvo.isAlive()) {          // sumiu ou morreu: volta a procurar
                if (alvo != null) soltar(nivel, a);
                a.fase = 0; a.tempo = 0; a.idAlvo = -1;
                continue;
            }

            // mantém o mob flutuando na frente do jogador
            Vec3 ponto = olhos.add(olhar.scale(DISTANCIA_SEGURAR)).subtract(0, alvo.getBbHeight() / 2.0D, 0);
            Vec3 pos = alvo.position();
            Vec3 novo = pos.add(ponto.subtract(pos).scale(0.35D));
            alvo.setPos(novo.x, novo.y, novo.z);
            alvo.setDeltaMovement(Vec3.ZERO);
            alvo.fallDistance = 0.0F;
            alvo.hurtMarked = true;
            if (alvo instanceof Mob m) {
                m.getNavigation().stop();
                m.setTarget(null);
            }
            Vec3 c = alvo.position().add(0, alvo.getBbHeight() / 2.0D, 0);
            double tam = Math.max(alvo.getBbWidth(), alvo.getBbHeight());
            BlockState estado = nivel.getBlockState(BlockPos.containing(c).below(2));
            if (estado.isAir()) estado = Blocks.STONE.defaultBlockState();

            if (a.fase == 1) {
                nucleo(nivel, c, agora, 1.0D);
                arcos(nivel, c, tam * 0.8D + 0.6D, agora, 0.3D, 5);
                if (a.tempo % 2 == 0) estilhacos(nivel, c, 2, tam * 0.6D + 0.8D, tam + 1.6D, 0.5D, estado);
                faiscasEntrando(nivel, c, tam + 1.8D, 3, 0.25D);
                if (a.tempo % 12 == 0) nivel.playSound(null, c.x, c.y, c.z, SoundEvents.BEACON_AMBIENT, SoundSource.PLAYERS, 1.5F, 1.9F);
                if (a.tempo % 2 == 0) p.displayClientMessage(Component.literal("§b§lAzul §7- §fclique esquerdo para apagar"), true);
            } else {
                // encolhendo: gira rápido, tudo é sugado pro núcleo e o mob some
                float prog = a.tempo / (float) TICKS_ENCOLHER;
                float giro = alvo.getYRot() + 12.0F + 40.0F * prog;
                alvo.setYRot(giro);
                if (alvo instanceof LivingEntity viv) { viv.setYBodyRot(giro); viv.setYHeadRot(giro); }
                nucleo(nivel, c, agora, 1.0D + prog);
                arcos(nivel, c, (tam * 0.8D + 0.6D) * (1.0D - 0.5D * prog), agora, 0.3D + 0.5D * prog, 6);
                estilhacos(nivel, c, 3 + (int) (6 * prog), tam * 0.5D + 0.5D, tam + 2.4D, 0.9D, estado);
                faiscasEntrando(nivel, c, tam + 2.5D, 5 + (int) (6 * prog), 0.4D);
                if (a.tempo % 5 == 0) {
                    nivel.playSound(null, c.x, c.y, c.z, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.PLAYERS, 1.0F, 0.5F + 1.5F * prog);
                }
                p.displayClientMessage(Component.literal("§b§lAzul §7- §9apagando..."), true);
                if (a.tempo >= TICKS_ENCOLHER) {
                    fim(nivel, c);
                    alvo.discard();
                    APERTOS.remove(en.getKey());
                }
            }
        }
    }

    /** O mob some: tudo colapsa no núcleo e solta uma onda de choque. */
    private static void fim(ServerLevel nivel, Vec3 c) {
        nivel.sendParticles(ParticleTypes.FLASH, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        nivel.sendParticles(ParticleTypes.SONIC_BOOM, c.x, c.y, c.z, 1, 0, 0, 0, 0);
        nivel.sendParticles(BRANCO, c.x, c.y, c.z, 12, 0.2D, 0.2D, 0.2D, 0.0D);
        for (int i = 0; i < 48; i++) {
            double a = i * (Math.PI * 2.0D / 48.0D);
            double inc = (nivel.random.nextDouble() - 0.5D) * 0.8D;
            nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, c.x, c.y, c.z, 0, Math.cos(a), inc, Math.sin(a), 0.8D);
            nivel.sendParticles(ParticleTypes.END_ROD, c.x, c.y, c.z, 0, Math.cos(a), inc, Math.sin(a), 0.3D);
        }
        nivel.playSound(null, c.x, c.y, c.z, SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 0.8F, 1.9F);
        nivel.playSound(null, c.x, c.y, c.z, SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1.2F, 2.0F);
        nivel.playSound(null, c.x, c.y, c.z, SoundEvents.LIGHTNING_BOLT_IMPACT, SoundSource.PLAYERS, 0.6F, 2.0F);
    }
}
