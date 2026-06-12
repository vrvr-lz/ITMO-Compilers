package Parser.Ast;

public class ReturnStatement extends Statement {
    private final Expression value;

    public ReturnStatement(int line, int column, Expression value) {
        super(line, column);
        this.value = value;
    }

    public Expression getValue() {
        return value;
    }
}
