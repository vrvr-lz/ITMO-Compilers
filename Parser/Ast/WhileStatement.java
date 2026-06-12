package Parser.Ast;

public class WhileStatement extends Statement {
    private final Expression condition;
    private final Statement body;

    public WhileStatement(int line, int column, Expression condition, Statement body) {
        super(line, column);
        this.condition = condition;
        this.body = body;
    }

    public Expression getCondition() {
        return condition;
    }

    public Statement getBody() {
        return body;
    }
}
