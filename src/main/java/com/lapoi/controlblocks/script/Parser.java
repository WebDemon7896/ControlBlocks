package com.lapoi.controlblocks.script;

import java.util.ArrayList;
import java.util.List;

public class Parser
{
    // AST node types

    public abstract static class Node {}

    public static class ProgramNode extends Node
    {
        public final List<Node> statements;
        public ProgramNode(List<Node> statements) { this.statements = statements; }
    }

    public static class AssignNode extends Node
    {
        public final String name;
        public final Node value;
        public final boolean isDeclaration;
        public AssignNode(String name, Node value, boolean isDeclaration)
        {
            this.name = name;
            this.value = value;
            this.isDeclaration = isDeclaration;
        }
    }

    public static class FuncCallNode extends Node
    {
        public final String name;
        public final List<Node> args;
        public FuncCallNode(String name, List<Node> args) { this.name = name; this.args = args; }
    }

    // run() is special — raw string, variables resolved at runtime
    public static class RunCallNode extends Node
    {
        public final String rawArgs;
        public RunCallNode(String rawArgs) { this.rawArgs = rawArgs; }
    }

    public static class IfNode extends Node
    {
        public static class Branch
        {
            public final Node condition;
            public final List<Node> body;
            public Branch(Node condition, List<Node> body) { this.condition = condition; this.body = body; }
        }
        public final List<Branch> branches;
        public IfNode(List<Branch> branches) { this.branches = branches; }
    }

    public static class WhileNode extends Node
    {
        public final Node condition;
        public final List<Node> body;
        public WhileNode(Node condition, List<Node> body) { this.condition = condition; this.body = body; }
    }

    public static class ForNode extends Node
    {
        public final String varName;
        public final Node start;
        public final Node stop;
        public final Node step; // null = default step of 1
        public final List<Node> body;
        public ForNode(String varName, Node start, Node stop, Node step, List<Node> body)
        {
            this.varName = varName;
            this.start   = start;
            this.stop    = stop;
            this.step    = step;
            this.body    = body;
        }
    }

    public static class FuncDefNode extends Node
    {
        public final String name;
        public final List<String> params;
        public final List<Node> body;
        public FuncDefNode(String name, List<String> params, List<Node> body)
        {
            this.name   = name;
            this.params = params;
            this.body   = body;
        }
    }

    public static class ReturnNode extends Node
    {
        public final Node value; // null = bare return
        public ReturnNode(Node value) { this.value = value; }
    }

    public static class BinaryNode extends Node
    {
        public final Node left;
        public final String op;
        public final Node right;
        public BinaryNode(Node left, String op, Node right) { this.left = left; this.op = op; this.right = right; }
    }

    public static class LiteralNode extends Node
    {
        public final Object value;
        public LiteralNode(Object value) { this.value = value; }
    }

    public static class VarRefNode extends Node
    {
        public final String name;
        public VarRefNode(String name) { this.name = name; }
    }

    // parser state

    private final List<Token> tokens;
    private final String source;
    private int pos;

    public Parser(List<Token> tokens, String source)
    {
        this.tokens = tokens;
        this.source = source;
        this.pos    = 0;
    }

    public ProgramNode parse() throws ControlScriptException
    {
        List<Node> statements = new ArrayList<>();
        skipNewlines();
        while (!isAtEnd()) { statements.add(parseStatement()); skipNewlines(); }
        return new ProgramNode(statements);
    }

    private Node parseStatement() throws ControlScriptException
    {
        Token t = peek();

        if (t.type == Token.Type.VAR)       return parseVarDecl();
        if (t.type == Token.Type.IF)        return parseIf();
        if (t.type == Token.Type.WHILE)     return parseWhile();
        if (t.type == Token.Type.FOR)       return parseFor();
        if (t.type == Token.Type.FUNCTION)  return parseFuncDef();
        if (t.type == Token.Type.RETURN)    return parseReturn();

        if (t.type == Token.Type.IDENTIFIER)
        {
            Token next = peekAt(1);
            if (next.type == Token.Type.ASSIGN) return parseAssignment();
            if (next.type == Token.Type.LPAREN) return parseFuncCallStatement();
            throw new ControlScriptException("unexpected token '" + t.value + "'", t.line);
        }

        throw new ControlScriptException("unexpected token '" + t.value + "'", t.line);
    }

