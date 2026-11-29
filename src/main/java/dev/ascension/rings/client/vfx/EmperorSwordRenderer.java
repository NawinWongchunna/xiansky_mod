package dev.ascension.rings.client.vfx;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.ascension.rings.EmperorSwordTimeline;
import dev.ascension.rings.client.sword.EmperorSwordState;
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

/** Geometry-only 3D blade, dimensional rifts, nine falling swords, and dragon-like energy coils. */
public final class EmperorSwordRenderer {
    private static final double TAU = Math.PI * 2.0;
    private static final int[] HELLS = {175, 38, 255};
    private static final int[] GOLD = {255, 186, 76};

    private EmperorSwordRenderer() {}

    public static void render(WorldRenderContext context) {
        if (EmperorSwordState.SUMMONING.isEmpty()
                && EmperorSwordState.DRAWN.isEmpty()
                && EmperorSwordState.SKILLS.isEmpty()) return;
        MinecraftClient mc = MinecraftClient.getInstance();
        ClientWorld world = mc.world;
        if (world == null) return;

        AscensionRenderer.Frame frame = AscensionRenderer.makeFrame(context);
        AscensionRenderer.beginWorldState();
        Mesh solid = new Mesh(frame, false);
        Mesh glow = new Mesh(frame, true);

        for (EmperorSwordState.Summon summon : EmperorSwordState.SUMMONING.values()) {
            PlayerEntity player = world.getPlayerByUuid(summon.player);
            if (player != null) drawSummon(solid, glow, frame, summon, player, context.tickDelta());
        }

        for (UUID id : EmperorSwordState.DRAWN) {
            if (EmperorSwordState.SUMMONING.containsKey(id)) continue;
            PlayerEntity player = world.getPlayerByUuid(id);
            if (player != null) drawHeldSword(solid, glow, frame, player, context.tickDelta());
        }

        for (EmperorSwordState.Skill skill : EmperorSwordState.SKILLS.values()) {
            drawNineDragonSkill(solid, glow, frame, skill, context.tickDelta());
        }

        solid.end();
        glow.end();
        AscensionRenderer.endWorldState();
    }

    // --------------------------------------------------------------------- L: sky rift and sword catch

    private static void drawSummon(Mesh solid, Mesh glow, AscensionRenderer.Frame frame,
                                   EmperorSwordState.Summon summon, PlayerEntity player, float tickDelta) {
        double time = summon.ticks + tickDelta;
        double u = keyProgress(time, EmperorSwordTimeline.SUMMON_KEYS, EmperorSwordTimeline.SUMMON_TICKS);
        Vec3d hand = handPosition(player, tickDelta);
        Vec3d sway = frame.camRight.multiply(Math.sin(u * Math.PI) * 3.2)
                .add(0.0, Math.sin(u * Math.PI * 2.0) * 1.8, 0.0);
        Vec3d origin = mix(summon.rift, hand, u).add(sway);
        Vec3d direction = mix(new Vec3d(0.04, -1.0, 0.02), handDirection(player, tickDelta), u).normalize();
        double scale = 1.5 - 0.88 * u;
        double alpha = 1.0 - smooth((time - EmperorSwordTimeline.SUMMON_TICKS + 3.0) / 8.0);

        double portalOpen = smooth(time / 8.0) * (1.0 - smooth((time - 34.0) / 16.0));
        drawRift(solid, glow, frame, summon.rift, 3.0 + 4.0 * portalOpen,
                0.75 + 1.6 * portalOpen, (float) (portalOpen * alpha), time * 0.035);
        drawSword(solid, new Pose(origin, direction, time * 0.04), scale, (float) alpha, true);

        if (u > 0.72) {
            Vec3d catchPoint = hand.add(0.0, 0.15, 0.0);
            drawGroundRing(glow, catchPoint, 0.5 + 2.4 * smooth((u - 0.72) / 0.28),
                    0.24, (float) ((1.0 - u) * 0.8), time * 0.08, 195, 80, 255);
        }
    }

