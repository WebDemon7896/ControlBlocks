package com.lapoi.controlblocks.script;

import com.lapoi.controlblocks.ControlBlocksMod;
import com.lapoi.controlblocks.blockentity.ControlBlockEntity;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.entity.BlockEntity;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Executes a ControlScript AST produced by the Parser.<br/>
 * <br/>
 * ── Architecture ──────────────────────────────────────────────────────────<br/>
 * <br/>
 * The executor uses an explicit frame stack instead of Java recursion.
 * This is what makes wait() work anywhere — including inside loops and
 * functions. When wait() is called, the entire frame stack is captured
 * and stored in the ControlBlockEntity. After the delay, execution resumes
 * by restoring the stack and continuing from where it left off. <br/>
 *<br/>
 * Each ExecutionFrame holds: <br/>
 *   - A list of statements to execute <br/>
 *   - The current index into that list<br/>
 *   - The variable scope for that frame<br/>
 *<br/>
 * ── Adding a built-in void function ──────────────────────────────────────<br/>
 *<br/>
 * 1. Add a case to execBuiltinVoid() pointing to your method.<br/>
 * 2. Implement a private method with signature:<br/>
 *    private void execMyFunc(List<Object> args) throws ControlScriptException<br/>
 *<br/>
 * ── Adding a built-in value-returning function ────────────────────────────<br/>
 *<br/>
 * 1. Add a case to evalBuiltin() pointing to your method.<br/>
 * 2. Implement a private method with signature:<br/>
 *    private Object evalMyFunc(List<Object> args) throws ControlScriptException<br/>
 *<br/>
 * ── Addon functions (from external mods) ─────────────────────────────────<br/>
 *<br/>
 * Handled automatically via ControlScriptAPI. No changes to this file needed.<br/>
 * See ControlScriptAPI.java for the addon author guide.<br/>
 *<br/>
 * ── Argument helpers ──────────────────────────────────────────────────────<br/>
 *<br/>
 * argNumber(args, index, funcName) — extracts and validates a number<br/>
 * argString(args, index, funcName) — extracts and converts to string<br/>
 * Both are public static so addon authors can use them too.<br/>
 */
public class Executor
{
    // ----- Execution state ------------------------------------------------

    private final Level level;
    private final BlockPos pos;
    private final MinecraftServer server;
    private final ScriptContext context;
    private static final Random random = new Random();

    /**
     * The frame stack. Each frame represents one "scope level" of execution:
     * a function body, a loop body, an if body, or the top-level program.
     *
     * The stack is what gets saved when wait() is called and restored on resume.
     */
    private final Deque<ExecutionFrame> frameStack = new ArrayDeque<>();

    /** User-defined functions declared with `function name() ... end`. */
    private final Map<String, Parser.FuncDefNode> userFunctions = new HashMap<>();

    /**
     * Thrown internally when `return` is hit inside a user function.
     * Unwinds the frame stack back to callUserFunction().
     */
    private static class ReturnSignal extends RuntimeException
    {
        final Object value;
        ReturnSignal(Object value) { super(null, null, true, false); this.value = value; }
    }

    /**
     * Thrown internally when `wait(ticks)` is called.
     * Carries the full frame stack so execution can be resumed later.
     * Caught by ControlScriptEngine, which hands it to ControlBlockEntity.
     */
    public static class WaitSignal extends RuntimeException
    {
        final int ticks;
        final Deque<ExecutionFrame> savedStack;
        final Map<String, Parser.FuncDefNode> savedFunctions;

        WaitSignal(int ticks, Deque<ExecutionFrame> stack, Map<String, Parser.FuncDefNode> functions)
        {
            super(null, null, true, false);
            this.ticks          = ticks;
            this.savedStack     = stack;
            this.savedFunctions = functions;
        }
    }

    // ----- Constructors ---------------------------------------------------

    public Executor(Level level, BlockPos pos, ControlBlockEntity entity)
    {
        this.level   = level;
        this.pos     = pos;
        this.server  = level.getServer();
        this.context = new ScriptContext(level, pos, server, entity);
    }

    /**
     * Resume constructor — restores a suspended execution state after wait().
     * Called by ControlScriptEngine when resuming a paused script.
     */
    public Executor(Level level, BlockPos pos, ControlBlockEntity entity,
                    Deque<ExecutionFrame> savedStack,
                    Map<String, Parser.FuncDefNode> savedFunctions)
    {
        this(level, pos, entity);
        this.frameStack.addAll(savedStack);
        this.userFunctions.putAll(savedFunctions);
    }

