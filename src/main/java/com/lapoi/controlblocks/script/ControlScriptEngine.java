package com.lapoi.controlblocks.script;

import com.lapoi.controlblocks.blockentity.ControlBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.Level;

/**
 * Entry point for ControlScript execution.
 * Orchestrates: Lexer → Parser → Executor
 *
 * Also handles wait() by catching the WaitSignal thrown by the Executor
 * and handing the suspended execution state to the ControlBlockEntity
 * for later resumption.
 *
 * wait() works at ANY level — inside loops, functions, nested ifs, anywhere.
 * The executor uses a frame stack (see ExecutionFrame) so the full execution
 * state can be captured and restored at any depth.
 */
public class ControlScriptEngine
{
    private final Level level;
    private final BlockPos pos;
    private final MinecraftServer server;
    private final ControlBlockEntity entity;

    public ControlScriptEngine(Level level, BlockPos pos, ControlBlockEntity entity)
    {
        this.level  = level;
        this.pos    = pos;
        this.server = level.getServer();
        this.entity = entity;
    }

    /**
     * Starts a fresh script execution.
     */
    public void execute(String script)
    {
        if (server == null) return;
        if (script == null || script.isBlank()) return;

        try
        {
            Lexer lexer = new Lexer(script);
            var tokens = lexer.tokenize();

            Parser parser = new Parser(tokens, script);
            Parser.ProgramNode program = parser.parse();

            Executor executor = new Executor(level, pos, entity);
            executor.execute(program);
        }
        catch (Executor.WaitSignal wait)
        {
            scheduleResume(wait);
        }
        catch (ControlScriptException e)
        {
            broadcastError(e.getFormattedMessage());
        }
        catch (Exception e)
        {
            broadcastError("[ControlScript Error] Unexpected error: " + e.getMessage());
        }
    }

    /**
     * Resumes a script after a wait() completes.
     * Called by ControlBlockEntity after the wait timer expires.
     */
    public void resume(Executor.WaitSignal savedState)
    {
        if (server == null) return;

        try
        {
            Executor executor = new Executor(level, pos, entity,
                    savedState.savedStack, savedState.savedFunctions);
            executor.resume();
        }
        catch (Executor.WaitSignal nextWait)
        {
            // Another wait() was hit during resumption — schedule again
            scheduleResume(nextWait);
        }
        catch (ControlScriptException e)
        {
            broadcastError(e.getFormattedMessage());
        }
        catch (Exception e)
        {
            broadcastError("[ControlScript Error] Unexpected error: " + e.getMessage());
        }
    }

    /**
     * Hands a WaitSignal to the entity for tick-based scheduling.
     */
    private void scheduleResume(Executor.WaitSignal wait)
    {
        if (entity == null)
        {
            broadcastError("[ControlScript] ❌ Error: wait() is not supported in this context");
            return;
        }
        entity.scheduleWait(wait.ticks, wait);
    }

    private void broadcastError(String msg)
    {
        if (server != null)
            server.getPlayerList().broadcastSystemMessage(Component.literal(msg), false);
    }
}