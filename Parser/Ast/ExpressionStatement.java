package Parser.Ast;

public class ExpressionStatement extends Statement {
    private final Expression expression;

    public ExpressionStatement(int line, int column, Expression expression) {
        super(line, column);
        this.expression = expression;
    }

    public Expression getExpression() {
        return expression;
    }
}
