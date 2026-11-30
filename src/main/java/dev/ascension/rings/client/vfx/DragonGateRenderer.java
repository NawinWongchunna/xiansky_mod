package dev.ascension.rings.client.vfx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.ascension.rings.DragonGateTimeline;
import dev.ascension.rings.client.sword.DragonGateState;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderContext;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.BufferBuilder;
import net.minecraft.client.render.GameRenderer;
import net.minecraft.client.render.Tessellator;
import net.minecraft.client.render.VertexFormat;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.Vec3d;
import org.joml.Matrix4f;

import java.util.UUID;

/** Geometry-only 3D VFX for X: nine spirit dragons spiral in and form a crosscut. */
public final class DragonGateRenderer {
    private static final double TAU = Math.PI * 2.0;
    private static final int[][] COLORS = {
            {146, 238, 255}, {255, 211, 132}, {178, 135, 255},
            {111, 206, 255}, {255, 237, 190}, {163, 117, 247},
            {122, 242, 224}, {255, 184, 118}, {204, 220, 255}
    };

    private DragonGateRenderer() {}

    public static void render(WorldRenderContext context) {
        if (DragonGateState.ACTIVE.isEmpty()) return;
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        if (world == null) return;

        AscensionRenderer.Frame frame = AscensionRenderer.makeFrame(context);
        AscensionRenderer.beginWorldState();
        Mesh solid = new Mesh(frame, false);
        Mesh glow = new Mesh(frame, true);
        for (DragonGateState.Run run : DragonGateState.ACTIVE.values()) {
            PlayerEntity player = world.getPlayerByUuid(run.player);
            if (player == null) continue;
            drawRun(solid, glow, frame, run, context.tickDelta());
        }
        solid.end();
        glow.end();
        AscensionRenderer.endWorldState();
    }

    private static void drawRun(Mesh solid, Mesh glow, AscensionRenderer.Frame frame,
                                DragonGateState.Run run, float tickDelta) {
        double time = run.ticks + tickDelta;
        double impactAge = time - DragonGateTimeline.IMPACT;
        float alpha = 1.0f - (float) DragonGateTimeline.smooth(
                (time - DragonGateTimeline.FADE_START) / (DragonGateTimeline.TOTAL - DragonGateTimeline.FADE_START));
        if (run.endAt >= 0) alpha *= 1.0f - (float) DragonGateTimeline.smooth((time - run.endAt) / 14.0);
        if (alpha <= 0.005f) return;

        double progress = DragonGateTimeline.pathProgress(time);
        double open = DragonGateTimeline.smooth(time / 12.0)
                * (1.0 - DragonGateTimeline.smooth((time - 46.0) / 18.0));
        drawGate(solid, glow, frame, run.target.add(0.0, 6.0, 0.0),
                2.8 + open * 5.0, 1.8 + open * 3.4, (float) open * alpha, time * 0.035);
        drawDragons(solid, glow, run, progress, time, impactAge, alpha);

        if (impactAge >= 0.0) {
            double burst = DragonGateTimeline.smooth(impactAge / 8.0);
            double fade = 1.0 - DragonGateTimeline.smooth(impactAge / 28.0);
            drawCrosscut(glow, frame, run.target.add(0.0, 5.5, 0.0),
                    (4.0 + 17.0 * burst), (float) (fade * alpha), time);
            drawGroundWave(glow, run.target.add(0.0, 0.16, 0.0),
                    1.5 + 20.0 * DragonGateTimeline.smooth(impactAge / 25.0),
                    (float) (fade * alpha), time);
        }
    }

