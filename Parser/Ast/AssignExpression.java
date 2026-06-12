package Parser.Ast;

public class AssignExpression extends Expression {
    private final String name;
    private final Expression value;

    public AssignExpression(int line, int column, String name, Expression value) {
        super(line, column);
        this.name = name;
        this.value = value;
    }

    public String getName() {
        return name;
    }

    public Expression getValue() {
        return value;
    }
}
