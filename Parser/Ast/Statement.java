package Parser.Ast;

public abstract class Statement {
    private final int line;
    private final int column;

    protected Statement(int line, int column) {
        this.line = line;
        this.column = column;
    }

    public int getLine() {
        return line;
    }

    public int getColumn() {
        return column;
    }
}
