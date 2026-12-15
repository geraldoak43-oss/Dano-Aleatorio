package com.carlos.danoaleatorio.barreira;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.FishingHook;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.network.PacketDistributor;
import org.joml.Vector3f;

/** Toda a lógica da Barreira Infinita (roda só no servidor). */
public class BarreiraEventos {
    private static final String DESLIGADA = "barreira_desligada";   // ausente = ligada
    private static final String PARADO = "barreira_parado";          // projétil congelado (ticks restantes)
    private static final String ESM = "barreira_esm";                // quantos ticks esmagado
    private static final String ESM_T = "barreira_esm_t";            // tickCount do último esmagamento
    private static final String ESM_VIDA = "barreira_esm_vida";      // vida que o mob tinha ao começar a ser prensado
    private static final int TICKS_PARA_MORRER = 30;                 // 1,5 segundo prensado na parede = morte
    private static final int TICKS_ATE_VIDA_BAIXA = 15;             // em 0,75 segundo a vida cai até o mínimo

    private static final double FOLGA = 1.0D;           // distância da barreira até o corpo: 1 bloco
    private static final double MEIA_LARGURA_JOGADOR = 0.3D;

    private static final DustParticleOptions SANGUE = new DustParticleOptions(new Vector3f(0.65F, 0.02F, 0.04F), 1.3F);

    public static boolean ativa(Player p) {
        return !p.getPersistentData().getBoolean(DESLIGADA);
    }

    // =====================================================================================
    //  Liga / desliga (tecla X)
    // =====================================================================================
    public static void alternar(ServerPlayer p) {
        boolean ligar = !ativa(p);
        p.getPersistentData().putBoolean(DESLIGADA, !ligar);
        ServerLevel nivel = p.serverLevel();
        double x = p.getX(), y = p.getY(), z = p.getZ();
        if (ligar) {
            p.displayClientMessage(Component.literal("§b§lInfinito: §aATIVADO"), true);
            nivel.playSound(null, x, y, z, SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1.0F, 1.4F);
            nivel.playSound(null, x, y, z, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.2F, 0.6F);
            anel(nivel, x, y + 0.1D, z, 48, 0.35D);
            anel(nivel, x, y + 1.0D, z, 48, 0.25D);
        } else {
            p.displayClientMessage(Component.literal("§b§lInfinito: §cDESATIVADO"), true);
            nivel.playSound(null, x, y, z, SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.0F, 1.2F);
            nivel.sendParticles(ParticleTypes.SMOKE, x, y + 1.0D, z, 25, 0.5D, 0.7D, 0.5D, 0.02D);
            // projéteis parados voltam a cair
            for (Projectile pr : nivel.getEntitiesOfClass(Projectile.class, p.getBoundingBox().inflate(8.0D),
                    e -> e.getPersistentData().contains(PARADO))) {
                pr.getPersistentData().remove(PARADO);
                pr.setNoGravity(false);
            }
        }
    }

    /** Anel de partículas que se abre para fora. */
    private static void anel(ServerLevel nivel, double x, double y, double z, int n, double vel) {
        for (int i = 0; i < n; i++) {
            double a = i * (Math.PI * 2.0D / n);
            nivel.sendParticles(ParticleTypes.END_ROD, x, y, z, 0, Math.cos(a), 0.0D, Math.sin(a), vel);
        }
    }

    /** O estado liga/desliga continua depois de morrer. */
    @SubscribeEvent
    public void aoClonar(PlayerEvent.Clone ev) {
        if (ev.getOriginal().getPersistentData().getBoolean(DESLIGADA)) {
            ev.getEntity().getPersistentData().putBoolean(DESLIGADA, true);
        }
    }

