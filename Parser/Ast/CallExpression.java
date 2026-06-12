package Parser.Ast;

import java.util.List;

public class CallExpression extends Expression {
    private final String calleeName;
    private final List<Expression> arguments;

    public CallExpression(int line, int column, String calleeName, List<Expression> arguments) {
        super(line, column);
        this.calleeName = calleeName;
        this.arguments = arguments;
    }

    public String getCalleeName() {
        return calleeName;
    }

    public List<Expression> getArguments() {
        return arguments;
    }
}
