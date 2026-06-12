package Lexer;

public final class Token {
    private final TokenType type;
    private final String value;
    private final int position;
    private final int line;
    private final int column;

    public Token(TokenType type, String value, int position, int line, int column) {
        this.type = type;
        this.value = value;
        this.position = position;
        this.line = line;
        this.column = column;
    }

    public TokenType getType() {
        return type;
    }

    public String getValue() {
        return value;
    }

    public int getPosition() {
        return position;
    }

    public int getLine() {
        return line;
    }

    public int getColumn() {
        return column;
    }

    @Override
    public String toString() {
        return "[" + line + ":" + column + "] Token(" + type + ", '" + value + "')";
    }
}