    private static void drawDragons(Mesh solid, Mesh glow, DragonGateState.Run run,
                                    double progress, double time, double impactAge, float alpha) {
        boolean coiling = impactAge >= 0.0;
        double coilGrow = coiling ? DragonGateTimeline.smooth(impactAge / 12.0) : 0.0;
        double coilFade = coiling ? 1.0 - DragonGateTimeline.smooth((impactAge - 20.0) / 28.0) : 1.0;
        for (int dragon = 0; dragon < 9; dragon++) {
            int[] color = COLORS[dragon];
            double headProgress = coiling ? 1.0 : progress;
            double tailProgress = coiling ? 0.64 : Math.max(0.0, progress - 0.22);
            Vec3d previous = dragonPoint(run, dragon, tailProgress, time, coilGrow, coiling);
            for (int step = 1; step <= 24; step++) {
                double fraction = step / 24.0;
                double along = tailProgress + (headProgress - tailProgress) * fraction;
                Vec3d next = dragonPoint(run, dragon, along, time, coilGrow, coiling);
                double taper = 0.12 + 0.12 * Math.sin(fraction * Math.PI) + 0.06 * fraction;
                float a = (float) (alpha * coilFade * (0.92 - 0.28 * fraction));
                tubeSegment(solid, previous, next, taper, a, color[0], color[1], color[2], step);
                if ((step & 1) == 0) {
                    line(glow, previous, next, taper * 0.42, 220, 249, 255, a * 0.86f);
                }
                if (step % 6 == 0) drawScale(glow, previous, next, taper, color, a);
                previous = next;
            }
            Vec3d head = dragonPoint(run, dragon, headProgress, time, coilGrow, coiling);
            Vec3d neck = dragonPoint(run, dragon, Math.max(tailProgress, headProgress - 0.035),
                    time, coilGrow, coiling);
            drawDragonHead(solid, glow, head, head.subtract(neck).normalize(),
                    0.66, (float) (alpha * coilFade), color);
        }
    }

    private static Vec3d dragonPoint(DragonGateState.Run run, int dragon, double u,
                                     double time, double coilGrow, boolean coiling) {
        double phase = dragon * TAU / 9.0;
        if (coiling) {
            double angle = phase + u * TAU * 1.6 + time * 0.018;
            double radius = 3.0 + 11.5 * coilGrow;
            return run.target.add(Math.cos(angle) * radius,
                    1.0 + u * 15.0, Math.sin(angle) * radius);
        }

        Vec3d travel = run.target.subtract(run.origin);
        Vec3d flat = new Vec3d(travel.x, 0.0, travel.z);
        flat = flat.lengthSquared() < 1.0e-5 ? new Vec3d(0.0, 0.0, 1.0) : flat.normalize();
        Vec3d side = new Vec3d(-flat.z, 0.0, flat.x);
        double angle = phase + u * TAU * 1.15 + time * 0.028;
        double radius = Math.sin(u * Math.PI) * 7.5 + 0.6;
        Vec3d path = run.origin.add(run.target.subtract(run.origin).multiply(u));
        return path.add(side.multiply(Math.cos(angle) * radius))
                .add(flat.multiply(Math.sin(angle) * 2.5))
                .add(0.0, Math.sin(u * Math.PI) * 7.0 + Math.sin(angle * 1.7) * 1.5, 0.0);
    }

    private static void drawGate(Mesh solid, Mesh glow, AscensionRenderer.Frame frame,
                                 Vec3d center, double rx, double ry, float alpha, double spin) {
        if (alpha <= 0.01f) return;
        Vec3d right = frame.camRight, up = frame.camUp;
        Vec3d previous = center.add(right.multiply(rx).add(up.multiply(0.0)));
        for (int i = 1; i <= 72; i++) {
            double angle = i * TAU / 72.0 + spin;
            Vec3d next = center.add(right.multiply(Math.cos(angle) * rx))
                    .add(up.multiply(Math.sin(angle) * ry));
            line(glow, previous, next, 0.30, 113, 228, 255, alpha * 0.78f);
            if (i % 2 == 0) line(glow, previous, next, 0.08, 255, 225, 160, alpha);
            previous = next;
        }
        Vec3d previousInner = center;
        for (int i = 1; i <= 48; i++) {
            double u = i / 48.0;
            double angle = spin * -1.4 + u * TAU * 2.2;
            Vec3d next = center.add(right.multiply(Math.cos(angle) * rx * u))
                    .add(up.multiply(Math.sin(angle) * ry * u));
            line(glow, previousInner, next, 0.06 + 0.05 * (1.0 - u),
                    163, 219, 255, alpha * (float) (0.86 - 0.48 * u));
            previousInner = next;
        }
        triangle(solid, center.add(up.multiply(0.5)), center.add(right.multiply(-rx * 0.28)),
                center.add(right.multiply(rx * 0.28)), 12, 25, 48, alpha * 0.12f);
    }