    private static void drawHeldSword(Mesh solid, Mesh glow, AscensionRenderer.Frame frame,
                                      PlayerEntity player, float tickDelta) {
        Vec3d hand = handPosition(player, tickDelta);
        Vec3d direction = handDirection(player, tickDelta);
        Pose pose = new Pose(hand, direction, -0.12);
        drawSword(solid, pose, 0.68, 1.0f, false);
        drawSwordRunes(glow, pose, 0.68, 0.72f);
    }

    private static Vec3d handPosition(PlayerEntity player, float tickDelta) {
        Vec3d look = player.getRotationVec(tickDelta).normalize();
        Vec3d flat = new Vec3d(look.x, 0.0, look.z);
        flat = flat.lengthSquared() < 1.0e-5 ? new Vec3d(0.0, 0.0, 1.0) : flat.normalize();
        Vec3d right = new Vec3d(-flat.z, 0.0, flat.x);
        return player.getLerpedPos(tickDelta).add(0.0, 1.04, 0.0).add(right.multiply(0.30)).add(look.multiply(0.30));
    }

    private static Vec3d handDirection(PlayerEntity player, float tickDelta) {
        Vec3d look = player.getRotationVec(tickDelta).normalize();
        return look.multiply(0.55).add(0.0, 0.78, 0.0).normalize();
    }

    // --------------------------------------------------------------------- Z: Nine Dragon Emperor Sword — Hell Abyss

    private static void drawNineDragonSkill(Mesh solid, Mesh glow, AscensionRenderer.Frame frame,
                                            EmperorSwordState.Skill skill, float tickDelta) {
        double time = skill.ticks + tickDelta;
        float alpha = skill.endAt < 0 ? 1.0f : 1.0f - (float) smooth((time - skill.endAt) / 12.0);
        if (time > EmperorSwordTimeline.SKILL_FADE_START) {
            alpha *= 1.0f - (float) smooth((time - EmperorSwordTimeline.SKILL_FADE_START)
                    / (EmperorSwordTimeline.SKILL_END - EmperorSwordTimeline.SKILL_FADE_START));
        }
        if (alpha <= 0.01f) return;

        Vec3d target = skill.target;
        double portalTime = smooth(time / EmperorSwordTimeline.SKILL_RIFT_OPEN);
        double portalClose = 1.0 - smooth((time - 45.0) / 20.0);
        Vec3d sky = target.add(0.0, 52.0, 0.0);
        drawRift(solid, glow, frame, sky, 4.0 + portalTime * 7.0,
                0.9 + portalTime * 2.4, (float) (portalTime * portalClose) * alpha, time * 0.045);

        drawNineSwords(solid, glow, target, time, alpha);
        double impactAge = time - EmperorSwordTimeline.SKILL_IMPACT;
        if (impactAge >= 0.0) {
            double shockAlpha = alpha * (1.0 - smooth(impactAge / 45.0));
            drawGroundRing(glow, target.add(0.0, 0.18, 0.0), 2.0 + 27.0 * smooth(impactAge / 38.0),
                    0.6 + 1.2 * (1.0 - smooth(impactAge / 38.0)), (float) shockAlpha, time * 0.03, 255, 172, 67);
            drawGroundRing(glow, target.add(0.0, 0.22, 0.0), 1.0 + 21.0 * smooth(impactAge / 34.0),
                    0.35, (float) (shockAlpha * 0.7), -time * 0.025, 177, 38, 255);
            drawDragonCoils(glow, target, time, alpha);
        }
    }

