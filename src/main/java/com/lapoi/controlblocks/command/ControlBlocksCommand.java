package com.lapoi.controlblocks.command;

import com.lapoi.controlblocks.ControlBlocksMod;
import com.lapoi.controlblocks.config.ServerConfig;
import com.lapoi.controlblocks.script.Executor;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.ChatFormatting;

import javax.naming.ldap.Control;
import java.util.Objects;

/*
I've decided to use 1 command for all the mod, with many sublevels in it to facilitate the UX :)
 */
public class ControlBlocksCommand
{
    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(
                Commands.literal("controlblocks")
                        .requires(src -> src.hasPermission(4))
                        .then(
                                Commands.literal("enabled")
                                        .then(Commands.argument("state", BoolArgumentType.bool())
                                                .executes(ctx -> {
                                                    boolean state = BoolArgumentType.getBool(ctx, "state");
                                                    return setEnabled(ctx.getSource(), state);
                                                })
                                        )
                        )
                        .then(
                                Commands.literal("maxIterations")
                                        .then(Commands.argument("value", IntegerArgumentType.integer(1, 50_000))
                                                .executes(ctx -> {
                                                    int val1 = IntegerArgumentType.getInteger(ctx, "value");
                                                    ControlBlocksMod.MAX_ITERATIONS = val1;
                                                    ctx.getSource().sendSuccess(() ->
                                                            Component.literal("[Control Blocks] ✅ Success: Max iterations set to " + val1), true);
                                                    return 1;
                                                })
                                        )
                        )
                        .then(
                                Commands.literal("maxScriptLength")
                                        .then(Commands.argument("value", IntegerArgumentType.integer(1000, 50_000))
                                                .executes(ctx -> {
                                                    int val2 = IntegerArgumentType.getInteger(ctx, "value");
                                                    ControlBlocksMod.MAX_SCRIPT_LENGTH = val2;
                                                    ctx.getSource().sendSuccess(() ->
                                                            Component.literal("[Control Blocks] ✅ Success: Max Script Length set to " + val2), true);
                                                    return 1;
                                                })
                                        )
                        )
                        .then(
                                Commands.literal("copyBeforeCrash")
                                        .then(Commands.argument("state", BoolArgumentType.bool()))
                                        .executes(ctx -> {
                                            boolean copyBeforeCrashSTATE = BoolArgumentType.getBool(ctx, "state");
                                            ControlBlocksMod.DO_COPY_BEFORE_CRASH = copyBeforeCrashSTATE;
                                            ctx.getSource().sendSuccess(() ->
                                                    Component.literal("[Control Blocks] ✅ Success: copyBeforeCrash is now set to " + copyBeforeCrashSTATE), true);
                                            return 1;
                                        })
                        )
                        .then(
                                Commands.literal("help")
                                        .then(Commands.literal("enabled")
                                                .executes(ctx -> {
                                                    ctx.getSource().sendSuccess(() ->
                                                            Component.literal("[Control Blocks Help] Use 'enabled' followed by true or false to enable or disable if the Control Blocks will execute."), true);
                                                    return 1;
                                                })
                                        )
                                        .then(Commands.literal("maxIterations")
                                                .executes(ctx -> {
                                                    ctx.getSource().sendSuccess(() ->
                                                            Component.literal("[Control Blocks Help] Use 'maxIterations' followed by a number to define the number of times a loops will be gone thru in a script before ending the script. This is used to detect and stop infinite loops that could crash/freeze the game. Min: 1, Max: 50000"), true);
                                                    return 1;
                                                })
                                        )
                                        .then(Commands.literal("maxScriptLength")
                                                .executes(ctx -> {
                                                    ctx.getSource().sendSuccess(() ->
                                                            Component.literal("[Control Blocks Help] Use 'maxScriptLength' followed by a number to define the maximum amount of characters that a script can be. This is used to prevent NBT Chunk Ban. Making it to high could harm your world. Min: 1000, Max: 50000, Default: 32000"), true);
                                                    return 1;
                                                })
                                        )
                                        .then(Commands.literal("copyBeforeCrash")
                                                .executes(ctx -> {
                                                    ctx.getSource().sendSuccess(() ->
                                                            Component.literal("[Control Blocks Help] Use 'copyBeforeCrash' followed by true or false to decide if scripts will be copied to user's clipboard when the script length is too big and the editor closes. This can prevent you or others from loosing big scripts."), true);
                                                    return 1;
                                                })
                                        )
                        )
        );
    }

    private static int setEnabled(CommandSourceStack source, boolean enabled)
    {
        ServerConfig.setExecutionEnabled(enabled);

        String msg = enabled
                ? "[Control Blocks] ✅ Success: Execution enabled by an administrator."
                : "[Control Blocks] ✅ Success: Execution disabled by an administrator.";

        source.getServer().getPlayerList().broadcastSystemMessage(Component.literal(msg), false);
        return 1;
    }
}