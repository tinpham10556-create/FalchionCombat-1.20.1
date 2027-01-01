package com.falchioncombat;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

@Mod.EventBusSubscriber(modid = FalchionCombatMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class SlashTrailRenderer {
    private static final List<SlashArc> ACTIVE = new ArrayList<>();

    public static void spawnSlash(Vec3 origin, Vec3 lookDir, int combo, int weaponType) {
        Vec3 flat = new Vec3(lookDir.x, 0, lookDir.z);
        if (flat.lengthSqr() < 1e-4) flat = new Vec3(0, 0, 1);
        flat = flat.normalize();
        Vec3 right = new Vec3(-flat.z, 0, flat.x).normalize();
        Vec3 up = new Vec3(0, 1, 0);

        float radius = weaponType == 1 ? 3.2F : (weaponType == 2 ? 2.9F : 2.3F);
        float width = weaponType == 2 ? 0.68F : (weaponType == 1 ? 0.50F : 0.44F);
        boolean crimson = (weaponType == 2) || (combo == 2);

        Vec3 axisU, axisV;
        if (combo == 0) {
            // Diagonal right-high -> left-low
            axisU = right.scale(0.88).add(up.scale(0.46)).normalize();
            axisV = flat;
        } else if (combo == 1) {
            // Reverse horizontal sweep left -> right
            axisU = right.scale(-0.96).add(up.scale(-0.18)).normalize();
            axisV = flat;
        } else {
            // Overhead vertical chop
            axisU = up;
            axisV = flat;
        }

        ACTIVE.add(new SlashArc(origin, axisU, axisV, radius, width, crimson ? 0.96F : 0.90F,
                crimson ? 0.16F : 0.94F, crimson ? 0.16F : 1.0F, 9.0F, false));
    }

    public static void spawnParryRing(Vec3 origin) {
        ACTIVE.add(new SlashArc(origin, new Vec3(1, 0, 0), new Vec3(0, 0, 1),
                1.9F, 0.35F, 1.0F, 0.85F, 0.25F, 10.0F, true));
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) return;
        if (ACTIVE.isEmpty()) return;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;

        float pt = event.getPartialTick();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();

        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        Matrix4f mat = pose.last().pose();

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.depthMask(false);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Tesselator tess = Tesselator.getInstance();
        BufferBuilder buf = tess.getBuilder();
        buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

        Iterator<SlashArc> it = ACTIVE.iterator();
        while (it.hasNext()) {
            SlashArc arc = it.next();
            arc.age += (mc.isPaused() ? 0.0F : 0.35F);
            if (arc.age >= arc.maxAge) {
                it.remove();
                continue;
            }
            float life = arc.age / arc.maxAge;
            float alphaBase = (float) Math.sin((1.0 - life) * Math.PI * 0.5);

            int segs = arc.fullRing ? 24 : 18;
            float startA = arc.fullRing ? 0.0F : -1.25F;
            float endA = arc.fullRing ? (float) (Math.PI * 2.0) : (-1.25F + Math.min(1.0F, life * 2.1F) * 2.55F);
            float r = arc.fullRing ? (0.4F + life * arc.radius) : arc.radius;

            for (int i = 0; i < segs; i++) {
                float f0 = (float) i / segs;
                float f1 = (float) (i + 1) / segs;
                float a0 = startA + (endA - startA) * f0;
                float a1 = startA + (endA - startA) * f1;

                float taper0 = arc.fullRing ? 1.0F : (float) Math.sin(f0 * Math.PI);
                float taper1 = arc.fullRing ? 1.0F : (float) Math.sin(f1 * Math.PI);

                float w0 = arc.width * taper0 * (1.0F - life * 0.35F);
                float w1 = arc.width * taper1 * (1.0F - life * 0.35F);

                Vec3 d0 = arc.u.scale(Math.sin(a0)).add(arc.v.scale(Math.cos(a0)));
                Vec3 d1 = arc.u.scale(Math.sin(a1)).add(arc.v.scale(Math.cos(a1)));

                Vec3 o0 = arc.origin.add(d0.scale(r));
                Vec3 i0 = arc.origin.add(d0.scale(Math.max(0.2F, r - w0)));
                Vec3 o1 = arc.origin.add(d1.scale(r));
                Vec3 i1 = arc.origin.add(d1.scale(Math.max(0.2F, r - w1)));

                float al0 = alphaBase * (arc.fullRing ? 0.85F : Math.max(0.05F, taper0));
                float al1 = alphaBase * (arc.fullRing ? 0.85F : Math.max(0.05F, taper1));

                // Outer colored edge -> white-hot inner leading edge
                buf.vertex(mat, (float) i0.x, (float) i0.y, (float) i0.z).color(arc.r, arc.g, arc.b, al0 * 0.55F).endVertex();
                buf.vertex(mat, (float) o0.x, (float) o0.y, (float) o0.z).color(1.0F, 1.0F, 1.0F, al0).endVertex();
                buf.vertex(mat, (float) o1.x, (float) o1.y, (float) o1.z).color(1.0F, 1.0F, 1.0F, al1).endVertex();
                buf.vertex(mat, (float) i1.x, (float) i1.y, (float) i1.z).color(arc.r, arc.g, arc.b, al1 * 0.55F).endVertex();
            }
        }

        BufferUploader.drawWithShader(buf.end());
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        pose.popPose();
    }

    private static class SlashArc {
        final Vec3 origin, u, v;
        final float radius, width, r, g, b, maxAge;
        final boolean fullRing;
        float age = 0.0F;

        SlashArc(Vec3 origin, Vec3 u, Vec3 v, float radius, float width,
                 float r, float g, float b, float maxAge, boolean fullRing) {
            this.origin = origin;
            this.u = u;
            this.v = v;
            this.radius = radius;
            this.width = width;
            this.r = r;
            this.g = g;
            this.b = b;
            this.maxAge = maxAge;
            this.fullRing = fullRing;
        }
    }
}
