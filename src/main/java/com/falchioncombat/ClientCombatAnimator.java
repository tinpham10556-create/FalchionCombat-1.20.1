package com.falchioncombat;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = FalchionCombatMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class ClientCombatAnimator {
    private static final Map<UUID, Float> LAST_ATTACK_ANIM = new HashMap<>();
    private static final Map<UUID, Integer> COMBO_INDEX = new HashMap<>();
    private static final Map<UUID, Long> SWING_START_TICK = new HashMap<>();
    private static final Map<UUID, Long> ROLL_START_TICK = new HashMap<>();

    private static final float SWING_DURATION_TICKS = 11.0F;
    private static final float ROLL_DURATION_TICKS = 9.0F;
    private static long lastRollCooldownEnd = 0L;
    private static boolean rWasDown = false;
    private static boolean wasGuarding = false;
    private static float cameraShake = 0.0F;
    private static float cameraPitchKick = 0.0F;

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        long now = mc.level.getGameTime();
        LocalPlayer local = mc.player;

        // Directional Dodge Roll on 'R'
        if (mc.screen == null && local.getMainHandItem().getItem() instanceof FalchionWeaponItem) {
            boolean rDown = InputConstants.isKeyDown(mc.getWindow().getWindow(), GLFW.GLFW_KEY_R);
            if (rDown && !rWasDown && now >= lastRollCooldownEnd) {
                Vec3 dir = local.getDeltaMovement();
                Vec3 horiz = new Vec3(dir.x, 0, dir.z);
                if (horiz.lengthSqr() < 0.002) {
                    Vec3 look = local.getLookAngle();
                    horiz = new Vec3(look.x, 0, look.z);
                }
                horiz = horiz.normalize().scale(0.86);
                local.setDeltaMovement(horiz.x, Math.max(local.getDeltaMovement().y, 0.24), horiz.z);
                ROLL_START_TICK.put(local.getUUID(), now);
                lastRollCooldownEnd = now + 22L;
                local.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.65F, 1.45F);
                mc.level.addParticle(ParticleTypes.CLOUD, local.getX(), local.getY() + 0.2, local.getZ(), 0, 0.05, 0);
            }
            rWasDown = rDown;

            boolean isGuard = local.isUsingItem() && local.getUseItem().getItem() instanceof FalchionWeaponItem;
            if (isGuard && !wasGuarding) {
                SlashTrailRenderer.spawnParryRing(local.position().add(0, 1.25, 0).add(local.getLookAngle().scale(0.9)));
            }
            wasGuarding = isGuard;
        } else {
            rWasDown = false;
            wasGuarding = false;
        }

        for (Player p : mc.level.players()) {
            UUID id = p.getUUID();
            float curAnim = p.attackAnim;
            float prevAnim = LAST_ATTACK_ANIM.getOrDefault(id, 0.0F);
            if (curAnim > 0.0F && prevAnim <= 0.001F && p.getMainHandItem().getItem() instanceof FalchionWeaponItem weapon) {
                int nextCombo = (COMBO_INDEX.getOrDefault(id, -1) + 1) % 3;
                COMBO_INDEX.put(id, nextCombo);
                SWING_START_TICK.put(id, now);
                SlashTrailRenderer.spawnSlash(p.position().add(0, 1.25, 0), p.getLookAngle(), nextCombo, weapon.weaponType);
                if (p == local) {
                    cameraShake = (nextCombo == 2 || weapon.weaponType == 2) ? 3.2F : 1.8F;
                    cameraPitchKick = (nextCombo == 2) ? 2.4F : 0.7F;
                }
            }
            LAST_ATTACK_ANIM.put(id, curAnim);
        }

        cameraShake = (Math.abs(cameraShake) > 0.05F) ? cameraShake * 0.72F : 0.0F;
        cameraPitchKick = (Math.abs(cameraPitchKick) > 0.05F) ? cameraPitchKick * 0.70F : 0.0F;
    }

    private static float getProgress(Map<UUID, Long> map, Player player, float duration, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return -1.0F;
        Long start = map.get(player.getUUID());
        if (start == null) return -1.0F;
        float elapsed = (mc.level.getGameTime() - start) + partialTick;
        if (elapsed < 0.0F || elapsed > duration) return -1.0F;
        return Mth.clamp(elapsed / duration, 0.0F, 1.0F);
    }

    private static float easeOutQuad(float t) { return 1.0F - (1.0F - t) * (1.0F - t); }
    private static float easeOutQuint(float t) { float u = 1.0F - t; return 1.0F - u * u * u * u * u; }
    private static float easeInOutCubic(float t) { return t < 0.5F ? 4.0F * t * t * t : 1.0F - (float) Math.pow(-2.0F * t + 2.0F, 3.0) * 0.5F; }
    private static float easeOutBack(float t) { float c1 = 1.70158F, c3 = c1 + 1.0F, u = t - 1.0F; return 1.0F + c3 * u * u * u + c1 * u * u; }

    private static float eval4Phase(float p, float idle, float windup, float strike, float overshoot) {
        if (p < 0.24F) return Mth.lerp(easeOutQuad(p / 0.24F), idle, windup);
        if (p < 0.46F) return Mth.lerp(easeOutQuint((p - 0.24F) / 0.22F), windup, strike);
        if (p < 0.70F) return Mth.lerp(Mth.clamp(easeOutBack((p - 0.46F) / 0.24F), 0.0F, 1.12F), strike, overshoot);
        return Mth.lerp(easeInOutCubic((p - 0.70F) / 0.30F), overshoot, idle);
    }

    public static void applyPlayerLimbAnim(Player player, PlayerModel<?> model, int weaponType) {
        float pt = Minecraft.getInstance().getFrameTime();
        float roll = getProgress(ROLL_START_TICK, player, ROLL_DURATION_TICKS, pt);
        float p = getProgress(SWING_START_TICK, player, SWING_DURATION_TICKS, pt);
        boolean guarding = player.isUsingItem() && player.getUseItem().getItem() instanceof FalchionWeaponItem;
        float breath = Mth.sin((player.tickCount + pt) * 0.1F) * 0.04F;

        if (roll >= 0.0F) {
            float spin = roll * (float) (Math.PI * 2.0);
            model.body.xRot = spin;
            model.head.xRot = 0.65F;
            model.rightArm.xRot = -1.2F + spin * 0.2F;
            model.leftArm.xRot = -1.2F + spin * 0.2F;
            model.rightLeg.xRot = -1.0F;
            model.leftLeg.xRot = -1.0F;
            syncOverlays(model);
            return;
        }

        if (guarding) {
            model.body.yRot = 0.28F;
            model.body.xRot = 0.10F;
            model.head.yRot -= 0.20F;
            model.rightArm.xRot = -1.35F + breath * 0.5F;
            model.rightArm.yRot = -0.58F;
            model.rightArm.zRot = 0.28F;
            model.leftArm.xRot = -1.18F + breath * 0.5F;
            model.leftArm.yRot = 0.56F;
            model.leftArm.zRot = -0.22F;
            if (player.getDeltaMovement().horizontalDistanceSqr() < 0.002) {
                model.rightLeg.xRot = -0.26F;
                model.leftLeg.xRot = 0.26F;
            }
            syncOverlays(model);
            return;
        }

        if (p < 0.0F) {
            if (player.isSprinting()) {
                model.body.xRot = 0.22F;
                model.head.xRot -= 0.18F;
                model.rightArm.xRot = (weaponType == 1 ? -0.95F : 0.58F) + Mth.sin((player.tickCount + pt) * 0.5F) * 0.10F;
                model.rightArm.yRot = -0.22F;
                model.rightArm.zRot = 0.18F;
                model.leftArm.xRot = -0.45F - Mth.sin((player.tickCount + pt) * 0.5F) * 0.24F;
            } else {
                float rBase = (weaponType == 2) ? -0.72F : (weaponType == 1 ? -0.58F : -0.46F);
                model.rightArm.xRot = Mth.lerp(0.55F, model.rightArm.xRot, rBase + breath);
                model.rightArm.yRot = -0.14F;
                model.rightArm.zRot = 0.06F;
                if (weaponType == 2 || weaponType == 1) {
                    model.leftArm.xRot = Mth.lerp(0.5F, model.leftArm.xRot, -0.62F - breath * 0.6F);
                    model.leftArm.yRot = 0.36F;
                }
            }
            syncOverlays(model);
            return;
        }

        int combo = COMBO_INDEX.getOrDefault(player.getUUID(), 0);
        boolean moving = player.getDeltaMovement().horizontalDistanceSqr() > 0.003;

        if (weaponType == 1 && combo == 1) {
            // Halberd signature forward THRUST lunge!
            model.body.yRot = eval4Phase(p, 0.0F, -0.35F, 0.28F, 0.22F);
            model.body.xRot = eval4Phase(p, 0.0F, -0.06F, 0.26F, 0.18F);
            model.head.yRot -= model.body.yRot * 0.7F;
            model.rightArm.xRot = eval4Phase(p, -0.58F, -0.85F, -1.68F, -1.52F);
            model.rightArm.yRot = eval4Phase(p, -0.14F, -0.25F, 0.08F, 0.05F);
            model.leftArm.xRot = eval4Phase(p, -0.45F, -0.90F, -1.25F, -1.05F);
            if (!moving) {
                model.rightLeg.xRot = eval4Phase(p, 0.0F, 0.10F, -0.58F, -0.44F);
                model.leftLeg.xRot = eval4Phase(p, 0.0F, -0.10F, 0.56F, 0.42F);
            }
        } else if (combo == 0) {
            model.body.yRot = eval4Phase(p, 0.0F, -0.48F, 0.58F, 0.68F);
            model.body.xRot = eval4Phase(p, 0.0F, -0.06F, 0.18F, 0.12F);
            model.head.yRot -= model.body.yRot * 0.72F;
            model.rightArm.xRot = eval4Phase(p, -0.46F, -2.35F, -0.58F, -0.34F);
            model.rightArm.yRot = eval4Phase(p, -0.14F, -0.72F, 0.92F, 1.08F);
            model.rightArm.zRot = eval4Phase(p, 0.06F, -0.48F, 0.42F, 0.52F);
            model.leftArm.xRot = eval4Phase(p, -0.25F, weaponType == 2 ? -2.20F : -1.05F, weaponType == 2 ? -0.45F : 0.52F, 0.30F);
            model.leftArm.yRot = eval4Phase(p, 0.10F, 0.45F, -0.35F, -0.22F);
            if (!moving) {
                model.rightLeg.xRot = eval4Phase(p, 0.0F, -0.10F, -0.42F, -0.32F);
                model.leftLeg.xRot = eval4Phase(p, 0.0F, 0.15F, 0.46F, 0.34F);
            }
        } else if (combo == 1) {
            model.body.yRot = eval4Phase(p, 0.0F, 0.54F, -0.56F, -0.66F);
            model.body.xRot = eval4Phase(p, 0.0F, -0.04F, 0.16F, 0.10F);
            model.head.yRot -= model.body.yRot * 0.72F;
            model.rightArm.xRot = eval4Phase(p, -0.46F, -1.28F, -1.36F, -1.10F);
            model.rightArm.yRot = eval4Phase(p, -0.14F, 1.04F, -0.96F, -1.12F);
            model.rightArm.zRot = eval4Phase(p, 0.06F, 0.52F, -0.58F, -0.68F);
            model.leftArm.xRot = eval4Phase(p, -0.25F, weaponType == 2 ? -1.15F : 0.42F, -0.92F, -0.70F);
            model.leftArm.yRot = eval4Phase(p, 0.10F, -0.35F, 0.48F, 0.36F);
            if (!moving) {
                model.rightLeg.xRot = eval4Phase(p, 0.0F, -0.18F, -0.36F, -0.26F);
                model.leftLeg.xRot = eval4Phase(p, 0.0F, 0.22F, 0.42F, 0.30F);
            }
        } else {
            model.body.yRot = eval4Phase(p, 0.0F, -0.10F, 0.14F, 0.10F);
            model.body.xRot = eval4Phase(p, 0.0F, -0.22F, 0.34F, 0.24F);
            model.head.xRot -= model.body.xRot * 0.45F;
            model.rightArm.xRot = eval4Phase(p, -0.46F, -2.86F, -0.34F, -0.18F);
            model.rightArm.yRot = eval4Phase(p, -0.14F, -0.16F, 0.12F, 0.10F);
            model.rightArm.zRot = 0.08F;
            model.leftArm.xRot = eval4Phase(p, -0.35F, -2.78F, -0.32F, -0.18F);
            model.leftArm.yRot = eval4Phase(p, 0.24F, 0.22F, -0.16F, -0.12F);
            model.leftArm.zRot = -0.10F;
            if (!moving) {
                model.rightLeg.xRot = eval4Phase(p, 0.0F, -0.10F, -0.54F, -0.40F);
                model.leftLeg.xRot = eval4Phase(p, 0.0F, 0.14F, 0.56F, 0.42F);
            }
        }

        syncOverlays(model);
    }

    private static void syncOverlays(PlayerModel<?> model) {
        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof FalchionWeaponItem weapon)) return;

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;

        float pt = event.getPartialTick();
        float p = getProgress(SWING_START_TICK, player, SWING_DURATION_TICKS, pt);
        boolean guarding = player.isUsingItem() && player.getUseItem() == stack;

        PoseStack pose = event.getPoseStack();
        MultiBufferSource buffer = event.getMultiBufferSource();
        int light = event.getPackedLight();

        event.setCanceled(true);
        pose.pushPose();

        float breathX = Mth.sin((player.tickCount + pt) * 0.08F) * 0.012F;
        float breathY = Mth.cos((player.tickCount + pt) * 0.16F) * 0.010F;
        float baseScale = weapon.weaponType == 2 ? 1.22F : (weapon.weaponType == 1 ? 1.15F : 1.05F);

        if (guarding) {
            pose.translate(0.18F, -0.18F + breathY, -0.58F);
            pose.mulPose(Axis.YP.rotationDegrees(48.0F));
            pose.mulPose(Axis.ZP.rotationDegrees(44.0F));
            pose.mulPose(Axis.XP.rotationDegrees(-24.0F));
        } else if (p >= 0.0F) {
            int combo = COMBO_INDEX.getOrDefault(player.getUUID(), 0);
            if (weapon.weaponType == 1 && combo == 1) {
                pose.translate(0.32F, -0.30F, eval4Phase(p, -0.72F, -0.45F, -1.25F, -1.05F));
                pose.mulPose(Axis.XP.rotationDegrees(eval4Phase(p, -18.0F, -65.0F, -82.0F, -78.0F)));
            } else if (combo == 0) {
                pose.translate(eval4Phase(p, 0.54F, 0.78F, -0.56F, -0.66F),
                               eval4Phase(p, -0.44F, 0.18F, -0.44F, -0.52F),
                               eval4Phase(p, -0.72F, -0.60F, -0.88F, -0.80F));
                pose.mulPose(Axis.YP.rotationDegrees(eval4Phase(p, -12.0F, -48.0F, 92.0F, 108.0F)));
                pose.mulPose(Axis.ZP.rotationDegrees(eval4Phase(p, 0.0F, -52.0F, 68.0F, 82.0F)));
                pose.mulPose(Axis.XP.rotationDegrees(eval4Phase(p, -18.0F, 16.0F, -78.0F, -86.0F)));
            } else if (combo == 1) {
                pose.translate(eval4Phase(p, 0.54F, -0.62F, 0.68F, 0.78F),
                               eval4Phase(p, -0.44F, -0.22F, -0.20F, -0.32F),
                               eval4Phase(p, -0.72F, -0.58F, -0.86F, -0.76F));
                pose.mulPose(Axis.YP.rotationDegrees(eval4Phase(p, -12.0F, 108.0F, -38.0F, -54.0F)));
                pose.mulPose(Axis.ZP.rotationDegrees(eval4Phase(p, 0.0F, 74.0F, -54.0F, -68.0F)));
                pose.mulPose(Axis.XP.rotationDegrees(eval4Phase(p, -18.0F, -58.0F, -64.0F, -72.0F)));
            } else {
                pose.translate(eval4Phase(p, 0.54F, 0.24F, 0.16F, 0.16F),
                               eval4Phase(p, -0.44F, 0.44F, -0.60F, -0.68F),
                               eval4Phase(p, -0.72F, -0.60F, -0.92F, -0.82F));
                pose.mulPose(Axis.YP.rotationDegrees(12.0F));
                pose.mulPose(Axis.ZP.rotationDegrees(6.0F));
                pose.mulPose(Axis.XP.rotationDegrees(eval4Phase(p, -18.0F, 68.0F, -104.0F, -112.0F)));
            }
        } else {
            pose.translate(0.54F + breathX, -0.44F + breathY, -0.72F);
            pose.mulPose(Axis.YP.rotationDegrees(-12.0F));
            pose.mulPose(Axis.XP.rotationDegrees(-18.0F));
        }

        pose.scale(baseScale, baseScale, baseScale);
        mc.getItemRenderer().renderStatic(player, stack, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
                false, pose, buffer, player.level(), light, OverlayTexture.NO_OVERLAY,
                player.getId() + ItemDisplayContext.FIRST_PERSON_RIGHT_HAND.ordinal());
        pose.popPose();
    }

    @SubscribeEvent
    public static void onComputeCamera(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (cameraShake <= 0.01F && cameraPitchKick <= 0.01F) return;

        int combo = COMBO_INDEX.getOrDefault(mc.player.getUUID(), 0);
        float dir = (combo == 1) ? -1.0F : 1.0F;
        if (combo == 2) {
            event.setPitch(event.getPitch() + cameraPitchKick);
        } else {
            event.setRoll(event.getRoll() + dir * cameraShake * 0.75F);
            event.setPitch(event.getPitch() + cameraPitchKick * 0.35F);
        }
    }
}
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.lwjgl.glfw.GLFW;

