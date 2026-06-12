package Parser.Ast;

import java.util.List;

public class BlockStatement extends Statement {
    private final List<Statement> statements;

    public BlockStatement(int line, int column, List<Statement> statements) {
        super(line, column);
        this.statements = statements;
    }

    public List<Statement> getStatements() {
        return statements;
    }
}
