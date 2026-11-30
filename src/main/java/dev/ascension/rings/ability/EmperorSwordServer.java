package dev.ascension.rings.ability;

import dev.ascension.rings.AscensionMod;
import dev.ascension.rings.EmperorSwordTimeline;
import dev.ascension.rings.ability.DragonGateServer;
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

/** Server authority for drawing and using the Nine Dragon Emperor Sword. */
public final class EmperorSwordServer {
    private static final class SummonRun {
        int ticks;
        final Vec3d rift;
        SummonRun(Vec3d rift) { this.rift = rift; }
    }

    private static final class SkillRun {
        int ticks;
        boolean hit;
        final Vec3d target;
        SkillRun(Vec3d target) { this.target = target; }
    }

    private static final Map<UUID, SummonRun> SUMMONS = new HashMap<>();
    private static final Map<UUID, SkillRun> SKILLS = new HashMap<>();
    private static final Map<UUID, Long> COOLDOWNS = new HashMap<>();
    private static final Set<UUID> DRAWN = new HashSet<>();

    private EmperorSwordServer() {}

    public static boolean isDrawn(UUID player) {
        return DRAWN.contains(player);
    }

    public static boolean isBusy(UUID player) {
        return SKILLS.containsKey(player) || SUMMONS.containsKey(player);
    }

    public static void pressSummon(ServerPlayerEntity player) {
        UUID id = player.getUuid();
        if (SKILLS.containsKey(id) || SUMMONS.containsKey(id) || DragonGateServer.isActive(id)) return;
        if (DRAWN.remove(id)) {
            sendNearby(player, player.getPos(), Net.BLADE_HOLSTER, uuidPacket(id));
            return;
        }
        if (!player.isAlive() || player.isSpectator()
                || AscensionServer.isActive(id) || SwordServer.isActive(id) || YinYangServer.isActive(id)) return;

        Vec3d rift = player.getPos().add(0.0, 54.0, 0.0);
        SUMMONS.put(id, new SummonRun(rift));
        PacketByteBuf packet = PacketByteBufs.create();
        packet.writeUuid(id);
        writeVec(packet, rift);
        sendNearby(player, rift, Net.BLADE_SUMMON_START, packet);
        player.getServerWorld().playSound(null, rift.x, rift.y, rift.z,
                SoundEvents.ENTITY_ENDER_DRAGON_GROWL, SoundCategory.PLAYERS, 2.5f, 0.7f);
    }

    public static void pressNineDragon(ServerPlayerEntity player) {
        UUID id = player.getUuid();
        if (!DRAWN.contains(id)) {
            player.sendMessage(Text.translatable("message.ascension_rings.sword_not_drawn").formatted(Formatting.GRAY), true);
            return;
        }
        if (SKILLS.containsKey(id) || SUMMONS.containsKey(id) || DragonGateServer.isActive(id)
                || AscensionServer.isActive(id) || SwordServer.isActive(id) || YinYangServer.isActive(id)) return;
        ServerWorld world = player.getServerWorld();
        long now = world.getTime();
        Long until = COOLDOWNS.get(id);
        if (until != null && now < until) {
            player.sendMessage(Text.translatable("message.ascension_rings.cooldown", (until - now) / 20 + 1)
                    .formatted(Formatting.RED), true);
            return;
        }

        Vec3d target;
        HitResult hit = player.raycast(96.0, 1.0f, false);
        if (hit.getType() == HitResult.Type.BLOCK) {
            target = hit.getPos();
        } else {
            Vec3d look = player.getRotationVec(1.0f);
            double x = player.getX() + look.x * 48.0;
            double z = player.getZ() + look.z * 48.0;
            int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
            double y = world.isChunkLoaded(bx >> 4, bz >> 4)
                    ? world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, bx, bz)
                    : player.getY();
            target = new Vec3d(x, y, z);
        }

