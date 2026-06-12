package Parser.Ast;

public class NumberExpression extends Expression {
    private final double value;

    public NumberExpression(int line, int column, double value) {
        super(line, column);
        this.value = value;
    }

    public double getValue() {
        return value;
    }
}