    // =====================================================================================
    //  Nada te atinge
    // =====================================================================================
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void aoSerAtacado(LivingAttackEvent ev) {
        if (ev.getEntity() instanceof Player p && !p.level().isClientSide() && ativa(p)
                && !ev.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {   // vazio e /kill continuam valendo
            ev.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public void aoSerFerido(LivingHurtEvent ev) {
        if (ev.getEntity() instanceof Player p && !p.level().isClientSide() && ativa(p)
                && !ev.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            ev.setCanceled(true);
        }
    }

    /** Explosões não te empurram nem te machucam. */
    @SubscribeEvent
    public void aoExplodir(ExplosionEvent.Detonate ev) {
        ev.getAffectedEntities().removeIf(e -> e instanceof Player p && ativa(p));
    }

    // =====================================================================================
    //  Projéteis: param a 1 bloco
    // =====================================================================================
    @SubscribeEvent
    public void aoImpactar(ProjectileImpactEvent ev) {
        Projectile pr = ev.getProjectile();
        if (pr.level().isClientSide()) return;
        if (pr.getPersistentData().contains(PARADO)) {         // projétil parado não acerta nada
            ev.setCanceled(true);
            return;
        }
        if (ev.getRayTraceResult() instanceof EntityHitResult eh && eh.getEntity() instanceof ServerPlayer p
                && ativa(p) && pr.getOwner() != p) {
            // plano B: se mesmo assim chegou no jogador, volta pra 1 bloco e congela
            Vec3 dir = pr.getDeltaMovement();
            dir = dir.lengthSqr() < 1.0E-6 ? new Vec3(0, 0, 1) : dir.normalize();
            Vec3 centro = p.position().add(0, p.getBbHeight() / 2.0D, 0);
            pr.setPos(centro.subtract(dir.scale(FOLGA + 0.6D)));
            congelar(pr, p);
            ev.setCanceled(true);
        }
    }

    private static double distanciaAteCaixa(Vec3 v, AABB c) {
        double dx = Math.max(Math.max(c.minX - v.x, 0.0D), v.x - c.maxX);
        double dy = Math.max(Math.max(c.minY - v.y, 0.0D), v.y - c.maxY);
        double dz = Math.max(Math.max(c.minZ - v.z, 0.0D), v.z - c.maxZ);
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static void congelar(Projectile pr, ServerPlayer p) {
        pr.setDeltaMovement(Vec3.ZERO);
        pr.setNoGravity(true);
        if (pr instanceof AbstractArrow seta) seta.setCritArrow(false);
        pr.getPersistentData().putInt(PARADO, (pr instanceof AbstractArrow) ? 40 : 6);
        ServerLevel nivel = p.serverLevel();
        nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, pr.getX(), pr.getY(), pr.getZ(), 10, 0.15D, 0.15D, 0.15D, 0.1D);
        nivel.sendParticles(ParticleTypes.END_ROD, pr.getX(), pr.getY(), pr.getZ(), 3, 0.05D, 0.05D, 0.05D, 0.01D);
        nivel.playSound(null, pr.getX(), pr.getY(), pr.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 1.0F, 0.6F);
    }

    private void projeteis(ServerLevel nivel, ServerPlayer p) {
        AABB caixa = p.getBoundingBox();
        List<Projectile> lista = nivel.getEntitiesOfClass(Projectile.class, caixa.inflate(7.0D),
            e -> e.isAlive() && !(e instanceof FishingHook) && e.getOwner() != p);
        for (Projectile pr : lista) {
            CompoundTag d = pr.getPersistentData();
            int resto = d.getInt(PARADO);
            if (d.contains(PARADO)) {                       // já está parado: segura no ar e conta o tempo
                pr.setDeltaMovement(Vec3.ZERO);
                pr.setNoGravity(true);
                d.putInt(PARADO, resto - 1);
                if (resto - 1 <= 0) {
                    nivel.sendParticles(ParticleTypes.POOF, pr.getX(), pr.getY(), pr.getZ(), 6, 0.1D, 0.1D, 0.1D, 0.02D);
                    pr.discard();
                }
                continue;
            }
            Vec3 pos = pr.position();
            Vec3 vel = pr.getDeltaMovement();
            double d0 = distanciaAteCaixa(pos, caixa);
            if (d0 <= FOLGA) {
                if (distanciaAteCaixa(pos.add(vel), caixa) < d0 || vel.lengthSqr() < 1.0E-4) congelar(pr, p);
                continue;
            }
            // anda pelo caminho do próximo tick procurando o ponto em que chega a 1 bloco
            int passos = 10;
            Vec3 anterior = pos;
            for (int i = 1; i <= passos; i++) {
                Vec3 q = pos.add(vel.scale(i / (double) passos));
                if (distanciaAteCaixa(q, caixa) <= FOLGA) {
                    Vec3 fora = anterior, dentro = q;
                    for (int k = 0; k < 5; k++) {          // refina até ficar bem em 1 bloco
                        Vec3 meio = fora.add(dentro).scale(0.5D);
                        if (distanciaAteCaixa(meio, caixa) <= FOLGA) dentro = meio; else fora = meio;
                    }
                    pr.setPos(dentro);
                    congelar(pr, p);
                    break;
                }
                anterior = q;
            }
        }
    }

    // =====================================================================================
    //  Mobs: empurrados a 1 bloco; sem saída = esmagados
    // =====================================================================================
    private static boolean aliado(Player p, Entity e) {
        if (e instanceof TamableAnimal t && t.isOwnedBy(p)) return true;
        if (e instanceof AbstractHorse h && p.getUUID().equals(h.getOwnerUUID())) return true;
        if (e == p.getVehicle() || e.isPassenger()) return true;
        CompoundTag d = e.getPersistentData();
        // zumbis domesticados do outro mod
        return d.hasUUID("zd_dono") && d.getUUID("zd_dono").equals(p.getUUID());
    }

    private void mobs(ServerLevel nivel, ServerPlayer p) {
        List<Mob> lista = nivel.getEntitiesOfClass(Mob.class, p.getBoundingBox().inflate(3.0D),
            m -> m.isAlive() && !aliado(p, m));
        for (Mob m : lista) empurrar(nivel, p, m);
    }

    private void empurrar(ServerLevel nivel, ServerPlayer p, Mob m) {
        CompoundTag dados = m.getPersistentData();
        if (dados.getInt(ESM) > 0 && m.tickCount - dados.getInt(ESM_T) > 5) dados.remove(ESM);

        AABB pb = p.getBoundingBox();
        AABB mb = m.getBoundingBox();
        if (mb.minY > pb.maxY + 0.3D || mb.maxY < pb.minY - 0.3D) return;

        double raio = MEIA_LARGURA_JOGADOR + FOLGA + m.getBbWidth() / 2.0D;
        double dx = m.getX() - p.getX();
        double dz = m.getZ() - p.getZ();
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist >= raio) return;

        double nx, nz;
        if (dist < 1.0E-4D) { nx = 1.0D; nz = 0.0D; } else { nx = dx / dist; nz = dz / dist; }
        double falta = raio - dist;

        double[] angulos = {0.0D, 0.7D, -0.7D, 1.3D, -1.3D};
        double[] fracoes = {1.0D, 0.5D, 0.25D};
        for (double fr : fracoes) {
            double passo = Math.min(falta, 0.6D) * fr;
            for (double ang : angulos) {
                double c = Math.cos(ang), s = Math.sin(ang);
                double rx = nx * c - nz * s;
                double rz = nx * s + nz * c;
                AABB alvo = mb.move(rx * passo, 0.0D, rz * passo);
                if (nivel.noCollision(m, alvo)) {
                    m.setPos(m.getX() + rx * passo, m.getY(), m.getZ() + rz * passo);
                    if (fr < 1.0D) {
                        // só coube um pedacinho: tem parede logo atrás, ele está sendo prensado
                        esmagar(nivel, p, m, nx, nz);
                        return;
                    }
                    m.setDeltaMovement(m.getDeltaMovement().multiply(0.3D, 1.0D, 0.3D).add(rx * 0.25D, 0.04D, rz * 0.25D));
                    m.hurtMarked = true;
                    if (m.tickCount % 4 == 0) {
                        nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK,
                            p.getX() + nx * (FOLGA + 0.3D), m.getY() + m.getBbHeight() / 2.0D, p.getZ() + nz * (FOLGA + 0.3D),
                            3, 0.1D, 0.3D, 0.1D, 0.05D);
                    }
                    return;
                }
            }
        }
        esmagar(nivel, p, m, nx, nz);
    }

    private void esmagar(ServerLevel nivel, ServerPlayer p, Mob m, double nx, double nz) {
        CompoundTag d = m.getPersistentData();
        int n = d.getInt(ESM) + 1;
        d.putInt(ESM, n);
        d.putInt(ESM_T, m.tickCount);
        double cx = m.getX(), cy = m.getY() + m.getBbHeight() / 2.0D, cz = m.getZ();

        // preso: não anda, não ataca
        m.getNavigation().stop();
        m.setDeltaMovement(0.0D, Math.min(0.0D, m.getDeltaMovement().y), 0.0D);
        m.setTarget(null);

        if (n == 1) {
            d.putFloat(ESM_VIDA, m.getHealth());
            nivel.playSound(null, cx, cy, cz, SoundEvents.SLIME_SQUISH, SoundSource.HOSTILE, 1.2F, 0.5F);
            nivel.playSound(null, cx, cy, cz, SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.5F, 0.5F);
        }
        if (n % 3 == 1) {
            Rede.CANAL.send(PacketDistributor.TRACKING_ENTITY.with(() -> m), new EsmagarPacote(m.getId(), 6, (float) nx, (float) nz));
        }

        // a vida cai até o mínimo no primeiros 0,75 segundo (e fica lá), sem matar antes dos 3 segundos
        float inicio = d.getFloat(ESM_VIDA);
        float minima = Math.max(1.0F, m.getMaxHealth() * 0.1F);
        if (inicio > minima) {
            float t = Math.min(1.0F, n / (float) TICKS_ATE_VIDA_BAIXA);
            float alvo = inicio - (inicio - minima) * t;
            if (m.getHealth() > alvo) m.setHealth(alvo);
        }

        // lascas do bloco da parede
        BlockPos atras = BlockPos.containing(cx + nx * (m.getBbWidth() / 2.0D + 0.4D), cy, cz + nz * (m.getBbWidth() / 2.0D + 0.4D));
        BlockState estado = nivel.getBlockState(atras);
        if (estado.isAir()) estado = Blocks.STONE.defaultBlockState();
        nivel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, estado), cx, cy, cz, 3, 0.2D, 0.4D, 0.2D, 0.05D);