    private Node parseVarDecl() throws ControlScriptException
    {
        consume(Token.Type.VAR, "expected 'var'");
        Token name = consume(Token.Type.IDENTIFIER, "expected variable name after 'var'");
        consume(Token.Type.ASSIGN, "expected '='");
        return new AssignNode(name.value, parseExpression(), true);
    }

    private Node parseAssignment() throws ControlScriptException
    {
        Token name = consume(Token.Type.IDENTIFIER, "expected variable name");
        consume(Token.Type.ASSIGN, "expected '='");
        return new AssignNode(name.value, parseExpression(), false);
    }

    private Node parseFuncCallStatement() throws ControlScriptException
    {
        Token name = consume(Token.Type.IDENTIFIER, "expected function name");
        if (name.value.equals("run")) return parseRunCall();
        consume(Token.Type.LPAREN, "expected '(' after " + name.value);
        List<Node> args = parseArgList();
        consume(Token.Type.RPAREN, "expected ')'");
        return new FuncCallNode(name.value, args);
    }

    private List<Node> parseArgList() throws ControlScriptException
    {
        List<Node> args = new ArrayList<>();
        if (peek().type == Token.Type.RPAREN) return args;
        args.add(parseExpression());
        while (peek().type == Token.Type.COMMA) { advance(); args.add(parseExpression()); }
        return args;
    }

    // TODO: run() arg parsing is a bit fragile, might break with complex expressions
    private Node parseRunCall() throws ControlScriptException
    {
        consume(Token.Type.LPAREN, "expected '(' after 'run'");
        StringBuilder raw = new StringBuilder();
        int depth = 1;
        while (!isAtEnd() && depth > 0)
        {
            Token t = peek();
            if (t.type == Token.Type.LPAREN)      { advance(); depth++; if (raw.length() > 0) raw.append(" "); raw.append("("); }
            else if (t.type == Token.Type.RPAREN) { advance(); depth--; if (depth > 0) { if (raw.length() > 0) raw.append(" "); raw.append(")"); } }
            else { advance(); if (raw.length() > 0) raw.append(" "); raw.append(t.value); }
        }
        return new RunCallNode(raw.toString().trim());
    }

    private Node parseIf() throws ControlScriptException
    {
        List<IfNode.Branch> branches = new ArrayList<>();
        consume(Token.Type.IF, "expected 'if'");
        Node cond = parseCondition();
        consume(Token.Type.THEN, "expected 'then'");
        skipNewlines();
        branches.add(new IfNode.Branch(cond, parseBody()));

        while (peek().type == Token.Type.ELSEIF)
        {
            advance();
            Node elseifCond = parseCondition();
            consume(Token.Type.THEN, "expected 'then' after elseif");
            skipNewlines();
            branches.add(new IfNode.Branch(elseifCond, parseBody()));
        }

        if (peek().type == Token.Type.ELSE) { advance(); skipNewlines(); branches.add(new IfNode.Branch(null, parseBody())); }
        consume(Token.Type.END, "expected 'end' to close if");
        return new IfNode(branches);
    }

    private Node parseWhile() throws ControlScriptException
    {
        consume(Token.Type.WHILE, "expected 'while'");
        Node cond = parseCondition();
        consume(Token.Type.THEN, "expected 'then' after while condition");
        skipNewlines();
        List<Node> body = parseBody();
        consume(Token.Type.END, "expected 'end' to close while");
        return new WhileNode(cond, body);
    }

    private Node parseFor() throws ControlScriptException
    {
        consume(Token.Type.FOR, "expected 'for'");
        Token varName = consume(Token.Type.IDENTIFIER, "expected variable name after 'for'");
        consume(Token.Type.ASSIGN, "expected '='");
        Node start = parseExpression();
        consume(Token.Type.COMMA, "expected ',' after start value");
        Node stop = parseExpression();

        Node step = null;
        if (peek().type == Token.Type.COMMA) { advance(); step = parseExpression(); }

        consume(Token.Type.THEN, "expected 'then' after for range");
        skipNewlines();
        List<Node> body = parseBody();
        consume(Token.Type.END, "expected 'end' to close for");
        return new ForNode(varName.value, start, stop, step, body);
    }

