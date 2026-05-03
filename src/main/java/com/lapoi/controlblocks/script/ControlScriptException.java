package com.lapoi.controlblocks.script;

// thrown during lexing, parsing or execution
public class ControlScriptException extends Exception
{
    private final int line;

    public ControlScriptException(String message, int line)
    {
        super(message);
        this.line = line;
    }

    public int getLine() { return line; }

    public String getFormattedMessage()
    {
        if (line > 0)
            return "[ControlScript Error] Line " + line + ": " + getMessage();
        return "[ControlScript Error] " + getMessage();
    }
}