package Lexer;

import java.util.Collections;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.NoSuchElementException;

public final class Lexer {
    private final String input;
    private int position;
    private int line = 1;
    private int column = 1;

    private static final Map<String, TokenType> KEYWORDS = createKeywords();
    private static final Map<String, TokenType> OPERATORS = createOperators();

    public Lexer(String input) {
        this.input = (input != null) ? input : "";
    }

    public Iterable<Token> tokenize() {
        return () -> new Iterator<Token>() {
            private boolean emittedEof = false;

            @Override
            public boolean hasNext() {
                return !emittedEof;
            }

            @Override
            public Token next() {
                if (emittedEof) throw new NoSuchElementException();

                while (position < input.length()) {
                    char current = peek();

                    if (Character.isWhitespace(current)) {
                        nextChar();
                        continue;
                    }

                    if (current == '"') {
                        return readString();
                    }

                    if (Character.isDigit(current)) {
                        return readNumber();
                    }

                    if (Character.isLetter(current)) {
                        return readWord();
                    }

                    return readOperatorOrPunctuation();
                }

                emittedEof = true;
                return new Token(TokenType.EOF, "\0", position, line, column);
            }
        };
    }

    private Token readString() {
        int startPos = position;
        int startLine = line;
        int startCol = column;

        nextChar();
        StringBuilder sb = new StringBuilder();
        while (peek() != '"' && peek() != '\0' && peek() != '\n') {
            sb.append(nextChar());
        }
        if (peek() != '"') {
            throw new RuntimeException("[Lexer Error] Unterminated string at Line " + startLine + ", Column " + startCol);
        }
        nextChar();
        return new Token(TokenType.STRING, sb.toString(), startPos, startLine, startCol);
    }

    private Token readNumber() {
        int startPos = position;
        int startLine = line;
        int startCol = column;

        while (Character.isDigit(peek())) {
            nextChar();
        }

        String text = input.substring(startPos, position);
        return new Token(TokenType.NUMBER, text, startPos, startLine, startCol);
    }

    private Token readWord() {
        int startPos = position;
        int startLine = line;
        int startCol = column;

        while (Character.isLetterOrDigit(peek())) {
            nextChar();
        }

        String text = input.substring(startPos, position);
        TokenType type = KEYWORDS.getOrDefault(text, TokenType.ID);
        return new Token(type, text, startPos, startLine, startCol);
    }

    private Token readOperatorOrPunctuation() {
        int startPos = position;
        int startLine = line;
        int startCol = column;

        if (position + 1 < input.length()) {
            String twoChars = input.substring(position, position + 2);

            TokenType opType = OPERATORS.get(twoChars);
            if (opType != null) {
                nextChar();
                nextChar();
                return new Token(opType, twoChars, startPos, startLine, startCol);
            }
        }

        String oneChar = String.valueOf(input.charAt(position));
        TokenType type = OPERATORS.get(oneChar);
        if (type != null) {
            nextChar();
            return new Token(type, oneChar, startPos, startLine, startCol);
        }

        char badChar = peek();
        throw new RuntimeException("[Lexer Error] Unexpected character '" + badChar
                + "' at Line " + startLine + ", Column " + startCol);
    }

    private char peek() {
        return (position >= input.length()) ? '\0' : input.charAt(position);
    }

    private char nextChar() {
        if (position >= input.length()) return '\0';

        char current = input.charAt(position++);
        if (current == '\n') {
            line++;
            column = 1;
        } else {
            column++;
        }
        return current;
    }

    private static Map<String, TokenType> createKeywords() {
        Map<String, TokenType> m = new HashMap<>();
        m.put("var", TokenType.VAR);
        m.put("print", TokenType.PRINT);
        m.put("if", TokenType.IF);
        m.put("else", TokenType.ELSE);
        m.put("while", TokenType.WHILE);
        m.put("function", TokenType.FUNCTION);
        m.put("return", TokenType.RETURN);
        return Collections.unmodifiableMap(m);
    }

    private static Map<String, TokenType> createOperators() {
        Map<String, TokenType> m = new HashMap<>();
        m.put("==", TokenType.EQEQ);
        m.put("!=", TokenType.NEQ);
        m.put("<=", TokenType.LTEQ);
        m.put(">=", TokenType.GTEQ);
        m.put("&&", TokenType.AND);
        m.put("||", TokenType.OR);

        m.put("+", TokenType.PLUS);
        m.put("-", TokenType.MINUS);
        m.put("*", TokenType.STAR);
        m.put("/", TokenType.SLASH);

        m.put("=", TokenType.EQ);
        m.put("<", TokenType.LT);
        m.put(">", TokenType.GT);
        m.put("!", TokenType.EXCL);

        m.put("(", TokenType.LPAREN);
        m.put(")", TokenType.RPAREN);
        m.put("[", TokenType.LBRACKET);
        m.put("]", TokenType.RBRACKET);
        m.put("{", TokenType.LBRACE);
        m.put("}", TokenType.RBRACE);
        m.put(";", TokenType.SEMICOLON);
        m.put(",", TokenType.COMMA);
        return Collections.unmodifiableMap(m);
    }
}