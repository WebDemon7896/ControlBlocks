package com.lapoi.controlblocks.config;

import net.minecraftforge.common.ForgeConfigSpec;
import net.minecraftforge.fml.ModLoadingContext;
import net.minecraftforge.fml.config.ModConfig;

// server config persists execution enabled state across restarts
public class ServerConfig
{
    private static final ForgeConfigSpec.Builder BUILDER = new ForgeConfigSpec.Builder();
    public static final ForgeConfigSpec SPEC;

    public static final ForgeConfigSpec.BooleanValue EXECUTION_ENABLED;
    // public static final ForgeConfigSpec.IntValue MAX_SCRIPT_LENGTH;

    static
    {
        BUILDER.comment("Control Blocks Server Configuration File.",
                "All settings can be changed via commands with OP Level 4",
                "ControlBlocks V1.0.1");

        BUILDER.push("Security & Limits");
        EXECUTION_ENABLED = BUILDER
                .comment("[EXECUTION]",
                        "Set to false to disable execution. Set to true to enable execution.",
                        "Command: [/controlblocks enabled true] or [/controlblocks enabled false]")
                .define("executionEnabled", true);

        /* MAX_SCRIPT_LENGTH = BUILDER
                .comment("[MAX SCRIPT LENGTH]",
                        "Character limit per block for scripts.",
                        "[WARNING]: Increasing limit too much can increase chances of NBT chunk bans. This is a safety guardrail.")
                .defineInRange("maxScriptLength", 32000, 1000, 50000); */

        BUILDER.pop();
        SPEC = BUILDER.build();
    }

    public static void register()
    {
        ModLoadingContext.get().registerConfig(ModConfig.Type.SERVER, SPEC, "controlblocks-server.toml");
    }

    public static boolean isExecutionEnabled() {return EXECUTION_ENABLED.get();}
    // public static int isMaxScriptLength() {return MAX_SCRIPT_LENGTH.get();}

    public static void setExecutionEnabled(boolean enabled)
    {
        EXECUTION_ENABLED.set(enabled);
        SPEC.save();
    }
}