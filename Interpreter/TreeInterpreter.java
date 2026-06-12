package Interpreter;

import Lexer.TokenType;
import Parser.Ast.*;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class TreeInterpreter {
    private RuntimeEnvironment environment = new RuntimeEnvironment();

    public void interpret(List<Statement> statements) {
        try {
            for (Statement statement : statements) {
                execute(statement);
            }
        } catch (Exception ex) {
            System.err.println("[CRITICAL RUNTIME ERROR]: " + ex.getMessage());
        }
    }

    private void execute(Statement stmt) {
        if (stmt instanceof PrintStatement) {
            PrintStatement p = (PrintStatement) stmt;
            Object value = evaluate(p.getExpression());
            System.out.println(formatValue(value));
            return;
        }
        if (stmt instanceof VarStatement) {
            VarStatement v = (VarStatement) stmt;
            Object initValue = null;
            if (v.getInitializer() != null) {
                initValue = evaluate(v.getInitializer());
            }
            environment.define(v.getName(), initValue);
            return;
        }
        if (stmt instanceof ExpressionStatement) {
            ExpressionStatement e = (ExpressionStatement) stmt;
            evaluate(e.getExpression());
            return;
        }
        if (stmt instanceof BlockStatement) {
            BlockStatement b = (BlockStatement) stmt;
            RuntimeEnvironment previousEnv = environment;
            environment = new RuntimeEnvironment(previousEnv);
            try {
                for (Statement innerStmt : b.getStatements()) {
                    execute(innerStmt);
                }
            } finally {
                environment = previousEnv;
            }
            return;
        }
        if (stmt instanceof IfStatement) {
            IfStatement i = (IfStatement) stmt;
            if (isTruthy(evaluate(i.getCondition()))) {
                execute(i.getThenBranch());
            } else if (i.getElseBranch() != null) {
                execute(i.getElseBranch());
            }
            return;
        }
        if (stmt instanceof WhileStatement) {
            WhileStatement w = (WhileStatement) stmt;
            while (isTruthy(evaluate(w.getCondition()))) {
                execute(w.getBody());
            }
            return;
        }
        if (stmt instanceof FunctionStatement) {
            FunctionStatement f = (FunctionStatement) stmt;
            environment.defineFunction(f.getName(), f);
            return;
        }
        if (stmt instanceof ReturnStatement) {
            ReturnStatement r = (ReturnStatement) stmt;
            Object returnValue = null;
            if (r.getValue() != null) {
                returnValue = evaluate(r.getValue());
            }
            throw new ReturnException(returnValue);
        }
        throw new RuntimeException("Неизвестная инструкция: " + stmt.getClass().getSimpleName());
    }

    private Object evaluate(Expression expr) {
        if (expr instanceof NumberExpression) {
            return ((NumberExpression) expr).getValue();
        }
        if (expr instanceof BoolExpression) {
            return ((BoolExpression) expr).getValue();
        }
        if (expr instanceof StringExpression) {
            return ((StringExpression) expr).getValue();
        }
        if (expr instanceof VariableExpression) {
            VariableExpression v = (VariableExpression) expr;
            return environment.get(v.getName());
        }
        if (expr instanceof AssignExpression) {
            AssignExpression a = (AssignExpression) expr;
            Object val = evaluate(a.getValue());
            environment.assign(a.getName(), val);
            return val;
        }
        if (expr instanceof BinaryExpression) {
            return evaluateBinary((BinaryExpression) expr);
        }
        if (expr instanceof UnaryExpression) {
            UnaryExpression u = (UnaryExpression) expr;
            Object rightVal = evaluate(u.getRight());
            if (u.getOperator() == TokenType.MINUS) {
                return -toDouble(rightVal);
            }
            if (u.getOperator() == TokenType.EXCL) {
                return !isTruthy(rightVal);
            }
            return rightVal;
        }
        if (expr instanceof CallExpression) {
            return evaluateCall((CallExpression) expr);
        }
        if (expr instanceof ArrayExpression) {
            return evaluateArray((ArrayExpression) expr);
        }
        if (expr instanceof IndexExpression) {
            return evaluateIndex((IndexExpression) expr);
        }
        if (expr instanceof IndexAssignExpression) {
            return evaluateIndexAssign((IndexAssignExpression) expr);
        }
        throw new RuntimeException("Неизвестное выражение: " + expr.getClass().getSimpleName());
    }

    private Object evaluateBinary(BinaryExpression b) {
        TokenType op = b.getOperator();

        if (op == TokenType.OR) {
            Object leftOr = evaluate(b.getLeft());
            if (isTruthy(leftOr)) {
                return true;
            }
            return isTruthy(evaluate(b.getRight()));
        }
        if (op == TokenType.AND) {
            Object leftAnd = evaluate(b.getLeft());
            if (!isTruthy(leftAnd)) {
                return false;
            }
            return isTruthy(evaluate(b.getRight()));
        }

        Object left = evaluate(b.getLeft());
        Object right = evaluate(b.getRight());

        switch (op) {
            case MINUS:
                return toDouble(left) - toDouble(right);
            case SLASH:
                double divisor = toDouble(right);
                if (divisor == 0.0) {
                    throw new RuntimeException("Деление на ноль!");
                }
                return toDouble(left) / divisor;
            case STAR:
                return toDouble(left) * toDouble(right);
            case PLUS:
                if (left instanceof Double && right instanceof Double) {
                    return (Double) left + (Double) right;
                }
                if (left instanceof String || right instanceof String) {
                    return String.valueOf(left) + String.valueOf(right);
                }
                break;
            case GT:
                return toDouble(left) > toDouble(right);
            case GTEQ:
                return toDouble(left) >= toDouble(right);
            case LT:
                return toDouble(left) < toDouble(right);
            case LTEQ:
                return toDouble(left) <= toDouble(right);
            case EQEQ:
                return isEqual(left, right);
            case NEQ:
                return !isEqual(left, right);
            default:
                break;
        }
        throw new RuntimeException("Неизвестный бинарный оператор.");
    }

    private List<Object> evaluateArray(ArrayExpression expr) {
        List<Object> values = new ArrayList<>();
        for (Expression element : expr.getElements()) {
            values.add(evaluate(element));
        }
        return values;
    }

    private Object evaluateIndex(IndexExpression expr) {
        Object object = evaluate(expr.getObject());
        int index = toIndex(evaluate(expr.getIndex()));
        List<Object> array = requireArray(object, expr.getLine(), expr.getColumn());
        checkBounds(array, index, expr.getLine(), expr.getColumn());
        return array.get(index);
    }

    private Object evaluateIndexAssign(IndexAssignExpression expr) {
        Object object = evaluate(expr.getObject());
        int index = toIndex(evaluate(expr.getIndex()));
        Object value = evaluate(expr.getValue());
        List<Object> array = requireArray(object, expr.getLine(), expr.getColumn());
        checkBounds(array, index, expr.getLine(), expr.getColumn());
        array.set(index, value);
        return value;
    }

    @SuppressWarnings("unchecked")
    private static List<Object> requireArray(Object object, int line, int column) {
        if (object instanceof List) {
            return (List<Object>) object;
        }
        throw new RuntimeException("[Runtime Error] Line " + line + ", Col " + column
                + ": ожидался массив, получено: " + object);
    }

    private static int toIndex(Object indexObj) {
        if (!(indexObj instanceof Number)) {
            throw new RuntimeException("[Runtime Error] Индекс массива должен быть числом, получено: " + indexObj);
        }
        double raw = ((Number) indexObj).doubleValue();
        if (raw != Math.floor(raw) || raw < 0) {
            throw new RuntimeException("[Runtime Error] Индекс массива должен быть неотрицательным целым числом.");
        }
        return (int) raw;
    }

    private static void checkBounds(List<Object> array, int index, int line, int column) {
        if (index < 0 || index >= array.size()) {
            throw new RuntimeException("[Runtime Error] Line " + line + ", Col " + column
                    + ": индекс " + index + " вне границ массива (размер " + array.size() + ").");
        }
    }

    private Object evaluateCall(CallExpression call) {
        FunctionStatement functionDecl = environment.getFunction(call.getCalleeName());
        List<Object> args = new ArrayList<>();
        for (Expression argExpr : call.getArguments()) {
            args.add(evaluate(argExpr));
        }

        RuntimeEnvironment callEnv = new RuntimeEnvironment(environment);
        for (int i = 0; i < functionDecl.getParameters().size(); i++) {
            String paramName = functionDecl.getParameters().get(i);
            Object argValue = i < args.size() ? args.get(i) : null;
            callEnv.define(paramName, argValue);
        }

        RuntimeEnvironment previousEnv = environment;
        environment = callEnv;
        try {
            for (Statement inner : functionDecl.getBody().getStatements()) {
                execute(inner);
            }
        } catch (ReturnException ret) {
            return ret.getValue();
        } finally {
            environment = previousEnv;
        }
        return null;
    }

    private static double toDouble(Object obj) {
        if (obj instanceof Number) {
            return ((Number) obj).doubleValue();
        }
        throw new RuntimeException("[Runtime Error] Ожидалось число, получено: " + obj);
    }

    private boolean isTruthy(Object obj) {
        if (obj == null) {
            return false;
        }
        if (obj instanceof Boolean) {
            return (Boolean) obj;
        }
        return true;
    }

    private static String formatValue(Object value) {
        if (value == null) {
            return "null";
        }
        if (value instanceof Double) {
            double d = (Double) value;
            if (d == Math.floor(d) && !Double.isInfinite(d)) {
                return String.valueOf((long) d);
            }
            return String.valueOf(d);
        }
        if (value instanceof List) {
            List<?> list = (List<?>) value;
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < list.size(); i++) {
                if (i > 0) {
                    sb.append(", ");
                }
                sb.append(formatValue(list.get(i)));
            }
            sb.append(']');
            return sb.toString();
        }
        return String.valueOf(value);
    }

    private boolean isEqual(Object a, Object b) {
        if (a == null && b == null) {
            return true;
        }
        if (a == null) {
            return false;
        }
        if (a instanceof Double && b instanceof Double) {
            return Double.compare((Double) a, (Double) b) == 0;
        }
        if (a instanceof List && b instanceof List) {
            List<?> la = (List<?>) a;
            List<?> lb = (List<?>) b;
            if (la.size() != lb.size()) {
                return false;
            }
            for (int i = 0; i < la.size(); i++) {
                if (!isEqual(la.get(i), lb.get(i))) {
                    return false;
                }
            }
            return true;
        }
        return Objects.equals(a, b);
    }
}