    // ----- Entry point ----------------------------------------------------

    /**
     * Starts execution of a freshly parsed program.
     */
    public void execute(Parser.ProgramNode program) throws ControlScriptException
    {
        frameStack.push(new ExecutionFrame(program.statements, currentScope()));
        runFrameStack();
    }

    /**
     * Resumes execution from a saved frame stack (after wait() completes).
     */
    public void resume() throws ControlScriptException
    {
        runFrameStack();
    }

    /**
     * Drives the frame stack until it's empty, a wait() is hit, or an error occurs.
     * This is the main execution loop.
     */
    private void runFrameStack() throws ControlScriptException
    {
        while (!frameStack.isEmpty())
        {
            ExecutionFrame frame = frameStack.peek();

            if (!frame.hasNext())
            {
                frameStack.pop();
                continue;
            }

            Parser.Node stmt = frame.next();
            executeStatement(stmt, frame.variables);
        }
    }

    // ----- Frame and scope ------------------------------------------------

    /**
     * Returns the variable scope of the current (top) frame, or a new empty map.
     */
    private Map<String, Object> currentScope()
    {
        return frameStack.isEmpty() ? new HashMap<>() : frameStack.peek().variables;
    }

    // ----- Statement execution --------------------------------------------

    private void executeStatement(Parser.Node node, Map<String, Object> scope) throws ControlScriptException
    {
        if (node instanceof Parser.AssignNode a)
        {
            executeAssign(a, scope);
        }
        else if (node instanceof Parser.FuncCallNode fc)
        {
            // Check for wait() before anything else
            if (fc.name.equals("wait"))
            {
                executeWait(fc, scope);
                return;
            }
            executeFuncCallStatement(fc, scope);
        }
        else if (node instanceof Parser.RunCallNode r)
        {
            executeRun(r, scope);
        }
        else if (node instanceof Parser.IfNode i)
        {
            executeIf(i, scope);
        }
        else if (node instanceof Parser.WhileNode w)
        {
            executeWhile(w, scope);
        }
        else if (node instanceof Parser.ForNode f)
        {
            executeFor(f, scope);
        }
        else if (node instanceof Parser.FuncDefNode fd)
        {
            userFunctions.put(fd.name, fd);
        }
        else if (node instanceof Parser.ReturnNode ret)
        {
            throw new ReturnSignal(ret.value != null ? evalExpression(ret.value, scope) : null);
        }
        else
        {
            throw new ControlScriptException("Unknown statement type: " + node.getClass().getSimpleName(), 0);
        }
    }

    // ----- wait() ---------------------------------------------------------

    /**
     * Handles wait(ticks). Captures the current frame stack state and throws
     * a WaitSignal, which unwinds the Java call stack back to ControlScriptEngine.
     *
     * The remaining statements in each frame are preserved so execution can
     * resume exactly where it left off — whether that's inside a loop, a
     * function, or anywhere else.
     */
    private void executeWait(Parser.FuncCallNode node, Map<String, Object> scope) throws ControlScriptException
    {
        if (node.args.isEmpty())
            throw new ControlScriptException("wait() requires a tick count argument", 0);

        int ticks = (int) toNumber(evalExpression(node.args.get(0), scope), "wait ticks");
        if (ticks < 1) ticks = 1;

        // The current frame's remaining statements are already in the frame
        // (ExecutionFrame.next() advances the index, so the rest is still there)
        // We just need to snapshot the full stack.
        Deque<ExecutionFrame> snapshot = new ArrayDeque<>();
        for (ExecutionFrame frame : frameStack) // iterates top to bottom
            snapshot.addLast(frame.snapshot());

        throw new WaitSignal(ticks, snapshot, new HashMap<>(userFunctions));
    }

    // ----- Assignment -----------------------------------------------------

    private void executeAssign(Parser.AssignNode node, Map<String, Object> scope) throws ControlScriptException
    {
        if (!node.isDeclaration && !scope.containsKey(node.name))
            throw new ControlScriptException("Variable '" + node.name + "' used before declaration", 0);
        scope.put(node.name, evalExpression(node.value, scope));
    }

    // ----- Function call as statement -------------------------------------

