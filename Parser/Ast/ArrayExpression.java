package Parser.Ast;

import java.util.Collections;
import java.util.List;

public class ArrayExpression extends Expression {
    private final List<Expression> elements;

    public ArrayExpression(int line, int column, List<Expression> elements) {
        super(line, column);
        this.elements = Collections.unmodifiableList(elements);
    }

    public List<Expression> getElements() {
        return elements;
    }
}
