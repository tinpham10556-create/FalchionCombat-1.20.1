package com.falchioncombat;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

@Mod.EventBusSubscriber(modid = FalchionCombatMod.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public class CombatHudRenderer {
    @SubscribeEvent
    public static void onRenderBars(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;

        Player player = mc.player;
        float pt = event.getPartialTick();
        Vec3 cam = event.getCamera().getPosition();
        AABB box = player.getBoundingBox().inflate(22.0);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        PoseStack pose = event.getPoseStack();

        for (LivingEntity e : mc.level.getEntitiesOfClass(LivingEntity.class, box)) {
            if (e == player || !e.isAlive()) continue;
            boolean damaged = e.getHealth() < e.getMaxHealth();
            boolean isKnight = e.hasCustomName() && "Iron Knight".equals(e.getCustomName().getString());
            if (!damaged && !isKnight) continue;

            double x = e.xo + (e.getX() - e.xo) * pt - cam.x;
            double y = e.yo + (e.getY() - e.yo) * pt + e.getBbHeight() + 0.55 - cam.y;
            double z = e.zo + (e.getZ() - e.zo) * pt - cam.z;

            float hpFrac = Math.max(0.0F, Math.min(1.0F, e.getHealth() / e.getMaxHealth()));
            float halfW = 0.55F;

            pose.pushPose();
            pose.translate(x, y, z);
            pose.mulPose(event.getCamera().rotation());
            Matrix4f mat = pose.last().pose();

            BufferBuilder buf = Tesselator.getInstance().getBuilder();
            buf.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);

            // Dark backing frame
            quad(buf, mat, -halfW - 0.03F, -0.09F, halfW + 0.03F, 0.09F, 0.06F, 0.07F, 0.10F, 0.78F);
            // Red HP bar
            float fillX = -halfW + (halfW * 2.0F * hpFrac);
            quad(buf, mat, -halfW, -0.055F, fillX, 0.055F, 0.88F, 0.22F, 0.26F, 0.96F);
            // Subtle highlight strip
            quad(buf, mat, -halfW, 0.025F, fillX, 0.055F, 1.0F, 0.45F, 0.45F, 0.55F);

            BufferUploader.drawWithShader(buf.end());
            pose.popPose();
        }

        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    private static void quad(BufferBuilder buf, Matrix4f mat, float x0, float y0, float x1, float y1,
                             float r, float g, float b, float a) {
        buf.vertex(mat, x0, y0, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1, y0, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, x1, y1, 0).color(r, g, b, a).endVertex();
        buf.vertex(mat, x0, y1, 0).color(r, g, b, a).endVertex();
    }
}
