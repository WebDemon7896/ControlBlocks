package com.lapoi.controlblocks.script;

import java.util.ArrayList;
import java.util.List;

public class Lexer
{
    private final String source;
    private int pos;
    private int line;

    public Lexer(String source)
    {
        this.source = source;
        this.pos = 0;
        this.line = 1;
    }

    public List<Token> tokenize() throws ControlScriptException
    {
        List<Token> tokens = new ArrayList<>();

        while (pos < source.length())
        {
            skipWhitespaceAndComments();
            if (pos >= source.length()) break;

            char c = source.charAt(pos);

            if (Character.isDigit(c) || (c == '-' && pos + 1 < source.length() && Character.isDigit(source.charAt(pos + 1)) && (tokens.isEmpty() || isOperatorContext(tokens))))
                tokens.add(readNumber());
            else if (c == '"')
                tokens.add(readString());
            else if (Character.isLetter(c) || c == '_' || c == '@')
                tokens.add(readIdentifierOrKeyword());
            else if (c == '.' && peek(1) == '.') { tokens.add(new Token(Token.Type.DOTDOT, "..", line)); pos += 2; }
            else if (c == '=' && peek(1) == '=') { tokens.add(new Token(Token.Type.EQ,    "==", line)); pos += 2; }
            else if (c == '!' && peek(1) == '=') { tokens.add(new Token(Token.Type.NEQ,   "!=", line)); pos += 2; }
            else if (c == '>' && peek(1) == '=') { tokens.add(new Token(Token.Type.GTE,   ">=", line)); pos += 2; }
            else if (c == '<' && peek(1) == '=') { tokens.add(new Token(Token.Type.LTE,   "<=", line)); pos += 2; }
            else if (c == '=') { tokens.add(new Token(Token.Type.ASSIGN, "=",  line)); pos++; }
            else if (c == '>') { tokens.add(new Token(Token.Type.GT,     ">",  line)); pos++; }
            else if (c == '<') { tokens.add(new Token(Token.Type.LT,     "<",  line)); pos++; }
            else if (c == '+') { tokens.add(new Token(Token.Type.PLUS,   "+",  line)); pos++; }
            else if (c == '-') { tokens.add(new Token(Token.Type.MINUS,  "-",  line)); pos++; }
            else if (c == '*') { tokens.add(new Token(Token.Type.STAR,   "*",  line)); pos++; }
            else if (c == '/') { tokens.add(new Token(Token.Type.SLASH,  "/",  line)); pos++; }
            else if (c == '(') { tokens.add(new Token(Token.Type.LPAREN, "(",  line)); pos++; }
            else if (c == ')') { tokens.add(new Token(Token.Type.RPAREN, ")",  line)); pos++; }
            else if (c == ',') { tokens.add(new Token(Token.Type.COMMA,  ",",  line)); pos++; }
            else if (c == '\n') { line++; pos++; }
            else { pos++; } // skip unknown chars (e.g. stray \r)
        }

        tokens.add(new Token(Token.Type.EOF, "", line));
        return tokens;
    }

    private Token readNumber() throws ControlScriptException
    {
        int start = pos;
        if (source.charAt(pos) == '-') pos++;
        while (pos < source.length() && (Character.isDigit(source.charAt(pos)) || source.charAt(pos) == '.')) pos++;
        String num = source.substring(start, pos);
        try { Double.parseDouble(num); }
        catch (NumberFormatException e) { throw new ControlScriptException("invalid number: " + num, line); }
        return new Token(Token.Type.NUMBER, num, line);
    }

    private Token readString() throws ControlScriptException
    {
        pos++; // skip opening quote
        StringBuilder sb = new StringBuilder();
        while (pos < source.length())
        {
            char c = source.charAt(pos);
            if (c == '"') { pos++; break; }
            if (c == '\n') throw new ControlScriptException("unterminated string on line " + line, line);
            if (c == '\\' && pos + 1 < source.length())
            {
                pos++;
                char esc = source.charAt(pos);
                if (esc == 'n') sb.append('\n');
                else if (esc == 't') sb.append('\t');
                else sb.append(esc);
            }
            else sb.append(c);
            pos++;
        }
        return new Token(Token.Type.STRING, sb.toString(), line);
    }

    private Token readIdentifierOrKeyword()
    {
        int start = pos;

        // handle @p, @a, @e etc.
        if (source.charAt(pos) == '@')
        {
            pos++;
            if (pos < source.length() && Character.isLetterOrDigit(source.charAt(pos))) pos++;
            return new Token(Token.Type.IDENTIFIER, source.substring(start, pos), line);
        }

        // allow dots in identifiers for player.health style keys
        while (pos < source.length() && (Character.isLetterOrDigit(source.charAt(pos))
                || source.charAt(pos) == '_'
                || source.charAt(pos) == ':'
                || (source.charAt(pos) == '.' && pos + 1 < source.length() && Character.isLetter(source.charAt(pos + 1)))))
            pos++;

        String word = source.substring(start, pos);
        return switch (word)
        {
            case "var"      -> new Token(Token.Type.VAR,      word, line);
            case "if"       -> new Token(Token.Type.IF,       word, line);
            case "elseif"   -> new Token(Token.Type.ELSEIF,   word, line);
            case "else"     -> new Token(Token.Type.ELSE,     word, line);
            case "end"      -> new Token(Token.Type.END,      word, line);
            case "then"     -> new Token(Token.Type.THEN,     word, line);
            case "while"    -> new Token(Token.Type.WHILE,    word, line);
            case "for"      -> new Token(Token.Type.FOR,      word, line);
            case "function" -> new Token(Token.Type.FUNCTION, word, line);
            case "return"   -> new Token(Token.Type.RETURN,   word, line);
            case "true"     -> new Token(Token.Type.BOOLEAN,  word, line);
            case "false"    -> new Token(Token.Type.BOOLEAN,  word, line);
            default         -> new Token(Token.Type.IDENTIFIER, word, line);
        };
    }

    private void skipWhitespaceAndComments() throws ControlScriptException
    {
        while (pos < source.length())
        {
            char c = source.charAt(pos);
            if (c == ' ' || c == '\t' || c == '\r') { pos++; }
            else if (c == '\n') { break; }
            else if (c == '-' && peek(1) == '-' && peek(2) == '[' && peek(3) == '[')
            {
                // multi-line comment --[[ ... ]]
                pos += 4;
                while (pos + 1 < source.length())
                {
                    if (source.charAt(pos) == ']' && source.charAt(pos + 1) == ']') { pos += 2; break; }
                    if (source.charAt(pos) == '\n') line++;
                    pos++;
                }
            }
            else if (c == '-' && peek(1) == '-')
            {
                // single line comment
                while (pos < source.length() && source.charAt(pos) != '\n') pos++;
            }
            else break;
        }
    }

    private char peek(int offset)
    {
        int i = pos + offset;
        return i < source.length() ? source.charAt(i) : '\0';
    }

    // TODO: this could probably be simplified
    private boolean isOperatorContext(List<Token> tokens)
    {
        Token last = tokens.get(tokens.size() - 1);
        return last.type == Token.Type.ASSIGN  || last.type == Token.Type.PLUS
                || last.type == Token.Type.MINUS   || last.type == Token.Type.STAR
                || last.type == Token.Type.SLASH   || last.type == Token.Type.LPAREN
                || last.type == Token.Type.COMMA   || last.type == Token.Type.EQ
                || last.type == Token.Type.NEQ     || last.type == Token.Type.GT
                || last.type == Token.Type.LT      || last.type == Token.Type.GTE
                || last.type == Token.Type.LTE     || last.type == Token.Type.THEN;
    }
}