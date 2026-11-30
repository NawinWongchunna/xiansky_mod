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
            drawRun(solid, glow, run, context.tickDelta());
        }
        solid.end();
        glow.end();
        AscensionRenderer.endWorldState();
    }

    private static void drawRun(Mesh solid, Mesh glow, DragonGateState.Run run, float tickDelta) {
        double time = run.ticks + tickDelta;
        double impactAge = time - DragonGateTimeline.IMPACT;
        float alpha = 1.0f - (float) DragonGateTimeline.smooth(
                (time - DragonGateTimeline.FADE_START) / (DragonGateTimeline.TOTAL - DragonGateTimeline.FADE_START));
        if (run.endAt >= 0) alpha *= 1.0f - (float) DragonGateTimeline.smooth((time - run.endAt) / 14.0);
        if (alpha <= 0.005f) return;

        double progress = DragonGateTimeline.pathProgress(time);
        double open = DragonGateTimeline.smooth(time / 12.0)
                * (1.0 - DragonGateTimeline.smooth((time - 46.0) / 18.0));
        Vec3d forward = horizontalDirection(run.origin, run.target);
        drawGate(solid, glow, run.target.add(0.0, 6.0, 0.0), forward,
                2.8 + open * 5.0, 1.8 + open * 3.4, (float) open * alpha, time * 0.035);
        drawDragons(solid, glow, run, progress, time, impactAge, alpha);

        if (impactAge >= 0.0) {
            double burst = DragonGateTimeline.smooth(impactAge / 8.0);
            double fade = 1.0 - DragonGateTimeline.smooth(impactAge / 28.0);
            drawCrosscut(solid, glow, run, run.target.add(0.0, 5.5, 0.0),
                    (4.0 + 17.0 * burst), (float) (fade * alpha), time);
            drawGroundWave(glow, run.target.add(0.0, 0.16, 0.0),
                    1.5 + 20.0 * DragonGateTimeline.smooth(impactAge / 25.0),
                    (float) (fade * alpha), time);
        }
    }

    private static void drawDragons(Mesh solid, Mesh glow, DragonGateState.Run run,
                                    double progress, double time, double impactAge, float alpha) {
        double coilBlend = impactAge < 0.0 ? 0.0 : DragonGateTimeline.smooth(impactAge / 16.0);
        double coilFade = impactAge < 0.0 ? 1.0
                : 1.0 - DragonGateTimeline.smooth((impactAge - 20.0) / 28.0);
        for (int dragon = 0; dragon < 9; dragon++) {
            int[] color = COLORS[dragon];
            double flightTail = Math.max(0.0, progress - 0.22);
            Vec3d previous = mix(dragonFlightPoint(run, dragon, flightTail, time),
                    dragonCoilPoint(run, dragon, 0.64, time, coilBlend), coilBlend);
            for (int step = 1; step <= 48; step++) {
                double fraction = step / 48.0;
                double flightAlong = flightTail + (progress - flightTail) * fraction;
                double coilAlong = 0.64 + 0.36 * fraction;
                Vec3d next = mix(dragonFlightPoint(run, dragon, flightAlong, time),
                        dragonCoilPoint(run, dragon, coilAlong, time, coilBlend), coilBlend);
                double taper = 0.12 + 0.12 * Math.sin(fraction * Math.PI) + 0.06 * fraction;
                float a = (float) (alpha * coilFade * (0.92 - 0.28 * fraction));
                tubeSegment(solid, previous, next, taper, a, color[0], color[1], color[2], step);
                if ((step & 3) == 0) {
                    line(glow, previous, next, taper * 0.42, 220, 249, 255, a * 0.86f);
                }
                if (step % 8 == 0) drawScale(glow, previous, next, taper, color, a);
                previous = next;
            }
            Vec3d head = mix(dragonFlightPoint(run, dragon, progress, time),
                    dragonCoilPoint(run, dragon, 1.0, time, coilBlend), coilBlend);
            double neckProgress = Math.max(0.0, progress - 0.035);
            Vec3d neck = mix(dragonFlightPoint(run, dragon, neckProgress, time),
                    dragonCoilPoint(run, dragon, 0.965, time, coilBlend), coilBlend);
            drawDragonHead(solid, glow, head, head.subtract(neck).normalize(),
                    0.66, (float) (alpha * coilFade), color);
        }
    }

    private static Vec3d dragonFlightPoint(DragonGateState.Run run, int dragon, double u, double time) {
        double phase = dragon * TAU / 9.0;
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

    private static Vec3d dragonCoilPoint(DragonGateState.Run run, int dragon, double u,
                                         double time, double coilBlend) {
        double phase = dragon * TAU / 9.0;
        double angle = phase + u * TAU * 1.6 + time * 0.018;
        double radius = 3.0 + 11.5 * coilBlend;
        return run.target.add(Math.cos(angle) * radius, 1.0 + u * 15.0, Math.sin(angle) * radius);
    }

    private static void drawGate(Mesh solid, Mesh glow, Vec3d center, Vec3d forward,
                                 double rx, double ry, float alpha, double spin) {
        if (alpha <= 0.01f) return;
        Vec3d up = new Vec3d(0.0, 1.0, 0.0);
        Vec3d side = new Vec3d(-forward.z, 0.0, forward.x).normalize();
        int segments = 80;
        for (int i = 0; i < segments; i++) {
            double a0 = i * TAU / segments + spin;
            double a1 = (i + 1) * TAU / segments + spin;
            Vec3d front0 = gatePoint(center, side, up, forward, rx, ry, a0, 0.42);
            Vec3d front1 = gatePoint(center, side, up, forward, rx, ry, a1, 0.42);
            Vec3d back0 = gatePoint(center, side, up, forward, rx * 0.92, ry * 0.92, a0, -0.42);
            Vec3d back1 = gatePoint(center, side, up, forward, rx * 0.92, ry * 0.92, a1, -0.42);
            triangle(solid, center, gatePoint(center, side, up, forward, rx * 0.92, ry * 0.92, a0, 0.0),
                    gatePoint(center, side, up, forward, rx * 0.92, ry * 0.92, a1, 0.0),
                    8, 18, 38, alpha * 0.34f);
            line(solid, front0, front1, 0.18, 44, 106, 145, alpha * 0.9f);
            line(glow, front0, front1, 0.34, 113, 228, 255, alpha * 0.80f);
            line(solid, back0, back1, 0.12, 91, 63, 127, alpha * 0.72f);
            line(glow, back0, back1, 0.20, 255, 214, 141, alpha * 0.54f);
            if (i % 8 == 0) line(solid, front0, back0, 0.10, 255, 236, 192, alpha * 0.88f);
        }

        Vec3d previous = center.add(forward.multiply(0.48));
        for (int i = 1; i <= 64; i++) {
            double u = i / 64.0;
            double angle = spin * -1.4 + u * TAU * 2.35;
            Vec3d next = center.add(side.multiply(Math.cos(angle) * rx * u))
                    .add(up.multiply(Math.sin(angle) * ry * u)).add(forward.multiply(0.48));
            line(glow, previous, next, 0.07 + 0.04 * (1.0 - u),
                    163, 219, 255, alpha * (float) (0.86 - 0.48 * u));
            previous = next;
        }
    }

    private static Vec3d gatePoint(Vec3d center, Vec3d side, Vec3d up, Vec3d forward,
                                   double rx, double ry, double angle, double depth) {
        return center.add(side.multiply(Math.cos(angle) * rx))
                .add(up.multiply(Math.sin(angle) * ry)).add(forward.multiply(depth));
    }

    private static void drawCrosscut(Mesh solid, Mesh glow, DragonGateState.Run run, Vec3d center,
                                     double radius, float alpha, double time) {
        Vec3d forward = horizontalDirection(run.origin, run.target);
        Vec3d side = new Vec3d(-forward.z, 0.0, forward.x).normalize();
        Vec3d up = new Vec3d(0.0, 1.0, 0.0);
        drawSlashBlade(solid, glow, center, side, up, forward, radius, 1.0, time, alpha);
        drawSlashBlade(solid, glow, center, side, up, forward, radius, -1.0, time, alpha);

        Vec3d flash = center.add(forward.multiply(0.3 * Math.sin(time * 0.04)));
        for (int i = 0; i < 12; i++) {
            double angle = i * TAU / 12.0 + time * 0.02;
            Vec3d direction = side.multiply(Math.cos(angle)).add(up.multiply(Math.sin(angle)));
            Vec3d tip = flash.add(direction.multiply(radius * (0.55 + (i % 3) * 0.12)));
            line(glow, flash, tip, 0.24, 174, 235, 255, alpha * 0.45f);
        }
    }

    /** A curved, beveled blade strip with front, back, and side faces; this is a 3D mesh, not a billboard. */
    private static void drawSlashBlade(Mesh solid, Mesh glow, Vec3d center, Vec3d side, Vec3d up,
                                       Vec3d forward, double radius, double sign, double time, float alpha) {
        Vec3d widthAxis = side.multiply(-sign).add(up).normalize();
        Vec3d previous = slashPoint(center, side, up, forward, radius, -1.0, sign, time);
        for (int step = 1; step <= 40; step++) {
            double u0 = (step - 1) / 40.0;
            double u1 = step / 40.0;
            Vec3d next = slashPoint(center, side, up, forward, radius, 2.0 * u1 - 1.0, sign, time);
            double w0 = 0.20 + 1.0 * Math.sin(Math.PI * u0);
            double w1 = 0.20 + 1.0 * Math.sin(Math.PI * u1);
            double depth = 0.18;
            Vec3d fl0 = previous.add(widthAxis.multiply(w0)).add(forward.multiply(depth));
            Vec3d fr0 = previous.subtract(widthAxis.multiply(w0)).add(forward.multiply(depth));
            Vec3d fl1 = next.add(widthAxis.multiply(w1)).add(forward.multiply(depth));
            Vec3d fr1 = next.subtract(widthAxis.multiply(w1)).add(forward.multiply(depth));
            Vec3d bl0 = previous.add(widthAxis.multiply(w0)).subtract(forward.multiply(depth));
            Vec3d br0 = previous.subtract(widthAxis.multiply(w0)).subtract(forward.multiply(depth));
            Vec3d bl1 = next.add(widthAxis.multiply(w1)).subtract(forward.multiply(depth));
            Vec3d br1 = next.subtract(widthAxis.multiply(w1)).subtract(forward.multiply(depth));
            int red = step % 3 == 0 ? 255 : 132;
            int green = step % 3 == 0 ? 232 : 215;
            int blue = step % 3 == 0 ? 176 : 255;
            quad(solid, fl0, fl1, fr1, fr0, red, green, blue, alpha * 0.86f);
            quad(solid, br0, br1, bl1, bl0, 36, 76, 119, alpha * 0.82f);
            quad(solid, fl0, fl1, bl1, bl0, 182, 231, 255, alpha * 0.76f);
            quad(solid, fr0, br0, br1, fr1, 75, 132, 187, alpha * 0.76f);
            line(glow, previous, next, 0.22, 220, 250, 255, alpha * 0.96f);
            line(glow, fl0, fl1, 0.12, 255, 232, 170, alpha);
            previous = next;
        }
    }

    private static Vec3d slashPoint(Vec3d center, Vec3d side, Vec3d up, Vec3d forward,
                                    double radius, double along, double sign, double time) {
        double u = (along + 1.0) * 0.5;
        double bow = Math.sin(Math.PI * u);
        double depth = sign * 0.38 * bow + 0.16 * Math.sin(time * 0.03 + u * TAU);
        return center.add(side.multiply(along * radius))
                .add(up.multiply(sign * along * radius)).add(forward.multiply(depth));
    }

    private static void drawGroundWave(Mesh mesh, Vec3d center, double radius, float alpha, double time) {
        int segments = 96;
        for (int i = 0; i < segments; i++) {
            double a0 = i * TAU / segments + time * 0.01;
            double a1 = (i + 1) * TAU / segments + time * 0.01;
            Vec3d p0 = center.add(Math.cos(a0) * radius, 0.0, Math.sin(a0) * radius);
            Vec3d p1 = center.add(Math.cos(a1) * radius, 0.0, Math.sin(a1) * radius);
            Vec3d q0 = center.add(Math.cos(a0) * (radius - 0.42), 0.0, Math.sin(a0) * (radius - 0.42));
            Vec3d q1 = center.add(Math.cos(a1) * (radius - 0.42), 0.0, Math.sin(a1) * (radius - 0.42));
            line(mesh, p0, p1, 0.55, 101, 218, 255, alpha * 0.74f);
            line(mesh, q0, q1, 0.14, 255, 233, 184, alpha * 0.82f);
        }
    }

    private static void drawDragonHead(Mesh solid, Mesh glow, Vec3d center, Vec3d direction,
                                       double size, float alpha, int[] color) {
        Vec3d forward = direction.lengthSquared() < 1.0e-5 ? new Vec3d(0.0, 0.0, 1.0) : direction.normalize();
        Vec3d ref = Math.abs(forward.y) > 0.92 ? new Vec3d(1.0, 0.0, 0.0) : new Vec3d(0.0, 1.0, 0.0);
        Vec3d side = forward.crossProduct(ref).normalize();
        Vec3d up = side.crossProduct(forward).normalize();
        ellipsoid(solid, center, side, up, forward, size * 0.48, size * 0.39, size * 0.54,
                color[0], color[1], color[2], alpha);
        Vec3d muzzle = center.add(forward.multiply(size * 0.54)).subtract(up.multiply(size * 0.08));
        ellipsoid(solid, muzzle, side, up, forward, size * 0.31, size * 0.23, size * 0.66,
                clamp(color[0] - 12), clamp(color[1] - 18), color[2], alpha);
        Vec3d jaw = center.add(forward.multiply(size * 0.42)).subtract(up.multiply(size * 0.25));
        ellipsoid(solid, jaw, side, up, forward, size * 0.27, size * 0.10, size * 0.43,
                clamp(color[0] - 48), clamp(color[1] - 48), color[2], alpha * 0.96f);
        Vec3d nose = muzzle.add(forward.multiply(size * 0.57));
        ellipsoid(glow, nose, side, up, forward, size * 0.13, size * 0.10, size * 0.15,
                255, 247, 214, alpha * 0.92f);
        for (int sign : new int[]{-1, 1}) {
            Vec3d hornBase = center.add(side.multiply(size * 0.30 * sign)).add(up.multiply(size * 0.23));
            Vec3d hornTip = hornBase.add(side.multiply(size * 0.60 * sign)).add(up.multiply(size * 0.86))
                    .subtract(forward.multiply(size * 0.30));
            cone(solid, hornBase, hornTip, size * 0.20, 255, 222, 157, alpha);
            line(glow, hornBase, hornTip, 0.08, 255, 238, 193, alpha * 0.94f);

            Vec3d cheek = center.add(side.multiply(size * 0.36 * sign)).add(up.multiply(-size * 0.05))
                    .add(forward.multiply(size * 0.14));
            Vec3d eye = cheek.add(forward.multiply(size * 0.28)).add(up.multiply(size * 0.10));
            ellipsoid(glow, eye, side, up, forward, size * 0.085, size * 0.075, size * 0.10,
                    255, 255, 224, alpha);
            Vec3d whiskerPrevious = cheek;
            for (int step = 1; step <= 10; step++) {
                double u = step / 10.0;
                Vec3d whiskerNext = cheek.add(side.multiply(sign * size * (0.16 + 0.82 * u)))
                        .add(up.multiply(size * 0.34 * Math.sin(u * Math.PI)))
                        .add(forward.multiply(size * 0.38 * u));
                line(glow, whiskerPrevious, whiskerNext, size * 0.075 * (1.0 - 0.55 * u),
                        color[0], color[1], color[2], alpha * 0.82f);
                whiskerPrevious = whiskerNext;
            }
        }
    }

    private static void ellipsoid(Mesh mesh, Vec3d center, Vec3d side, Vec3d up, Vec3d forward,
                                  double rx, double ry, double rz, int red, int green, int blue, float alpha) {
        int stacks = 7, slices = 12;
        for (int stack = 0; stack < stacks; stack++) {
            double lat0 = -Math.PI / 2.0 + Math.PI * stack / stacks;
            double lat1 = -Math.PI / 2.0 + Math.PI * (stack + 1) / stacks;
            for (int slice = 0; slice < slices; slice++) {
                double a0 = TAU * slice / slices, a1 = TAU * (slice + 1) / slices;
                Vec3d p00 = ellipsoidPoint(center, side, up, forward, rx, ry, rz, lat0, a0);
                Vec3d p01 = ellipsoidPoint(center, side, up, forward, rx, ry, rz, lat0, a1);
                Vec3d p11 = ellipsoidPoint(center, side, up, forward, rx, ry, rz, lat1, a1);
                Vec3d p10 = ellipsoidPoint(center, side, up, forward, rx, ry, rz, lat1, a0);
                int shade = ((stack + slice) % 3 - 1) * 16;
                quad(mesh, p00, p01, p11, p10, clamp(red + shade), clamp(green + shade),
                        clamp(blue + shade), alpha);
            }
        }
    }

    private static Vec3d ellipsoidPoint(Vec3d center, Vec3d side, Vec3d up, Vec3d forward,
                                        double rx, double ry, double rz, double latitude, double longitude) {
        double ring = Math.cos(latitude);
        return center.add(side.multiply(Math.cos(longitude) * rx * ring))
                .add(up.multiply(Math.sin(latitude) * ry))
                .add(forward.multiply(Math.sin(longitude) * rz * ring));
    }

    private static void cone(Mesh mesh, Vec3d base, Vec3d tip, double radius,
                              int red, int green, int blue, float alpha) {
        Vec3d axis = tip.subtract(base).normalize();
        Vec3d reference = Math.abs(axis.y) < 0.9 ? new Vec3d(0.0, 1.0, 0.0) : new Vec3d(1.0, 0.0, 0.0);
        Vec3d side = axis.crossProduct(reference).normalize();
        Vec3d up = axis.crossProduct(side).normalize();
        Vec3d[] ring = new Vec3d[8];
        for (int i = 0; i < ring.length; i++) {
            double angle = TAU * i / ring.length;
            ring[i] = base.add(side.multiply(Math.cos(angle) * radius))
                    .add(up.multiply(Math.sin(angle) * radius));
        }
        for (int i = 0; i < ring.length; i++) {
            int shade = i % 2 == 0 ? 18 : -22;
            triangle(mesh, ring[i], ring[(i + 1) % ring.length], tip,
                    clamp(red + shade), clamp(green + shade), clamp(blue + shade), alpha);
            triangle(mesh, base, ring[(i + 1) % ring.length], ring[i],
                    clamp(red - 35), clamp(green - 35), clamp(blue - 35), alpha);
        }
    }

    private static void drawScale(Mesh mesh, Vec3d from, Vec3d to, double width, int[] color, float alpha) {
        Vec3d tangent = to.subtract(from).normalize();
        Vec3d side = tangent.crossProduct(new Vec3d(0.0, 1.0, 0.0));
        if (side.lengthSquared() < 1.0e-5) side = tangent.crossProduct(new Vec3d(1.0, 0.0, 0.0));
        side = side.normalize();
        Vec3d root = mix(from, to, 0.55);
        Vec3d tip = root.add(tangent.multiply(width * 1.8)).add(side.multiply(width * 0.8));
        cone(mesh, root, tip, width * 0.58, color[0], color[1], color[2], alpha * 0.68f);
    }

    private static void tubeSegment(Mesh mesh, Vec3d from, Vec3d to, double radius, float alpha,
                                    int red, int green, int blue, int step) {
        Vec3d tangent = to.subtract(from).normalize();
        Vec3d ref = Math.abs(tangent.y) < 0.9 ? new Vec3d(0.0, 1.0, 0.0) : new Vec3d(1.0, 0.0, 0.0);
        Vec3d side = tangent.crossProduct(ref).normalize();
        Vec3d up = tangent.crossProduct(side).normalize();
        int faces = 8;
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

    private static Vec3d horizontalDirection(Vec3d from, Vec3d to) {
        Vec3d direction = new Vec3d(to.x - from.x, 0.0, to.z - from.z);
        return direction.lengthSquared() < 1.0e-5 ? new Vec3d(0.0, 0.0, 1.0) : direction.normalize();
    }

    private static void line(Mesh mesh, Vec3d from, Vec3d to, double width,
                             int red, int green, int blue, float alpha) {
        tubeSegment(mesh, from, to, width * 0.5, alpha, red, green, blue, 0);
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