    private Node parseFuncDef() throws ControlScriptException
    {
        consume(Token.Type.FUNCTION, "expected 'function'");
        Token name = consume(Token.Type.IDENTIFIER, "expected function name");
        consume(Token.Type.LPAREN, "expected '('");

        List<String> params = new ArrayList<>();
        if (peek().type != Token.Type.RPAREN)
        {
            params.add(consume(Token.Type.IDENTIFIER, "expected param name").value);
            while (peek().type == Token.Type.COMMA)
            {
                advance();
                params.add(consume(Token.Type.IDENTIFIER, "expected param name").value);
            }
        }
        consume(Token.Type.RPAREN, "expected ')'");
        skipNewlines();
        List<Node> body = parseBody();
        consume(Token.Type.END, "expected 'end' to close function");
        return new FuncDefNode(name.value, params, body);
    }

    private Node parseReturn() throws ControlScriptException
    {
        consume(Token.Type.RETURN, "expected 'return'");
        Token next = peek();
        boolean hasVal = next.type != Token.Type.END
                && next.type != Token.Type.ELSE
                && next.type != Token.Type.ELSEIF
                && next.type != Token.Type.EOF;
        return new ReturnNode(hasVal ? parseExpression() : null);
    }

    private List<Node> parseBody() throws ControlScriptException
    {
        List<Node> stmts = new ArrayList<>();
        while (!isAtEnd()
                && peek().type != Token.Type.END
                && peek().type != Token.Type.ELSE
                && peek().type != Token.Type.ELSEIF)
        {
            stmts.add(parseStatement());
            skipNewlines();
        }
        return stmts;
    }

    private Node parseCondition() throws ControlScriptException
    {
        Node left = parseExpression();
        Token op = peek();
        if (op.type == Token.Type.EQ  || op.type == Token.Type.NEQ
                || op.type == Token.Type.GT  || op.type == Token.Type.LT
                || op.type == Token.Type.GTE || op.type == Token.Type.LTE)
        {
            advance();
            return new BinaryNode(left, op.value, parseExpression());
        }
        throw new ControlScriptException("expected comparison operator", op.line);
    }

    private Node parseExpression() throws ControlScriptException
    {
        Node left = parseTerm();
        while (peek().type == Token.Type.PLUS || peek().type == Token.Type.MINUS || peek().type == Token.Type.DOTDOT)
        {
            String op = advance().value;
            left = new BinaryNode(left, op, parseTerm());
        }
        return left;
    }

    private Node parseTerm() throws ControlScriptException
    {
        Node left = parseFactor();
        while (peek().type == Token.Type.STAR || peek().type == Token.Type.SLASH)
        {
            String op = advance().value;
            left = new BinaryNode(left, op, parseFactor());
        }
        return left;
    }

    private Node parseFactor() throws ControlScriptException
    {
        Token t = peek();
        if (t.type == Token.Type.NUMBER)     { advance(); return new LiteralNode(Double.parseDouble(t.value)); }
        if (t.type == Token.Type.STRING)     { advance(); return new LiteralNode(t.value); }
        if (t.type == Token.Type.BOOLEAN)    { advance(); return new LiteralNode(t.value.equals("true")); }
        if (t.type == Token.Type.IDENTIFIER) { if (peekAt(1).type == Token.Type.LPAREN) return parseFuncCallExpr(); advance(); return new VarRefNode(t.value); }
        if (t.type == Token.Type.LPAREN)     { advance(); Node inner = parseExpression(); consume(Token.Type.RPAREN, "expected ')'"); return inner; }
        throw new ControlScriptException("unexpected '" + t.value + "' in expression", t.line);
    }

    private Node parseFuncCallExpr() throws ControlScriptException
    {
        Token name = consume(Token.Type.IDENTIFIER, "expected function name");
        consume(Token.Type.LPAREN, "expected '('");
        List<Node> args = parseArgList();
        consume(Token.Type.RPAREN, "expected ')'");
        return new FuncCallNode(name.value, args);
    }

    private Token peek()             { return tokens.get(pos); }
    private Token peekAt(int offset) { int i = pos + offset; return (i < tokens.size()) ? tokens.get(i) : tokens.get(tokens.size() - 1); }
    private Token advance()          { Token t = tokens.get(pos); if (!isAtEnd()) pos++; return t; }
    private boolean isAtEnd()        { return tokens.get(pos).type == Token.Type.EOF; }
    private void skipNewlines()      { /* newlines handled by lexer */ }

    private Token consume(Token.Type expected, String msg) throws ControlScriptException
    {
        Token t = peek();
        if (t.type != expected) throw new ControlScriptException(msg + " (got '" + t.value + "')", t.line);
        return advance();
    }
}