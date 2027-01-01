package com.falchioncombat;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEntityUseItemEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import org.joml.Vector3f;

public class CombatEventHandler {
    private static final DustParticleOptions CRIMSON_SLASH =
            new DustParticleOptions(new Vector3f(0.95F, 0.14F, 0.14F), 1.4F);
    private static final DustParticleOptions SILVER_SLASH =
            new DustParticleOptions(new Vector3f(0.95F, 0.97F, 1.0F), 1.15F);
    private static final DustParticleOptions BLOOD_DROP =
            new DustParticleOptions(new Vector3f(0.68F, 0.04F, 0.04F), 1.0F);
    private static final DustParticleOptions GOLD_SPARK =
            new DustParticleOptions(new Vector3f(1.0F, 0.85F, 0.2F), 1.25F);

    private static final Map<UUID, Long> PARRY_START = new HashMap<>();
    private static final Map<UUID, Long> LAST_PLAYER_SWING = new HashMap<>();
    private static final Map<UUID, Integer> COMBO_STEP = new HashMap<>();
    private static final Map<UUID, Long> STAGGER_UNTIL = new HashMap<>();
    private static final Map<UUID, Float> TARGET_POISE = new HashMap<>();

    @SubscribeEvent
    public static void onGuardStart(LivingEntityUseItemEvent.Start event) {
        if (event.getEntity() instanceof Player player && event.getItem().getItem() instanceof FalchionWeaponItem) {
            PARRY_START.put(player.getUUID(), player.level().getGameTime());
            if (!player.level().isClientSide()) {
                player.level().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.ARMOR_EQUIP_IRON, SoundSource.PLAYERS, 0.7F, 1.3F);
            }
        }
    }

    @SubscribeEvent
    public static void onLivingHurt(LivingHurtEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide() || !(victim.level() instanceof ServerLevel serverLevel)) return;

        long now = serverLevel.getGameTime();
        Entity directAttacker = event.getSource().getEntity();

        // 1. Timed Parry, Normal Guard & Weapon Clash (Fiery Combat style)
        if (victim instanceof Player defender && defender.getMainHandItem().getItem() instanceof FalchionWeaponItem) {
            boolean isGuarding = defender.isUsingItem() && defender.getUseItem().getItem() instanceof FalchionWeaponItem;
            long lastSwing = LAST_PLAYER_SWING.getOrDefault(defender.getUUID(), -999L);
            boolean isClash = !isGuarding && (now - lastSwing) <= 6L && directAttacker instanceof LivingEntity;

            if (isClash) {
                LivingEntity attacker = (LivingEntity) directAttacker;
                event.setCanceled(true);
                Vec3 away = attacker.position().subtract(defender.position()).normalize().scale(0.65);
                attacker.setDeltaMovement(away.x, 0.2, away.z);
                defender.setDeltaMovement(-away.x * 0.45, 0.12, -away.z * 0.45);
                serverLevel.playSound(null, defender.getX(), defender.getY(), defender.getZ(),
                        SoundEvents.ANVIL_PLACE, SoundSource.PLAYERS, 1.1F, 1.85F);
                serverLevel.sendParticles(GOLD_SPARK,
                        (defender.getX() + attacker.getX()) * 0.5, defender.getY() + 1.25,
                        (defender.getZ() + attacker.getZ()) * 0.5, 22, 0.35, 0.35, 0.35, 0.22);
                if (defender instanceof ServerPlayer sp) {
                    sp.displayClientMessage(
                            Component.literal("⚔ CLASH!").withStyle(ChatFormatting.YELLOW, ChatFormatting.BOLD), true);
                }
                return;
            }

            if (isGuarding) {
                long startTick = PARRY_START.getOrDefault(defender.getUUID(), -999L);
                boolean isPerfectParry = (now - startTick) <= 10L;

                if (isPerfectParry && directAttacker instanceof LivingEntity attacker) {
                    event.setCanceled(true);
                    triggerStagger(serverLevel, attacker, now);
                    Vec3 push = attacker.position().subtract(defender.position()).normalize().scale(0.8);
                    attacker.setDeltaMovement(push.x, 0.25, push.z);
                    serverLevel.playSound(null, defender.getX(), defender.getY(), defender.getZ(),
                            SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1.0F, 1.55F);
                    serverLevel.sendParticles(GOLD_SPARK,
                            defender.getX(), defender.getY() + 1.2, defender.getZ(), 26, 0.5, 0.4, 0.5, 0.16);
                    if (defender instanceof ServerPlayer sp) {
                        sp.displayClientMessage(
                                Component.literal("⚡ PARRY! POISE BREAK").withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD),
                                true);
                    }
                    return;
                } else {
                    event.setAmount(event.getAmount() * 0.35F);
                    serverLevel.playSound(null, defender.getX(), defender.getY(), defender.getZ(),
                            SoundEvents.SHIELD_BLOCK, SoundSource.PLAYERS, 1.0F, 0.9F);
                    serverLevel.sendParticles(GOLD_SPARK,
                            defender.getX(), defender.getY() + 1.1, defender.getZ(), 10, 0.3, 0.3, 0.3, 0.08);
                }
            }
        }

        // 2. Player melee combo, Poise damage, crescent slash VFX, blood & cleave
        if (directAttacker instanceof Player attacker) {
            ItemStack main = attacker.getMainHandItem();
            if (main.getItem() instanceof FalchionWeaponItem weapon) {
                LAST_PLAYER_SWING.put(attacker.getUUID(), now);
                int step = COMBO_STEP.getOrDefault(attacker.getUUID(), 0);
                COMBO_STEP.put(attacker.getUUID(), (step + 1) % 3);

                boolean isStaggered = STAGGER_UNTIL.getOrDefault(victim.getUUID(), 0L) > now;
                boolean heavy = (step == 2) || (weapon.weaponType == 2);

                float dmg = event.getAmount();
                if (isStaggered) {
                    dmg *= 1.8F;
                    STAGGER_UNTIL.remove(victim.getUUID());
                    TARGET_POISE.put(victim.getUUID(), 100.0F);
                } else if (step == 2) {
                    dmg *= 1.25F;
                }
                event.setAmount(dmg);

                // Apply Poise damage based on weapon weight
                float poiseDmg = weapon.weaponType == 2 ? 48.0F : (weapon.weaponType == 1 ? 36.0F : 26.0F);
                if (step == 2) poiseDmg *= 1.35F;
                float remPoise = TARGET_POISE.getOrDefault(victim.getUUID(), 100.0F) - poiseDmg;
                boolean brokePoise = false;
                if (!isStaggered && remPoise <= 0.0F) {
                    triggerStagger(serverLevel, victim, now);
                    remPoise = 0.0F;
                    brokePoise = true;
                }
                TARGET_POISE.put(victim.getUUID(), Math.max(0.0F, remPoise));

                spawnSlashArc(serverLevel, attacker, step, heavy);
                spawnBlood(serverLevel, victim, heavy ? 16 : 9);

                if (heavy) {
                    serverLevel.playSound(null, victim.getX(), victim.getY(), victim.getZ(),
                            SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.2F, 0.75F);
                }

                if (weapon.weaponType == 1 || weapon.weaponType == 2) {
                    double cleaveRange = weapon.weaponType == 1 ? 2.4 : 2.0;
                    AABB area = victim.getBoundingBox().inflate(cleaveRange, 0.8, cleaveRange);
                    for (LivingEntity other : serverLevel.getEntitiesOfClass(LivingEntity.class, area)) {
                        if (other == victim || other == attacker || other instanceof Player) continue;
                        other.hurt(serverLevel.damageSources().playerAttack(attacker), dmg * 0.55F);
                        spawnBlood(serverLevel, other, 6);
                    }
                }

                if (attacker instanceof ServerPlayer sp) {
                    String status = isStaggered ? " CRIT!" : (brokePoise ? " POISE BREAK!" : (step == 2 ? " FINISHER" : ""));
                    String msg = String.format(Locale.ROOT, "⚔ %.1f%s  |  POISE %.0f/100", dmg, status, remPoise);
                    ChatFormatting color = (isStaggered || brokePoise) ? ChatFormatting.GOLD : (heavy ? ChatFormatting.RED : ChatFormatting.WHITE);
                    sp.displayClientMessage(Component.literal(msg).withStyle(color, ChatFormatting.BOLD), true);
                }
            }
        }
    }

    private static void triggerStagger(ServerLevel level, LivingEntity target, long now) {
        STAGGER_UNTIL.put(target.getUUID(), now + 50L);
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 5, false, true));
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 50, 3, false, true));
        level.sendParticles(ParticleTypes.CRIT,
                target.getX(), target.getY() + target.getBbHeight() + 0.3, target.getZ(), 14, 0.35, 0.2, 0.35, 0.12);
    }

    private static void spawnSlashArc(ServerLevel level, LivingEntity attacker, int combo, boolean heavy) {
        Vec3 look = attacker.getLookAngle().normalize();
        Vec3 right = new Vec3(-look.z, 0, look.x).normalize();
        Vec3 origin = attacker.position().add(0, 1.25, 0).add(look.scale(1.6));
        DustParticleOptions color = heavy ? CRIMSON_SLASH : SILVER_SLASH;

        int points = 16;
        for (int i = 0; i < points; i++) {
            double t = -1.0 + (2.0 * i) / (points - 1);
            Vec3 offset;
            if (combo == 0) {
                offset = right.scale(t * 1.65).add(0, t * 0.45, 0).add(look.scale((1.0 - t * t) * 0.85));
            } else if (combo == 1) {
                offset = right.scale(-t * 1.75).add(0, -t * 0.35, 0).add(look.scale((1.0 - t * t) * 0.9));
            } else {
                offset = new Vec3(0, -t * 1.55, 0).add(look.scale((1.0 - t * t) * 1.05));
            }
            Vec3 p = origin.add(offset);
            level.sendParticles(color, p.x, p.y, p.z, 1, 0.02, 0.02, 0.02, 0.0);
        }
    }

    private static void spawnBlood(ServerLevel level, LivingEntity target, int count) {
        level.sendParticles(BLOOD_DROP,
                target.getX(), target.getY() + target.getBbHeight() * 0.6, target.getZ(),
                count, 0.35, 0.35, 0.35, 0.12);
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        int ticks = event.getServer().getTickCount();

        // Slow poise recovery every 10 ticks
        if (ticks % 10 == 0 && !TARGET_POISE.isEmpty()) {
            TARGET_POISE.replaceAll((id, val) -> Math.min(100.0F, val + 2.5F));
        }

        if (STAGGER_UNTIL.isEmpty() || ticks % 5 != 0) return;

        long now = event.getServer().overworld().getGameTime();
        Iterator<Map.Entry<UUID, Long>> it = STAGGER_UNTIL.entrySet().iterator();
        while (it.hasNext()) {
            Map.Entry<UUID, Long> entry = it.next();
            if (entry.getValue() <= now) {
                it.remove();
                continue;
            }
            for (ServerLevel lvl : event.getServer().getAllLevels()) {
                Entity e = lvl.getEntity(entry.getKey());
                if (e instanceof LivingEntity living) {
                    double ang = (now * 0.35);
                    double ox = Math.cos(ang) * 0.55;
                    double oz = Math.sin(ang) * 0.55;
                    lvl.sendParticles(GOLD_SPARK,
                            living.getX() + ox, living.getY() + living.getBbHeight() + 0.35, living.getZ() + oz,
                            1, 0, 0, 0, 0);
                    lvl.sendParticles(GOLD_SPARK,
                            living.getX() - ox, living.getY() + living.getBbHeight() + 0.35, living.getZ() - oz,
                            1, 0, 0, 0, 0);
                    break;
                }
            }
        }
    }
}
