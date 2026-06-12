package Parser.Ast;

public class IndexExpression extends Expression {
    private final Expression object;
    private final Expression index;

    public IndexExpression(int line, int column, Expression object, Expression index) {
        super(line, column);
        this.object = object;
        this.index = index;
    }

    public Expression getObject() {
        return object;
    }

    public Expression getIndex() {
        return index;
    }
}
