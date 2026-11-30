package dev.ascension.rings.client.sword;

import dev.ascension.rings.DragonGateTimeline;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.util.math.Vec3d;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Client-side timeline and ambience particles for X: Ninefold Rift: Dragon Crosscut. */
public final class DragonGateState {
    public static final class Run {
        public final UUID player;
        public final Vec3d origin;
        public final Vec3d target;
        public int ticks;
        public int endAt = -1;

        Run(UUID player, Vec3d origin, Vec3d target) {
            this.player = player;
            this.origin = origin;
            this.target = target;
        }
    }

    public static final Map<UUID, Run> ACTIVE = new HashMap<>();
    private static final Random RANDOM = new Random();

    private DragonGateState() {}

    public static void start(UUID id, Vec3d origin, Vec3d target) {
        ACTIVE.put(id, new Run(id, origin, target));
    }

    public static void end(UUID id) {
        Run run = ACTIVE.get(id);
        if (run != null && run.endAt < 0) run.endAt = run.ticks;
    }

    public static void clear() {
        ACTIVE.clear();
    }

    public static boolean isLocalActive() {
        MinecraftClient client = MinecraftClient.getInstance();
        return client.player != null && ACTIVE.containsKey(client.player.getUuid());
    }

    public static void tick(MinecraftClient client) {
        ClientWorld world = client.world;
        if (world == null) {
            clear();
            return;
        }
        Iterator<Run> iterator = ACTIVE.values().iterator();
        while (iterator.hasNext()) {
            Run run = iterator.next();
            run.ticks++;
            double progress = DragonGateTimeline.pathProgress(run.ticks);
            if (run.ticks < DragonGateTimeline.IMPACT && run.ticks % 2 == 0) {
                for (int i = 0; i < 3; i++) {
                    double angle = RANDOM.nextDouble() * Math.PI * 2.0;
                    Vec3d point = run.origin.lerp(run.target, progress);
                    double radius = 2.0 + RANDOM.nextDouble() * 5.0;
                    world.addParticle(ParticleTypes.END_ROD,
                            point.x + Math.cos(angle) * radius,
                            point.y + 2.0 + RANDOM.nextDouble() * 4.0,
                            point.z + Math.sin(angle) * radius,
                            Math.cos(angle) * 0.05, 0.07, Math.sin(angle) * 0.05);
                }
            } else if (run.ticks >= DragonGateTimeline.IMPACT && run.ticks < DragonGateTimeline.IMPACT + 24) {
                for (int i = 0; i < 5; i++) {
                    double angle = RANDOM.nextDouble() * Math.PI * 2.0;
                    double radius = 3.0 + RANDOM.nextDouble() * 10.0;
                    world.addParticle(i % 2 == 0 ? ParticleTypes.END_ROD : ParticleTypes.PORTAL,
                            run.target.x + Math.cos(angle) * radius,
                            run.target.y + 0.5 + RANDOM.nextDouble() * 5.0,
                            run.target.z + Math.sin(angle) * radius,
                            Math.cos(angle) * 0.08, 0.10, Math.sin(angle) * 0.08);
                }
            }
            if (run.endAt >= 0 && run.ticks - run.endAt > 16) iterator.remove();
            else if (run.endAt < 0 && run.ticks > DragonGateTimeline.TOTAL + 30) iterator.remove();
        }
    }
}