    private static void drawNineSwords(Mesh solid, Mesh glow, Vec3d target, double time, float alpha) {
        for (int i = 0; i < 9; i++) {
            double start = EmperorSwordTimeline.SKILL_FIRST_FALL + i * 1.8;
            double age = time - start;
            if (age < 0.0) continue;
            double flight = 28.0;
            double u = smooth(age / flight);
            double angle = i * TAU / 9.0 + 0.12 * Math.sin(time * 0.04);
            double radius = 5.0 + (i % 3) * 2.4;
            Vec3d radial = new Vec3d(Math.cos(angle), 0.0, Math.sin(angle));
            Vec3d from = target.add(radial.multiply(radius * 0.45)).add(0.0, 56.0 + (i % 3) * 2.0, 0.0);
            Vec3d landed = target.add(radial.multiply(radius)).add(0.0, 3.15, 0.0);
            Vec3d position = mix(from, landed, u).add(0.0, Math.sin(Math.min(1.0, age / flight) * Math.PI) * 2.5, 0.0);
            Vec3d direction = mix(new Vec3d(-radial.x * 0.16, -1.0, -radial.z * 0.16),
                    new Vec3d(-radial.x * 0.28, -1.0, -radial.z * 0.28), u).normalize();
            float swordAlpha = alpha * (float) Math.min(1.0, age / 3.0);
            Pose pose = new Pose(position, direction, angle + time * 0.018);
            drawSword(solid, pose, 1.08, swordAlpha, true);
            if (age < flight + 8.0) drawSwordRunes(glow, pose, 1.08, swordAlpha * 0.65f);

            if (age < flight && age > 2.0) {
                Vec3d tip = position.add(direction.multiply(3.2));
                line(glow, tip, tip.add(0.0, 3.0, 0.0), 0.12,
                        192, 55, 255, swordAlpha * 0.65f);
            }
        }
    }

    private static void drawDragonCoils(Mesh glow, Vec3d center, double time, float alpha) {
        double age = time - EmperorSwordTimeline.SKILL_IMPACT;
        double growth = smooth(age / 26.0);
        double fade = 1.0 - smooth((age - 28.0) / 30.0);
        if (growth <= 0.001 || fade <= 0.001) return;
        for (int dragon = 0; dragon < 9; dragon++) {
            double phase = dragon * TAU / 9.0;
            Vec3d previous = dragonPoint(center, phase, 0.0, growth, time);
            for (int step = 1; step <= 36; step++) {
                double u = step / 36.0;
                Vec3d next = dragonPoint(center, phase, u, growth, time);
                Vec3d tangent = next.subtract(previous).normalize();
                Vec3d side = tangent.crossProduct(new Vec3d(0.0, 1.0, 0.0));
                if (side.lengthSquared() < 1.0e-5) side = new Vec3d(1.0, 0.0, 0.0);
                side = side.normalize().multiply(0.18 + 0.12 * Math.sin(u * Math.PI));
                float localAlpha = (float) (alpha * fade * (0.78 - 0.35 * u));
                int cr = dragon % 3 == 0 ? 255 : 174;
                int cg = dragon % 3 == 0 ? 143 : 48;
                int cb = dragon % 3 == 1 ? 255 : 88;
                quad(glow, previous.add(side), previous.subtract(side), next.subtract(side), next.add(side),
                        cr, cg, cb, localAlpha);
                if (step % 4 == 0) {
                    Vec3d spike = next.add(side.multiply(2.5)).add(0.0, 0.22, 0.0);
                    triangle(glow, next.add(side), next.subtract(side), spike,
                            255, 195, 92, localAlpha * 0.85f);
                }
                previous = next;
            }
            Vec3d head = dragonPoint(center, phase, 1.0, growth, time);
            drawDragonHead(glow, head, new Vec3d(Math.cos(phase + time * 0.02), 0.45,
                    Math.sin(phase + time * 0.02)).normalize(), 0.42, alpha * (float) fade);
        }
    }

    private static Vec3d dragonPoint(Vec3d center, double phase, double along, double growth, double time) {
        double u = along * growth;
        double angle = phase + u * TAU * 1.7 + time * 0.022;
        double radius = 2.5 + 15.0 * u;
        double height = 1.5 + 24.0 * u + 1.8 * Math.sin(u * TAU * 2.0 + time * 0.04);
        return center.add(Math.cos(angle) * radius, height, Math.sin(angle) * radius);
    }

    // --------------------------------------------------------------------- 3D dimensional rift and sword mesh

