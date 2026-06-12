package Optimizer;

import Lexer.TokenType;
import Parser.Ast.*;

import java.util.List;
import java.util.stream.Collectors;

public final class AstPrinter {
    private final StringBuilder sb = new StringBuilder();
    private int indent;

    public String print(List<Statement> statements) {
        sb.setLength(0);
        indent = 0;
        for (Statement stmt : statements) {
            printStatement(stmt);
        }
        return sb.toString().trim();
    }

    private void printStatement(Statement stmt) {
        if (stmt instanceof VarStatement) {
            VarStatement v = (VarStatement) stmt;
            line("Var " + v.getName()
                    + (v.getInitializer() != null ? " = " + printExpr(v.getInitializer()) : ""));
        } else if (stmt instanceof PrintStatement) {
            line("Print " + printExpr(((PrintStatement) stmt).getExpression()));
        } else if (stmt instanceof ExpressionStatement) {
            line("Expr " + printExpr(((ExpressionStatement) stmt).getExpression()));
        } else if (stmt instanceof IfStatement) {
            IfStatement i = (IfStatement) stmt;
            line("If " + printExpr(i.getCondition()) + " {");
            indent++;
            printStatement(i.getThenBranch());
            indent--;
            if (i.getElseBranch() != null) {
                line("} Else {");
                indent++;
                printStatement(i.getElseBranch());
                indent--;
            }
            line("}");
        } else if (stmt instanceof WhileStatement) {
            WhileStatement w = (WhileStatement) stmt;
            line("While " + printExpr(w.getCondition()) + " {");
            indent++;
            printStatement(w.getBody());
            indent--;
            line("}");
        } else if (stmt instanceof BlockStatement) {
            line("Block {");
            indent++;
            for (Statement inner : ((BlockStatement) stmt).getStatements()) {
                printStatement(inner);
            }
            indent--;
            line("}");
        } else if (stmt instanceof FunctionStatement) {
            FunctionStatement f = (FunctionStatement) stmt;
            String params = f.getParameters().stream().collect(Collectors.joining(", "));
            line("Function " + f.getName() + "(" + params + ") {");
            indent++;
            for (Statement inner : f.getBody().getStatements()) {
                printStatement(inner);
            }
            indent--;
            line("}");
        } else if (stmt instanceof ReturnStatement) {
            ReturnStatement r = (ReturnStatement) stmt;
            line("Return" + (r.getValue() != null ? " " + printExpr(r.getValue()) : ""));
        } else {
            line(stmt.getClass().getSimpleName());
        }
    }

    private String printExpr(Expression expr) {
        if (expr instanceof NumberExpression) {
            return formatNumber(((NumberExpression) expr).getValue());
        }
        if (expr instanceof StringExpression) {
            return "\"" + ((StringExpression) expr).getValue() + "\"";
        }
        if (expr instanceof BoolExpression) {
            return ((BoolExpression) expr).getValue() ? "true" : "false";
        }
        if (expr instanceof VariableExpression) {
            return ((VariableExpression) expr).getName();
        }
        if (expr instanceof AssignExpression) {
            AssignExpression a = (AssignExpression) expr;
            return a.getName() + " = " + printExpr(a.getValue());
        }
        if (expr instanceof UnaryExpression) {
            UnaryExpression u = (UnaryExpression) expr;
            return u.getOperator() + printExpr(u.getRight());
        }
        if (expr instanceof BinaryExpression) {
            BinaryExpression b = (BinaryExpression) expr;
            return "(" + printExpr(b.getLeft()) + " " + b.getOperator() + " " + printExpr(b.getRight()) + ")";
        }
        if (expr instanceof CallExpression) {
            CallExpression c = (CallExpression) expr;
            String args = c.getArguments().stream().map(this::printExpr).collect(Collectors.joining(", "));
            return c.getCalleeName() + "(" + args + ")";
        }
        if (expr instanceof ArrayExpression) {
            String elements = ((ArrayExpression) expr).getElements().stream()
                    .map(this::printExpr)
                    .collect(Collectors.joining(", "));
            return "[" + elements + "]";
        }
        if (expr instanceof IndexExpression) {
            IndexExpression idx = (IndexExpression) expr;
            return printExpr(idx.getObject()) + "[" + printExpr(idx.getIndex()) + "]";
        }
        if (expr instanceof IndexAssignExpression) {
            IndexAssignExpression a = (IndexAssignExpression) expr;
            return printExpr(a.getObject()) + "[" + printExpr(a.getIndex()) + "] = " + printExpr(a.getValue());
        }
        return expr.getClass().getSimpleName();
    }

    private void line(String text) {
        sb.append("  ".repeat(indent)).append(text).append('\n');
    }

    private static String formatNumber(double value) {
        if (value == Math.floor(value) && !Double.isInfinite(value)) {
            return String.valueOf((long) value);
        }
        return String.valueOf(value);
    }
}
