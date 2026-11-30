package dev.ascension.rings.client.sword;

import dev.ascension.rings.EmperorSwordTimeline;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;

/** Client timeline for the 3D emperor sword. All animation is interpolated from ticks + tickDelta. */
public final class EmperorSwordState {
    public static final class Summon {
        public final UUID player;
        public final Vec3d rift;
        public int ticks;

        Summon(UUID player, Vec3d rift) {
            this.player = player;
            this.rift = rift;
        }
    }

    public static final class Skill {
        public final UUID player;
        public final Vec3d target;
        public int ticks;
        public int endAt = -1;

        Skill(UUID player, Vec3d target) {
            this.player = player;
            this.target = target;
        }
    }

    public static final Map<UUID, Summon> SUMMONING = new HashMap<>();
    public static final Map<UUID, Skill> SKILLS = new HashMap<>();
    public static final Set<UUID> DRAWN = new HashSet<>();
    private static final Random RNG = new Random();

    private EmperorSwordState() {}

    public static void summonStart(UUID id, Vec3d rift) {
        DRAWN.remove(id);
        SUMMONING.put(id, new Summon(id, rift));
    }

    public static void equipped(UUID id) {
        SUMMONING.remove(id);
        DRAWN.add(id);
    }

    public static void holster(UUID id) {
        SUMMONING.remove(id);
        DRAWN.remove(id);
        SKILLS.remove(id);
    }

    public static void skillStart(UUID id, Vec3d target) {
        SKILLS.put(id, new Skill(id, target));
    }

    public static void skillEnd(UUID id) {
        Skill skill = SKILLS.get(id);
        if (skill != null && skill.endAt < 0) skill.endAt = skill.ticks;
    }

    public static void clear() {
        SUMMONING.clear();
        SKILLS.clear();
        DRAWN.clear();
    }

    public static boolean isLocalBusy() {
        MinecraftClient mc = MinecraftClient.getInstance();
        if (mc.player == null) return false;
        UUID id = mc.player.getUuid();
        return SUMMONING.containsKey(id) || SKILLS.containsKey(id);
    }

    public static boolean isLocalDrawn() {
        MinecraftClient mc = MinecraftClient.getInstance();
        return mc.player != null && DRAWN.contains(mc.player.getUuid());
    }

    public static void tick(MinecraftClient mc) {
        ClientWorld world = mc.world;
        if (world == null) {
            clear();
            return;
        }

        Iterator<Summon> summons = SUMMONING.values().iterator();
        while (summons.hasNext()) {
            Summon summon = summons.next();
            summon.ticks++;
            if (summon.ticks < EmperorSwordTimeline.SUMMON_TICKS && summon.ticks % 2 == 0) {
                world.addParticle(ParticleTypes.PORTAL,
                        summon.rift.x + (RNG.nextDouble() - 0.5) * 3.0,
                        summon.rift.y + (RNG.nextDouble() - 0.5) * 1.2,
                        summon.rift.z + (RNG.nextDouble() - 0.5) * 3.0,
                        0.0, -0.15, 0.0);
            }
            if (summon.ticks > EmperorSwordTimeline.SUMMON_TICKS + 30) {
                DRAWN.add(summon.player);
                summons.remove();
            }
        }

        Iterator<Skill> skills = SKILLS.values().iterator();
        while (skills.hasNext()) {
            Skill skill = skills.next();
            skill.ticks++;
            if (skill.ticks > 0 && skill.ticks < EmperorSwordTimeline.SKILL_IMPACT && skill.ticks % 2 == 0) {
                double angle = RNG.nextDouble() * Math.PI * 2.0;
                double radius = 3.0 + RNG.nextDouble() * 10.0;
                world.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                        skill.target.x + Math.cos(angle) * radius,
                        skill.target.y + 48.0 + RNG.nextDouble() * 8.0,
                        skill.target.z + Math.sin(angle) * radius,
                        0.0, -0.35, 0.0);
            }
            if (skill.ticks >= EmperorSwordTimeline.SKILL_IMPACT && skill.ticks % 2 == 0
                    && skill.ticks <= EmperorSwordTimeline.SKILL_TRAIL_END) {
                double angle = RNG.nextDouble() * Math.PI * 2.0;
                double radius = 2.0 + RNG.nextDouble() * 20.0;
                world.addParticle(ParticleTypes.SOUL_FIRE_FLAME,
                        skill.target.x + Math.cos(angle) * radius,
                        skill.target.y + 0.4 + RNG.nextDouble() * 4.0,
                        skill.target.z + Math.sin(angle) * radius,
                        Math.cos(angle) * 0.12, 0.12, Math.sin(angle) * 0.12);
                if (skill.ticks % 4 == 0) {
                    double smokeAngle = RNG.nextDouble() * Math.PI * 2.0;
                    double smokeRadius = 4.0 + RNG.nextDouble() * 18.0;
                    world.addParticle(ParticleTypes.LARGE_SMOKE,
                            skill.target.x + Math.cos(smokeAngle) * smokeRadius,
                            skill.target.y + 0.35,
                            skill.target.z + Math.sin(smokeAngle) * smokeRadius,
                            Math.cos(smokeAngle) * 0.025, 0.16 + RNG.nextDouble() * 0.10,
                            Math.sin(smokeAngle) * 0.025);
                }
            }
            if (skill.endAt >= 0 && skill.ticks - skill.endAt > 14) skills.remove();
            else if (skill.endAt < 0 && skill.ticks > EmperorSwordTimeline.SKILL_END + 30) skills.remove();
        }
    }
}
