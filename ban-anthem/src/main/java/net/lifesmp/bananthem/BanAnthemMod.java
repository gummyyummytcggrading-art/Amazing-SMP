package net.lifesmp.bananthem;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.commands.Commands;
import net.minecraft.network.protocol.game.ClientboundStopSoundPacket;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.server.permissions.Permissions;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.Registry;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class BanAnthemMod implements ModInitializer {
    private static final ResourceLocation SOUND_ID = Identifier.fromNamespaceAndPath("lifesmp_ban_anthem", "ban_anthem");
    private static final SoundEvent BAN_ANTHEM = SoundEvent.createVariableRangeEvent(SOUND_ID);
    private static final long REPLAY_INTERVAL_TICKS = 2270L;
    private static final Map<UUID, Long> NEXT_PLAY_TICK = new ConcurrentHashMap<>();

    @Override
    public void onInitialize() {
        Registry.register(BuiltInRegistries.SOUND_EVENT, SOUND_ID, BAN_ANTHEM);

        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(Commands.literal("bananthem")
                .requires(source -> source.permissions().hasPermission(Permissions.COMMANDS_MODERATOR))
                .then(Commands.literal("stopall")
                    .executes(context -> {
                        stopAll(context.getSource().getServer());
                        context.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.literal("Stopped the ban anthem for everyone."), true);
                        return 1;
                    }))
                .then(Commands.literal("stop")
                    .then(Commands.argument("player", StringArgumentType.word())
                        .executes(context -> {
                            String name = StringArgumentType.getString(context, "player");
                            ServerPlayer target = context.getSource().getServer().getPlayerList().getPlayerByName(name);
                            if (target == null) {
                                context.getSource().sendFailure(net.minecraft.network.chat.Component.literal("That player is not online."));
                                return 0;
                            }
                            stop(target);
                            context.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.literal("Stopped the ban anthem for " + target.getGameProfile().name() + "."), true);
                            return 1;
                        })))
                .then(Commands.argument("player", StringArgumentType.word())
                    .executes(context -> {
                        String name = StringArgumentType.getString(context, "player");
                        ServerPlayer target = context.getSource().getServer().getPlayerList().getPlayerByName(name);
                        if (target == null) {
                            context.getSource().sendFailure(net.minecraft.network.chat.Component.literal("That player is not online."));
                            return 0;
                        }
                        NEXT_PLAY_TICK.put(target.getUUID(), (long) context.getSource().getServer().getTickCount());
                        play(target);
                        context.getSource().sendSuccess(() -> net.minecraft.network.chat.Component.literal("Playing the LifeSMP ban anthem for " + target.getGameProfile().getName() + " until stopped."), true);
                        return 1;
                    }))
            );
        });

        ServerTickEvents.END_SERVER_TICK.register(server -> {
            long now = server.getTickCount();
            NEXT_PLAY_TICK.forEach((uuid, nextTick) -> {
                if (now >= nextTick) {
                    ServerPlayer player = server.getPlayerList().getPlayer(uuid);
                    if (player == null) {
                        NEXT_PLAY_TICK.remove(uuid);
                    } else {
                        play(player);
                        NEXT_PLAY_TICK.put(uuid, now + REPLAY_INTERVAL_TICKS);
                    }
                }
            });
        });
    }

    private static void play(ServerPlayer player) {
        player.playSound(BAN_ANTHEM, 1.0F, 1.0F);
    }

    private static void stop(ServerPlayer player) {
        NEXT_PLAY_TICK.remove(player.getUUID());
        player.connection.send(new ClientboundStopSoundPacket(SOUND_ID, SoundSource.MASTER));
    }

    private static void stopAll(MinecraftServer server) {
        for (UUID uuid : NEXT_PLAY_TICK.keySet()) {
            ServerPlayer player = server.getPlayerList().getPlayer(uuid);
            if (player != null) {
                player.connection.send(new ClientboundStopSoundPacket(SOUND_ID, SoundSource.MASTER));
            }
        }
        NEXT_PLAY_TICK.clear();
    }
}