        // partículas vermelhas saindo do mob: nuvem de sangue + jatos de lado (espremido) e pra cima
        nivel.sendParticles(SANGUE, cx, cy, cz, 10, 0.3D, 0.5D, 0.3D, 0.0D);
        BlockParticleOption pedacos = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState());
        double px = -nz, pz = nx;                           // direção "de lado" (perpendicular à prensa)
        for (int i = 0; i < 2; i++) {
            nivel.sendParticles(pedacos, cx, cy, cz, 0, px, 0.25D, pz, 0.25D + nivel.random.nextDouble() * 0.15D);
            nivel.sendParticles(pedacos, cx, cy, cz, 0, -px, 0.25D, -pz, 0.25D + nivel.random.nextDouble() * 0.15D);
        }
        if (n % 2 == 0) {
            nivel.sendParticles(pedacos, cx, m.getY() + m.getBbHeight(), cz, 0, 0.0D, 1.0D, 0.0D, 0.2D);
            nivel.sendParticles(SANGUE, cx + px * 0.4D, cy, cz + pz * 0.4D, 4, 0.1D, 0.4D, 0.1D, 0.0D);
            nivel.sendParticles(SANGUE, cx - px * 0.4D, cy, cz - pz * 0.4D, 4, 0.1D, 0.4D, 0.1D, 0.0D);
        }

        if (n % 10 == 0 && n < TICKS_PARA_MORRER) {
            nivel.playSound(null, cx, cy, cz, SoundEvents.TURTLE_EGG_CRACK, SoundSource.HOSTILE, 1.0F, 0.4F + nivel.random.nextFloat() * 0.3F);
            nivel.sendParticles(ParticleTypes.CRIT, cx, cy, cz, 8, 0.4D, 0.1D, 0.4D, 0.3D);
        }

        if (n >= TICKS_PARA_MORRER) {                 // 1,5 segundo inteiro: acabou
            m.setLastHurtByMob(p);
            m.invulnerableTime = 0;
            m.hurt(m.damageSources().genericKill(), 1.0E6F);
        }
    }

    /** O fim de um esmagado: explosão de pressão que empurra quem estiver em volta. */
    @SubscribeEvent
    public void aoMorrer(LivingDeathEvent ev) {
        LivingEntity m = ev.getEntity();
        if (!(m.level() instanceof ServerLevel nivel)) return;
        CompoundTag d = m.getPersistentData();
        if (d.getInt(ESM) <= 0 || m.tickCount - d.getInt(ESM_T) > 8) return;

        double x = m.getX(), y = m.getY() + m.getBbHeight() / 2.0D, z = m.getZ();
        nivel.sendParticles(ParticleTypes.SONIC_BOOM, x, y, z, 1, 0.0D, 0.0D, 0.0D, 0.0D);
        nivel.sendParticles(ParticleTypes.EXPLOSION, x, y, z, 2, 0.3D, 0.3D, 0.3D, 0.0D);
        nivel.sendParticles(SANGUE, x, y, z, 50, 0.5D, 0.6D, 0.5D, 0.0D);
        nivel.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.REDSTONE_BLOCK.defaultBlockState()),
            x, y, z, 40, 0.5D, 0.6D, 0.5D, 0.15D);
        nivel.sendParticles(ParticleTypes.ELECTRIC_SPARK, x, y, z, 30, 0.4D, 0.5D, 0.4D, 0.4D);
        for (int i = 0; i < 32; i++) {                   // onda de choque no chão
            double a = i * (Math.PI * 2.0D / 32.0D);
            nivel.sendParticles(ParticleTypes.CLOUD, x, m.getY() + 0.1D, z, 0, Math.cos(a), 0.02D, Math.sin(a), 0.5D);
        }
        nivel.playSound(null, x, y, z, SoundEvents.ANVIL_LAND, SoundSource.HOSTILE, 0.8F, 0.4F);
        nivel.playSound(null, x, y, z, SoundEvents.GENERIC_EXPLODE, SoundSource.HOSTILE, 0.6F, 1.5F);
        nivel.playSound(null, x, y, z, SoundEvents.PLAYER_ATTACK_CRIT, SoundSource.HOSTILE, 1.0F, 0.6F);

        List<Mob> perto = nivel.getEntitiesOfClass(Mob.class, m.getBoundingBox().inflate(3.0D),
            e -> e != m && e.isAlive());
        for (Mob e : perto) {
            double ex = e.getX() - x, ez = e.getZ() - z;
            double len = Math.max(0.3D, Math.sqrt(ex * ex + ez * ez));
            // não joga pra longe os aliados do jogador
            boolean aliadoDeAlguem = false;
            for (ServerPlayer j : nivel.players()) {
                if (aliado(j, e)) { aliadoDeAlguem = true; break; }
            }
            if (aliadoDeAlguem) continue;
            e.setDeltaMovement(e.getDeltaMovement().add(ex / len * 0.9D, 0.35D, ez / len * 0.9D));
            e.hurtMarked = true;
        }
    }

    // =====================================================================================
    //  Ritmo do jogo
    // =====================================================================================
    @SubscribeEvent
    public void aoTiquePlayer(TickEvent.PlayerTickEvent ev) {
        if (ev.phase != TickEvent.Phase.END || !(ev.player instanceof ServerPlayer p) || !ativa(p)) return;
        // veneno, wither, etc.: tira os efeitos ruins
        List<MobEffect> ruins = new ArrayList<>();
        for (MobEffectInstance e : p.getActiveEffects()) {
            if (e.getEffect().getCategory() == MobEffectCategory.HARMFUL) ruins.add(e.getEffect());
        }
        for (MobEffect e : ruins) p.removeEffect(e);
        if (p.isOnFire()) p.clearFire();
    }

    @SubscribeEvent
    public void aoTiqueMundo(TickEvent.LevelTickEvent ev) {
        if (!(ev.level instanceof ServerLevel nivel)) return;
        if (ev.phase == TickEvent.Phase.START) {
            for (ServerPlayer p : nivel.players()) {
                if (ativa(p) && !p.isSpectator()) projeteis(nivel, p);
            }
        } else {
            for (ServerPlayer p : nivel.players()) {
                if (ativa(p) && !p.isSpectator()) mobs(nivel, p);
            }
        }
    }
}