@Mod.EventBusSubscriber(modid = FalchionCombatMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class ClientCombatAnimator {
    private static final Map<UUID, Float> LAST_ATTACK_ANIM = new HashMap<>();
    private static final Map<UUID, Integer> COMBO_INDEX = new HashMap<>();
    private static final Map<UUID, Long> SWING_START_TICK = new HashMap<>();
    private static final Map<UUID, Long> ROLL_START_TICK = new HashMap<>();

    private static final float SWING_DURATION_TICKS = 11.0F;
    private static final float ROLL_DURATION_TICKS = 9.0F;
    private static long lastRollCooldownEnd = 0L;
    private static boolean rWasDown = false;
    private static float cameraShake = 0.0F;
    private static float cameraPitchKick = 0.0F;

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        long now = mc.level.getGameTime();
        LocalPlayer local = mc.player;

        // Fiery Combat-style directional Dodge Roll on 'R' key
        if (mc.screen == null && local.getMainHandItem().getItem() instanceof FalchionWeaponItem) {
            boolean rDown = InputConstants.isKeyDown(mc.getWindow().getWindow(), GLFW.GLFW_KEY_R);
            if (rDown && !rWasDown && now >= lastRollCooldownEnd) {
                Vec3 dir = local.getDeltaMovement();
                Vec3 horiz = new Vec3(dir.x, 0, dir.z);
                if (horiz.lengthSqr() < 0.002) {
                    Vec3 look = local.getLookAngle();
                    horiz = new Vec3(look.x, 0, look.z);
                }
                horiz = horiz.normalize().scale(0.82);
                local.setDeltaMovement(horiz.x, Math.max(local.getDeltaMovement().y, 0.22), horiz.z);
                ROLL_START_TICK.put(local.getUUID(), now);
                lastRollCooldownEnd = now + 22L;
                local.playSound(SoundEvents.PLAYER_ATTACK_SWEEP, 0.65F, 1.45F);
                mc.level.addParticle(ParticleTypes.CLOUD, local.getX(), local.getY() + 0.2, local.getZ(), 0, 0.05, 0);
            }
            rWasDown = rDown;
        } else {
            rWasDown = false;
        }

        for (Player p : mc.level.players()) {
            UUID id = p.getUUID();
            float curAnim = p.attackAnim;
            float prevAnim = LAST_ATTACK_ANIM.getOrDefault(id, 0.0F);
            if (curAnim > 0.0F && prevAnim <= 0.001F && p.getMainHandItem().getItem() instanceof FalchionWeaponItem) {
                int nextCombo = (COMBO_INDEX.getOrDefault(id, -1) + 1) % 3;
                COMBO_INDEX.put(id, nextCombo);
                SWING_START_TICK.put(id, now);
                if (p == local) {
                    cameraShake = (nextCombo == 2) ? 2.8F : 1.6F;
                    cameraPitchKick = (nextCombo == 2) ? 2.0F : 0.6F;
                }
            }
            LAST_ATTACK_ANIM.put(id, curAnim);
        }

        cameraShake = (Math.abs(cameraShake) > 0.05F) ? cameraShake * 0.72F : 0.0F;
        cameraPitchKick = (Math.abs(cameraPitchKick) > 0.05F) ? cameraPitchKick * 0.70F : 0.0F;
    }

    private static float getProgress(Map<UUID, Long> map, Player player, float duration, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return -1.0F;
        Long start = map.get(player.getUUID());
        if (start == null) return -1.0F;
        float elapsed = (mc.level.getGameTime() - start) + partialTick;
        if (elapsed < 0.0F || elapsed > duration) return -1.0F;
        return Mth.clamp(elapsed / duration, 0.0F, 1.0F);
    }

    private static float easeOutQuad(float t) {
        return 1.0F - (1.0F - t) * (1.0F - t);
    }

    private static float easeOutQuint(float t) {
        float u = 1.0F - t;
        return 1.0F - u * u * u * u * u;
    }

    private static float easeInOutCubic(float t) {
        return t < 0.5F ? 4.0F * t * t * t : 1.0F - (float) Math.pow(-2.0F * t + 2.0F, 3.0) * 0.5F;
    }

    private static float easeOutBack(float t) {
        float c1 = 1.70158F;
        float c3 = c1 + 1.0F;
        float u = t - 1.0F;
        return 1.0F + c3 * u * u * u + c1 * u * u;
    }

    private static float eval4Phase(float p, float idle, float windup, float strike, float overshoot) {
        if (p < 0.24F) {
            return Mth.lerp(easeOutQuad(p / 0.24F), idle, windup);
        } else if (p < 0.46F) {
            return Mth.lerp(easeOutQuint((p - 0.24F) / 0.22F), windup, strike);
        } else if (p < 0.70F) {
            float k = Mth.clamp(easeOutBack((p - 0.46F) / 0.24F), 0.0F, 1.12F);
            return Mth.lerp(k, strike, overshoot);
        } else {
            return Mth.lerp(easeInOutCubic((p - 0.70F) / 0.30F), overshoot, idle);
        }
    }

    // TRUE ARTICULATED LIMB ANIMATION — inspired by Fiery Combat x FAnimation
    public static void applyPlayerLimbAnim(Player player, PlayerModel<?> model, int weaponType) {
        float pt = Minecraft.getInstance().getFrameTime();
        float roll = getProgress(ROLL_START_TICK, player, ROLL_DURATION_TICKS, pt);
        float p = getProgress(SWING_START_TICK, player, SWING_DURATION_TICKS, pt);
        boolean guarding = player.isUsingItem() && player.getUseItem().getItem() instanceof FalchionWeaponItem;
        float breath = Mth.sin((player.tickCount + pt) * 0.1F) * 0.04F;

        // Directional Dodge Roll tuck animation
        if (roll >= 0.0F) {
            float spin = roll * (float) (Math.PI * 2.0);
            model.body.xRot = spin;
            model.head.xRot = 0.65F;
            model.rightArm.xRot = -1.2F + spin * 0.2F;
            model.leftArm.xRot = -1.2F + spin * 0.2F;
            model.rightLeg.xRot = -1.0F;
            model.leftLeg.xRot = -1.0F;
            syncOverlays(model);
            return;
        }

        if (guarding) {
            model.body.yRot = 0.28F;
            model.body.xRot = 0.10F;
            model.head.yRot -= 0.20F;
            model.rightArm.xRot = -1.35F + breath * 0.5F;
            model.rightArm.yRot = -0.58F;
            model.rightArm.zRot = 0.28F;
            model.leftArm.xRot = -1.18F + breath * 0.5F;
            model.leftArm.yRot = 0.56F;
            model.leftArm.zRot = -0.22F;
            if (player.getDeltaMovement().horizontalDistanceSqr() < 0.002) {
                model.rightLeg.xRot = -0.26F;
                model.leftLeg.xRot = 0.26F;
            }
            syncOverlays(model);
            return;
        }

        if (p < 0.0F) {
            // Fiery Combat x FAnimation sprinting with sword trailed behind & two-handed idle
            boolean sprinting = player.isSprinting();
            if (sprinting) {
                model.body.xRot = 0.20F;
                model.head.xRot -= 0.16F;
                model.rightArm.xRot = 0.58F + Mth.sin((player.tickCount + pt) * 0.5F) * 0.12F;
                model.rightArm.yRot = -0.22F;
                model.rightArm.zRot = 0.18F;
                model.leftArm.xRot = -0.45F - Mth.sin((player.tickCount + pt) * 0.5F) * 0.25F;
            } else {
                float rBase = (weaponType == 2) ? -0.68F : -0.46F;
                model.rightArm.xRot = Mth.lerp(0.55F, model.rightArm.xRot, rBase + breath);
                model.rightArm.yRot = -0.14F;
                model.rightArm.zRot = 0.06F;
                if (weaponType == 2 || weaponType == 1) {
                    model.leftArm.xRot = Mth.lerp(0.5F, model.leftArm.xRot, -0.58F - breath * 0.6F);
                    model.leftArm.yRot = 0.34F;
                }
            }
            syncOverlays(model);
            return;
        }

        int combo = COMBO_INDEX.getOrDefault(player.getUUID(), 0);
        boolean moving = player.getDeltaMovement().horizontalDistanceSqr() > 0.003;

        if (combo == 0) {
            model.body.yRot = eval4Phase(p, 0.0F, -0.48F, 0.58F, 0.68F);
            model.body.xRot = eval4Phase(p, 0.0F, -0.06F, 0.18F, 0.12F);
            model.head.yRot -= model.body.yRot * 0.72F;
            model.rightArm.xRot = eval4Phase(p, -0.46F, -2.35F, -0.58F, -0.34F);
            model.rightArm.yRot = eval4Phase(p, -0.14F, -0.72F, 0.92F, 1.08F);
            model.rightArm.zRot = eval4Phase(p, 0.06F, -0.48F, 0.42F, 0.52F);
            model.leftArm.xRot = eval4Phase(p, -0.25F, -1.05F, 0.52F, 0.38F);
            model.leftArm.yRot = eval4Phase(p, 0.10F, 0.45F, -0.35F, -0.22F);
            if (!moving) {
                model.rightLeg.xRot = eval4Phase(p, 0.0F, -0.10F, -0.42F, -0.32F);
                model.leftLeg.xRot = eval4Phase(p, 0.0F, 0.15F, 0.46F, 0.34F);
            }
        } else if (combo == 1) {
            model.body.yRot = eval4Phase(p, 0.0F, 0.54F, -0.56F, -0.66F);
            model.body.xRot = eval4Phase(p, 0.0F, -0.04F, 0.16F, 0.10F);
            model.head.yRot -= model.body.yRot * 0.72F;
            model.rightArm.xRot = eval4Phase(p, -0.46F, -1.28F, -1.36F, -1.10F);
            model.rightArm.yRot = eval4Phase(p, -0.14F, 1.04F, -0.96F, -1.12F);
            model.rightArm.zRot = eval4Phase(p, 0.06F, 0.52F, -0.58F, -0.68F);
            model.leftArm.xRot = eval4Phase(p, -0.25F, 0.42F, -0.92F, -0.70F);
            model.leftArm.yRot = eval4Phase(p, 0.10F, -0.35F, 0.48F, 0.36F);
            if (!moving) {
                model.rightLeg.xRot = eval4Phase(p, 0.0F, -0.18F, -0.36F, -0.26F);
                model.leftLeg.xRot = eval4Phase(p, 0.0F, 0.22F, 0.42F, 0.30F);
            }
        } else {
            model.body.yRot = eval4Phase(p, 0.0F, -0.10F, 0.14F, 0.10F);
            model.body.xRot = eval4Phase(p, 0.0F, -0.22F, 0.34F, 0.24F);
            model.head.xRot -= model.body.xRot * 0.45F;
            model.rightArm.xRot = eval4Phase(p, -0.46F, -2.86F, -0.34F, -0.18F);
            model.rightArm.yRot = eval4Phase(p, -0.14F, -0.16F, 0.12F, 0.10F);
            model.rightArm.zRot = 0.08F;
            model.leftArm.xRot = eval4Phase(p, -0.35F, -2.78F, -0.32F, -0.18F);
            model.leftArm.yRot = eval4Phase(p, 0.24F, 0.22F, -0.16F, -0.12F);
            model.leftArm.zRot = -0.10F;
            if (!moving) {
                model.rightLeg.xRot = eval4Phase(p, 0.0F, -0.10F, -0.54F, -0.40F);
                model.leftLeg.xRot = eval4Phase(p, 0.0F, 0.14F, 0.56F, 0.42F);
            }
        }

        syncOverlays(model);
    }

    private static void syncOverlays(PlayerModel<?> model) {
        model.hat.copyFrom(model.head);
        model.jacket.copyFrom(model.body);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightPants.copyFrom(model.rightLeg);
        model.leftPants.copyFrom(model.leftLeg);
    }

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof FalchionWeaponItem weapon)) return;

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;

        float pt = event.getPartialTick();
        float p = getProgress(SWING_START_TICK, player, SWING_DURATION_TICKS, pt);
        boolean guarding = player.isUsingItem() && player.getUseItem() == stack;

        PoseStack pose = event.getPoseStack();
        MultiBufferSource buffer = event.getMultiBufferSource();
        int light = event.getPackedLight();

        event.setCanceled(true);
        pose.pushPose();

        float breathX = Mth.sin((player.tickCount + pt) * 0.08F) * 0.012F;
        float breathY = Mth.cos((player.tickCount + pt) * 0.16F) * 0.010F;
        float baseScale = weapon.weaponType == 2 ? 1.20F : (weapon.weaponType == 1 ? 1.14F : 1.05F);

        if (guarding) {
            pose.translate(0.18F, -0.18F + breathY, -0.58F);
            pose.mulPose(Axis.YP.rotationDegrees(48.0F));
            pose.mulPose(Axis.ZP.rotationDegrees(44.0F));
            pose.mulPose(Axis.XP.rotationDegrees(-24.0F));
        } else if (p >= 0.0F) {
            int combo = COMBO_INDEX.getOrDefault(player.getUUID(), 0);
            if (combo == 0) {
                pose.translate(eval4Phase(p, 0.54F, 0.78F, -0.56F, -0.66F),
                               eval4Phase(p, -0.44F, 0.18F, -0.44F, -0.52F),
                               eval4Phase(p, -0.72F, -0.60F, -0.88F, -0.80F));
                pose.mulPose(Axis.YP.rotationDegrees(eval4Phase(p, -12.0F, -48.0F, 92.0F, 108.0F)));
                pose.mulPose(Axis.ZP.rotationDegrees(eval4Phase(p, 0.0F, -52.0F, 68.0F, 82.0F)));
                pose.mulPose(Axis.XP.rotationDegrees(eval4Phase(p, -18.0F, 16.0F, -78.0F, -86.0F)));
            } else if (combo == 1) {
                pose.translate(eval4Phase(p, 0.54F, -0.62F, 0.68F, 0.78F),
                               eval4Phase(p, -0.44F, -0.22F, -0.20F, -0.32F),
                               eval4Phase(p, -0.72F, -0.58F, -0.86F, -0.76F));
                pose.mulPose(Axis.YP.rotationDegrees(eval4Phase(p, -12.0F, 108.0F, -38.0F, -54.0F)));
                pose.mulPose(Axis.ZP.rotationDegrees(eval4Phase(p, 0.0F, 74.0F, -54.0F, -68.0F)));
                pose.mulPose(Axis.XP.rotationDegrees(eval4Phase(p, -18.0F, -58.0F, -64.0F, -72.0F)));
            } else {
                pose.translate(eval4Phase(p, 0.54F, 0.24F, 0.16F, 0.16F),
                               eval4Phase(p, -0.44F, 0.44F, -0.60F, -0.68F),
                               eval4Phase(p, -0.72F, -0.60F, -0.92F, -0.82F));
                pose.mulPose(Axis.YP.rotationDegrees(12.0F));
                pose.mulPose(Axis.ZP.rotationDegrees(6.0F));
                pose.mulPose(Axis.XP.rotationDegrees(eval4Phase(p, -18.0F, 68.0F, -104.0F, -112.0F)));
            }
        } else {
            pose.translate(0.54F + breathX, -0.44F + breathY, -0.72F);
            pose.mulPose(Axis.YP.rotationDegrees(-12.0F));
            pose.mulPose(Axis.XP.rotationDegrees(-18.0F));
        }

        pose.scale(baseScale, baseScale, baseScale);
        mc.getItemRenderer().renderStatic(player, stack, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
                false, pose, buffer, player.level(), light, OverlayTexture.NO_OVERLAY,
                player.getId() + ItemDisplayContext.FIRST_PERSON_RIGHT_HAND.ordinal());
        pose.popPose();
    }

    @SubscribeEvent
    public static void onComputeCamera(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (cameraShake <= 0.01F && cameraPitchKick <= 0.01F) return;

        int combo = COMBO_INDEX.getOrDefault(mc.player.getUUID(), 0);
        float dir = (combo == 1) ? -1.0F : 1.0F;
        if (combo == 2) {
            event.setPitch(event.getPitch() + cameraPitchKick);
        } else {
            event.setRoll(event.getRoll() + dir * cameraShake * 0.75F);
            event.setPitch(event.getPitch() + cameraPitchKick * 0.35F);
        }
    }
}
