package Parser.Ast;

public class PrintStatement extends Statement {
    private final Expression expression;

    public PrintStatement(int line, int column, Expression expression) {
        super(line, column);
        this.expression = expression;
    }

    public Expression getExpression() {
        return expression;
    }
}
