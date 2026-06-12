package Parser.Ast;

public class StringExpression extends Expression {
    private final String value;

    public StringExpression(int line, int column, String value) {
        super(line, column);
        this.value = value;
    }

    public String getValue() {
        return value;
    }
}