        SKILLS.put(id, new SkillRun(target));
        PacketByteBuf packet = PacketByteBufs.create();
        packet.writeUuid(id);
        writeVec(packet, target);
        Set<ServerPlayerEntity> recipients = new HashSet<>(PlayerLookup.around(world, player.getPos(), 192.0));
        recipients.addAll(PlayerLookup.around(world, target, 192.0));
        recipients.add(player);
        for (ServerPlayerEntity recipient : recipients) ServerPlayNetworking.send(recipient, Net.NINE_DRAGON_START, packet);
        world.playSound(null, player.getX(), player.getY(), player.getZ(),
                SoundEvents.ENTITY_WARDEN_SONIC_CHARGE, SoundCategory.PLAYERS, 4.0f, 0.55f);
    }

    public static void tick(MinecraftServer server) {
        Iterator<Map.Entry<UUID, SummonRun>> summons = SUMMONS.entrySet().iterator();
        while (summons.hasNext()) {
            Map.Entry<UUID, SummonRun> entry = summons.next();
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(entry.getKey());
            if (player == null || !player.isAlive()) {
                if (player != null) sendNearby(player, player.getPos(), Net.BLADE_HOLSTER,
                        uuidPacket(entry.getKey()));
                summons.remove();
                continue;
            }
            SummonRun run = entry.getValue();
            run.ticks++;
            if (run.ticks >= EmperorSwordTimeline.SUMMON_TICKS) {
                DRAWN.add(entry.getKey());
                sendNearby(player, player.getPos(), Net.BLADE_EQUIPPED,
                        uuidPacket(entry.getKey()));
                player.getServerWorld().playSound(null, player.getX(), player.getY(), player.getZ(),
                        SoundEvents.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.PLAYERS, 1.5f, 0.7f);
                summons.remove();
            }
        }

        Iterator<Map.Entry<UUID, SkillRun>> skills = SKILLS.entrySet().iterator();
        while (skills.hasNext()) {
            Map.Entry<UUID, SkillRun> entry = skills.next();
            ServerPlayerEntity player = server.getPlayerManager().getPlayer(entry.getKey());
            if (player == null || !player.isAlive()) {
                if (player != null) sendNearby(player, player.getPos(), Net.NINE_DRAGON_END,
                        uuidPacket(entry.getKey()));
                skills.remove();
                continue;
            }
            SkillRun run = entry.getValue();
            run.ticks++;
            if (!run.hit && run.ticks >= EmperorSwordTimeline.SKILL_IMPACT) {
                run.hit = true;
                impact(player.getServerWorld(), player, run.target);
            }
            if (run.ticks >= EmperorSwordTimeline.SKILL_END) {
                COOLDOWNS.put(entry.getKey(), player.getServerWorld().getTime() + EmperorSwordTimeline.COOLDOWN_TICKS);
                sendNearby(player, run.target, Net.NINE_DRAGON_END,
                        uuidPacket(entry.getKey()));
                skills.remove();
            }
        }
    }

    public static void onDisconnect(ServerPlayerEntity player) {
        UUID id = player.getUuid();
        SUMMONS.remove(id);
        SKILLS.remove(id);
        COOLDOWNS.remove(id);
        if (DRAWN.remove(id)) sendNearby(player, player.getPos(), Net.BLADE_HOLSTER, uuidPacket(id));
    }

    private static void impact(ServerWorld world, ServerPlayerEntity caster, Vec3d center) {
        world.playSound(null, center.x, center.y, center.z,
                SoundEvents.ENTITY_GENERIC_EXPLODE, SoundCategory.PLAYERS, 8.0f, 0.55f);
        world.playSound(null, center.x, center.y, center.z,
                SoundEvents.ENTITY_WARDEN_SONIC_BOOM, SoundCategory.PLAYERS, 7.0f, 0.7f);
        world.spawnParticles(ParticleTypes.SONIC_BOOM, center.x, center.y + 1.0, center.z, 1, 0, 0, 0, 0);
        world.spawnParticles(ParticleTypes.SOUL_FIRE_FLAME, center.x, center.y + 1.0, center.z, 90, 8, 2, 8, 0.08);
        world.spawnParticles(ParticleTypes.PORTAL, center.x, center.y + 2.0, center.z, 160, 12, 10, 12, 0.4);

        double radius = EmperorSwordTimeline.SKILL_RADIUS;
        Box area = new Box(center.x - radius, world.getBottomY(), center.z - radius,
                center.x + radius, world.getTopY(), center.z + radius);
        for (LivingEntity target : world.getEntitiesByClass(LivingEntity.class, area,
                entity -> entity.isAlive() && entity != caster)) {
            double dx = target.getX() - center.x;
            double dz = target.getZ() - center.z;
            double distanceSquared = dx * dx + dz * dz;
            if (distanceSquared > radius * radius) continue;
            target.damage(world.getDamageSources().indirectMagic(caster, caster), EmperorSwordTimeline.SKILL_DAMAGE);
            if (distanceSquared > 1.0e-4) target.takeKnockback(1.7, -dx, -dz);
        }
    }

    private static void sendNearby(ServerPlayerEntity source, Vec3d center,
                                   net.minecraft.util.Identifier channel, PacketByteBuf packet) {
        Set<ServerPlayerEntity> recipients = new HashSet<>(PlayerLookup.around(source.getServerWorld(), center, 192.0));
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