    private static void drawRift(Mesh solid, Mesh glow, AscensionRenderer.Frame frame, Vec3d center,
                                 double radiusX, double radiusY, float alpha, double spin) {
        if (alpha <= 0.01f) return;
        Vec3d right = frame.camRight;
        Vec3d up = frame.camUp;
        int segments = 64;
        for (int i = 0; i < segments; i++) {
            double a0 = i * TAU / segments + spin;
            double a1 = (i + 1) * TAU / segments + spin;
            Vec3d p0 = center.add(right.multiply(Math.cos(a0) * radiusX * 0.86)).add(up.multiply(Math.sin(a0) * radiusY * 0.86));
            Vec3d p1 = center.add(right.multiply(Math.cos(a1) * radiusX * 0.86)).add(up.multiply(Math.sin(a1) * radiusY * 0.86));
            triangle(solid, center, p0, p1, 12, 5, 24, alpha * 0.88f);
            Vec3d q0 = center.add(right.multiply(Math.cos(a0) * radiusX)).add(up.multiply(Math.sin(a0) * radiusY));
            Vec3d q1 = center.add(right.multiply(Math.cos(a1) * radiusX)).add(up.multiply(Math.sin(a1) * radiusY));
            quad(glow, p0, p1, q1, q0, 195, 42, 255, alpha * 0.85f);
            Vec3d r0 = center.add(right.multiply(Math.cos(a0) * radiusX * 1.16)).add(up.multiply(Math.sin(a0) * radiusY * 1.16));
            Vec3d r1 = center.add(right.multiply(Math.cos(a1) * radiusX * 1.16)).add(up.multiply(Math.sin(a1) * radiusY * 1.16));
            quad(glow, q0, q1, r1, r0, 255, 177, 78, alpha * 0.48f);
        }
        for (int i = 0; i < 12; i++) {
            double a = spin + i * TAU / 12.0;
            Vec3d root = center.add(right.multiply(Math.cos(a) * radiusX * 1.02)).add(up.multiply(Math.sin(a) * radiusY * 1.02));
            Vec3d tip = center.add(right.multiply(Math.cos(a + 0.05) * radiusX * 1.35))
                    .add(up.multiply(Math.sin(a + 0.05) * radiusY * 1.35));
            line(glow, root, tip, 0.07, 255, 194, 89, alpha * 0.8f);
        }
    }

    private static void drawSword(Mesh mesh, Pose pose, double scale, float alpha, boolean infernal) {
        if (alpha <= 0.001f) return;
        int darkR = infernal ? 24 : 31, darkG = infernal ? 16 : 27, darkB = infernal ? 49 : 43;
        // Tapered diamond-section blade: shaded facets are actual 3D faces, with no texture map.
        bladeBand(mesh, pose, scale, 0.78, 0.32, 0.065, 2.45, 0.20, 0.045, alpha,
                darkR, darkG, darkB);
        bladeBand(mesh, pose, scale, 2.45, 0.20, 0.045, 3.30, 0.004, 0.004, alpha,
                darkR + 35, darkG + 32, darkB + 30);
        box(mesh, pose, scale, -0.086, 0.08, -0.075, 0.086, 0.70, 0.075, 31, 21, 45, alpha);
        cylinderY(mesh, pose, scale, 0.10, 0.67, 0.095, 10, 138, 89, 51, alpha);
        for (int i = 0; i < 6; i++) {
            double y = 0.16 + i * 0.078;
            lineLocal(mesh, pose, scale, -0.076, y, -0.075, 0.076, y + 0.06, 0.075,
                    229, 169, 89, alpha * 0.9f, 0.012);
        }
        // Winged dragon guard and raised central jewel.
        box(mesh, pose, scale, -0.60, 0.66, -0.10, 0.60, 0.80, 0.10, 91, 48, 124, alpha);
        box(mesh, pose, scale, -0.53, 0.68, -0.15, -0.43, 0.99, 0.15, 227, 154, 63, alpha);
        box(mesh, pose, scale, 0.43, 0.68, -0.15, 0.53, 0.99, 0.15, 227, 154, 63, alpha);
        crystal(mesh, pose, scale, 0.0, 0.82, 0.0, 0.14, 227, 72, 255, alpha);
        cylinderY(mesh, pose, scale, -0.02, 0.10, 0.145, 8, 72, 38, 83, alpha);
        crystal(mesh, pose, scale, 0.0, -0.10, 0.0, 0.16, 224, 166, 84, alpha);
    }

