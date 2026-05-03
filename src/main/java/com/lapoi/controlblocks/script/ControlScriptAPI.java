package com.lapoi.controlblocks.script;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * <h1>Public API for registering custom functions into ControlScript.</h1> <br/>
 *<br/>
 * Addon mods call these methods during mod initialization to add their own
 * functions. No access to Control Blocks source code is needed.
 *<br/>
 * ── Quick start for addon authors ─────────────────────────────────────────<br/>
 *<br/>
 * 1. Add Control Blocks as a dependency in your build.gradle.<br/>
 *<br/>
 * 2. Register functions in your mod's FMLCommonSetupEvent:<br/>
 *<br/>
 * EXAMPLE: <br/>
 *    // A function that returns a value (used in expressions):<br/>
 *    ControlScriptAPI.registerFunction("get_stress", (args, ctx) -> {<br/>
 *        BlockPos pos = ctx.getPos();<br/>
 *        // ... your logic here<br/>
 *        return 42.0; // must return Double, String, Boolean, or null<br/>
 *    });<br/>
 *<br/>
 *    // A void function (used as a statement):<br/>
 *    ControlScriptAPI.registerVoidFunction("my_action", (args, ctx) -> {<br/>
 *        String msg = Executor.argString(args, 0, "my_action");<br/>
 *        // ... your logic here<br/>
 *    });<br/>
 *<br/>
 * 3. In ControlScript, users can now call your function:<br/>
 *    var s = get_stress()<br/>
 *    my_action("hello")<br/>
 *<br/>
 * ── Type rules ────────────────────────────────────────────────────────────<br/>
 *<br/>
 * ControlScript only understands three types:<br/>
 *   - Double  (all numbers)<br/>
 *   - String<br/>
 *   - Boolean<br/>
 *<br/>
 * If your function returns a BlockPos, Vec3, or other Minecraft type,
 * convert it to one of the above before returning. The Executor.stringify()
 * helper can help with this.<br/>
 *<br/>
 * ── Argument helpers ──────────────────────────────────────────────────────<br/>
 *<br/>
 * Use Executor.argNumber() and Executor.argString() to safely extract
 * and validate arguments. They throw ControlScriptException with a clear
 * message if the argument is missing or the wrong type.<br/>
 *<br/>
 * ── New syntax (advanced) ─────────────────────────────────────────────────<br/>
 *<br/>
 * If your addon needs new keywords (not just new functions), listen for the
 * RegisterTokensEvent fired by Control Blocks during Lexer initialization
 * and add your Token. Type entries there.<br/>
 *<br/>
 * NOTE: Most addons only need new functions, not new syntax.<br/>
 */
public class ControlScriptAPI
{
    /**
     * A function that takes evaluated arguments and a context, and returns a value.
     * Used in expressions: var x = myFunc(1, 2)
     *
     * Return types must be Double, String, Boolean, or null.
     * Throw ControlScriptException for invalid arguments.
     */
    @FunctionalInterface
    public interface ScriptFunction
    {
        Object call(List<Object> args, ScriptContext ctx) throws ControlScriptException;
    }

    /**
     * A function that takes evaluated arguments and a context, returning nothing.
     * Used as a statement: myAction("hello")
     *
     * Throw ControlScriptException for invalid arguments.
     */
    @FunctionalInterface
    public interface VoidScriptFunction
    {
        void call(List<Object> args, ScriptContext ctx) throws ControlScriptException;
    }

    // Internal registries — package-private so Executor can read them
    static final Map<String, ScriptFunction>     functions     = new HashMap<>();
    static final Map<String, VoidScriptFunction> voidFunctions = new HashMap<>();

    /**
     * Registers a function that returns a value.
     * Used in expressions: var x = myFunc(args)
     *
     * @param name  Function name as it appears in ControlScript (e.g. "get_stress")
     * @param func  Your implementation
     */
    public static void registerFunction(String name, ScriptFunction func)
    {
        functions.put(name, func);
    }

    /**
     * Registers a void function (no return value).
     * Used as a statement: myAction(args)
     *
     * @param name  Function name as it appears in ControlScript
     * @param func  Your implementation
     */
    public static void registerVoidFunction(String name, VoidScriptFunction func)
    {
        voidFunctions.put(name, func);
    }

    public static boolean hasFunction(String name)     { return functions.containsKey(name); }
    public static boolean hasVoidFunction(String name) { return voidFunctions.containsKey(name); }
}