    private void executeFuncCallStatement(Parser.FuncCallNode node, Map<String, Object> scope) throws ControlScriptException
    {
        if (userFunctions.containsKey(node.name))
        {
            callUserFunction(node, scope, false);
            return;
        }
        if (ControlScriptAPI.hasVoidFunction(node.name))
        {
            List<Object> args = evalArgs(node.args, scope);
            ControlScriptAPI.voidFunctions.get(node.name).call(args, context);
            return;
        }
        execBuiltinVoid(node, scope);
    }

    /**
     * Built-in void functions.
     * To add a new one: add a case here, implement a private method below.
     */
    private void execBuiltinVoid(Parser.FuncCallNode node, Map<String, Object> scope) throws ControlScriptException
    {
        List<Object> args = evalArgs(node.args, scope);
        switch (node.name)
        {
            case "log"       -> execLog(args);
            case "outpower"  -> execOutpower(node, scope);  // needs raw nodes for coord args
            case "broadcast" -> execBroadcast(args);
            case "setglobal" -> execSetGlobal(args);
            default          -> throw new ControlScriptException("Unknown function: " + node.name + "()", 0);
        }
    }

    // ----- Function call as expression ------------------------------------

    private Object evalFuncCallExpr(Parser.FuncCallNode node, Map<String, Object> scope) throws ControlScriptException
    {
        if (userFunctions.containsKey(node.name))
            return callUserFunction(node, scope, true);

        if (ControlScriptAPI.hasFunction(node.name))
        {
            List<Object> args = evalArgs(node.args, scope);
            return ControlScriptAPI.functions.get(node.name).call(args, context);
        }

        return evalBuiltin(node, scope);
    }

    /**
     * Built-in value-returning functions.
     * To add a new one: add a case here, implement a private method below.
     */
    private Object evalBuiltin(Parser.FuncCallNode node, Map<String, Object> scope) throws ControlScriptException
    {
        List<Object> args = evalArgs(node.args, scope);
        return switch (node.name)
        {
            case "randint"   -> evalRandint(args);
            case "round"     -> evalRound(args);
            case "abs"       -> evalAbs(args);
            case "inpower"   -> evalInpower(node, scope); // needs raw nodes
            case "get"       -> evalGet(node, scope);     // needs raw nodes for key resolution
            case "getglobal" -> evalGetGlobal(args);
            default          -> throw new ControlScriptException("Unknown function: " + node.name + "()", 0);
        };
    }

    // ----- User-defined function calls ------------------------------------

    /**
     * Calls a function defined with `function name(params) ... end`.
     *
     * Creates a new scope for the function, binds parameters, pushes a new
     * frame onto the stack, and runs it. The frame stack approach means
     * wait() inside a user function works correctly.
     */
    private Object callUserFunction(Parser.FuncCallNode call, Map<String, Object> callerScope, boolean expectReturn)
            throws ControlScriptException
    {
        Parser.FuncDefNode def = userFunctions.get(call.name);

        if (call.args.size() != def.params.size())
            throw new ControlScriptException(
                    "Function '" + call.name + "' expects " + def.params.size() +
                            " arg(s), got " + call.args.size(), 0);

        // Evaluate args in caller's scope
        List<Object> argValues = evalArgs(call.args, callerScope);

        // Build function's local scope
        Map<String, Object> funcScope = new HashMap<>();
        for (int i = 0; i < def.params.size(); i++)
            funcScope.put(def.params.get(i), argValues.get(i));

        // Push a frame for the function body
        frameStack.push(new ExecutionFrame(def.body, funcScope));

        Object returnValue = null;
        try
        {
            // Run just this frame (the loop in runFrameStack will handle it)
            ExecutionFrame frame = frameStack.peek();
            while (frame.hasNext())
            {
                Parser.Node stmt = frame.next();
                executeStatement(stmt, frame.variables);
            }
            frameStack.pop();
        }
        catch (ReturnSignal sig)
        {
            if (!frameStack.isEmpty() && frameStack.peek().variables == funcScope)
                frameStack.pop();
            returnValue = sig.value;
        }

        return returnValue;
    }

    // ----- Control flow ---------------------------------------------------

