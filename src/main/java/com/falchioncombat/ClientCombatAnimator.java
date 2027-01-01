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

    private static final float SWING_DURATION_TICKS = 9.0F;
    private static float cameraShakeIntensity = 0.0F;
    private static long lastShakeTick = -1L;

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
            // Detect start of a new swing
            if (curAnim > 0.0F && prevAnim <= 0.001F && p.getMainHandItem().getItem() instanceof FalchionWeaponItem) {
                int nextCombo = (COMBO_INDEX.getOrDefault(id, -1) + 1) % 3;
                COMBO_INDEX.put(id, nextCombo);
                SWING_START_TICK.put(id, now);
                if (p == mc.player) {
                    cameraShakeIntensity = (nextCombo == 2) ? 3.2F : 1.7F;
                    lastShakeTick = now;
                }
            }
            LAST_ATTACK_ANIM.put(id, curAnim);
        }

        if (cameraShakeIntensity > 0.05F) {
            cameraShakeIntensity *= 0.72F;
        } else {
            cameraShakeIntensity = 0.0F;
        }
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

    private static float easeOutCubic(float t) {
        float u = 1.0F - t;
        return 1.0F - u * u * u;
    }

    // 1. Custom First-Person 3-Hit Combo & Guard/Parry Stance
    @SubscribeEvent
    public static void onRenderHand(RenderHandEvent event) {
        if (event.getHand() != InteractionHand.MAIN_HAND) return;
        ItemStack stack = event.getItemStack();
        if (!(stack.getItem() instanceof FalchionWeaponItem weapon)) return;

        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (player == null) return;

        float pt = event.getPartialTick();
        float prog = getSwingProgress(player, pt);
        boolean guarding = player.isUsingItem() && player.getUseItem() == stack;

        PoseStack pose = event.getPoseStack();
        MultiBufferSource buffer = event.getMultiBufferSource();
        int light = event.getPackedLight();

        event.setCanceled(true);
        pose.pushPose();

        if (guarding) {
            // Knight diagonal parry guard pose with subtle breathing
            float breath = Mth.sin((player.tickCount + pt) * 0.12F) * 0.012F;
            pose.translate(0.18F, -0.18F + breath, -0.58F);
            pose.mulPose(Axis.YP.rotationDegrees(48.0F));
            pose.mulPose(Axis.ZP.rotationDegrees(42.0F));
            pose.mulPose(Axis.XP.rotationDegrees(-24.0F));
        } else if (prog >= 0.0F) {
            int combo = COMBO_INDEX.getOrDefault(player.getUUID(), 0);
            float e = easeOutCubic(prog);
            float arch = Mth.sin(prog * (float) Math.PI);

            if (combo == 0) {
                // Wide diagonal slash: right-high -> left-low
                float x = Mth.lerp(e, 0.72F, -0.68F);
                float y = Mth.lerp(e, 0.08F, -0.45F) + arch * 0.12F;
                float z = -0.65F - arch * 0.25F;
                pose.translate(x, y, z);
                pose.mulPose(Axis.YP.rotationDegrees(Mth.lerp(e, -25.0F, 95.0F)));
                pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(e, -40.0F, 65.0F)));
                pose.mulPose(Axis.XP.rotationDegrees(Mth.lerp(e, -15.0F, -78.0F)));
            } else if (combo == 1) {
                // Fast reverse horizontal sweep: left -> right
                float x = Mth.lerp(e, -0.65F, 0.70F);
                float y = -0.22F + arch * 0.08F;
                float z = -0.62F - arch * 0.28F;
                pose.translate(x, y, z);
                pose.mulPose(Axis.YP.rotationDegrees(Mth.lerp(e, 105.0F, -35.0F)));
                pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(e, 70.0F, -55.0F)));
                pose.mulPose(Axis.XP.rotationDegrees(-62.0F));
            } else {
                // Heavy overhead vertical chop slam
                float x = 0.22F;
                float y = (prog < 0.3F)
                        ? Mth.lerp(prog / 0.3F, -0.10F, 0.42F)
                        : Mth.lerp((prog - 0.3F) / 0.7F, 0.42F, -0.58F);
                float z = -0.68F - arch * 0.22F;
                float pitch = (prog < 0.3F)
                        ? Mth.lerp(prog / 0.3F, 15.0F, 65.0F)
                        : Mth.lerp((prog - 0.3F) / 0.7F, 65.0F, -98.0F);
                pose.translate(x, y, z);
                pose.mulPose(Axis.YP.rotationDegrees(14.0F));
                pose.mulPose(Axis.ZP.rotationDegrees(8.0F));
                pose.mulPose(Axis.XP.rotationDegrees(pitch));
            }
        } else {
            // Ready combat idle stance
            float swayX = Mth.sin((player.tickCount + pt) * 0.08F) * 0.015F;
            float swayY = Mth.cos((player.tickCount + pt) * 0.16F) * 0.012F;
            float baseScale = weapon.weaponType == 2 ? 1.18F : (weapon.weaponType == 1 ? 1.12F : 1.04F);
            pose.translate(0.54F + swayX, -0.44F + swayY, -0.72F);
            pose.mulPose(Axis.YP.rotationDegrees(-12.0F));
            pose.mulPose(Axis.XP.rotationDegrees(-18.0F));
            pose.scale(baseScale, baseScale, baseScale);
        }

        // Extra reach/size for claymore & halberd during swings
        if (prog >= 0.0F || guarding) {
            float sc = weapon.weaponType == 2 ? 1.22F : (weapon.weaponType == 1 ? 1.15F : 1.05F);
            pose.scale(sc, sc, sc);
        }

        mc.getItemRenderer().renderStatic(player, stack, ItemDisplayContext.FIRST_PERSON_RIGHT_HAND,
                false, pose, buffer, player.level(), light, OverlayTexture.NO_OVERLAY,
                player.getId() + ItemDisplayContext.FIRST_PERSON_RIGHT_HAND.ordinal());
        pose.popPose();
    }

    // 2. Third-Person Dynamic Body Twist & Forward Lunge
    @SubscribeEvent
    public static void onRenderPlayerPre(RenderPlayerEvent.Pre event) {
        Player player = event.getEntity();
        if (!(player.getMainHandItem().getItem() instanceof FalchionWeaponItem)) return;

        float prog = getSwingProgress(player, event.getPartialTick());
        boolean guarding = player.isUsingItem();

        if (prog >= 0.0F || guarding) {
            PoseStack pose = event.getPoseStack();
            pose.pushPose();
            PUSHED_POSE.add(player.getUUID());

            if (guarding) {
                // Sturdy crouched guard lean
                pose.translate(0.0F, -0.05F, 0.0F);
                pose.mulPose(Axis.XP.rotationDegrees(-6.0F));
                pose.mulPose(Axis.YP.rotationDegrees(14.0F));
            } else {
                int combo = COMBO_INDEX.getOrDefault(player.getUUID(), 0);
                float arch = Mth.sin(prog * (float) Math.PI);
                if (combo == 0) {
                    // Twist body into diagonal right-to-left cut
                    pose.mulPose(Axis.YP.rotationDegrees(Mth.lerp(easeOutCubic(prog), -22.0F, 34.0F)));
                    pose.mulPose(Axis.XP.rotationDegrees(arch * 12.0F));
                } else if (combo == 1) {
                    // Reverse twist left-to-right
                    pose.mulPose(Axis.YP.rotationDegrees(Mth.lerp(easeOutCubic(prog), 32.0F, -28.0F)));
                    pose.mulPose(Axis.XP.rotationDegrees(arch * 10.0F));
                } else {
                    // Heavy forward lunge slam
                    pose.mulPose(Axis.XP.rotationDegrees(arch * 22.0F));
                    pose.translate(0.0F, -arch * 0.10F, 0.0F);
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

    // 3. Snappy Camera Roll & Hit Punch
    @SubscribeEvent
    public static void onComputeCamera(ViewportEvent.ComputeCameraAngles event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (cameraShakeIntensity <= 0.01F) return;

        int combo = COMBO_INDEX.getOrDefault(mc.player.getUUID(), 0);
        float dir = (combo == 1) ? -1.0F : 1.0F;
        if (combo == 2) {
            event.setPitch(event.getPitch() + cameraShakeIntensity * 0.65F);
        } else {
            event.setRoll(event.getRoll() + dir * cameraShakeIntensity * 0.85F);
        }
    }
}
