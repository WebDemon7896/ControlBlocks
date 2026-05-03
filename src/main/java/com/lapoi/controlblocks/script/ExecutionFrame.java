package com.lapoi.controlblocks.script;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * One frame on the executor's call stack.
 *
 * Each frame represents a single "scope level" of execution:
 * a function body, a loop iteration body, an if branch, or the top-level program.
 *
 * The frame tracks which statement is currently being executed via an index.
 * When wait() is called, all frames on the stack are snapshotted so execution
 * can resume from the correct position after the delay.
 */
public class ExecutionFrame
{
    /** All statements in this scope. */
    public final List<Parser.Node> statements;

    /** Index of the next statement to execute. */
    private int index;

    /** Variable scope for this frame. Shared with child frames where appropriate. */
    public final Map<String, Object> variables;

    public ExecutionFrame(List<Parser.Node> statements, Map<String, Object> variables)
    {
        this.statements = statements;
        this.variables  = variables;
        this.index      = 0;
    }

    /** Returns true if there are more statements to execute in this frame. */
    public boolean hasNext()
    {
        return index < statements.size();
    }

    /** Returns the next statement and advances the index. */
    public Parser.Node next()
    {
        return statements.get(index++);
    }

    /**
     * Creates a snapshot of this frame for wait() suspension.
     * The snapshot starts from the current index, so resumed execution
     * continues from exactly where the wait() was called.
     */
    public ExecutionFrame snapshot()
    {
        // Remaining statements = everything from current index onward
        List<Parser.Node> remaining = statements.subList(index, statements.size());
        ExecutionFrame snap = new ExecutionFrame(remaining, new HashMap<>(variables));
        return snap;
    }
}