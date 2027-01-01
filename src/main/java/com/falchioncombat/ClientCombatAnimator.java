package com.falchioncombat;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderHandEvent;
import net.minecraftforge.client.event.RenderPlayerEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

@Mod.EventBusSubscriber(modid = FalchionCombatMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class ClientCombatAnimator {
    private static final Map<UUID, Float> LAST_ATTACK_ANIM = new HashMap<>();
    private static final Map<UUID, Integer> COMBO_INDEX = new HashMap<>();
    private static final Map<UUID, Long> SWING_START_TICK = new HashMap<>();
    private static final Set<UUID> PUSHED_POSE = new HashSet<>();

    private static final float SWING_DURATION_TICKS = 11.0F;
    private static float cameraShake = 0.0F;
    private static float cameraPitchKick = 0.0F;

    @SubscribeEvent
    public static void onClientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        long now = mc.level.getGameTime();
        for (Player p : mc.level.players()) {
            UUID id = p.getUUID();
            float curAnim = p.attackAnim;
            float prevAnim = LAST_ATTACK_ANIM.getOrDefault(id, 0.0F);
            if (curAnim > 0.0F && prevAnim <= 0.001F && p.getMainHandItem().getItem() instanceof FalchionWeaponItem) {
                int nextCombo = (COMBO_INDEX.getOrDefault(id, -1) + 1) % 3;
                COMBO_INDEX.put(id, nextCombo);
                SWING_START_TICK.put(id, now);
                if (p == mc.player) {
                    cameraShake = (nextCombo == 2) ? 3.8F : 2.1F;
                    cameraPitchKick = (nextCombo == 2) ? 2.8F : 0.9F;
                }
            }
            LAST_ATTACK_ANIM.put(id, curAnim);
        }

        cameraShake = (Math.abs(cameraShake) > 0.05F) ? cameraShake * 0.72F : 0.0F;
        cameraPitchKick = (Math.abs(cameraPitchKick) > 0.05F) ? cameraPitchKick * 0.70F : 0.0F;
    }

    private static float getSwingProgress(Player player, float partialTick) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return -1.0F;
        Long start = SWING_START_TICK.get(player.getUUID());
        if (start == null) return -1.0F;
        float elapsed = (mc.level.getGameTime() - start) + partialTick;
        if (elapsed < 0.0F || elapsed > SWING_DURATION_TICKS) return -1.0F;
        return Mth.clamp(elapsed / SWING_DURATION_TICKS, 0.0F, 1.0F);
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

    // 4-phase animation curve: idle -> anticipation wind-up -> fast snap -> overshoot -> recovery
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

    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof FalchionWeaponItem weapon)) return;

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;

        float pt = event.getPartialTick();
        float p = getSwingProgress(player, pt);
        boolean guarding = player.isUsingItem() && player.getUseItem() == stack;

        PoseStack pose = event.getPoseStack();
        MultiBufferSource buffer = event.getMultiBufferSource();
        int light = event.getPackedLight();

        event.setCanceled(true);
        pose.pushPose();

        float breathX = Mth.sin((player.tickCount + pt) * 0.08F) * 0.014F;
        float breathY = Mth.cos((player.tickCount + pt) * 0.16F) * 0.011F;
        float baseScale = weapon.weaponType == 2 ? 1.22F : (weapon.weaponType == 1 ? 1.15F : 1.06F);

        if (guarding) {
            pose.translate(0.18F, -0.18F + breathY, -0.58F);
            pose.mulPose(Axis.YP.rotationDegrees(48.0F));
            pose.mulPose(Axis.ZP.rotationDegrees(44.0F));
            pose.mulPose(Axis.XP.rotationDegrees(-24.0F));
        } else if (p >= 0.0F) {
            int combo = COMBO_INDEX.getOrDefault(player.getUUID(), 0);
            if (combo == 0) {
                // Diagonal slash with wind-up pull-back, snap cut, overshoot, and smooth return
                float x = eval4Phase(p, 0.54F, 0.78F, -0.56F, -0.66F);
                float y = eval4Phase(p, -0.44F, 0.18F, -0.44F, -0.52F);
                float z = eval4Phase(p, -0.72F, -0.60F, -0.88F, -0.80F);
                float ry = eval4Phase(p, -12.0F, -48.0F, 92.0F, 108.0F);
                float rz = eval4Phase(p, 0.0F, -52.0F, 68.0F, 82.0F);
                float rx = eval4Phase(p, -18.0F, 16.0F, -78.0F, -86.0F);
                pose.translate(x, y, z);
                pose.mulPose(Axis.YP.rotationDegrees(ry));
                pose.mulPose(Axis.ZP.rotationDegrees(rz));
                pose.mulPose(Axis.XP.rotationDegrees(rx));
            } else if (combo == 1) {
                // Reverse horizontal sweep with hip snap & overshoot
                float x = eval4Phase(p, 0.54F, -0.62F, 0.68F, 0.78F);
                float y = eval4Phase(p, -0.44F, -0.22F, -0.20F, -0.32F);
                float z = eval4Phase(p, -0.72F, -0.58F, -0.86F, -0.76F);
                float ry = eval4Phase(p, -12.0F, 108.0F, -38.0F, -54.0F);
                float rz = eval4Phase(p, 0.0F, 74.0F, -54.0F, -68.0F);
                float rx = eval4Phase(p, -18.0F, -58.0F, -64.0F, -72.0F);
                pose.translate(x, y, z);
                pose.mulPose(Axis.YP.rotationDegrees(ry));
                pose.mulPose(Axis.ZP.rotationDegrees(rz));
                pose.mulPose(Axis.XP.rotationDegrees(rx));
            } else {
                // Heavy overhead vertical slam with deep anticipation raise & ground-smash overshoot
                float x = eval4Phase(p, 0.54F, 0.24F, 0.16F, 0.16F);
                float y = eval4Phase(p, -0.44F, 0.44F, -0.60F, -0.68F);
                float z = eval4Phase(p, -0.72F, -0.60F, -0.92F, -0.82F);
                float rx = eval4Phase(p, -18.0F, 68.0F, -104.0F, -112.0F);
                pose.translate(x, y, z);
                pose.mulPose(Axis.YP.rotationDegrees(12.0F));
                pose.mulPose(Axis.ZP.rotationDegrees(6.0F));
                pose.mulPose(Axis.XP.rotationDegrees(rx));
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
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        if (!(player.getMainHandItem().getItem() instanceof FalchionWeaponItem)) return;

        float p = getSwingProgress(player, event.getPartialTick());
        boolean guarding = player.isUsingItem();

        if (p >= 0.0F || guarding) {
            PoseStack pose = event.getPoseStack();
            pose.pushPose();
            PUSHED_POSE.add(player.getUUID());

            if (guarding) {
                pose.translate(0.0F, -0.06F, 0.0F);
                pose.mulPose(Axis.XP.rotationDegrees(-8.0F));
                pose.mulPose(Axis.YP.rotationDegrees(16.0F));
            } else {
                int combo = COMBO_INDEX.getOrDefault(player.getUUID(), 0);
                if (combo == 0) {
                    pose.mulPose(Axis.YP.rotationDegrees(eval4Phase(p, 0.0F, -26.0F, 34.0F, 42.0F)));
                    pose.mulPose(Axis.XP.rotationDegrees(eval4Phase(p, 0.0F, -8.0F, 15.0F, 10.0F)));
                } else if (combo == 1) {
                    pose.mulPose(Axis.YP.rotationDegrees(eval4Phase(p, 0.0F, 32.0F, -30.0F, -38.0F)));
                    pose.mulPose(Axis.XP.rotationDegrees(eval4Phase(p, 0.0F, -6.0F, 14.0F, 8.0F)));
                } else {
                    pose.translate(0.0F, eval4Phase(p, 0.0F, 0.04F, -0.11F, -0.07F), 0.0F);
                    pose.mulPose(Axis.XP.rotationDegrees(eval4Phase(p, 0.0F, -14.0F, 26.0F, 18.0F)));
                }
            }
        }
    }

    @SubscribeEvent
    public static void onRenderPlayerPost(RenderPlayerEvent.Post event) {
        if (PUSHED_POSE.remove(event.getEntity().getUUID())) {
            event.getPoseStack().popPose();
        }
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
            event.setRoll(event.getRoll() + dir * cameraShake * 0.85F);
            event.setPitch(event.getPitch() + cameraPitchKick * 0.4F);
        }
    }
}
