package com.ascendant.client;

import com.ascendant.Net;
import com.mojang.blaze3d.vertex.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import java.util.Random;

/** Additive-blended geometry: overlapping layers bloom toward white. */
@Mod.EventBusSubscriber(modid = "ascendant", value = Dist.CLIENT)
public class Vfx {
    private static VertexConsumer vc;
    private static Matrix4f mat;
    private static float r, g, b;

    private static void color(int c) {
        r = (c >> 16 & 255) / 255F;
        g = (c >> 8 & 255) / 255F;
        b = (c & 255) / 255F;
    }

    private static void v(Vec3 p, float a) {
        vc.vertex(mat, (float) p.x, (float) p.y, (float) p.z).color(r, g, b, a).endVertex();
    }

    private static void quad(Vec3 p1, Vec3 p2, Vec3 p3, Vec3 p4, float a12, float a34) {
        v(p1, a12); v(p2, a12); v(p3, a34); v(p4, a34);
        v(p4, a34); v(p3, a34); v(p2, a12); v(p1, a12);
    }

    /** Glowing tube made of three nested shells. */
    private static void line(Vec3 from, Vec3 to, float width, float alpha) {
        Vec3 dir = to.subtract(from).normalize();
        Vec3 side = dir.cross(Math.abs(dir.y) > 0.9 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize();
        Vec3 up = dir.cross(side);
        for (int shell = 0; shell < 3; shell++) {
            float w = width * (0.3F + shell * 0.45F);
            float a = alpha * (shell == 0 ? 0.9F : shell == 1 ? 0.35F : 0.12F);
            for (int i = 0; i < 6; i++) {
                double a0 = i * Math.PI / 3, a1 = (i + 1) * Math.PI / 3;
                Vec3 o0 = side.scale(Math.cos(a0) * w).add(up.scale(Math.sin(a0) * w));
                Vec3 o1 = side.scale(Math.cos(a1) * w).add(up.scale(Math.sin(a1) * w));
                quad(from.add(o0), from.add(o1), to.add(o1), to.add(o0), a, a);
            }
        }
    }

    private static Vec3 polar(Vec3 c, double radius, double angle, double y) {
        return c.add(Math.cos(angle) * radius, y, Math.sin(angle) * radius);
    }

    private static void ring(Vec3 c, double radius, double width, double height, float alpha) {
        for (int i = 0; i < 48; i++) {
            double a0 = i * Math.PI / 24, a1 = (i + 1) * Math.PI / 24;
            quad(polar(c, radius, a0, 0), polar(c, radius, a1, 0),
                    polar(c, radius - width, a1, 0), polar(c, radius - width, a0, 0), alpha, 0);
            quad(polar(c, radius, a0, 0), polar(c, radius, a1, 0),
                    polar(c, radius, a1, height), polar(c, radius, a0, height), alpha, 0);
        }
    }

    private static void sphere(Vec3 c, double radius, float alpha) {
        for (int i = 0; i < 12; i++) {
            double t0 = i * Math.PI / 12, t1 = (i + 1) * Math.PI / 12;
            for (int j = 0; j < 24; j++) {
                double p0 = j * Math.PI / 12, p1 = (j + 1) * Math.PI / 12;
                quad(polar(c, Math.sin(t0) * radius, p0, Math.cos(t0) * radius),
                        polar(c, Math.sin(t0) * radius, p1, Math.cos(t0) * radius),
                        polar(c, Math.sin(t1) * radius, p1, Math.cos(t1) * radius),
                        polar(c, Math.sin(t1) * radius, p0, Math.cos(t1) * radius), alpha, alpha);
            }
        }
    }

    private static void jagged(Vec3 from, Vec3 to, float width, float alpha, double spread, long seed, int steps) {
        Random rand = new Random(seed);
        Vec3 last = from;
        for (int i = 1; i <= steps; i++) {
            Vec3 next = from.lerp(to, i / (double) steps);
            if (i < steps) next = next.add((rand.nextDouble() - .5) * spread,
                    (rand.nextDouble() - .5) * spread, (rand.nextDouble() - .5) * spread);
            line(last, next, width, alpha);
            last = next;
        }
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES || ClientState.EFFECTS.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = event.getCamera().getPosition();
        PoseStack pose = event.getPoseStack();
        var buffers = mc.renderBuffers().bufferSource();
        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        mat = pose.last().pose();
        vc = buffers.getBuffer(RenderType.lightning());
        float pt = event.getPartialTick();
        for (ClientState.Effect e : ClientState.EFFECTS) draw(mc, e, pt);
        buffers.endBatch(RenderType.lightning());
        pose.popPose();
    }

    private static void draw(Minecraft mc, ClientState.Effect e, float pt) {
        Net.Vfx f = e.v;
        float age = e.age + pt;
        float t = Math.min(1, age / f.life());
        float fade = 1 - t;
        float grow = 1 - fade * fade * fade;
        float size = f.size();
        Vec3 a = f.from(), z = f.to();
        color(f.color());
        switch (f.type()) {
            case Net.BEAM -> {
                line(a, z, size * fade + 0.03F, fade);
                Vec3 dir = z.subtract(a).normalize();
                Vec3 side = dir.cross(new Vec3(0, 1, 0.01)).normalize(), up = dir.cross(side);
                double len = a.distanceTo(z);
                Vec3 last = null;
                for (double s = 0; s < len; s += 0.5) {
                    double ang = s * 1.8 - age;
                    Vec3 p = a.add(dir.scale(s)).add(side.scale(Math.cos(ang) * size * 1.6))
                            .add(up.scale(Math.sin(ang) * size * 1.6));
                    if (last != null) line(last, p, 0.04F, fade);
                    last = p;
                }
                sphere(z, size * 2 * grow, fade * 0.35F);
            }
            case Net.SHOCKWAVE -> {
                Vec3 c = a.add(0, 0.1, 0);
                ring(c, size * grow, size * 0.25, 1.2 * fade, fade * 0.8F);
                ring(c, size * grow * 0.65, size * 0.15, 0.6 * fade, fade * 0.5F);
            }
            case Net.NOVA -> {
                double radius = size * grow;
                sphere(a, radius, fade * 0.18F);
                sphere(a, radius * 0.6, fade * 0.3F);
                Random rand = new Random(e.seed);
                for (int i = 0; i < 24; i++) {
                    Vec3 d = new Vec3(rand.nextGaussian(), rand.nextGaussian(), rand.nextGaussian()).normalize();
                    line(a.add(d.scale(radius * 0.5)), a.add(d.scale(radius * 1.3)), 0.08F, fade * 0.8F);
                }
            }
            case Net.BOLT -> {
                long flicker = e.seed + e.age / 2;
                jagged(a, z, size, fade, 3, flicker, 14);
                jagged(a.lerp(z, 0.4), z.add(3, 1, -2), size * 0.5F, fade, 2, flicker + 1, 7);
            }
            case Net.VORTEX -> {
                float alpha = Math.min(1, Math.min(age / 6, (f.life() - age) / 10));
                if (alpha <= 0) return;
                for (int arm = 0; arm < 4; arm++) {
                    Vec3 last = null;
                    for (int i = 0; i <= 24; i++) {
                        double k = i / 24.0;
                        double ang = arm * Math.PI / 2 + k * 5 + age * 0.25;
                        Vec3 p = polar(a, size * k + 0.1, ang, Math.sin(k * 6 - age * 0.3) * 0.3 + (1 - k) * size * 0.2);
                        if (last != null) line(last, p, 0.02F + 0.06F * (float) k, alpha * 0.8F);
                        last = p;
                    }
                }
                ring(a, size, size * 0.1, 0.3, alpha * 0.5F);
            }
            case Net.PILLAR -> {
                line(a, z, size * (0.4F + 0.6F * fade), fade);
                for (int i = 0; i < 4; i++) {
                    float k = (age * 0.06F + i * 0.25F) % 1;
                    ring(a.add(0, k * 8, 0), size * (1.5 + k), 0.4, 0.15, fade);
                }
            }
            case Net.AURA -> {
                Entity ent = mc.level == null ? null : mc.level.getEntity(f.entity());
                if (ent == null || ent.isInvisible()) return;
                Vec3 c = ent.getPosition(pt);
                float time = ent.tickCount + pt;
                float alpha = (float) Math.sin(Math.PI * t) * 0.6F;
                ring(c.add(0, 0.05, 0), 0.9, 0.2, 0.05, alpha);
                if (ent == mc.player && mc.options.getCameraType().isFirstPerson()) return;
                for (int strand = 0; strand < 3; strand++) {
                    Vec3 last = null;
                    for (int i = 0; i <= 16; i++) {
                        double k = i / 16.0;
                        Vec3 p = polar(c, 0.75 - k * 0.35, strand * 2.094 + k * 4 + time * 0.2, k * 2.3);
                        if (last != null) line(last, p, 0.025F, alpha * (float) (1 - k));
                        last = p;
                    }
                }
            }
            case Net.TENDRIL -> {
                Vec3 tip = a.lerp(z, Math.min(1, age / 8));
                for (int i = 0; i < 3; i++)
                    jagged(a, tip, size * 0.5F, fade, 1.2, e.seed + i * 31L + e.age / 3, 12);
                sphere(tip, size, fade * 0.6F);
            }
            case Net.RIFT -> {
                double open = Math.sin(Math.PI * t);
                for (int k = 0; k < 3; k++) {
                    Vec3 last = null;
                    for (int i = 0; i <= 32; i++) {
                        double ang = i * Math.PI / 16 + age * 0.3 * (k % 2 == 0 ? 1 : -1);
                        double w = size * open * (1 - k * 0.25);
                        Vec3 p = a.add(Math.cos(ang) * w * 0.6, Math.sin(ang) * w, Math.sin(ang * 3) * 0.1);
                        if (last != null) line(last, p, 0.06F, (float) open);
                        last = p;
                    }
                }
                sphere(a, size * 0.25 * open, (float) open * 0.5F);
            }
            default -> {}
        }
    }
}
