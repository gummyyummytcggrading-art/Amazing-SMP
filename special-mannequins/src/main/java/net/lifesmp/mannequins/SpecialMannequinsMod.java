package net.lifesmp.mannequins;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.fabricmc.fabric.api.event.player.UseEntityCallback;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;

import java.util.UUID;

public final class SpecialMannequinsMod implements ModInitializer {
    private static final String MARKER = "lifesmp_special_mannequin";
    private static final String COMMAND_PREFIX = "lifesmp_command:";
    private static final String SELECTED_PREFIX = "lifesmp_selected:";

    @Override
    public void onInitialize() {
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            dispatcher.register(Commands.literal("lsm")
                .then(Commands.literal("mannequin")
                    .then(Commands.literal("summon")
                        .requires(source -> source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_MODERATOR))
                        .executes(context -> {
                            var source = context.getSource();
                            source.getServer().getCommands().performPrefixedCommand(
                                source,
                                "summon minecraft:mannequin ~ ~ ~ {Tags:[\""+MARKER+"\"]}"
                            );
                            source.sendSuccess(() -> Component.literal("Spawned a LifeSMP special mannequin. Hold a command block and right-click it to select it."), true);
                            return 1;
                        }))
                    .then(Commands.literal("set")
                        .requires(source -> source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_MODERATOR))
                        .then(Commands.argument("command", StringArgumentType.greedyString())
                            .executes(context -> setSelectedCommand(context.getSource().getPlayerOrException(), StringArgumentType.getString(context, "command")))))
                    .then(Commands.literal("clear")
                        .requires(source -> source.permissions().hasPermission(net.minecraft.server.permissions.Permissions.COMMANDS_MODERATOR))
                        .executes(context -> setSelectedCommand(context.getSource().getPlayerOrException(), "")))
                )
            );
        });

        UseEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClientSide() || !(player instanceof ServerPlayer serverPlayer)) {
                return InteractionResult.PASS;
            }
            if (!isSpecial(entity) || !serverPlayer.getItemInHand(hand).is(Items.COMMAND_BLOCK)) {
                return InteractionResult.PASS;
            }
            if (!isOperator(serverPlayer)) {
                serverPlayer.sendSystemMessage(Component.literal("Only operators can configure special mannequins."));
                return InteractionResult.FAIL;
            }

            clearSelection(serverPlayer);
            serverPlayer.addTag(SELECTED_PREFIX + entity.getUUID());
            serverPlayer.sendSystemMessage(Component.literal("Special mannequin selected. Run /lsm mannequin set <command> or /lsm mannequin clear."));
            return InteractionResult.SUCCESS;
        });

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hitResult) -> {
            if (world.isClientSide() || !(player instanceof ServerPlayer serverPlayer) || !isSpecial(entity)) {
                return InteractionResult.PASS;
            }
            String command = getCommand(entity);
            if (command == null || command.isBlank()) {
                serverPlayer.sendSystemMessage(Component.literal("This mannequin has no command assigned."));
                return InteractionResult.SUCCESS;
            }

            // Run with the clicker's own command source and permissions, not elevated server permissions.
            serverPlayer.getServer().getCommands().performPrefixedCommand(
                serverPlayer.createCommandSourceStack(),
                command.startsWith("/") ? command.substring(1) : command
            );
            return InteractionResult.SUCCESS;
        });
    }

    private static int setSelectedCommand(ServerPlayer player, String rawCommand) {
        Entity selected = getSelected(player);
        if (selected == null || !isSpecial(selected)) {
            player.sendSystemMessage(Component.literal("No special mannequin selected. Hold a command block and right-click one first."));
            return 0;
        }
        String command = rawCommand.startsWith("/") ? rawCommand.substring(1) : rawCommand;
        if (command.length() > 900) {
            player.sendSystemMessage(Component.literal("That command is too long (maximum 900 characters)."));
            return 0;
        }

        for (String tag : selected.getTags()) {
            if (tag.startsWith(COMMAND_PREFIX)) {
                selected.removeTag(tag);
            }
        }
        if (!command.isBlank()) {
            selected.addTag(COMMAND_PREFIX + command);
        }
        player.sendSystemMessage(Component.literal(command.isBlank()
            ? "Cleared the mannequin command."
            : "Saved the mannequin command. Players will run it as themselves when they left-click the mannequin."));
        return 1;
    }

    private static boolean isOperator(ServerPlayer player) {
        return player.getServer().getPlayerList().isOp(player.getGameProfile());
    }

    private static boolean isSpecial(Entity entity) {
        return entity.getTags().contains(MARKER);
    }

    private static String getCommand(Entity entity) {
        for (String tag : entity.getTags()) {
            if (tag.startsWith(COMMAND_PREFIX)) {
                return tag.substring(COMMAND_PREFIX.length());
            }
        }
        return null;
    }

    private static void clearSelection(ServerPlayer player) {
        for (String tag : player.getTags()) {
            if (tag.startsWith(SELECTED_PREFIX)) {
                player.removeTag(tag);
            }
        }
    }

    private static Entity getSelected(ServerPlayer player) {
        for (String tag : player.getTags()) {
            if (tag.startsWith(SELECTED_PREFIX)) {
                try {
                    UUID uuid = UUID.fromString(tag.substring(SELECTED_PREFIX.length()));
                    var level = player.getServer().getLevel(player.level().dimension());
                    return level == null ? null : level.getEntity(uuid);
                } catch (IllegalArgumentException ignored) {
                    return null;
                }
            }
        }
        return null;
    }
}
