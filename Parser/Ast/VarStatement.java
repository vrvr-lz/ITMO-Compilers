package Parser.Ast;

public class VarStatement extends Statement {
    private final String name;
    private final Expression initializer;

    public VarStatement(int line, int column, String name, Expression initializer) {
        super(line, column);
        this.name = name;
        this.initializer = initializer;
    }

    public String getName() {
        return name;
    }

    public Expression getInitializer() {
        return initializer;
    }
}