    private void executeIf(Parser.IfNode node, Map<String, Object> scope) throws ControlScriptException
    {
        for (Parser.IfNode.Branch branch : node.branches)
        {
            if (branch.condition == null || isTruthy(evalExpression(branch.condition, scope)))
            {
                frameStack.push(new ExecutionFrame(branch.body, new HashMap<>(scope)));
                return; // runFrameStack() will handle the new frame
            }
        }
    }

    /**
     * Expands a while loop into a sequence of frames by checking the condition
     * and pushing the body if true. The loop re-checks on each iteration by
     * pushing a WhileNode back onto a special continuation frame.
     *
     * Simpler approach: we run the while body inline here. This means wait()
     * inside a while loop works because the frame for the body is on the stack.
     */
    private void executeWhile(Parser.WhileNode node, Map<String, Object> scope) throws ControlScriptException
    {
        int iterations = 0;
        while (isTruthy(evalExpression(node.condition, scope)))
        {
            if (++iterations > ControlBlocksMod.MAX_ITERATIONS)
                throw new ControlScriptException("while loop exceeded " + ControlBlocksMod.MAX_ITERATIONS + " iterations", 0);

            // Push a frame for the loop body
            ExecutionFrame bodyFrame = new ExecutionFrame(node.body, new HashMap<>(scope));
            frameStack.push(bodyFrame);

            // Execute the body frame manually so wait() inside the loop works
            try
            {
                while (bodyFrame.hasNext())
                {
                    Parser.Node stmt = bodyFrame.next();
                    executeStatement(stmt, bodyFrame.variables);
                }
            }
            finally
            {
                if (!frameStack.isEmpty() && frameStack.peek() == bodyFrame)
                    frameStack.pop();
            }

            // Merge any variable changes back up to the enclosing scope
            scope.putAll(bodyFrame.variables);
        }
    }

    private void executeFor(Parser.ForNode node, Map<String, Object> scope) throws ControlScriptException
    {
        double start = toNumber(evalExpression(node.start, scope), "for start");
        double stop  = toNumber(evalExpression(node.stop,  scope), "for stop");
        double step  = node.step != null ? toNumber(evalExpression(node.step, scope), "for step") : 1.0;

        if (step == 0)
            throw new ControlScriptException("for loop step cannot be zero", 0);

        int iterations = 0;
        for (double i = start; step > 0 ? i <= stop : i >= stop; i += step)
        {
            if (++iterations > ControlBlocksMod.MAX_ITERATIONS)
                throw new ControlScriptException("for loop exceeded " + ControlBlocksMod.MAX_ITERATIONS + " iterations", 0);

            Map<String, Object> loopScope = new HashMap<>(scope);
            loopScope.put(node.varName, i);

            ExecutionFrame bodyFrame = new ExecutionFrame(node.body, loopScope);
            frameStack.push(bodyFrame);

            try
            {
                while (bodyFrame.hasNext())
                {
                    Parser.Node stmt = bodyFrame.next();
                    executeStatement(stmt, bodyFrame.variables);
                }
            }
            finally
            {
                if (!frameStack.isEmpty() && frameStack.peek() == bodyFrame)
                    frameStack.pop();
            }
        }
    }

    // ----- Built-in void function implementations -------------------------

    /** log(message) — broadcasts to all players. */
    private void execLog(List<Object> args) throws ControlScriptException
    {
        if (args.isEmpty()) throw new ControlScriptException("log() requires one argument", 0);
        if (server != null)
            server.getPlayerList().broadcastSystemMessage(
                    Component.literal(stringify(args.get(0))), false);
    }

    /**
     * outpower(level)
     * outpower(level, ticks)
     * outpower(level, x, y, z)
     * outpower(level, x, y, z, ticks)
     *
     * Sets the redstone output power of a Control Block.
     * level: 0-15. ticks: pulse duration (-1 = hold indefinitely).
     */
    private void execOutpower(Parser.FuncCallNode node, Map<String, Object> scope) throws ControlScriptException
    {
        if (node.args.isEmpty())
            throw new ControlScriptException("outpower() requires at least a power level", 0);

        int power = (int) toNumber(evalExpression(node.args.get(0), scope), "outpower level");
        power = Math.max(0, Math.min(15, power));

        if (node.args.size() >= 4)
        {
            // outpower(level, x, y, z) or outpower(level, x, y, z, ticks)
            int x = (int) toNumber(evalExpression(node.args.get(1), scope), "x");
            int y = (int) toNumber(evalExpression(node.args.get(2), scope), "y");
            int z = (int) toNumber(evalExpression(node.args.get(3), scope), "z");
            int ticks = node.args.size() >= 5
                    ? (int) toNumber(evalExpression(node.args.get(4), scope), "ticks") : -1;
            setBlockPower(new BlockPos(x, y, z), power, ticks);
        }
        else
        {
            // outpower(level) or outpower(level, ticks)
            int ticks = node.args.size() >= 2
                    ? (int) toNumber(evalExpression(node.args.get(1), scope), "ticks") : -1;
            setBlockPower(pos, power, ticks);
        }
    }