    private static void drawCrosscut(Mesh glow, AscensionRenderer.Frame frame, Vec3d center,
                                     double radius, float alpha, double time) {
        Vec3d right = frame.camRight, up = frame.camUp;
        double spin = Math.sin(time * 0.025) * 0.11;
        for (int cut = 0; cut < 2; cut++) {
            double sign = cut == 0 ? 1.0 : -1.0;
            Vec3d a = center.add(right.multiply(-radius)).add(up.multiply(sign * radius * (1.0 + spin)));
            Vec3d b = center.add(right.multiply(radius)).add(up.multiply(-sign * radius * (1.0 + spin)));
            line(glow, a, b, 1.05, 96, 210, 255, alpha * 0.68f);
            line(glow, a.add(0.0, 0.0, 0.08), b.add(0.0, 0.0, 0.08),
                    0.42, 255, 228, 165, alpha * 0.94f);
            line(glow, a.subtract(0.0, 0.0, 0.08), b.subtract(0.0, 0.0, 0.08),
                    0.16, 232, 248, 255, alpha);
        }
        Vec3d flash = center.add(up.multiply(0.1 * Math.sin(time * 0.04)));
        for (int i = 0; i < 12; i++) {
            double angle = i * TAU / 12.0 + time * 0.02;
            Vec3d direction = right.multiply(Math.cos(angle)).add(up.multiply(Math.sin(angle)));
            Vec3d tip = flash.add(direction.multiply(radius * (0.55 + (i % 3) * 0.12)));
            line(glow, flash, tip, 0.24, 174, 235, 255, alpha * 0.45f);
        }
    }

    private static void drawGroundWave(Mesh mesh, Vec3d center, double radius, float alpha, double time) {
        int segments = 80;
        for (int i = 0; i < segments; i++) {
            double a0 = i * TAU / segments + time * 0.01;
            double a1 = (i + 1) * TAU / segments + time * 0.01;
            Vec3d p0 = center.add(Math.cos(a0) * (radius - 0.38), 0.0, Math.sin(a0) * (radius - 0.38));
            Vec3d p1 = center.add(Math.cos(a1) * (radius - 0.38), 0.0, Math.sin(a1) * (radius - 0.38));
            Vec3d q0 = center.add(Math.cos(a0) * (radius + 0.38), 0.0, Math.sin(a0) * (radius + 0.38));
            Vec3d q1 = center.add(Math.cos(a1) * (radius + 0.38), 0.0, Math.sin(a1) * (radius + 0.38));
            quad(mesh, p0, p1, q1, q0, 101, 218, 255, alpha * 0.62f);
        }
    }

    private static void drawDragonHead(Mesh solid, Mesh glow, Vec3d center, Vec3d direction,
                                       double size, float alpha, int[] color) {
        Vec3d forward = direction.lengthSquared() < 1.0e-5 ? new Vec3d(0.0, 0.0, 1.0) : direction.normalize();
        Vec3d ref = Math.abs(forward.y) > 0.92 ? new Vec3d(1.0, 0.0, 0.0) : new Vec3d(0.0, 1.0, 0.0);
        Vec3d side = forward.crossProduct(ref).normalize();
        Vec3d up = side.crossProduct(forward).normalize();
        Vec3d crown = center.add(up.multiply(size * 0.42));
        Vec3d jaw = center.subtract(up.multiply(size * 0.26));
        Vec3d nose = center.add(forward.multiply(size * 1.25)).subtract(up.multiply(size * 0.06));
        Vec3d left = center.add(side.multiply(size * 0.46));
        Vec3d right = center.subtract(side.multiply(size * 0.46));
        triangle(solid, nose, left, crown, color[0], color[1], color[2], alpha);
        triangle(solid, nose, crown, right, Math.max(0, color[0] - 36), color[1], color[2], alpha);
        triangle(solid, left, jaw, nose, color[0] / 2, color[1] / 2, color[2], alpha);
        triangle(solid, jaw, right, nose, color[0] / 2, color[1] / 2, color[2], alpha);
        for (int sign : new int[]{-1, 1}) {
            Vec3d base = center.add(side.multiply(size * 0.26 * sign)).add(up.multiply(size * 0.3));
            Vec3d tip = base.add(side.multiply(size * 0.58 * sign)).add(up.multiply(size * 0.85))
                    .subtract(forward.multiply(size * 0.28));
            line(glow, base, tip, 0.09, 255, 232, 177, alpha * 0.92f);
            Vec3d eye = center.add(side.multiply(size * 0.25 * sign)).add(forward.multiply(size * 0.3));
            line(glow, eye, eye.add(side.multiply(size * 0.12 * sign)), 0.10, 255, 255, 226, alpha);
        }
    }

    private static void drawScale(Mesh mesh, Vec3d from, Vec3d to, double width, int[] color, float alpha) {
        Vec3d tangent = to.subtract(from).normalize();
        Vec3d side = tangent.crossProduct(new Vec3d(0.0, 1.0, 0.0));
        if (side.lengthSquared() < 1.0e-5) side = tangent.crossProduct(new Vec3d(1.0, 0.0, 0.0));
        side = side.normalize().multiply(width * 1.8);
        Vec3d root = mix(from, to, 0.55);
        Vec3d tip = root.add(tangent.multiply(width * 1.7)).add(0.0, width * 1.4, 0.0);
        triangle(mesh, root.subtract(side), tip, root.add(side), color[0], color[1], color[2], alpha * 0.62f);
    }

