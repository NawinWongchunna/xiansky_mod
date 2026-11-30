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
    private static final int GOLD_R = 255, GOLD_G = 196, GOLD_B = 104;
    private static final int ABYSS_R = 177, ABYSS_G = 73, ABYSS_B = 255;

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
        Vec3d hand = handPosition(player, tickDelta);
        Vec3d look = player.getRotationVec(tickDelta).normalize();
        Vec3d flat = new Vec3d(look.x, 0.0, look.z);
        flat = flat.lengthSquared() < 1.0e-5 ? new Vec3d(0.0, 0.0, 1.0) : flat.normalize();
        Vec3d right = new Vec3d(-flat.z, 0.0, flat.x);
        Vec3d start = summon.rift.add(0.0, 0.30, 0.0);

        double u = keyProgress(time - EmperorSwordTimeline.SUMMON_FLIGHT_START,
                EmperorSwordTimeline.SUMMON_KEYS, EmperorSwordTimeline.SUMMON_FLIGHT_TICKS);
        double portalOpen = keyProgress(time, EmperorSwordTimeline.SUMMON_RIFT_KEYS,
                EmperorSwordTimeline.SUMMON_RIFT_OPEN_TICKS);
        double portalClose = 1.0 - smooth((time - (EmperorSwordTimeline.SUMMON_TICKS - 20.0)) / 20.0);
        double alpha = smooth((time - 3.0) / 13.0);
        double riftHeight = 0.24 + 2.37 * portalOpen;

        drawRift(solid, glow, frame, summon.rift,
                0.08 + 6.1 * portalOpen, riftHeight,
                (float) (portalOpen * portalClose * alpha), time * 0.035);

        Vec3d origin = summonPath(start, hand, right, u);
        double before = Math.max(0.0, u - 0.012);
        double after = Math.min(1.0, u + 0.012);
        Vec3d velocity = summonPath(start, hand, right, after)
                .subtract(summonPath(start, hand, right, before)).normalize();
        if (velocity.lengthSquared() < 1.0e-5) velocity = new Vec3d(0.0, -1.0, 0.0);
        double catchBlend = smooth((u - 0.82) / 0.18);
        Vec3d direction = mix(velocity, handDirection(player, tickDelta), catchBlend).normalize();
        double emergence = smooth((time - 6.0) / 12.0);
        double scale = 0.16 + 0.84 * emergence;
        scale += (0.68 - scale) * catchBlend;
        scale *= 1.0 + 0.035 * Math.sin(time * 0.42) * (1.0 - catchBlend);
        double spin = TAU * 1.28 * u * (1.0 - catchBlend) - 0.12 * catchBlend
                + Math.sin(time * 0.74) * 0.085 * (1.0 - catchBlend)
                + Math.sin(time * 2.4) * 0.025 * catchBlend * (1.0 - catchBlend);
        Pose pose = new Pose(origin, direction, spin);
        float bladeAlpha = (float) (alpha * (0.18 + 0.82 * emergence));
        drawSword(solid, pose, scale, bladeAlpha, true);
        drawSwordRunes(glow, pose, scale, bladeAlpha * 0.72f);

        double tether = portalOpen * portalClose * (1.0 - smooth((u - 0.72) / 0.28));
        if (tether > 0.01) drawSummonTether(glow, frame, summon.rift, origin, time, (float) (alpha * tether));
        if (u > 0.025 && u < 0.995) drawBladeWake(glow, frame, origin, direction, scale, u, time, bladeAlpha);

        if (u > 0.72) {
            Vec3d catchPoint = hand.add(0.0, 0.15, 0.0);
            double catchPulse = smooth((u - 0.72) / 0.28);
            drawGroundRing(glow, catchPoint, 0.45 + 2.2 * catchPulse,
                    0.20, (float) ((1.0 - catchPulse) * alpha * 0.82), time * 0.08, 195, 80, 255);
        }
    }

    private static Vec3d summonPath(Vec3d start, Vec3d hand, Vec3d right, double u) {
        double arc = Math.sin(Math.PI * u);
        double lateral = 4.8 * arc * Math.sin(TAU * 0.82 * u + 0.28);
        double vertical = 1.65 * arc * Math.sin(TAU * 0.58 * u + 0.45);
        return mix(start, hand, u).add(right.multiply(lateral)).add(0.0, vertical, 0.0);
    }

    private static void drawSummonTether(Mesh glow, AscensionRenderer.Frame frame, Vec3d rift,
                                         Vec3d blade, double time, float alpha) {
        Vec3d axis = blade.subtract(rift);
        if (axis.lengthSquared() < 0.16) return;
        Vec3d side = frame.camRight;
        Vec3d up = frame.camUp;
        for (int strand = 0; strand < 3; strand++) {
            Vec3d previous = rift;
            for (int step = 1; step <= 28; step++) {
                double u = step / 28.0;
                double angle = time * 0.18 + u * TAU * 1.7 + strand * TAU / 3.0;
                double radius = 0.12 + 0.38 * Math.sin(Math.PI * u);
                Vec3d next = mix(rift, blade, u)
                        .add(side.multiply(Math.cos(angle) * radius))
                        .add(up.multiply(Math.sin(angle) * radius));
                int red = strand == 0 ? 255 : 131;
                int green = strand == 1 ? 222 : 174;
                int blue = strand == 2 ? 255 : 233;
                line(glow, previous, next, 0.055, red, green, blue,
                        alpha * (float) (0.92 - 0.54 * u));
                previous = next;
            }
        }
    }

    private static void drawBladeWake(Mesh glow, AscensionRenderer.Frame frame, Vec3d origin,
                                      Vec3d direction, double scale, double progress, double time, float alpha) {
        double length = (2.0 + 4.0 * (1.0 - progress)) * scale;
        Vec3d tip = origin.add(direction.multiply(2.7 * scale));
        Vec3d tail = origin.subtract(direction.multiply(length));
        Vec3d side = frame.camRight;
        Vec3d up = frame.camUp;
        line(glow, tip, tail, 0.16, 255, 193, 99, alpha * 0.78f);
        line(glow, tip.add(side.multiply(0.11)), tail.add(side.multiply(0.48)),
                0.075, 178, 91, 255, alpha * 0.78f);
        line(glow, tip.add(up.multiply(0.08)), tail.add(up.multiply(-0.36)),
                0.045, 219, 243, 255, alpha * 0.86f);
        double flutter = 0.12 * Math.sin(time * 0.7);
        for (int i = 0; i < 3; i++) {
            double u = (i + 1.0) / 4.0;
            Vec3d spark = mix(tip, tail, u).add(side.multiply(flutter * (i - 1))).add(up.multiply(0.10 * Math.sin(time + i)));
            line(glow, spark, spark.add(side.multiply(0.32)).add(up.multiply(0.24)),
                    0.05, 255, 228, 165, alpha * 0.66f);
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
        drawEmperorBlade(solid, glow, target, time, alpha);
        double impactAge = time - EmperorSwordTimeline.SKILL_IMPACT;
        if (impactAge >= 0.0) {
            double shockAlpha = alpha * (1.0 - smooth(impactAge / 45.0));
            drawGroundRing(glow, target.add(0.0, 0.18, 0.0), 2.0 + 27.0 * smooth(impactAge / 38.0),
                    0.6 + 1.2 * (1.0 - smooth(impactAge / 38.0)), (float) shockAlpha, time * 0.03, 255, 172, 67);
            drawGroundRing(glow, target.add(0.0, 0.22, 0.0), 1.0 + 21.0 * smooth(impactAge / 34.0),
                    0.35, (float) (shockAlpha * 0.7), -time * 0.025, 177, 38, 255);
            drawImpactSigil(glow, target, impactAge, time, (float) shockAlpha);
            drawDragonCoils(solid, glow, target, time, alpha);
        }
    }

    /** The central emperor blade leads the nine orbiting swords down from the dimensional rift. */
    private static void drawEmperorBlade(Mesh solid, Mesh glow, Vec3d target, double time, float alpha) {
        double age = time - EmperorSwordTimeline.SKILL_CORE_START;
        if (age < 0.0) return;

        double progress = keyProgress(age, EmperorSwordTimeline.CORE_FALL_KEYS,
                EmperorSwordTimeline.SKILL_CORE_FLIGHT);
        double orbit = (1.0 - progress) * 5.2;
        double spiral = progress * TAU * 0.8;
        Vec3d position = target.add(Math.cos(spiral) * orbit,
                60.0 + (3.1 - 60.0) * progress,
                Math.sin(spiral) * orbit);
        Vec3d direction = new Vec3d(Math.cos(spiral) * 0.07, -1.0,
                Math.sin(spiral) * 0.07).normalize();

        Pose pose = new Pose(position, direction, spiral * 0.35 + Math.sin(time * 0.12) * 0.035);
        float bladeAlpha = alpha * (float) (age < EmperorSwordTimeline.SKILL_CORE_FLIGHT + 14
                ? 1.0 : 1.0 - smooth((age - EmperorSwordTimeline.SKILL_CORE_FLIGHT - 14) / 18.0));
        drawSword(solid, pose, 2.65, bladeAlpha, true);
        drawSwordRunes(glow, pose, 2.65, bladeAlpha * 0.76f);

        if (progress < 0.995) {
            Vec3d tip = position.add(direction.multiply(8.75));
            Vec3d tail = position.subtract(direction.multiply(13.0));
            line(glow, tip, tail, 0.95, 255, 190, 92, bladeAlpha * 0.74f);
            line(glow, tip.add(0.16, 0.0, 0.0), tail.add(0.48, 0.0, 0.0),
                    0.38, 184, 72, 255, bladeAlpha * 0.82f);
            line(glow, tip.subtract(0.16, 0.0, 0.0), tail.subtract(0.48, 0.0, 0.0),
                    0.16, 224, 241, 255, bladeAlpha * 0.92f);
            double halo = 0.62 + 0.18 * Math.sin(time * 0.36);
            drawGroundRing(glow, position.subtract(direction.multiply(2.0)),
                    halo, 0.13, bladeAlpha * 0.68f, spiral, 255, 216, 141);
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
                double trail = 2.4 + 2.8 * (1.0 - u);
                Vec3d tail = tip.add(0.0, trail, 0.0);
                line(glow, tip, tail, 0.20, 255, 204, 107, swordAlpha * 0.82f);
                line(glow, tip.add(radial.multiply(0.12)), tail.add(radial.multiply(0.46)),
                        0.11, 192, 69, 255, swordAlpha * 0.72f);
                line(glow, tip.subtract(radial.multiply(0.12)), tail.subtract(radial.multiply(0.46)),
                        0.055, 229, 238, 255, swordAlpha * 0.78f);
                if (stepSpark(age, i)) {
                    Vec3d spark = mix(tip, tail, 0.35 + 0.3 * Math.sin(time * 0.22 + i));
                    line(glow, spark, spark.add(radial.multiply(0.65)).add(0.0, 0.55, 0.0),
                            0.07, 255, 229, 160, swordAlpha * 0.8f);
                }
            }
        }
    }

    private static boolean stepSpark(double age, int index) {
        return ((int) (age * 3.0 + index * 7.0) & 3) == 0;
    }

    private static void drawDragonCoils(Mesh solid, Mesh glow, Vec3d center, double time, float alpha) {
        double age = time - EmperorSwordTimeline.SKILL_IMPACT;
        double growth = smooth(age / 26.0);
        double fade = 1.0 - smooth((age - 28.0) / 30.0);
        if (growth <= 0.001 || fade <= 0.001) return;
        for (int dragon = 0; dragon < 9; dragon++) {
            double phase = dragon * TAU / 9.0;
            Vec3d previous = dragonPoint(center, phase, 0.0, growth, time);
            boolean golden = dragon % 2 == 0;
            int cr = golden ? GOLD_R : ABYSS_R;
            int cg = golden ? GOLD_G : ABYSS_G;
            int cb = golden ? GOLD_B : ABYSS_B;
            for (int step = 1; step <= 32; step++) {
                double u = step / 32.0;
                Vec3d next = dragonPoint(center, phase, u, growth, time);
                float localAlpha = (float) (alpha * fade * (0.78 - 0.35 * u));
                double width = (0.20 + 0.18 * Math.sin(u * Math.PI) + 0.12 * u * u) * growth;
                dragonBodySegment(solid, previous, next, width, localAlpha, cr, cg, cb, step);
                if (step % 2 == 0) {
                    line(glow, previous, next, width * 0.30, 255, 230, 182, localAlpha * 0.82f);
                }
                if (step % 3 == 0) {
                    Vec3d radial = new Vec3d(next.x - center.x, 0.0, next.z - center.z).normalize();
                    Vec3d spineRoot = next.add(radial.multiply(width * 0.72));
                    Vec3d spineTip = spineRoot.add(radial.multiply(width * 0.55)).add(0.0, width * 1.45, 0.0);
                    triangle(solid, previous, next, spineTip, cr, cg, cb, localAlpha * 0.92f);
                    line(glow, spineRoot, spineTip, width * 0.22, 255, 223, 152, localAlpha);
                }
                previous = next;
            }
            Vec3d head = dragonPoint(center, phase, 1.0, growth, time);
            Vec3d neck = dragonPoint(center, phase, 0.96, growth, time);
            drawDragonHead(solid, glow, head, head.subtract(neck).normalize(), 0.72 * growth,
                    alpha * (float) (fade * Math.min(1.0, growth * 3.0)), golden);
        }
    }

    private static void dragonBodySegment(Mesh mesh, Vec3d from, Vec3d to, double radius, float alpha,
                                          int red, int green, int blue, int step) {
        Vec3d tangent = to.subtract(from).normalize();
        Vec3d reference = Math.abs(tangent.y) < 0.88 ? new Vec3d(0.0, 1.0, 0.0) : new Vec3d(1.0, 0.0, 0.0);
        Vec3d side = tangent.crossProduct(reference).normalize();
        Vec3d up = tangent.crossProduct(side).normalize();
        int sides = 6;
        for (int face = 0; face < sides; face++) {
            double a0 = face * TAU / sides;
            double a1 = (face + 1) * TAU / sides;
            Vec3d r0 = side.multiply(Math.cos(a0) * radius).add(up.multiply(Math.sin(a0) * radius));
            Vec3d r1 = side.multiply(Math.cos(a1) * radius).add(up.multiply(Math.sin(a1) * radius));
            int shade = (face + step) % 3 == 0 ? 26 : (face + step) % 3 == 1 ? 0 : -22;
            quad(mesh, from.add(r0), from.add(r1), to.add(r1), to.add(r0),
                    clampColor(red + shade), clampColor(green + shade), clampColor(blue + shade), alpha);
        }
    }

    private static int clampColor(int color) {
        return Math.max(0, Math.min(255, color));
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
        // Fine calibration marks, diamond seals, and a rotating double helix make the portal read as a gate.
        for (int i = 0; i < 32; i++) {
            double angle = spin * (i % 2 == 0 ? 1.0 : -0.72) + i * TAU / 32.0;
            Vec3d radial = right.multiply(Math.cos(angle)).add(up.multiply(Math.sin(angle))).normalize();
            Vec3d root = center.add(right.multiply(Math.cos(angle) * radiusX * 1.03))
                    .add(up.multiply(Math.sin(angle) * radiusY * 1.03));
            double length = i % 4 == 0 ? 0.43 : 0.19;
            Vec3d end = root.add(radial.multiply(length));
            line(glow, root, end, i % 4 == 0 ? 0.075 : 0.042,
                    i % 4 == 0 ? 255 : 194, i % 4 == 0 ? 224 : 150, i % 4 == 0 ? 150 : 255, alpha * 0.74f);
            if (i % 8 == 0) {
                Vec3d diamond = root.add(radial.multiply(length + 0.12));
                Vec3d tangent = right.multiply(-Math.sin(angle)).add(up.multiply(Math.cos(angle))).normalize().multiply(0.16);
                triangle(glow, diamond.add(tangent), diamond.add(radial.multiply(0.20)), diamond.subtract(tangent),
                        255, 225, 164, alpha * 0.92f);
                triangle(glow, diamond.add(tangent), diamond.subtract(radial.multiply(0.12)), diamond.subtract(tangent),
                        193, 90, 255, alpha * 0.68f);
            }
        }
        for (int strand = 0; strand < 2; strand++) {
            Vec3d previous = center;
            for (int step = 1; step <= 42; step++) {
                double u = step / 42.0;
                double angle = spin * (strand == 0 ? 1.0 : -1.0) + u * TAU * 2.15 + strand * Math.PI;
                double radius = u * 0.78;
                Vec3d next = center.add(right.multiply(Math.cos(angle) * radiusX * radius))
                        .add(up.multiply(Math.sin(angle) * radiusY * radius));
                line(glow, previous, next, 0.045 + 0.06 * (1.0 - u),
                        strand == 0 ? 255 : 177, strand == 0 ? 211 : 76, strand == 0 ? 132 : 255,
                        alpha * (float) (0.88 - 0.48 * u));
                previous = next;
            }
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
        lineLocal(mesh, pose, scale, -0.075, 1.05, 0.044, -0.028, 3.13, 0.018,
                255, 222, 157, alpha * 0.82f, 0.025);
        lineLocal(mesh, pose, scale, 0.075, 1.05, 0.044, 0.028, 3.13, 0.018,
                131, 207, 255, alpha * 0.78f, 0.022);
        // Recessed fuller and raised spine catch light along both edges of the blade.
        lineLocal(mesh, pose, scale, 0.0, 0.90, -0.047, 0.0, 3.10, -0.009,
                190, 95, 255, alpha * 0.68f, 0.018);
        box(mesh, pose, scale, -0.086, 0.08, -0.075, 0.086, 0.70, 0.075, 31, 21, 45, alpha);
        cylinderY(mesh, pose, scale, 0.10, 0.67, 0.095, 10, 138, 89, 51, alpha);
        for (int i = 0; i < 6; i++) {
            double y = 0.16 + i * 0.078;
            lineLocal(mesh, pose, scale, -0.076, y, -0.075, 0.076, y + 0.06, 0.075,
                    229, 169, 89, alpha * 0.9f, 0.012);
        }
        // Swept dragon-wing guard with beveled gold edges and a raised central jewel.
        box(mesh, pose, scale, -0.48, 0.65, -0.105, 0.48, 0.79, 0.105, 91, 48, 124, alpha);
        triangle(mesh, pose.point(-0.36, 0.72, 0.06, scale), pose.point(-0.78, 0.93, 0.03, scale),
                pose.point(-0.59, 0.54, 0.02, scale), 119, 57, 163, alpha);
        triangle(mesh, pose.point(0.36, 0.72, 0.06, scale), pose.point(0.78, 0.93, 0.03, scale),
                pose.point(0.59, 0.54, 0.02, scale), 119, 57, 163, alpha);
        triangle(mesh, pose.point(-0.36, 0.72, -0.06, scale), pose.point(-0.78, 0.93, -0.03, scale),
                pose.point(-0.59, 0.54, -0.02, scale), 58, 34, 89, alpha);
        triangle(mesh, pose.point(0.36, 0.72, -0.06, scale), pose.point(0.78, 0.93, -0.03, scale),
                pose.point(0.59, 0.54, -0.02, scale), 58, 34, 89, alpha);
        lineLocal(mesh, pose, scale, -0.42, 0.75, 0.10, -0.77, 0.94, 0.035,
                255, 201, 112, alpha, 0.035);
        lineLocal(mesh, pose, scale, 0.42, 0.75, 0.10, 0.77, 0.94, 0.035,
                255, 201, 112, alpha, 0.035);
        crystal(mesh, pose, scale, 0.0, 0.82, 0.0, 0.17, 227, 72, 255, alpha);
        crystal(mesh, pose, scale, -0.57, 0.55, 0.0, 0.08, 255, 194, 91, alpha);
        crystal(mesh, pose, scale, 0.57, 0.55, 0.0, 0.08, 255, 194, 91, alpha);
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
        for (int i = 0; i < 8; i++) {
            double y = 0.98 + i * 0.27;
            double x = 0.105 * Math.sin(i * 2.1);
            float runeAlpha = alpha * (i % 2 == 0 ? 1.0f : 0.72f);
            lineLocal(mesh, pose, scale, x - 0.065, y, 0.057, x + 0.065, y + 0.07, 0.057,
                    i % 2 == 0 ? 255 : 194, 119, 255, runeAlpha, 0.025);
            lineLocal(mesh, pose, scale, x + 0.035, y + 0.035, 0.06, x - 0.025, y + 0.15, 0.06,
                    255, 217, 147, runeAlpha * 0.86f, 0.018);
            if (i % 2 == 0) {
                triangle(mesh, pose.point(x, y + 0.18, 0.061, scale),
                        pose.point(x - 0.045, y + 0.12, 0.061, scale),
                        pose.point(x + 0.045, y + 0.12, 0.061, scale), 174, 93, 255, runeAlpha * 0.8f);
            }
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

    private static void drawImpactSigil(Mesh mesh, Vec3d center, double age, double time, float alpha) {
        double grow = smooth(age / 30.0);
        double fade = 1.0 - smooth((age - 34.0) / 27.0);
        if (grow <= 0.001 || fade <= 0.001) return;
        float ink = alpha * (float) fade;
        double radius = 4.0 + 17.5 * grow;
        Vec3d ground = center.add(0.0, 0.28, 0.0);
        drawGroundRing(mesh, ground, radius, 0.085, ink * 0.86f, time * 0.018, 255, 211, 137);
        drawGroundRing(mesh, ground, radius * 0.79, 0.055, ink * 0.58f, -time * 0.026, 192, 91, 255);
        drawGroundRing(mesh, ground, radius * 0.46, 0.07, ink * 0.46f, time * 0.036, 246, 178, 255);

        for (int i = 0; i < 36; i++) {
            double angle = i * TAU / 36.0 + time * 0.012;
            Vec3d radial = new Vec3d(Math.cos(angle), 0.0, Math.sin(angle));
            Vec3d tangent = new Vec3d(-Math.sin(angle), 0.0, Math.cos(angle));
            double r = radius * (i % 3 == 0 ? 0.91 : 0.72);
            Vec3d anchor = ground.add(radial.multiply(r));
            double mark = 0.25 + (i % 3 == 0 ? 0.24 : 0.0);
            Vec3d a = anchor.add(tangent.multiply(-mark * 0.5));
            Vec3d b = anchor.add(radial.multiply(mark * 0.82));
            Vec3d c = b.add(tangent.multiply(mark * 0.72));
            Vec3d d = anchor.add(tangent.multiply(mark * 0.5));
            int red = i % 2 == 0 ? 255 : 190;
            int green = i % 2 == 0 ? 211 : 104;
            int blue = i % 2 == 0 ? 135 : 255;
            line(mesh, a, b, 0.045, red, green, blue, ink * 0.82f);
            line(mesh, b, c, 0.04, red, green, blue, ink * 0.72f);
            line(mesh, c, d, 0.04, red, green, blue, ink * 0.72f);
            if (i % 4 == 0) {
                Vec3d tip = anchor.add(radial.multiply(0.74));
                Vec3d left = anchor.add(tangent.multiply(-0.18));
                Vec3d right = anchor.add(tangent.multiply(0.18));
                triangle(mesh, left, tip, right, 255, 194, 105, ink * 0.42f);
            }
        }
        double flash = 1.0 - smooth(age / 8.0);
        if (flash > 0.001) {
            for (int i = 0; i < 18; i++) {
                double angle = i * TAU / 18.0 - time * 0.04;
                Vec3d radial = new Vec3d(Math.cos(angle), 0.0, Math.sin(angle));
                Vec3d tangent = new Vec3d(-Math.sin(angle), 0.0, Math.cos(angle));
                Vec3d tip = ground.add(radial.multiply(6.0 + 12.0 * grow));
                triangle(mesh, ground.add(radial.multiply(1.2)).add(tangent.multiply(0.42)), tip,
                        ground.add(radial.multiply(1.2)).subtract(tangent.multiply(0.42)),
                        255, 190, 112, ink * (float) flash * 0.16f);
            }
        }
    }

    private static void drawDragonHead(Mesh solid, Mesh glow, Vec3d center, Vec3d direction,
                                       double size, float alpha, boolean golden) {
        Vec3d forward = direction.lengthSquared() < 1.0e-5 ? new Vec3d(0.0, 1.0, 0.0) : direction.normalize();
        Vec3d reference = Math.abs(forward.y) > 0.92 ? new Vec3d(1.0, 0.0, 0.0) : new Vec3d(0.0, 1.0, 0.0);
        Vec3d side = forward.crossProduct(reference).normalize();
        Vec3d up = side.crossProduct(forward).normalize();
        Vec3d crown = center.add(up.multiply(size * 0.48));
        Vec3d jaw = center.subtract(up.multiply(size * 0.28));
        Vec3d snout = center.add(forward.multiply(size * 1.05));
        Vec3d nose = center.add(forward.multiply(size * 1.46)).subtract(up.multiply(size * 0.06));
        Vec3d left = center.add(side.multiply(size * 0.46));
        Vec3d right = center.subtract(side.multiply(size * 0.46));
        int red = golden ? 255 : 193, green = golden ? 201 : 113, blue = golden ? 126 : 255;

        // Faceted skull, cheek plates, elongated muzzle, and lower jaw form a volumetric dragon head.
        triangle(solid, nose, left, crown, red, green, blue, alpha);
        triangle(solid, nose, crown, right, clampColor(red - 24), clampColor(green - 38), blue, alpha);
        triangle(solid, left, jaw, nose, clampColor(red - 48), clampColor(green - 55), clampColor(blue - 18), alpha);
        triangle(solid, jaw, right, nose, clampColor(red - 65), clampColor(green - 70), blue, alpha);
        triangle(solid, left, center.add(up.multiply(size * 0.15)), crown,
                clampColor(red - 35), clampColor(green - 48), blue, alpha);
        triangle(solid, center.add(up.multiply(size * 0.15)), right, crown,
                red, clampColor(green - 18), blue, alpha);

        for (int sign : new int[]{-1, 1}) {
            Vec3d flank = center.add(side.multiply(size * 0.31 * sign)).add(up.multiply(size * 0.10));
            Vec3d eye = flank.add(forward.multiply(size * 0.42)).add(up.multiply(size * 0.02));
            Vec3d hornBase = center.add(side.multiply(size * 0.26 * sign)).add(up.multiply(size * 0.38));
            Vec3d hornTip = hornBase.subtract(forward.multiply(size * 0.55))
                    .add(side.multiply(size * 0.42 * sign)).add(up.multiply(size * 0.64));
            Vec3d whisker = nose.add(side.multiply(size * 0.80 * sign)).add(up.multiply(size * 0.12));
            triangle(glow, eye.add(up.multiply(size * 0.06)), eye.subtract(up.multiply(size * 0.06)),
                    eye.add(side.multiply(size * 0.06 * sign)), 255, 239, 190, alpha);
            triangle(solid, hornBase, hornTip, flank, golden ? 255 : 176, golden ? 222 : 133, 255, alpha);
            line(glow, hornBase, hornTip, 0.07, 255, 217, 145, alpha * 0.92f);
            line(glow, flank, whisker, 0.045, red, green, blue, alpha * 0.84f);
        }
        line(glow, jaw, nose, 0.045, 255, 231, 178, alpha * 0.88f);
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
                double span = t1 - t0;
                double k = (u - t0) / span;
                double slope0 = i == 2 ? 0.0 : (v1 - keys[i - 3]) / (t1 - keys[i - 4]);
                double slope1 = i + 2 >= keys.length ? 0.0 : (keys[i + 3] - v0) / (keys[i + 2] - t0);
                double k2 = k * k, k3 = k2 * k;
                double value = (2.0 * k3 - 3.0 * k2 + 1.0) * v0
                        + (k3 - 2.0 * k2 + k) * span * slope0
                        + (-2.0 * k3 + 3.0 * k2) * v1
                        + (k3 - k2) * span * slope1;
                return Math.max(v0, Math.min(v1, value));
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
