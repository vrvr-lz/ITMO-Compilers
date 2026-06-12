package Parser.Ast;

public class BoolExpression extends Expression {
    private final boolean value;

    public BoolExpression(int line, int column, boolean value) {
        super(line, column);
        this.value = value;
    }

    public boolean getValue() {
        return value;
    }
}