    private static void bladeBand(Mesh mesh, Pose pose, double scale, double y0, double w0, double d0,
                                  double y1, double w1, double d1, float alpha, int darkR, int darkG, int darkB) {
        quadLocal(mesh, pose, scale, -w0 / 2, y0, 0, 0, y0, d0, 0, y1, d1, -w1 / 2, y1, 0,
                226, 234, 239, alpha);
        quadLocal(mesh, pose, scale, 0, y0, d0, w0 / 2, y0, 0, w1 / 2, y1, 0, 0, y1, d1,
                143, 163, 181, alpha);
        quadLocal(mesh, pose, scale, -w0 / 2, y0, 0, 0, y0, -d0, 0, y1, -d1, -w1 / 2, y1, 0,
                darkR + 25, darkG + 23, darkB + 21, alpha);
        quadLocal(mesh, pose, scale, 0, y0, -d0, w0 / 2, y0, 0, w1 / 2, y1, 0, 0, y1, -d1,
                darkR, darkG, darkB, alpha);
        quadLocal(mesh, pose, scale, -w0 / 2, y0, 0, -w0 / 2, y0, -0.01, -w1 / 2, y1, -0.01, -w1 / 2, y1, 0,
                56, 50, 76, alpha);
        lineLocal(mesh, pose, scale, 0, y0, d0, 0, y1, d1, 128, 220, 255, alpha * 0.78f, 0.018);
        lineLocal(mesh, pose, scale, 0, y0, -d0, 0, y1, -d1, 210, 84, 255, alpha * 0.46f, 0.014);
    }

    private static void drawSwordRunes(Mesh mesh, Pose pose, double scale, float alpha) {
        for (int i = 0; i < 6; i++) {
            double y = 1.02 + i * 0.32;
            double x = 0.10 * Math.sin(i * 2.1);
            lineLocal(mesh, pose, scale, x - 0.04, y, 0.055, x + 0.04, y + 0.13, 0.055,
                    201, 80, 255, alpha, 0.025);
        }
    }

    // --------------------------------------------------------------------- coil, mesh, and math helpers

    private static void drawGroundRing(Mesh mesh, Vec3d center, double radius, double width,
                                       float alpha, double rotation, int red, int green, int blue) {
        if (alpha <= 0.001f) return;
        int segments = 96;
        for (int i = 0; i < segments; i++) {
            double a0 = rotation + i * TAU / segments;
            double a1 = rotation + (i + 1) * TAU / segments;
            double ripple0 = 1.0 + 0.08 * Math.sin(i * 0.71 + rotation * 2.0);
            double ripple1 = 1.0 + 0.08 * Math.sin((i + 1) * 0.71 + rotation * 2.0);
            Vec3d p0 = center.add(Math.cos(a0) * (radius - width) * ripple0, 0.0, Math.sin(a0) * (radius - width) * ripple0);
            Vec3d p1 = center.add(Math.cos(a1) * (radius - width) * ripple1, 0.0, Math.sin(a1) * (radius - width) * ripple1);
            Vec3d q0 = center.add(Math.cos(a0) * (radius + width) * ripple0, 0.0, Math.sin(a0) * (radius + width) * ripple0);
            Vec3d q1 = center.add(Math.cos(a1) * (radius + width) * ripple1, 0.0, Math.sin(a1) * (radius + width) * ripple1);
            quad(mesh, p0, p1, q1, q0, red, green, blue, alpha * (0.72f + 0.28f * (float) Math.sin(a0 * 4.0)));
        }
    }

