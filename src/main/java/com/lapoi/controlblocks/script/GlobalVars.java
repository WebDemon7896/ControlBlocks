package com.lapoi.controlblocks.script;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Persistent global variables for ControlScript.
 *
 * Variables set with setglobal() survive server restarts and are
 * accessible from any Control Block in the same world.
 *
 * Stored as world NBT via Minecraft's SavedData system.
 *
 * Usage in ControlScript:
 *   setglobal("score", 10)
 *   var s = getglobal("score")  -- returns "nil" if not set
 */
public class GlobalVars extends SavedData
{
    private static final String DATA_KEY = "controlblocks_globals";
    private final CompoundTag data = new CompoundTag();

    public static GlobalVars get(Level level)
    {
        if (!(level instanceof net.minecraft.server.level.ServerLevel sl)) return new GlobalVars();
        return sl.getDataStorage().computeIfAbsent(
                GlobalVars::load,
                GlobalVars::new,
                DATA_KEY);
    }

    private static GlobalVars load(CompoundTag tag)
    {
        GlobalVars g = new GlobalVars();
        g.data.merge(tag);
        return g;
    }

    @Override
    public CompoundTag save(CompoundTag tag)
    {
        tag.merge(data);
        return tag;
    }

    // ----- Static access used by Executor ----------------------------------

    /**
     * Sets a global variable. Supports String, Double, and Boolean values.
     */
    public static void set(Level level, String key, Object value)
    {
        GlobalVars g = get(level);
        if (value instanceof Double d)   g.data.putDouble(key, d);
        else if (value instanceof Boolean b) g.data.putBoolean(key, b);
        else g.data.putString(key, Executor.stringify(value));
        g.setDirty();
    }

    /**
     * Gets a global variable. Returns "nil" if not set.
     */
    public static Object get(Level level, String key)
    {
        GlobalVars g = get(level);
        if (!g.data.contains(key)) return "nil";
        // Try to return the most appropriate type
        if (g.data.contains(key, 6))  return g.data.getDouble(key);  // double tag
        if (g.data.contains(key, 1))  return g.data.getBoolean(key); // byte (boolean) tag
        return g.data.getString(key);
    }
}