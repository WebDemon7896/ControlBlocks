package com.lapoi.controlblocks.script;

import java.util.List;
import java.util.Map;

/**
 * Thrown internally when wait(ticks) is called in a script.
 * Not a real error — carries the execution state needed to resume later.
 *
 * Like ReturnSignal, this uses an exception as a control-flow mechanism
 * to cleanly unwind the call stack back to ControlScriptEngine.
 */
public class WaitSignal extends RuntimeException
{
    /** How many ticks to wait before resuming. */
    public final int ticks;

    /** Statements still left to execute after the wait. */
    public final List<Parser.Node> remainingStatements;

    /** Variable scope at the time wait() was called. */
    public final Map<String, Object> savedVariables;

    /** User-defined functions at the time wait() was called. */
    public final Map<String, Parser.FuncDefNode> savedFunctions;

    public WaitSignal(int ticks, List<Parser.Node> remainingStatements,
                      Map<String, Object> savedVariables,
                      Map<String, Parser.FuncDefNode> savedFunctions)
    {
        super(null, null, true, false); // lightweight — no stack trace
        this.ticks                = ticks;
        this.remainingStatements  = remainingStatements;
        this.savedVariables       = savedVariables;
        this.savedFunctions       = savedFunctions;
    }
}