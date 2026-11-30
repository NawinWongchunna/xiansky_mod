package dev.ascension.rings.ability;

import dev.ascension.rings.DragonGateTimeline;
import dev.ascension.rings.network.Net;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.PlayerLookup;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.entity.LivingEntity;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.Heightmap;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Server-authoritative logic for X: Ninefold Rift, a non-terrain-destroying dragon crosscut. */
public final class DragonGateServer {
    private static final class Run {
        int ticks;
        boolean hit;
        final Vec3d origin;
        final Vec3d target;

        Run(Vec3d origin, Vec3d target) {
            this.origin = origin;
            this.target = target;
        }
    }

    private static final Map<UUID, Run> ACTIVE = new HashMap<>();
    private static final Map<UUID, Long> COOLDOWNS = new HashMap<>();

    private DragonGateServer() {}

    public static boolean isActive(UUID player) {
        return ACTIVE.containsKey(player);
    }

    public static void cast(ServerPlayerEntity player) {
        UUID id = player.getUuid();
        if (!EmperorSwordServer.isDrawn(id)) {
            player.sendMessage(Text.translatable("message.ascension_rings.blade_required")
                    .formatted(Formatting.GRAY), true);
            return;
        }
        if (!player.isAlive() || player.isSpectator() || ACTIVE.containsKey(id)
                || EmperorSwordServer.isBusy(id) || AscensionServer.isActive(id)
                || SwordServer.isActive(id) || YinYangServer.isActive(id)) return;

        ServerWorld world = player.getServerWorld();
        long now = world.getTime();
        Long until = COOLDOWNS.get(id);
        if (until != null && now < until) {
            player.sendMessage(Text.translatable("message.ascension_rings.cooldown", (until - now) / 20 + 1)
                    .formatted(Formatting.RED), true);
            return;
        }

        Vec3d origin = player.getPos().add(0.0, 1.0, 0.0);
        Vec3d target;
        HitResult hit = player.raycast(80.0, 1.0f, false);
        if (hit.getType() == HitResult.Type.BLOCK) {
            target = hit.getPos();
        } else {
            Vec3d look = player.getRotationVec(1.0f);
            double x = player.getX() + look.x * 36.0;
            double z = player.getZ() + look.z * 36.0;
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
            double y = world.isChunkLoaded(bx >> 4, bz >> 4)
                    ? world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, bx, bz)
                    : player.getY();
            target = new Vec3d(x, y, z);
        }

        ACTIVE.put(id, new Run(origin, target));
        PacketByteBuf packet = PacketByteBufs.create();
        packet.writeUuid(id);
        writeVec(packet, origin);
        writeVec(packet, target);
        Set<ServerPlayerEntity> recipients = new HashSet<>(PlayerLookup.around(world, origin, 160.0));
        recipients.addAll(PlayerLookup.around(world, target, 160.0));
        recipients.add(player);
        for (ServerPlayerEntity recipient : recipients) {
            ServerPlayNetworking.send(recipient, Net.DRAGON_GATE_START, packet);
        }
        world.playSound(null, origin.x, origin.y, origin.z,
                SoundEvents.ENTITY_WARDEN_SONIC_CHARGE, SoundCategory.PLAYERS, 3.2f, 0.85f);
    }

    public static void tick(MinecraftServer server) {
        Iterator<Map.Entry<UUID, Run>> iterator = ACTIVE.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Run> entry = iterator.next();
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(entry.getKey());
            if (player == null || !player.isAlive()) {
                if (player != null) sendNearby(player, entry.getValue().target, Net.DRAGON_GATE_END,
                        uuidPacket(entry.getKey()));
                iterator.remove();
                continue;
            }

            Run run = entry.getValue();
            run.ticks++;
            if (!run.hit && run.ticks >= DragonGateTimeline.IMPACT) {
                run.hit = true;
                impact(player.getServerWorld(), player, run.target);
            }
            if (run.ticks >= DragonGateTimeline.TOTAL) {
                COOLDOWNS.put(entry.getKey(), player.getServerWorld().getTime()
                        + DragonGateTimeline.COOLDOWN_TICKS);
                sendNearby(player, run.target, Net.DRAGON_GATE_END, uuidPacket(entry.getKey()));
                iterator.remove();
            }
        }
    }

    public static void onDisconnect(ServerPlayerEntity player) {
        ACTIVE.remove(player.getUuid());
    }

    private static void impact(ServerWorld world, ServerPlayerEntity caster, Vec3d center) {
        world.playSound(null, center.x, center.y, center.z,
                SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 5.0f, 0.82f);
        world.playSound(null, center.x, center.y, center.z,
                SoundEvents.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.PLAYERS, 4.0f, 1.25f);
        world.playSound(null, center.x, center.y, center.z,
                SoundEvents.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.PLAYERS, 5.0f, 0.9f);
        world.spawnParticles(ParticleTypes.SONIC_BOOM, center.x, center.y + 1.0, center.z, 1, 0, 0, 0, 0);
        world.spawnParticles(ParticleTypes.END_ROD, center.x, center.y + 2.0, center.z, 90, 6, 4, 6, 0.12);
        world.spawnParticles(ParticleTypes.PORTAL, center.x, center.y + 2.0, center.z, 120, 7, 4, 7, 0.22);
        world.spawnParticles(ParticleTypes.CLOUD, center.x, center.y + 0.4, center.z, 45, 5, 0.4, 5, 0.10);

        double radius = DragonGateTimeline.RADIUS;
        Box area = new Box(center.x - radius, center.y - radius, center.z - radius,
                center.x + radius, center.y + radius, center.z + radius);
        for (LivingEntity target : world.getEntitiesByClass(LivingEntity.class, area,
                entity -> entity.isAlive() && entity != caster)) {
            double dx = target.getX() - center.x;
            double dy = target.getY() + target.getHeight() * 0.5 - center.y;
            double dz = target.getZ() - center.z;
            double distanceSquared = dx * dx + dy * dy + dz * dz;
            if (distanceSquared > radius * radius) continue;
            target.damage(world.getDamageSources().indirectMagic(caster, caster), DragonGateTimeline.DAMAGE);
            double horizontal = dx * dx + dz * dz;
            if (horizontal > 1.0e-4) target.takeKnockback(1.25, -dx, -dz);
        }
    }

    private static void sendNearby(ServerPlayerEntity source, Vec3d center,
                                   net.minecraft.util.Identifier channel, PacketByteBuf packet) {
        Set<ServerPlayerEntity> recipients = new HashSet<>(PlayerLookup.around(source.getServerWorld(), center, 160.0));
        recipients.add(source);
        for (ServerPlayerEntity recipient : recipients) ServerPlayNetworking.send(recipient, channel, packet);
    }

    private static PacketByteBuf uuidPacket(UUID id) {
        PacketByteBuf packet = PacketByteBufs.create();
        packet.writeUuid(id);
        return packet;
    }

    private static void writeVec(PacketByteBuf packet, Vec3d value) {
        packet.writeDouble(value.x);
        packet.writeDouble(value.y);
        packet.writeDouble(value.z);
    }
}
