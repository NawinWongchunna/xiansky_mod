package dev.ascension.rings;

import dev.ascension.rings.ability.AscensionServer;
import dev.ascension.rings.ability.DragonGateServer;
import dev.ascension.rings.ability.EmperorSwordServer;
import dev.ascension.rings.ability.SwordServer;
import dev.ascension.rings.ability.YinYangServer;
import dev.ascension.rings.network.Net;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.server.command.CommandManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class AscensionMod implements ModInitializer {
    public static final String MOD_ID = "ascension_rings";
    public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

    @Override
    public void onInitialize() {
        AscensionConfig.load();
        ModSounds.init();

        ServerPlayNetworking.registerGlobalReceiver(Net.ACTIVATE,
                (server, player, handler, buf, responseSender) ->
                        server.execute(() -> {
                            if (!DragonGateServer.isActive(player.getUuid())) AscensionServer.start(player);
                        }));

        ServerPlayNetworking.registerGlobalReceiver(Net.SWORD_ACTIVATE,
                (server, player, handler, buf, responseSender) ->
                        server.execute(() -> {
                            if (!DragonGateServer.isActive(player.getUuid())) SwordServer.start(player);
                        }));

        ServerPlayNetworking.registerGlobalReceiver(Net.BLADE_DRAW,
                (server, player, handler, buf, responseSender) ->
                        server.execute(() -> EmperorSwordServer.pressSummon(player)));

        ServerPlayNetworking.registerGlobalReceiver(Net.NINE_DRAGON,
                (server, player, handler, buf, responseSender) ->
                        server.execute(() -> EmperorSwordServer.pressNineDragon(player)));

        ServerPlayNetworking.registerGlobalReceiver(Net.DRAGON_GATE,
                (server, player, handler, buf, responseSender) ->
                        server.execute(() -> DragonGateServer.cast(player)));

        ServerPlayNetworking.registerGlobalReceiver(Net.YY_ACTIVATE,
                (server, player, handler, buf, responseSender) ->
                        server.execute(() -> {
                            if (!DragonGateServer.isActive(player.getUuid())) YinYangServer.press(player);
                        }));

        ServerTickEvents.END_SERVER_TICK.register(AscensionServer::tick);
        ServerTickEvents.END_SERVER_TICK.register(YinYangServer::tick);
        ServerTickEvents.END_SERVER_TICK.register(SwordServer::tick);
        ServerTickEvents.END_SERVER_TICK.register(EmperorSwordServer::tick);
        ServerTickEvents.END_SERVER_TICK.register(DragonGateServer::tick);
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            AscensionServer.abort(handler.player);
            SwordServer.abort(handler.player);
            YinYangServer.abort(handler.player);
            EmperorSwordServer.onDisconnect(handler.player);
            DragonGateServer.onDisconnect(handler.player);
        });

        // /ascension  = ใช้สกิลโดยไม่ต้องกดปุ่ม (ไว้ทดสอบ)
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(CommandManager.literal("ascension").executes(ctx -> {
                    AscensionServer.start(ctx.getSource().getPlayerOrThrow());
                    return 1;
                })));

        // /voidblade = ใช้สกิล G โดยไม่ต้องกดปุ่ม (ไว้ทดสอบ)
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(CommandManager.literal("voidblade").requires(src -> src.hasPermissionLevel(2)).executes(ctx -> {
                    SwordServer.start(ctx.getSource().getPlayerOrThrow());
                    return 1;
                })));

        // /yinyang = สกิล J (เรียกครั้งแรก = เริ่ม, เรียกอีกครั้ง = สั่งโจมตีจุดที่เล็ง) ไว้ทดสอบ
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) ->
                dispatcher.register(CommandManager.literal("yinyang").requires(src -> src.hasPermissionLevel(2)).executes(ctx -> {
                    YinYangServer.press(ctx.getSource().getPlayerOrThrow());
                    return 1;
                })));

        LOGGER.info("Ascension Rings loaded");
    }
}