    private static void drawDragonHead(Mesh mesh, Vec3d center, Vec3d direction, double size, float alpha) {
        Vec3d side = direction.crossProduct(new Vec3d(0.0, 1.0, 0.0));
        if (side.lengthSquared() < 1.0e-5) side = new Vec3d(1.0, 0.0, 0.0);
        side = side.normalize().multiply(size * 0.42);
        Vec3d up = side.crossProduct(direction).normalize().multiply(size * 0.35);
        Vec3d nose = center.add(direction.multiply(size));
        Vec3d left = center.subtract(side);
        Vec3d right = center.add(side);
        Vec3d crown = center.add(up);
        triangle(mesh, nose, left, crown, 255, 164, 69, alpha);
        triangle(mesh, nose, crown, right, 212, 68, 255, alpha);
        line(mesh, center.add(side.multiply(0.65)), center.add(side.multiply(1.6)).add(up), 0.07,
                255, 204, 100, alpha);
        line(mesh, center.subtract(side.multiply(0.65)), center.subtract(side.multiply(1.6)).add(up), 0.07,
                191, 73, 255, alpha);
    }

    private static void cylinderY(Mesh mesh, Pose pose, double scale, double y0, double y1,
                                  double radius, int sides, int red, int green, int blue, float alpha) {
        for (int i = 0; i < sides; i++) {
            double a0 = i * TAU / sides, a1 = (i + 1) * TAU / sides;
            double x0 = Math.cos(a0) * radius, z0 = Math.sin(a0) * radius;
            double x1 = Math.cos(a1) * radius, z1 = Math.sin(a1) * radius;
            quad(mesh, pose.point(x0, y0, z0, scale), pose.point(x1, y0, z1, scale),
                    pose.point(x1, y1, z1, scale), pose.point(x0, y1, z0, scale), red, green, blue, alpha);
        }
    }

    private static void crystal(Mesh mesh, Pose pose, double scale, double x, double y, double z,
                                double radius, int red, int green, int blue, float alpha) {
        Vec3d tip = pose.point(x, y + radius * 1.5, z, scale);
        Vec3d bottom = pose.point(x, y - radius, z, scale);
        Vec3d[] ring = new Vec3d[6];
        for (int i = 0; i < ring.length; i++) {
            double a = i * TAU / ring.length;
            ring[i] = pose.point(x + Math.cos(a) * radius, y, z + Math.sin(a) * radius, scale);
        }
        for (int i = 0; i < ring.length; i++) {
            int shade = i % 2 == 0 ? 255 : 0;
            triangle(mesh, tip, ring[i], ring[(i + 1) % ring.length],
                    Math.min(255, red + shade / 5), green, blue, alpha);
            triangle(mesh, bottom, ring[(i + 1) % ring.length], ring[i], red / 2, green / 2, blue / 2, alpha);
        }
    }

    private static void box(Mesh mesh, Pose pose, double scale, double x0, double y0, double z0,
                            double x1, double y1, double z1, int red, int green, int blue, float alpha) {
        Vec3d[] v = {
                pose.point(x0, y0, z0, scale), pose.point(x1, y0, z0, scale),
                pose.point(x1, y1, z0, scale), pose.point(x0, y1, z0, scale),
                pose.point(x0, y0, z1, scale), pose.point(x1, y0, z1, scale),
                pose.point(x1, y1, z1, scale), pose.point(x0, y1, z1, scale)
        };
        int[][] faces = {{0, 1, 2, 3}, {5, 4, 7, 6}, {4, 0, 3, 7}, {1, 5, 6, 2}, {3, 2, 6, 7}, {4, 5, 1, 0}};
        for (int[] face : faces) quad(mesh, v[face[0]], v[face[1]], v[face[2]], v[face[3]], red, green, blue, alpha);
    }