    private void setBlockPower(BlockPos target, int power, int ticks)
    {
        BlockEntity be = level.getBlockEntity(target);
        if (!(be instanceof ControlBlockEntity cbe)) return;
        cbe.setPowerOutput(power, ticks);
        level.updateNeighborsAt(target, level.getBlockState(target).getBlock());
    }

    /**
     * broadcast(channel, value) — sends a value to a named channel.
     * Any Control Block can receive it with get(listen, "channel").
     */
    private void execBroadcast(List<Object> args) throws ControlScriptException
    {
        if (args.size() < 2) throw new ControlScriptException("broadcast() requires channel and value", 0);
        ControlBlockEntity.setBroadcast(stringify(args.get(0)), args.get(1));
    }

    /**
     * setglobal(name, value) — persists a value across sessions, accessible
     * from any Control Block. Stored in world NBT via GlobalVars.
     */
    private void execSetGlobal(List<Object> args) throws ControlScriptException
    {
        if (args.size() < 2) throw new ControlScriptException("setglobal() requires name and value", 0);
        GlobalVars.set(level, stringify(args.get(0)), args.get(1));
    }

    // ----- Built-in value-returning function implementations ---------------

    /** randint(min, max) — random integer between min and max inclusive. */
    private Object evalRandint(List<Object> args) throws ControlScriptException
    {
        if (args.size() < 2) throw new ControlScriptException("randint() requires two arguments", 0);
        int min = (int) toNumber(args.get(0), "randint min");
        int max = (int) toNumber(args.get(1), "randint max");
        if (min > max) throw new ControlScriptException("randint() min cannot be greater than max", 0);
        return (double) (random.nextInt(max - min + 1) + min);
    }

    /** round(number) — rounds to nearest integer. */
    private Object evalRound(List<Object> args) throws ControlScriptException
    {
        if (args.isEmpty()) throw new ControlScriptException("round() requires one argument", 0);
        return (double) Math.round(toNumber(args.get(0), "round"));
    }

    /** abs(number) — absolute value. */
    private Object evalAbs(List<Object> args) throws ControlScriptException
    {
        if (args.isEmpty()) throw new ControlScriptException("abs() requires one argument", 0);
        return Math.abs(toNumber(args.get(0), "abs"));
    }

    /**
     * inpower()              — redstone signal into this block (0-15)
     * inpower(face)          — signal on specific face: north/south/east/west/up/down
     * inpower(x, y, z)       — signal into block at coords
     * inpower(x, y, z, face) — signal on specific face at coords
     */
    private Object evalInpower(Parser.FuncCallNode node, Map<String, Object> scope) throws ControlScriptException
    {
        if (node.args.isEmpty())
            return (double) level.getBestNeighborSignal(pos);

        Object first = evalExpression(node.args.get(0), scope);
        if (first instanceof String s)
        {
            // inpower(face)
            return (double) level.getSignal(pos, parseDirection(s));
        }

        // inpower(x, y, z) or inpower(x, y, z, face)
        if (node.args.size() < 3)
            throw new ControlScriptException("inpower() with coordinates needs x, y, z", 0);
        int x = (int) toNumber(first, "x");
        int y = (int) toNumber(evalExpression(node.args.get(1), scope), "y");
        int z = (int) toNumber(evalExpression(node.args.get(2), scope), "z");
        BlockPos target = new BlockPos(x, y, z);

        if (node.args.size() >= 4)
        {
            Direction face = parseDirection(stringify(evalExpression(node.args.get(3), scope)));
            return (double) level.getSignal(target, face);
        }
        return (double) level.getBestNeighborSignal(target);
    }

