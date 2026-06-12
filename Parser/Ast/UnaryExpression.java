package Parser.Ast;

import Lexer.TokenType;

public class UnaryExpression extends Expression {
    private final TokenType operator;
    private final Expression right;

    public UnaryExpression(int line, int column, TokenType operator, Expression right) {
        super(line, column);
        this.operator = operator;
        this.right = right;
    }

    public TokenType getOperator() {
        return operator;
    }

    public Expression getRight() {
        return right;
    }
}