    private static void tubeSegment(Mesh mesh, Vec3d from, Vec3d to, double radius, float alpha,
                                    int red, int green, int blue, int step) {
        Vec3d tangent = to.subtract(from).normalize();
        Vec3d ref = Math.abs(tangent.y) < 0.9 ? new Vec3d(0.0, 1.0, 0.0) : new Vec3d(1.0, 0.0, 0.0);
        Vec3d side = tangent.crossProduct(ref).normalize();
        Vec3d up = tangent.crossProduct(side).normalize();
        int faces = 5;
        for (int i = 0; i < faces; i++) {
            double a0 = i * TAU / faces, a1 = (i + 1) * TAU / faces;
            Vec3d r0 = side.multiply(Math.cos(a0) * radius).add(up.multiply(Math.sin(a0) * radius));
            Vec3d r1 = side.multiply(Math.cos(a1) * radius).add(up.multiply(Math.sin(a1) * radius));
            int shade = (i + step) % 2 == 0 ? 24 : -12;
            quad(mesh, from.add(r0), from.add(r1), to.add(r1), to.add(r0),
                    clamp(red + shade), clamp(green + shade), clamp(blue + shade), alpha);
        }
    }

    private static int clamp(int c) { return Math.max(0, Math.min(255, c)); }

    private static Vec3d mix(Vec3d a, Vec3d b, double t) { return a.add(b.subtract(a).multiply(t)); }

    private static void line(Mesh mesh, Vec3d from, Vec3d to, double width,
                             int red, int green, int blue, float alpha) {
        Vec3d direction = to.subtract(from).normalize();
        Vec3d side = direction.crossProduct(new Vec3d(0.0, 1.0, 0.0));
        if (side.lengthSquared() < 1.0e-5) side = direction.crossProduct(new Vec3d(1.0, 0.0, 0.0));
        side = side.normalize().multiply(width * 0.5);
        quad(mesh, from.add(side), from.subtract(side), to.subtract(side), to.add(side), red, green, blue, alpha);
    }

    private static void quad(Mesh mesh, Vec3d a, Vec3d b, Vec3d c, Vec3d d,
                             int red, int green, int blue, float alpha) {
        triangle(mesh, a, b, c, red, green, blue, alpha);
        triangle(mesh, a, c, d, red, green, blue, alpha);
    }

    private static void triangle(Mesh mesh, Vec3d a, Vec3d b, Vec3d c,
                                 int red, int green, int blue, float alpha) {
        mesh.vertex(a, red, green, blue, alpha);
        mesh.vertex(b, red, green, blue, alpha);
        mesh.vertex(c, red, green, blue, alpha);
    }

    private static final class Mesh {
        private static final class Vertex {
            final float x, y, z, r, g, b, a;
            Vertex(float x, float y, float z, float r, float g, float b, float a) {
                this.x = x; this.y = y; this.z = z;
                this.r = r; this.g = g; this.b = b; this.a = a;
            }
        }

        final java.util.List<Vertex> vertices = new java.util.ArrayList<>();
        final Matrix4f matrix;
        final Vec3d camera;
        final boolean additive;

        Mesh(AscensionRenderer.Frame frame, boolean additive) {
            matrix = frame.m;
            camera = frame.cam;
            this.additive = additive;
        }

        void vertex(Vec3d point, int red, int green, int blue, float alpha) {
            Vec3d p = point.subtract(camera);
            vertices.add(new Vertex((float) p.x, (float) p.y, (float) p.z,
                    red / 255.0f, green / 255.0f, blue / 255.0f,
                    Math.max(0.0f, Math.min(1.0f, alpha))));
        }

        void end() {
            if (vertices.isEmpty()) return;
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);
            RenderSystem.enableBlend();
            if (additive) RenderSystem.blendFunc(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE);
            else RenderSystem.defaultBlendFunc();
            BufferBuilder buffer = Tessellator.getInstance().getBuffer();
            buffer.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
            for (Vertex v : vertices) {
                buffer.vertex(matrix, v.x, v.y, v.z).color(v.r, v.g, v.b, v.a).next();
            }
            Tessellator.getInstance().draw();
        }
    }
}