    /** getglobal(name) — retrieves a persisted global variable. Returns "nil" if not set. */
    private Object evalGetGlobal(List<Object> args) throws ControlScriptException
    {
        if (args.isEmpty()) throw new ControlScriptException("getglobal() requires a name argument", 0);
        return GlobalVars.get(level, stringify(args.get(0)));
    }

    // ----- get() ----------------------------------------------------------

    /**
     * get(key [, args...]) — reads world or player state.
     *
     * World keys:
     *   get(time)                    — game time 0-24000
     *   get(weather)                 — "clear", "rain", or "thunder"
     *   get(players)                 — number of online players
     *   get(light)                   — block light at this block (0-15)
     *   get(biome)                   — biome name at this block
     *   get(biome, x, y, z)          — biome name at coordinates
     *   get(block, x, y, z)          — block ID at coordinates
     *   get(listen, channel)         — last broadcast value on channel, or "nil"
     *
     * Player keys (target = @p | @r | @s | "PlayerName" | variable):
     *   get(player.health, target)
     *   get(player.food, target)
     *   get(player.air, target)
     *   get(player.level, target)
     *   get(player.x, target)
     *   get(player.y, target)
     *   get(player.z, target)
     *   get(player.name, target)
     *   get(player.gamemode, target)  — "survival","creative","adventure","spectator"
     */
    private Object evalGet(Parser.FuncCallNode node, Map<String, Object> scope) throws ControlScriptException
    {
        if (node.args.isEmpty())
            throw new ControlScriptException("get() requires a key argument", 0);

        String key = resolveKey(node.args.get(0), scope);

        return switch (key)
        {
            case "time"    -> (double) (level.getDayTime() % 24000L);
            case "weather" ->
            {
                if (!(level instanceof ServerLevel sl)) yield "clear";
                yield sl.isThundering() ? "thunder" : sl.isRaining() ? "rain" : "clear";
            }
            case "players" -> (double) (server != null ? server.getPlayerList().getPlayerCount() : 0);
            case "light"   -> (double) level.getBrightness(LightLayer.BLOCK, pos);
            case "biome"   ->
            {
                BlockPos t = node.args.size() >= 4 ? coordsFromArgs(node, 1, scope) : pos;
                Holder<Biome> h = level.getBiome(t);
                yield h.unwrapKey().map(k -> k.location().toString()).orElse("unknown");
            }
            case "block"   ->
            {
                if (node.args.size() < 4)
                    throw new ControlScriptException("get(block) requires x, y, z", 0);
                yield level.getBlockState(coordsFromArgs(node, 1, scope))
                        .getBlock().builtInRegistryHolder().key().location().toString();
            }
            case "listen"  ->
            {
                if (node.args.size() < 2)
                    throw new ControlScriptException("get(listen) requires a channel argument", 0);
                Object val = ControlBlockEntity.getBroadcast(
                        stringify(evalExpression(node.args.get(1), scope)));
                yield val != null ? val : "nil";
            }
            default ->
            {
                if (key.startsWith("player.")) yield evalGetPlayer(node, key, scope);
                throw new ControlScriptException("get() unknown key: \"" + key + "\"", 0);
            }
        };
    }

    private Object evalGetPlayer(Parser.FuncCallNode node, String key, Map<String, Object> scope)
            throws ControlScriptException
    {
        if (node.args.size() < 2)
            throw new ControlScriptException("get(" + key + ") requires a player target", 0);

        net.minecraft.server.level.ServerPlayer player = resolvePlayer(node.args.get(1), scope);
        if (player == null) return "nil";

        return switch (key)
        {
            case "player.health"   -> (double) player.getHealth();
            case "player.food"     -> (double) player.getFoodData().getFoodLevel();
            case "player.air"      -> (double) player.getAirSupply();
            case "player.level"    -> (double) player.experienceLevel;
            case "player.x"        -> player.getX();
            case "player.y"        -> player.getY();
            case "player.z"        -> player.getZ();
            case "player.name"     -> player.getName().getString();
            case "player.gamemode" -> switch (player.gameMode.getGameModeForPlayer())
            {
                case SURVIVAL  -> "survival";
                case CREATIVE  -> "creative";
                case ADVENTURE -> "adventure";
                case SPECTATOR -> "spectator";
            };
            default -> throw new ControlScriptException("get() unknown player key: \"" + key + "\"", 0);
        };
    }

    // ----- run() ----------------------------------------------------------

