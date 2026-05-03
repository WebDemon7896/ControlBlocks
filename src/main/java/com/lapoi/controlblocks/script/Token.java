package com.lapoi.controlblocks.script;

public class Token
{
    public enum Type
    {
        // literals
        NUMBER, STRING, BOOLEAN,

        // identifiers
        IDENTIFIER,

        // keywords
        VAR, IF, ELSEIF, ELSE, END, THEN,
        WHILE, FOR, FUNCTION, RETURN,

        // operators
        PLUS, MINUS, STAR, SLASH,
        ASSIGN, EQ, NEQ, GT, LT, GTE, LTE,
        DOTDOT,

        // punctuation
        LPAREN, RPAREN, COMMA,

        EOF
    }

    public final Type type;
    public final String value;
    public final int line;

    public Token(Type type, String value, int line)
    {
        this.type  = type;
        this.value = value;
        this.line  = line;
    }

    @Override
    public String toString() { return "Token(" + type + ", \"" + value + "\", line=" + line + ")"; }
}