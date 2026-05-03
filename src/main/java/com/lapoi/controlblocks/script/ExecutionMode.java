package com.lapoi.controlblocks.script;

public enum ExecutionMode
{
    PULSE,      // Runs once on redstone pulse
    REPEAT,     // Runs every X ticks
    REDSTONE    // Runs while powered
}