    /**
     * run(command) — executes a Minecraft command as the block with OP level 4.
     * Variable names in the command string are replaced with their current values.
     */
    private void executeRun(Parser.RunCallNode node, Map<String, Object> scope) throws ControlScriptException
    {
        if (server == null) return;
        StringBuilder sb = new StringBuilder();
        String[] words = node.rawArgs.split(" ");
        for (int i = 0; i < words.length; i++)
        {
            if (i > 0) sb.append(" ");
            sb.append(scope.containsKey(words[i]) ? stringify(scope.get(words[i])) : words[i]);
        }
        try
        {
            server.getCommands().performPrefixedCommand(createCommandSource(), "/" + sb);
        }
        catch (Exception e)
        {
            throw new ControlScriptException("run() failed: " + e.getMessage(), 0);
        }
    }

    // ----- Expression evaluation ------------------------------------------

    private Object evalExpression(Parser.Node node, Map<String, Object> scope) throws ControlScriptException
    {
        if (node instanceof Parser.LiteralNode lit)   return lit.value;
        if (node instanceof Parser.VarRefNode ref)
        {
            if (!scope.containsKey(ref.name))
                throw new ControlScriptException("Undefined variable: " + ref.name, 0);
            return scope.get(ref.name);
        }
        if (node instanceof Parser.BinaryNode bin)    return evalBinary(bin, scope);
        if (node instanceof Parser.FuncCallNode call) return evalFuncCallExpr(call, scope);
        throw new ControlScriptException("Cannot evaluate node: " + node.getClass().getSimpleName(), 0);
    }

    private Object evalBinary(Parser.BinaryNode node, Map<String, Object> scope) throws ControlScriptException
    {
        Object left  = evalExpression(node.left,  scope);
        Object right = evalExpression(node.right, scope);
        String op    = node.op;

        if (op.equals("..")) return stringify(left) + stringify(right);

        if (op.equals("+") || op.equals("-") || op.equals("*") || op.equals("/"))
        {
            double l = toNumber(left,  "Left side of '" + op + "'");
            double r = toNumber(right, "Right side of '" + op + "'");
            return switch (op)
            {
                case "+" -> l + r;
                case "-" -> l - r;
                case "*" -> l * r;
                case "/" -> {
                    if (r == 0) throw new ControlScriptException("Division by zero", 0);
                    yield l / r;
                }
                default -> throw new ControlScriptException("Unknown operator: " + op, 0);
            };
        }

        if (op.equals("==") || op.equals("!=")
                || op.equals(">")  || op.equals("<")
                || op.equals(">=") || op.equals("<="))
        {
            if (op.equals("==")) return objectsEqual(left, right);
            if (op.equals("!=")) return !objectsEqual(left, right);
            double l = toNumber(left,  "Left side of '" + op + "'");
            double r = toNumber(right, "Right side of '" + op + "'");
            return switch (op)
            {
                case ">"  -> l > r;
                case "<"  -> l < r;
                case ">=" -> l >= r;
                case "<=" -> l <= r;
                default   -> throw new ControlScriptException("Unknown comparison: " + op, 0);
            };
        }

        throw new ControlScriptException("Unknown operator: " + op, 0);
    }

    // ----- Helpers --------------------------------------------------------

    /**
     * Resolves a get() key argument.
     * Bare identifiers like get(time) are treated as the literal key string "time".
     * If the identifier matches a declared variable, uses the variable's value instead.
     */
    private String resolveKey(Parser.Node keyNode, Map<String, Object> scope) throws ControlScriptException
    {
        if (keyNode instanceof Parser.VarRefNode ref)
        {
            if (scope.containsKey(ref.name))
                return stringify(scope.get(ref.name));
            return ref.name;
        }
        return stringify(evalExpression(keyNode, scope));
    }

    /** Evaluates all arguments and returns them as a list. */
    private List<Object> evalArgs(List<Parser.Node> argNodes, Map<String, Object> scope) throws ControlScriptException
    {
        List<Object> result = new ArrayList<>(argNodes.size());
        for (Parser.Node arg : argNodes)
            result.add(evalExpression(arg, scope));
        return result;
    }

    /** Reads three consecutive arguments as x, y, z and returns a BlockPos. */
    private BlockPos coordsFromArgs(Parser.FuncCallNode node, int start, Map<String, Object> scope)
            throws ControlScriptException
    {
        int x = (int) toNumber(evalExpression(node.args.get(start),     scope), "x");
        int y = (int) toNumber(evalExpression(node.args.get(start + 1), scope), "y");
        int z = (int) toNumber(evalExpression(node.args.get(start + 2), scope), "z");
        return new BlockPos(x, y, z);
    }

