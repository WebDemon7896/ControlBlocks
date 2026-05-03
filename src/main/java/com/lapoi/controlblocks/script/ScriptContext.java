package com.lapoi.controlblocks.script;

import com.lapoi.controlblocks.blockentity.ControlBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

/**
 * Execution context passed to every script function.
 *
 * Addon mods receive this via their function implementations and can use it
 * to interact with the world, find the running block, look up players, etc.
 *
 * Example addon usage:
 *   ControlScriptAPI.registerFunction("get_stress", (args, ctx) -> {
 *       BlockPos pos = ctx.getPos();
 *       Level level = ctx.getLevel();
 *       // ... do something with the world
 *       return someValue;
 *   });
 */
public class ScriptContext
{
    private final Level level;
    private final BlockPos pos;
    private final MinecraftServer server;
    private final ControlBlockEntity entity;

    public ScriptContext(Level level, BlockPos pos, MinecraftServer server, ControlBlockEntity entity)
    {
        this.level  = level;
        this.pos    = pos;
        this.server = server;
        this.entity = entity;
    }

    /** The world the Control Block is in. */
    public Level getLevel() { return level; }

    /** The position of the Control Block running the script. */
    public BlockPos getPos() { return pos; }

    /** The server instance. */
    public MinecraftServer getServer() { return server; }

    /**
     * The Control Block entity running the script.
     * Can be null in test/headless contexts.
     */
    public ControlBlockEntity getEntity() { return entity; }

    /**
     * Convenience: returns the ServerLevel, or null if this is a client level.
     * Most server-side operations need this.
     */
    public ServerLevel getServerLevel()
    {
        return level instanceof ServerLevel sl ? sl : null;
    }
}