    private static void quadLocal(Mesh mesh, Pose pose, double scale,
                                  double x0, double y0, double z0, double x1, double y1, double z1,
                                  double x2, double y2, double z2, double x3, double y3, double z3,
                                  int red, int green, int blue, float alpha) {
        quad(mesh, pose.point(x0, y0, z0, scale), pose.point(x1, y1, z1, scale),
                pose.point(x2, y2, z2, scale), pose.point(x3, y3, z3, scale), red, green, blue, alpha);
    }

    private static void lineLocal(Mesh mesh, Pose pose, double scale,
                                  double x0, double y0, double z0, double x1, double y1, double z1,
                                  int red, int green, int blue, float alpha, double width) {
        line(mesh, pose.point(x0, y0, z0, scale), pose.point(x1, y1, z1, scale), width * scale,
                red, green, blue, alpha);
    }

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

    private static double keyProgress(double time, double[] keys, double duration) {
        double u = EmperorSwordTimeline.clamp01(time / duration);
        for (int i = 2; i < keys.length; i += 2) {
            if (u <= keys[i]) {
                double t0 = keys[i - 2], v0 = keys[i - 1];
                double t1 = keys[i], v1 = keys[i + 1];
                double k = EmperorSwordTimeline.smooth((u - t0) / (t1 - t0));
                return v0 + (v1 - v0) * k;
            }
        }
        return 1.0;
    }

    private static double smooth(double value) {
        return EmperorSwordTimeline.smooth(value);
    }

    private static Vec3d mix(Vec3d a, Vec3d b, double t) {
        return a.add(b.subtract(a).multiply(t));
    }

    private static final class Pose {
        final Vec3d origin;
        final Vec3d right;
        final Vec3d axis;
        final Vec3d normal;

        Pose(Vec3d origin, Vec3d direction, double roll) {
            this.origin = origin;
            axis = direction.lengthSquared() < 1.0e-6 ? new Vec3d(0.0, 1.0, 0.0) : direction.normalize();
            Vec3d reference = Math.abs(axis.y) > 0.96 ? new Vec3d(0.0, 0.0, 1.0) : new Vec3d(0.0, 1.0, 0.0);
            Vec3d baseRight = axis.crossProduct(reference).normalize();
            Vec3d baseNormal = baseRight.crossProduct(axis).normalize();
            right = baseRight.multiply(Math.cos(roll)).add(baseNormal.multiply(Math.sin(roll))).normalize();
            normal = baseNormal.multiply(Math.cos(roll)).subtract(baseRight.multiply(Math.sin(roll))).normalize();
        }

        Vec3d point(double x, double y, double z, double scale) {
            return origin.add(right.multiply(x * scale)).add(axis.multiply(y * scale)).add(normal.multiply(z * scale));
        }
    }

    private static final class Mesh {
        private static final class Vertex {
            final float x, y, z, r, g, b, a;
            Vertex(float x, float y, float z, float r, float g, float b, float a) {
                this.x = x; this.y = y; this.z = z; this.r = r; this.g = g; this.b = b; this.a = a;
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

        void vertex(Vec3d world, int red, int green, int blue, float alpha) {
            Vec3d p = world.subtract(camera);
            vertices.add(new Vertex((float) p.x, (float) p.y, (float) p.z,
                    red / 255.0f, green / 255.0f, blue / 255.0f, Math.max(0.0f, Math.min(1.0f, alpha))));
        }

        void end() {
            if (vertices.isEmpty()) return;
            RenderSystem.setShader(GameRenderer::getPositionColorProgram);
            RenderSystem.enableBlend();
            if (additive) RenderSystem.blendFunc(GlStateManager.SrcFactor.SRC_ALPHA, GlStateManager.DstFactor.ONE);
            else RenderSystem.defaultBlendFunc();
            BufferBuilder buffer = Tessellator.getInstance().getBuffer();
            buffer.begin(VertexFormat.DrawMode.TRIANGLES, VertexFormats.POSITION_COLOR);
            for (Vertex vertex : vertices) {
                buffer.vertex(matrix, vertex.x, vertex.y, vertex.z)
                        .color(vertex.r, vertex.g, vertex.b, vertex.a).next();
            }
            Tessellator.getInstance().draw();
        }
    }
}