    /**
     * Resolves a player target: @p (nearest), @r (random), @s (nearest for blocks), name.
     * Returns null if no matching player found.
     */
    private net.minecraft.server.level.ServerPlayer resolvePlayer(Parser.Node targetNode,
                                                                  Map<String, Object> scope) throws ControlScriptException
    {
        if (server == null || !(level instanceof ServerLevel sl)) return null;
        String target = resolveKey(targetNode, scope);
        return switch (target)
        {
            case "@p", "@s" ->
                    sl.getNearestPlayer(pos.getX(), pos.getY(), pos.getZ(), Double.MAX_VALUE, false)
                            instanceof net.minecraft.server.level.ServerPlayer sp ? sp : null;
            case "@r" ->
            {
                var players = server.getPlayerList().getPlayers();
                yield players.isEmpty() ? null : players.get(random.nextInt(players.size()));
            }
            default -> server.getPlayerList().getPlayerByName(target);
        };
    }

    /**
     * Parses a direction string. Valid values: north, south, east, west, up, down.
     */
    private Direction parseDirection(String s) throws ControlScriptException
    {
        return switch (s.toLowerCase())
        {
            case "north" -> Direction.NORTH;
            case "south" -> Direction.SOUTH;
            case "east"  -> Direction.EAST;
            case "west"  -> Direction.WEST;
            case "up"    -> Direction.UP;
            case "down"  -> Direction.DOWN;
            default      -> throw new ControlScriptException(
                    "Unknown direction: \"" + s + "\" — use north/south/east/west/up/down", 0);
        };
    }

    private boolean isTruthy(Object value)
    {
        if (value == null)              return false;
        if (value instanceof Boolean b) return b;
        if (value instanceof Double d)  return d != 0;
        if (value instanceof String s)  return !s.isEmpty();
        return true;
    }

    private boolean objectsEqual(Object a, Object b)
    {
        if (a == null && b == null) return true;
        if (a == null) return false;
        if (a instanceof Double da && b instanceof Double db) return da.equals(db);
        return a.equals(b);
    }

    /**
     * Converts a value to double. Throws with a clear message if it can't.
     * Public so addon authors can use it: Executor.toNumber(value, "context")
     */
    public static double toNumber(Object value, String context) throws ControlScriptException
    {
        if (value instanceof Double d) return d;
        if (value instanceof String s)
        {
            try { return Double.parseDouble(s); }
            catch (NumberFormatException ignored) {}
        }
        throw new ControlScriptException(context + " must be a number (got: " + stringify(value) + ")", 0);
    }

    /**
     * Converts a value to its string representation.
     * Integers are shown without decimal (5.0 → "5").
     * Public so addon authors can use it.
     */
    public static String stringify(Object value)
    {
        if (value == null) return "nil";
        if (value instanceof Double d)
        {
            if (d == Math.floor(d) && !Double.isInfinite(d)) return String.valueOf(d.longValue());
            return String.valueOf(d);
        }
        return String.valueOf(value);
    }

    /**
     * Extracts a number argument from an arg list.
     * Throws a clear error if missing or wrong type.
     * Public for addon authors: Executor.argNumber(args, 0, "myFunc")
     */
    public static double argNumber(List<Object> args, int index, String funcName) throws ControlScriptException
    {
        if (index >= args.size())
            throw new ControlScriptException(funcName + "() missing argument " + (index + 1), 0);
        return toNumber(args.get(index), funcName + " arg " + (index + 1));
    }

    /**
     * Extracts a string argument from an arg list.
     * Public for addon authors: Executor.argString(args, 0, "myFunc")
     */
    public static String argString(List<Object> args, int index, String funcName) throws ControlScriptException
    {
        if (index >= args.size())
            throw new ControlScriptException(funcName + "() missing argument " + (index + 1), 0);
        return stringify(args.get(index));
    }

    private CommandSourceStack createCommandSource()
    {
        return server.createCommandSourceStack()
                .withPosition(pos.getCenter())
                .withLevel((ServerLevel) level)
                .withSuppressedOutput()
                .withMaximumPermission(4);
    }
}