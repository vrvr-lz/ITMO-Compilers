package Parser.Ast;

public class IndexAssignExpression extends Expression {
    private final Expression object;
    private final Expression index;
    private final Expression value;

    public IndexAssignExpression(int line, int column, Expression object, Expression index, Expression value) {
        super(line, column);
        this.object = object;
        this.index = index;
        this.value = value;
    }

    public Expression getObject() {
        return object;
    }

    public Expression getIndex() {
        return index;
    }

    public Expression getValue() {
        return value;
    }
}
