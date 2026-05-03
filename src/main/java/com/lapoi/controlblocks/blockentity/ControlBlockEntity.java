package com.lapoi.controlblocks.blockentity;

import com.lapoi.controlblocks.config.ServerConfig;
import com.lapoi.controlblocks.script.ControlScriptEngine;
import com.lapoi.controlblocks.script.Executor;
import com.lapoi.controlblocks.script.ExecutionMode;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

import java.util.HashMap;
import java.util.Map;

public class ControlBlockEntity extends BlockEntity
{
    private String script        = "";
    private String blockName     = "";
    private ExecutionMode executionMode = ExecutionMode.PULSE;
    private int repeatInterval   = 20;
    private int tickCounter      = 0;
    private boolean wasPowered   = false;

    private int powerOutput      = 0;
    private int powerPulseTicks  = -1; // -1 = hold indefinitely

    // (WIP) Broadcast system below \/

    /**
     * Global in-memory broadcast store.
     * Maps channel name >>> last value broadcast on that channel.
     * They are shared across all Control Blocks. *Does NOT persist across restarts.*
     */
    // TODO: BROADCASTS WILL NOT BE PART OF THE MOD UNTIL LATER VERSIONS. NOT FOR V1
    /*
    NOTE:
    Broadcasts are in the code, but will not be documented or announced until completed. They will not be a functional part of V1 but are planned for later.
    */
    private static final Map<String, Object> broadcastChannels = new HashMap<>();

    public static void setBroadcast(String channel, Object value)
    {
        broadcastChannels.put(channel, value);
    }

    public static Object getBroadcast(String channel)
    {
        return broadcastChannels.get(channel);
    }

    // DELAYED EXECUTION WAIT()

    /**
     * Ticks remaining before the pending wait() continuation should resume.
     * -1 means no pending wait.
     */
    private int waitTicksRemaining = -1;

    /**
     *The suspended execution state to resume after the wait expires.
     * Stored as a WaitSignal which contains the full frame stack snapshot.
     */
    private Executor.WaitSignal pendingWait = null;

    /**
     * Schedules a wait() continuation.
     * Called by ControlScriptEngine when it catches a WaitSignal.
     *
     * @param ticks  How many ticks to wait
     * @param state  The suspended execution state to resume after waiting
     */
    public void scheduleWait(int ticks, Executor.WaitSignal state)
    {
        this.waitTicksRemaining = Math.max(1, ticks);
        this.pendingWait = state;
    }

    // CONSTRUCTOR

    public ControlBlockEntity(BlockPos pos, BlockState state)
    {
        super(ModBlockEntities.CONTROL_BLOCK_ENTITY.get(), pos, state);
    }

    // GETTERS/SETTERS

    public String getScript() { return script; }

    public void setScript(String script)
    {
        this.script          = script;
        this.powerOutput     = 0;
        this.powerPulseTicks = -1;
        // Cancel any pending wait when the script changes
        this.waitTicksRemaining = -1;
        this.pendingWait        = null;
        this.setChanged();
        if (this.level != null && !this.level.isClientSide)
        {
            this.level.updateNeighborsAt(this.worldPosition,
                    this.level.getBlockState(this.worldPosition).getBlock());
            this.level.sendBlockUpdated(this.worldPosition,
                    this.getBlockState(), this.getBlockState(), 3);
        }
    }

    public String getBlockName()    { return blockName; }
    public void setBlockName(String name) { this.blockName = name == null ? "" : name; this.setChanged(); }

    public ExecutionMode getExecutionMode()          { return executionMode; }
    public void setExecutionMode(ExecutionMode mode) { this.executionMode = mode; this.setChanged(); }

    public int getRepeatInterval()         { return repeatInterval; }
    public void setRepeatInterval(int t)   { this.repeatInterval = t; this.setChanged(); }

    public boolean wasPowered()            { return wasPowered; }
    public void setWasPowered(boolean v)   { this.wasPowered = v; }

    public int getPowerOutput() { return powerOutput; }
    public void setPowerOutput(int level, int ticks)
    {
        this.powerOutput     = Math.max(0, Math.min(15, level));
        this.powerPulseTicks = ticks;
        this.setChanged();
    }

    // TICK

    public void tick()
    {
        if (this.level == null || this.level.isClientSide) return;

        // it counts down redstone pulse timer
        if (powerOutput > 0 && powerPulseTicks > 0)
        {
            powerPulseTicks--;
            if (powerPulseTicks == 0)
            {
                powerOutput = 0;
                this.level.updateNeighborsAt(this.worldPosition,
                        this.level.getBlockState(this.worldPosition).getBlock());
                this.setChanged();
            }
        }

        // Count down wait() timer and resume when ready
        if (waitTicksRemaining > 0)
        {
            waitTicksRemaining--;
            if (waitTicksRemaining == 0 && pendingWait != null)
            {
                Executor.WaitSignal state = pendingWait;
                pendingWait        = null;
                waitTicksRemaining = -1;
                // Resume via engine so errors are reported properly
                new ControlScriptEngine(this.level, this.worldPosition, this).resume(state);
            }
            // makes sure it doesnt run normal scripts during
            return;
        }

        if (script == null || script.isEmpty()) return;

        if (executionMode == ExecutionMode.REPEAT)
        {
            tickCounter++;
            if (tickCounter >= repeatInterval) { tickCounter = 0; runScript(); }
        }
        else if (executionMode == ExecutionMode.REDSTONE)
        {
            if (wasPowered)
            {
                tickCounter++;
                if (tickCounter >= repeatInterval) { tickCounter = 0; runScript(); }
            }
            else { tickCounter = 0; }
        }
    }

    public void runScript()
    {
        if (this.level == null || this.level.isClientSide) return;
        if (script == null || script.isEmpty()) return;
        if (!ServerConfig.isExecutionEnabled()) return;

        new ControlScriptEngine(this.level, this.worldPosition, this).execute(script);
    }

    // NBT

    @Override
    protected void saveAdditional(CompoundTag tag)
    {
        super.saveAdditional(tag);
        tag.putString("script", script);
        tag.putString("blockName", blockName);
        tag.putString("executionMode", executionMode.name());
        tag.putInt("repeatInterval", repeatInterval);
        tag.putInt("powerOutput", powerOutput);
        tag.putInt("powerPulseTicks", powerPulseTicks);
        // Note: pendingWait is intentionally not persisted.
        // A wait() in progress is cancelled on world reload — this is by design,
        // since the AST nodes cannot be serialized to NBT cleanly.
        /*
        Note for myself: I am worried that saving things like this as NBT data could cause something like
        NBT chunks or world ban.
         */
    }

    @Override
    public void load(CompoundTag tag)
    {
        super.load(tag);
        script    = tag.getString("script");
        blockName = tag.contains("blockName") ? tag.getString("blockName") : "";
        try { executionMode = ExecutionMode.valueOf(tag.getString("executionMode")); }
        catch (Exception e) { executionMode = ExecutionMode.PULSE; }
        repeatInterval  = tag.getInt("repeatInterval");
        if (repeatInterval <= 0) repeatInterval = 20;
        powerOutput     = tag.getInt("powerOutput");
        powerPulseTicks = tag.contains("powerPulseTicks") ? tag.getInt("powerPulseTicks") : -1;
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket()
    {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag() { return saveWithoutMetadata(); }
}