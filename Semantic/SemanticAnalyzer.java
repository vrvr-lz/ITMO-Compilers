package Semantic;

import Lexer.TokenType;
import Parser.Ast.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class SemanticAnalyzer {
    private SemanticEnvironment environment = new SemanticEnvironment();
    private final List<String> errors = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();

    public List<String> getErrors() {
        return Collections.unmodifiableList(errors);
    }

    public List<String> getWarnings() {
        return Collections.unmodifiableList(warnings);
    }

    public void analyze(List<Statement> statements) {
        for (Statement statement : statements) {
            visitStatement(statement);
        }
        checkUnusedVariables();
    }

    public void visitStatement(Statement statement) {
        if (statement instanceof VarStatement) {
            analyzeVarStatement((VarStatement) statement);
        } else if (statement instanceof PrintStatement) {
            analyzePrintStatement((PrintStatement) statement);
        } else if (statement instanceof ExpressionStatement) {
            analyzeExpressionStatement((ExpressionStatement) statement);
        } else if (statement instanceof BlockStatement) {
            analyzeBlockStatement((BlockStatement) statement);
        } else if (statement instanceof IfStatement) {
            analyzeIfStatement((IfStatement) statement);
        } else if (statement instanceof WhileStatement) {
            analyzeWhileStatement((WhileStatement) statement);
        } else if (statement instanceof FunctionStatement) {
            analyzeFunctionStatement((FunctionStatement) statement);
        } else if (statement instanceof ReturnStatement) {
            ReturnStatement returnStatement = (ReturnStatement) statement;
            if (returnStatement.getValue() != null) {
                visitExpression(returnStatement.getValue());
            }
        } else {
            errors.add(prefix(statement.getLine(), statement.getColumn())
                    + "Неподдерживаемая инструкция: " + statement.getClass().getSimpleName());
        }
    }

    public void analyzeFunctionStatement(FunctionStatement stmt) {
        if (!environment.defineFunction(stmt.getName(), stmt.getParameters().size())) {
            errors.add(prefix(stmt.getLine(), stmt.getColumn())
                    + "Функция '" + stmt.getName() + "' уже объявлена в этой области видимости.");
            return;
        }

        SemanticEnvironment previousEnvironment = environment;
        environment = new SemanticEnvironment(previousEnvironment);

        for (String param : stmt.getParameters()) {
            if (!environment.defineVariable(param, true, DataType.Unknown)) {
                errors.add(prefix(stmt.getLine(), stmt.getColumn())
                        + "Параметр '" + param + "' уже объявлен в функции '" + stmt.getName() + "'.");
            }
        }

        for (Statement innerStatement : stmt.getBody().getStatements()) {
            visitStatement(innerStatement);
        }

        checkUnusedVariables();
        environment = previousEnvironment;
    }

    private DataType analyzeFunctionCallExpression(CallExpression expr) {
        SymbolInfo symbol = environment.getVariable(expr.getCalleeName());

        if (symbol == null || symbol.getType() != DataType.Function) {
            errors.add(prefix(expr.getLine(), expr.getColumn())
                    + "Вызов неопределенной функции '" + expr.getCalleeName() + "'.");
            return DataType.Unknown;
        }

        symbol.setUsed(true);

        int expectedArity = symbol.getArity() != null ? symbol.getArity() : 0;
        if (expr.getArguments().size() != expectedArity) {
            errors.add(prefix(expr.getLine(), expr.getColumn())
                    + "Неверное количество аргументов при вызове функции '" + expr.getCalleeName()
                    + "'. Ожидалось: " + expectedArity + ", получено: " + expr.getArguments().size() + ".");
        }
        for (Expression arg : expr.getArguments()) {
            visitExpression(arg);
        }

        return DataType.Unknown;
    }

    private void analyzeVarStatement(VarStatement stmt) {
        DataType initType = DataType.Unknown;

        if (stmt.getInitializer() != null) {
            initType = visitExpression(stmt.getInitializer());
        }

        if (!environment.defineVariable(stmt.getName(), stmt.getInitializer() != null, initType)) {
            errors.add(prefix(stmt.getLine(), stmt.getColumn())
                    + "Переменная '" + stmt.getName() + "' уже объявлена в этой области видимости.");
        }
    }

    private void analyzePrintStatement(PrintStatement stmt) {
        visitExpression(stmt.getExpression());
    }

    private void analyzeExpressionStatement(ExpressionStatement stmt) {
        visitExpression(stmt.getExpression());
    }

    private void analyzeBlockStatement(BlockStatement stmt) {
        SemanticEnvironment previousEnvironment = environment;
        environment = new SemanticEnvironment(previousEnvironment);

        for (Statement innerStatement : stmt.getStatements()) {
            visitStatement(innerStatement);
        }

        checkUnusedVariables();
        environment = previousEnvironment;
    }

    private void analyzeIfStatement(IfStatement stmt) {
        DataType conditionType = visitExpression(stmt.getCondition());

        if (conditionType != DataType.Bool && conditionType != DataType.Unknown) {
            errors.add(prefix(stmt.getLine(), stmt.getColumn())
                    + "Условие 'if' должно быть логическим выражением (Bool), а получено: " + conditionType + ".");
        }

        if (isAlwaysFalse(stmt.getCondition())) {
            warnings.add(prefix(stmt.getLine(), stmt.getColumn())
                    + "Обнаружен недостижимый код: ветка 'then' (if) никогда не выполнится.");
        }

        visitStatement(stmt.getThenBranch());

        if (stmt.getElseBranch() != null) {
            visitStatement(stmt.getElseBranch());
        }
    }

    private void analyzeWhileStatement(WhileStatement stmt) {
        DataType conditionType = visitExpression(stmt.getCondition());

        if (conditionType != DataType.Bool && conditionType != DataType.Unknown) {
            errors.add(prefix(stmt.getLine(), stmt.getColumn())
                    + "Условие 'while' должно быть логическим выражением (Bool), а получено: " + conditionType + ".");
        }

        if (isAlwaysFalse(stmt.getCondition())) {
            warnings.add(prefix(stmt.getLine(), stmt.getColumn())
                    + "Обнаружен недостижимый код: тело цикла 'while' никогда не выполнится.");
        }

        visitStatement(stmt.getBody());
    }

    private void checkUnusedVariables() {
        for (SymbolInfo symbol : environment.getLocalVariables()) {
            if (!symbol.isUsed()) {
                warnings.add("[Semantic Warning] Переменная '" + symbol.getName() + "' объявлена, но ни разу не использована.");
            }
        }
    }

    public DataType visitExpression(Expression expression) {
        if (expression instanceof NumberExpression) {
            return DataType.Number;
        }
        if (expression instanceof BoolExpression) {
            return DataType.Bool;
        }
        if (expression instanceof StringExpression) {
            return DataType.String;
        }
        if (expression instanceof VariableExpression) {
            return analyzeVariableExpression((VariableExpression) expression);
        }
        if (expression instanceof AssignExpression) {
            return analyzeAssignExpression((AssignExpression) expression);
        }
        if (expression instanceof BinaryExpression) {
            return analyzeBinaryExpression((BinaryExpression) expression);
        }
        if (expression instanceof UnaryExpression) {
            return analyzeUnaryExpression((UnaryExpression) expression);
        }
        if (expression instanceof CallExpression) {
            return analyzeFunctionCallExpression((CallExpression) expression);
        }
        if (expression instanceof ArrayExpression) {
            return analyzeArrayExpression((ArrayExpression) expression);
        }
        if (expression instanceof IndexExpression) {
            return analyzeIndexExpression((IndexExpression) expression);
        }
        if (expression instanceof IndexAssignExpression) {
            return analyzeIndexAssignExpression((IndexAssignExpression) expression);
        }

        errors.add(prefix(expression.getLine(), expression.getColumn())
                + "Неподдерживаемое выражение: " + expression.getClass().getSimpleName());
        return DataType.Unknown;
    }

    private DataType analyzeVariableExpression(VariableExpression expr) {
        SymbolInfo symbol = environment.getVariable(expr.getName());
        if (symbol == null) {
            errors.add(prefix(expr.getLine(), expr.getColumn())
                    + "Использование необъявленной переменной '" + expr.getName() + "'.");
            return DataType.Unknown;
        }

        symbol.setUsed(true);

        if (!symbol.isInitialized()) {
            errors.add(prefix(expr.getLine(), expr.getColumn())
                    + "Использование неинициализированной переменной '" + expr.getName() + "'.");
        }

        return symbol.getType();
    }

    private DataType analyzeAssignExpression(AssignExpression expr) {
        DataType valueType = visitExpression(expr.getValue());
        SymbolInfo symbol = environment.getVariable(expr.getName());

        if (symbol == null) {
            errors.add(prefix(expr.getLine(), expr.getColumn())
                    + "Попытка записи в необъявленную переменную '" + expr.getName() + "'.");
            return valueType;
        }

        symbol.setInitialized(true);

        if (symbol.getType() != DataType.Unknown && valueType != DataType.Unknown && symbol.getType() != valueType) {
            errors.add(prefix(expr.getLine(), expr.getColumn())
                    + "Ошибка типов: нельзя присвоить значение типа " + valueType
                    + " переменной '" + expr.getName() + "' (ожидался тип " + symbol.getType() + ").");
        } else if (symbol.getType() == DataType.Unknown && valueType != DataType.Unknown) {
            symbol.setType(valueType);
        }

        return symbol.getType();
    }

    private DataType analyzeBinaryExpression(BinaryExpression expr) {
        DataType leftType = visitExpression(expr.getLeft());
        DataType rightType = visitExpression(expr.getRight());

        if (leftType == DataType.Unknown || rightType == DataType.Unknown) {
            return DataType.Unknown;
        }

        switch (expr.getOperator()) {
            case PLUS:
                if (leftType == DataType.String || rightType == DataType.String) {
                    return DataType.String;
                }
                if (leftType == DataType.Number && rightType == DataType.Number) {
                    return DataType.Number;
                }
                errors.add(prefix(expr.getLine(), expr.getColumn())
                        + "Ошибка типов: нельзя применить оператор '+' к " + leftType + " и " + rightType + ".");
                return DataType.Unknown;

            case MINUS:
            case STAR:
            case SLASH:
                if (leftType == DataType.Number && rightType == DataType.Number) {
                    return DataType.Number;
                }
                errors.add(prefix(expr.getLine(), expr.getColumn())
                        + "Ошибка типов: оператор '" + expr.getOperator()
                        + "' работает только с числами (Number). Получено: " + leftType + " и " + rightType + ".");
                return DataType.Unknown;

            case LT:
            case GT:
            case LTEQ:
            case GTEQ:
                if (leftType == DataType.Number && rightType == DataType.Number) {
                    return DataType.Bool;
                }
                errors.add(prefix(expr.getLine(), expr.getColumn())
                        + "Ошибка типов: операторы сравнения работают только с числами (Number). Получено: "
                        + leftType + " и " + rightType + ".");
                return DataType.Unknown;

            case EQEQ:
            case NEQ:
                if (leftType != rightType) {
                    warnings.add(prefix(expr.getLine(), expr.getColumn())
                            + "Сравнение на равенство разных типов (" + leftType + " и " + rightType + ") всегда будет ложным.");
                }
                return DataType.Bool;

            case AND:
            case OR:
                if (leftType == DataType.Bool && rightType == DataType.Bool) {
                    return DataType.Bool;
                }
                errors.add(prefix(expr.getLine(), expr.getColumn())
                        + "Ошибка типов: логические операторы (&&, ||) требуют тип Bool. Получено: "
                        + leftType + " и " + rightType + ".");
                return DataType.Unknown;

            default:
                return DataType.Unknown;
        }
    }

    private DataType analyzeArrayExpression(ArrayExpression expr) {
        DataType elementType = DataType.Unknown;

        for (Expression element : expr.getElements()) {
            DataType type = visitExpression(element);
            if (elementType == DataType.Unknown) {
                elementType = type;
            } else if (type != DataType.Unknown && type != elementType) {
                errors.add(prefix(expr.getLine(), expr.getColumn())
                        + "Ошибка типов: элементы массива должны быть одного типа ("
                        + elementType + " и " + type + ").");
                return DataType.Array;
            }
        }

        return DataType.Array;
    }

    private DataType analyzeIndexExpression(IndexExpression expr) {
        DataType objectType = visitExpression(expr.getObject());
        DataType indexType = visitExpression(expr.getIndex());

        if (objectType != DataType.Array && objectType != DataType.Unknown) {
            errors.add(prefix(expr.getLine(), expr.getColumn())
                    + "Индексация применима только к массивам (Array), получено: " + objectType + ".");
        }
        if (indexType != DataType.Number && indexType != DataType.Unknown) {
            errors.add(prefix(expr.getLine(), expr.getColumn())
                    + "Индекс массива должен быть числом (Number), получено: " + indexType + ".");
        }

        return DataType.Unknown;
    }

    private DataType analyzeIndexAssignExpression(IndexAssignExpression expr) {
        DataType objectType = visitExpression(expr.getObject());
        DataType indexType = visitExpression(expr.getIndex());
        DataType valueType = visitExpression(expr.getValue());

        if (objectType != DataType.Array && objectType != DataType.Unknown) {
            errors.add(prefix(expr.getLine(), expr.getColumn())
                    + "Присваивание по индексу применимо только к массивам (Array), получено: " + objectType + ".");
        }
        if (indexType != DataType.Number && indexType != DataType.Unknown) {
            errors.add(prefix(expr.getLine(), expr.getColumn())
                    + "Индекс массива должен быть числом (Number), получено: " + indexType + ".");
        }

        return valueType;
    }

    private DataType analyzeUnaryExpression(UnaryExpression expr) {
        DataType rightType = visitExpression(expr.getRight());
        if (rightType == DataType.Unknown) {
            return DataType.Unknown;
        }

        if (expr.getOperator() == TokenType.MINUS) {
            if (rightType != DataType.Number) {
                errors.add(prefix(expr.getLine(), expr.getColumn())
                        + "Ошибка типов: унарный минус применяется только к числам. Получено: " + rightType + ".");
                return DataType.Unknown;
            }
            return DataType.Number;
        }

        if (expr.getOperator() == TokenType.EXCL) {
            if (rightType != DataType.Bool) {
                errors.add(prefix(expr.getLine(), expr.getColumn())
                        + "Ошибка типов: оператор '!' применяется только к Bool. Получено: " + rightType + ".");
                return DataType.Unknown;
            }
            return DataType.Bool;
        }

        return rightType;
    }

    private boolean isAlwaysFalse(Expression expr) {
        if (expr instanceof BoolExpression) {
            return !((BoolExpression) expr).getValue();
        }
        if (expr instanceof BinaryExpression) {
            BinaryExpression bin = (BinaryExpression) expr;
            if (bin.getOperator() == TokenType.EQEQ) {
                if (bin.getLeft() instanceof NumberExpression && bin.getRight() instanceof NumberExpression) {
                    NumberExpression numL = (NumberExpression) bin.getLeft();
                    NumberExpression numR = (NumberExpression) bin.getRight();
                    return numL.getValue() != numR.getValue();
                }
            } else if (bin.getOperator() == TokenType.NEQ) {
                if (bin.getLeft() instanceof NumberExpression && bin.getRight() instanceof NumberExpression) {
                    NumberExpression numL = (NumberExpression) bin.getLeft();
                    NumberExpression numR = (NumberExpression) bin.getRight();
                    return numL.getValue() == numR.getValue();
                }
            }
        }
        return false;
    }

    private static String prefix(int line, int column) {
        return "[" + line + ":" + column + "] ";
    }
}
