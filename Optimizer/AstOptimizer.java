package Optimizer;

import Lexer.TokenType;
import Parser.Ast.*;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class AstOptimizer {
    private static final int MAX_PASSES = 8;

    private final List<String> changes = new ArrayList<>();
    private boolean passChanged;

    public List<Statement> optimize(List<Statement> statements) {
        changes.clear();
        List<Statement> current = new ArrayList<>(statements);
        for (int pass = 1; pass <= MAX_PASSES; pass++) {
            passChanged = false;
            List<Statement> next = optimizePass(current);
            current = next;
            if (!passChanged) {
                break;
            }
        }
        return current;
    }

    public List<String> getChanges() {
        return Collections.unmodifiableList(changes);
    }

    private List<Statement> optimizePass(List<Statement> statements) {
        Set<String> reassigned = collectReassignedVariables(statements);
        List<Statement> optimized = optimizeStatements(statements, new ConstEnv(), reassigned);
        return flattenBlocks(optimized);
    }

    private List<Statement> optimizeStatements(List<Statement> statements, ConstEnv env, Set<String> reassigned) {
        List<Statement> result = new ArrayList<>();
        boolean unreachable = false;

        for (Statement stmt : statements) {
            if (unreachable) {
                log(stmt.getLine(), stmt.getColumn(), "Удалён недостижимый код после return");
                passChanged = true;
                continue;
            }

            Statement optimized = optimizeStatement(stmt, env, reassigned);
            if (optimized != null) {
                result.add(optimized);
                if (optimized instanceof ReturnStatement) {
                    unreachable = true;
                }
            }
        }
        return result;
    }

    private Statement optimizeStatement(Statement stmt, ConstEnv env, Set<String> reassigned) {
        if (stmt instanceof VarStatement) {
            VarStatement v = (VarStatement) stmt;
            Expression init = v.getInitializer() != null
                    ? optimizeExpression(v.getInitializer(), env, reassigned)
                    : null;
            if (!reassigned.contains(v.getName())) {
                updateBinding(v.getName(), init, env);
            }
            return new VarStatement(v.getLine(), v.getColumn(), v.getName(), init);
        }
        if (stmt instanceof PrintStatement) {
            PrintStatement p = (PrintStatement) stmt;
            return new PrintStatement(p.getLine(), p.getColumn(), optimizeExpression(p.getExpression(), env, reassigned));
        }
        if (stmt instanceof ExpressionStatement) {
            ExpressionStatement e = (ExpressionStatement) stmt;
            Expression expr = optimizeExpression(e.getExpression(), env, reassigned);
            trackAssignmentSideEffect(expr, env, reassigned);
            if (isPureConstant(expr) && !(expr instanceof CallExpression)) {
                log(e.getLine(), e.getColumn(), "Удалена бессмысленная инструкция-выражение (константа без эффекта)");
                passChanged = true;
                return null;
            }
            return new ExpressionStatement(e.getLine(), e.getColumn(), expr);
        }
        if (stmt instanceof BlockStatement) {
            BlockStatement b = (BlockStatement) stmt;
            ConstEnv blockEnv = env.child();
            List<Statement> inner = optimizeStatements(b.getStatements(), blockEnv, reassigned);
            if (inner.isEmpty()) {
                log(b.getLine(), b.getColumn(), "Удалён пустой блок");
                passChanged = true;
                return null;
            }
            if (inner.size() == 1) {
                log(b.getLine(), b.getColumn(), "Упрощён блок из одной инструкции");
                passChanged = true;
                return inner.get(0);
            }
            return new BlockStatement(b.getLine(), b.getColumn(), inner);
        }
        if (stmt instanceof IfStatement) {
            return optimizeIf((IfStatement) stmt, env, reassigned);
        }
        if (stmt instanceof WhileStatement) {
            return optimizeWhile((WhileStatement) stmt, env, reassigned);
        }
        if (stmt instanceof FunctionStatement) {
            FunctionStatement f = (FunctionStatement) stmt;
            Set<String> fnReassigned = collectReassignedVariables(f.getBody().getStatements());
            fnReassigned.addAll(f.getParameters());
            ConstEnv fnEnv = new ConstEnv();
            List<Statement> body = optimizeStatements(f.getBody().getStatements(), fnEnv, fnReassigned);
            BlockStatement newBody = new BlockStatement(
                    f.getBody().getLine(),
                    f.getBody().getColumn(),
                    body
            );
            return new FunctionStatement(f.getLine(), f.getColumn(), f.getName(), f.getParameters(), newBody);
        }
        if (stmt instanceof ReturnStatement) {
            ReturnStatement r = (ReturnStatement) stmt;
            Expression value = r.getValue() != null ? optimizeExpression(r.getValue(), env, reassigned) : null;
            return new ReturnStatement(r.getLine(), r.getColumn(), value);
        }
        return stmt;
    }

    private Statement optimizeIf(IfStatement stmt, ConstEnv env, Set<String> reassigned) {
        Expression cond = optimizeExpression(stmt.getCondition(), env, reassigned);
        ConstantValue cv = evaluateConstant(cond);

        if (cv.isKnown() && cv.getKind() == ConstantValue.Kind.BOOL && !referencesReassigned(cond, reassigned)) {
            passChanged = true;
            if (cv.asBool()) {
                log(stmt.getLine(), stmt.getColumn(), "if: условие всегда true — удалена ветка else");
                return optimizeStatement(stmt.getThenBranch(), env.child(), reassigned);
            }
            if (stmt.getElseBranch() != null) {
                log(stmt.getLine(), stmt.getColumn(), "if: условие всегда false — удалена ветка then");
                return optimizeStatement(stmt.getElseBranch(), env.child(), reassigned);
            }
            log(stmt.getLine(), stmt.getColumn(), "if: условие всегда false — инструкция удалена");
            return null;
        }

        ConstEnv thenEnv = env.child();
        ConstEnv elseEnv = env.child();
        Statement thenBranch = optimizeStatement(stmt.getThenBranch(), thenEnv, reassigned);
        Statement elseBranch = stmt.getElseBranch() != null ? optimizeStatement(stmt.getElseBranch(), elseEnv, reassigned) : null;

        if (thenBranch == null && elseBranch == null) {
            passChanged = true;
            return null;
        }
        if (thenBranch == null) {
            passChanged = true;
            return elseBranch;
        }

        return new IfStatement(stmt.getLine(), stmt.getColumn(), cond, thenBranch, elseBranch);
    }

    private Statement optimizeWhile(WhileStatement stmt, ConstEnv env, Set<String> reassigned) {
        Expression cond = optimizeExpression(stmt.getCondition(), env, reassigned);
        ConstantValue cv = evaluateConstant(cond);

        if (cv.isKnown() && cv.getKind() == ConstantValue.Kind.BOOL && !cv.asBool()
                && !referencesReassigned(cond, reassigned)) {
            log(stmt.getLine(), stmt.getColumn(), "while: условие всегда false — цикл удалён");
            passChanged = true;
            return null;
        }

        Statement body = optimizeStatement(stmt.getBody(), env.child(), reassigned);
        if (body == null) {
            log(stmt.getLine(), stmt.getColumn(), "while: тело пустое — цикл удалён");
            passChanged = true;
            return null;
        }

        return new WhileStatement(stmt.getLine(), stmt.getColumn(), cond, body);
    }

    private Expression optimizeExpression(Expression expr, ConstEnv env, Set<String> reassigned) {
        if (expr instanceof NumberExpression || expr instanceof StringExpression || expr instanceof BoolExpression) {
            return expr;
        }
        if (expr instanceof VariableExpression) {
            VariableExpression v = (VariableExpression) expr;
            if (reassigned.contains(v.getName())) {
                return expr;
            }
            ConstantValue known = env.get(v.getName());
            if (known != null && known.isKnown()) {
                Expression substituted = fromConstant(v.getLine(), v.getColumn(), known);
                if (substituted != null) {
                    log(v.getLine(), v.getColumn(), "Подстановка константы для '" + v.getName() + "'");
                    passChanged = true;
                    return substituted;
                }
            }
            return expr;
        }
        if (expr instanceof AssignExpression) {
            AssignExpression a = (AssignExpression) expr;
            Expression value = optimizeExpression(a.getValue(), env, reassigned);
            if (!reassigned.contains(a.getName())) {
                updateBinding(a.getName(), value, env);
            }
            return new AssignExpression(a.getLine(), a.getColumn(), a.getName(), value);
        }
        if (expr instanceof UnaryExpression) {
            UnaryExpression u = (UnaryExpression) expr;
            Expression right = optimizeExpression(u.getRight(), env, reassigned);
            Expression simplified = simplifyUnary(u.getLine(), u.getColumn(), u.getOperator(), right);
            if (simplified != null) {
                return simplified;
            }
            ConstantValue cv = evaluateConstant(new UnaryExpression(u.getLine(), u.getColumn(), u.getOperator(), right));
            Expression folded = fromConstant(u.getLine(), u.getColumn(), cv);
            if (folded != null) {
                log(u.getLine(), u.getColumn(), "Свёртка унарного выражения " + u.getOperator());
                passChanged = true;
                return folded;
            }
            return new UnaryExpression(u.getLine(), u.getColumn(), u.getOperator(), right);
        }
        if (expr instanceof BinaryExpression) {
            BinaryExpression b = (BinaryExpression) expr;
            Expression left = optimizeExpression(b.getLeft(), env, reassigned);
            Expression right = optimizeExpression(b.getRight(), env, reassigned);
            Expression simplified = simplifyBinary(b.getLine(), b.getColumn(), left, b.getOperator(), right, reassigned);
            if (simplified != null) {
                return simplified;
            }
            ConstantValue cv = evaluateConstant(new BinaryExpression(b.getLine(), b.getColumn(), left, b.getOperator(), right));
            Expression folded = fromConstant(b.getLine(), b.getColumn(), cv);
            if (folded != null) {
                log(b.getLine(), b.getColumn(), "Свёртка констант: " + b.getOperator());
                passChanged = true;
                return folded;
            }
            return new BinaryExpression(b.getLine(), b.getColumn(), left, b.getOperator(), right);
        }
        if (expr instanceof CallExpression) {
            CallExpression c = (CallExpression) expr;
            List<Expression> args = new ArrayList<>();
            for (Expression arg : c.getArguments()) {
                args.add(optimizeExpression(arg, env, reassigned));
            }
            return new CallExpression(c.getLine(), c.getColumn(), c.getCalleeName(), args);
        }
        if (expr instanceof ArrayExpression) {
            ArrayExpression a = (ArrayExpression) expr;
            List<Expression> elements = new ArrayList<>();
            for (Expression element : a.getElements()) {
                elements.add(optimizeExpression(element, env, reassigned));
            }
            return new ArrayExpression(a.getLine(), a.getColumn(), elements);
        }
        if (expr instanceof IndexExpression) {
            IndexExpression idx = (IndexExpression) expr;
            Expression object = optimizeExpression(idx.getObject(), env, reassigned);
            Expression index = optimizeExpression(idx.getIndex(), env, reassigned);
            return new IndexExpression(idx.getLine(), idx.getColumn(), object, index);
        }
        if (expr instanceof IndexAssignExpression) {
            IndexAssignExpression a = (IndexAssignExpression) expr;
            Expression object = optimizeExpression(a.getObject(), env, reassigned);
            Expression index = optimizeExpression(a.getIndex(), env, reassigned);
            Expression value = optimizeExpression(a.getValue(), env, reassigned);
            invalidateArrayBinding(object, env);
            return new IndexAssignExpression(a.getLine(), a.getColumn(), object, index, value);
        }
        return expr;
    }

    private Expression simplifyUnary(int line, int column, TokenType op, Expression right) {
        if (op == TokenType.EXCL && right instanceof BoolExpression) {
            log(line, column, "Упрощение: !" + ((BoolExpression) right).getValue() + " -> " + !((BoolExpression) right).getValue());
            passChanged = true;
            return new BoolExpression(line, column, !((BoolExpression) right).getValue());
        }
        if (op == TokenType.MINUS && right instanceof NumberExpression) {
            double v = -((NumberExpression) right).getValue();
            log(line, column, "Упрощение: унарный минус к литералу");
            passChanged = true;
            return new NumberExpression(line, column, v);
        }
        return null;
    }

    private Expression simplifyBinary(int line, int column, Expression left, TokenType op, Expression right, Set<String> reassigned) {
        if (op == TokenType.AND) {
            if (isBool(left, true)) {
                log(line, column, "Упрощение: true && x -> x");
                passChanged = true;
                return right;
            }
            if (isBool(left, false) || isBool(right, false)) {
                log(line, column, "Упрощение: ложное && x -> false");
                passChanged = true;
                return new BoolExpression(line, column, false);
            }
        }
        if (op == TokenType.OR) {
            if (isBool(left, true) || isBool(right, true)) {
                log(line, column, "Упрощение: x || true -> true");
                passChanged = true;
                return new BoolExpression(line, column, true);
            }
            if (isBool(left, false)) {
                log(line, column, "Упрощение: false || x -> x");
                passChanged = true;
                return right;
            }
        }

        if (sameVariable(left, right) && !referencesReassigned(left, reassigned)) {
            if (op == TokenType.MINUS) {
                log(line, column, "Упрощение: x - x -> 0");
                passChanged = true;
                return new NumberExpression(line, column, 0);
            }
            if (op == TokenType.EQEQ) {
                log(line, column, "Упрощение: x == x -> true");
                passChanged = true;
                return new BoolExpression(line, column, true);
            }
            if (op == TokenType.NEQ) {
                log(line, column, "Упрощение: x != x -> false");
                passChanged = true;
                return new BoolExpression(line, column, false);
            }
        }

        if (op == TokenType.PLUS) {
            if (isNumber(right, 0)) {
                log(line, column, "Упрощение: x + 0 -> x");
                passChanged = true;
                return left;
            }
            if (isNumber(left, 0)) {
                log(line, column, "Упрощение: 0 + x -> x");
                passChanged = true;
                return right;
            }
        }
        if (op == TokenType.MINUS && isNumber(right, 0)) {
            log(line, column, "Упрощение: x - 0 -> x");
            passChanged = true;
            return left;
        }
        if (op == TokenType.STAR) {
            if (isNumber(right, 1)) {
                log(line, column, "Упрощение: x * 1 -> x");
                passChanged = true;
                return left;
            }
            if (isNumber(left, 1)) {
                log(line, column, "Упрощение: 1 * x -> x");
                passChanged = true;
                return right;
            }
            if (isNumber(right, 0) || isNumber(left, 0)) {
                log(line, column, "Упрощение: x * 0 -> 0");
                passChanged = true;
                return new NumberExpression(line, column, 0);
            }
        }
        if (op == TokenType.SLASH && isNumber(right, 1)) {
            log(line, column, "Упрощение: x / 1 -> x");
            passChanged = true;
            return left;
        }

        return null;
    }

    private List<Statement> flattenBlocks(List<Statement> statements) {
        List<Statement> flat = new ArrayList<>();
        for (Statement stmt : statements) {
            flattenInto(stmt, flat);
        }
        return flat;
    }

    private void flattenInto(Statement stmt, List<Statement> out) {
        if (stmt instanceof BlockStatement) {
            BlockStatement b = (BlockStatement) stmt;
            log(b.getLine(), b.getColumn(), "Развёрнут вложенный блок");
            passChanged = true;
            for (Statement inner : b.getStatements()) {
                flattenInto(inner, out);
            }
            return;
        }
        if (stmt instanceof IfStatement) {
            IfStatement i = (IfStatement) stmt;
            Statement thenBranch = i.getThenBranch();
            Statement elseBranch = i.getElseBranch();
            if (thenBranch instanceof BlockStatement) {
                thenBranch = unwrapBlock((BlockStatement) thenBranch);
            }
            if (elseBranch instanceof BlockStatement) {
                elseBranch = unwrapBlock((BlockStatement) elseBranch);
            }
            out.add(new IfStatement(i.getLine(), i.getColumn(), i.getCondition(), thenBranch, elseBranch));
            return;
        }
        if (stmt instanceof WhileStatement) {
            WhileStatement w = (WhileStatement) stmt;
            Statement body = w.getBody();
            if (body instanceof BlockStatement) {
                body = unwrapBlock((BlockStatement) body);
            }
            out.add(new WhileStatement(w.getLine(), w.getColumn(), w.getCondition(), body));
            return;
        }
        if (stmt instanceof FunctionStatement) {
            FunctionStatement f = (FunctionStatement) stmt;
            List<Statement> bodyStmts = new ArrayList<>();
            for (Statement inner : f.getBody().getStatements()) {
                flattenInto(inner, bodyStmts);
            }
            BlockStatement body = new BlockStatement(
                    f.getBody().getLine(),
                    f.getBody().getColumn(),
                    bodyStmts
            );
            out.add(new FunctionStatement(f.getLine(), f.getColumn(), f.getName(), f.getParameters(), body));
            return;
        }
        out.add(stmt);
    }

    private Statement unwrapBlock(BlockStatement block) {
        if (block.getStatements().size() == 1) {
            return block.getStatements().get(0);
        }
        return block;
    }

    private void updateBinding(String name, Expression value, ConstEnv env) {
        if (value == null) {
            env.remove(name);
            return;
        }
        ConstantValue cv = evaluateConstant(value);
        if (cv.isKnown()) {
            env.set(name, cv);
        } else {
            env.remove(name);
        }
    }

    private void trackAssignmentSideEffect(Expression expr, ConstEnv env, Set<String> reassigned) {
        if (expr instanceof AssignExpression) {
            AssignExpression a = (AssignExpression) expr;
            if (!reassigned.contains(a.getName())) {
                updateBinding(a.getName(), a.getValue(), env);
            }
        } else if (expr instanceof IndexAssignExpression) {
            invalidateArrayBinding(((IndexAssignExpression) expr).getObject(), env);
        }
    }

    private void invalidateArrayBinding(Expression object, ConstEnv env) {
        if (object instanceof VariableExpression) {
            env.remove(((VariableExpression) object).getName());
        }
    }

    private Set<String> collectReassignedVariables(List<Statement> statements) {
        Set<String> names = new HashSet<>();
        for (Statement stmt : statements) {
            collectReassignedFromStatement(stmt, names);
        }
        return names;
    }

    private void collectReassignedFromStatement(Statement stmt, Set<String> out) {
        if (stmt instanceof ExpressionStatement) {
            collectReassignedFromExpression(((ExpressionStatement) stmt).getExpression(), out);
        } else if (stmt instanceof BlockStatement) {
            for (Statement inner : ((BlockStatement) stmt).getStatements()) {
                collectReassignedFromStatement(inner, out);
            }
        } else if (stmt instanceof IfStatement) {
            IfStatement i = (IfStatement) stmt;
            collectReassignedFromStatement(i.getThenBranch(), out);
            if (i.getElseBranch() != null) {
                collectReassignedFromStatement(i.getElseBranch(), out);
            }
        } else if (stmt instanceof WhileStatement) {
            collectReassignedFromStatement(((WhileStatement) stmt).getBody(), out);
        } else if (stmt instanceof FunctionStatement) {
            FunctionStatement f = (FunctionStatement) stmt;
            out.addAll(f.getParameters());
            for (Statement inner : f.getBody().getStatements()) {
                collectReassignedFromStatement(inner, out);
            }
        }
    }

    private void collectReassignedFromExpression(Expression expr, Set<String> out) {
        if (expr instanceof AssignExpression) {
            out.add(((AssignExpression) expr).getName());
            collectReassignedFromExpression(((AssignExpression) expr).getValue(), out);
        } else if (expr instanceof BinaryExpression) {
            BinaryExpression b = (BinaryExpression) expr;
            collectReassignedFromExpression(b.getLeft(), out);
            collectReassignedFromExpression(b.getRight(), out);
        } else if (expr instanceof UnaryExpression) {
            collectReassignedFromExpression(((UnaryExpression) expr).getRight(), out);
        } else if (expr instanceof CallExpression) {
            for (Expression arg : ((CallExpression) expr).getArguments()) {
                collectReassignedFromExpression(arg, out);
            }
        } else if (expr instanceof IndexAssignExpression) {
            IndexAssignExpression a = (IndexAssignExpression) expr;
            collectReassignedFromExpression(a.getObject(), out);
            collectReassignedFromExpression(a.getIndex(), out);
            collectReassignedFromExpression(a.getValue(), out);
        } else if (expr instanceof IndexExpression) {
            IndexExpression idx = (IndexExpression) expr;
            collectReassignedFromExpression(idx.getObject(), out);
            collectReassignedFromExpression(idx.getIndex(), out);
        } else if (expr instanceof ArrayExpression) {
            for (Expression element : ((ArrayExpression) expr).getElements()) {
                collectReassignedFromExpression(element, out);
            }
        }
    }

    private boolean referencesReassigned(Expression expr, Set<String> reassigned) {
        if (expr instanceof VariableExpression) {
            return reassigned.contains(((VariableExpression) expr).getName());
        }
        if (expr instanceof BinaryExpression) {
            BinaryExpression b = (BinaryExpression) expr;
            return referencesReassigned(b.getLeft(), reassigned) || referencesReassigned(b.getRight(), reassigned);
        }
        if (expr instanceof UnaryExpression) {
            return referencesReassigned(((UnaryExpression) expr).getRight(), reassigned);
        }
        if (expr instanceof AssignExpression) {
            AssignExpression a = (AssignExpression) expr;
            return reassigned.contains(a.getName()) || referencesReassigned(a.getValue(), reassigned);
        }
        if (expr instanceof CallExpression) {
            for (Expression arg : ((CallExpression) expr).getArguments()) {
                if (referencesReassigned(arg, reassigned)) {
                    return true;
                }
            }
        }
        if (expr instanceof IndexExpression) {
            IndexExpression idx = (IndexExpression) expr;
            return referencesReassigned(idx.getObject(), reassigned)
                    || referencesReassigned(idx.getIndex(), reassigned);
        }
        if (expr instanceof IndexAssignExpression) {
            IndexAssignExpression a = (IndexAssignExpression) expr;
            return referencesReassigned(a.getObject(), reassigned)
                    || referencesReassigned(a.getIndex(), reassigned)
                    || referencesReassigned(a.getValue(), reassigned);
        }
        if (expr instanceof ArrayExpression) {
            for (Expression element : ((ArrayExpression) expr).getElements()) {
                if (referencesReassigned(element, reassigned)) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isNumber(Expression expr, double value) {
        return expr instanceof NumberExpression
                && Double.compare(((NumberExpression) expr).getValue(), value) == 0;
    }

    private static boolean isBool(Expression expr, boolean value) {
        return expr instanceof BoolExpression && ((BoolExpression) expr).getValue() == value;
    }

    private static boolean sameVariable(Expression left, Expression right) {
        if (!(left instanceof VariableExpression) || !(right instanceof VariableExpression)) {
            return false;
        }
        return ((VariableExpression) left).getName().equals(((VariableExpression) right).getName());
    }

    private ConstantValue evaluateConstant(Expression expr) {
        if (expr instanceof NumberExpression) {
            return ConstantValue.number(((NumberExpression) expr).getValue());
        }
        if (expr instanceof StringExpression) {
            return ConstantValue.string(((StringExpression) expr).getValue());
        }
        if (expr instanceof BoolExpression) {
            return ConstantValue.bool(((BoolExpression) expr).getValue());
        }
        if (expr instanceof UnaryExpression) {
            UnaryExpression u = (UnaryExpression) expr;
            ConstantValue right = evaluateConstant(u.getRight());
            if (!right.isKnown()) {
                return ConstantValue.none();
            }
            if (u.getOperator() == TokenType.MINUS && right.getKind() == ConstantValue.Kind.NUMBER) {
                return ConstantValue.number(-right.asNumber());
            }
            if (u.getOperator() == TokenType.EXCL && right.getKind() == ConstantValue.Kind.BOOL) {
                return ConstantValue.bool(!right.asBool());
            }
            return ConstantValue.none();
        }
        if (expr instanceof BinaryExpression) {
            BinaryExpression b = (BinaryExpression) expr;
            ConstantValue left = evaluateConstant(b.getLeft());
            ConstantValue right = evaluateConstant(b.getRight());
            TokenType op = b.getOperator();

            if (op == TokenType.OR) {
                if (left.isKnown() && left.getKind() == ConstantValue.Kind.BOOL) {
                    if (left.asBool()) {
                        return ConstantValue.bool(true);
                    }
                    return right;
                }
                if (right.isKnown() && right.getKind() == ConstantValue.Kind.BOOL) {
                    if (right.asBool()) {
                        return ConstantValue.bool(true);
                    }
                    return left;
                }
                return ConstantValue.none();
            }
            if (op == TokenType.AND) {
                if (left.isKnown() && left.getKind() == ConstantValue.Kind.BOOL) {
                    if (!left.asBool()) {
                        return ConstantValue.bool(false);
                    }
                    return right;
                }
                if (right.isKnown() && right.getKind() == ConstantValue.Kind.BOOL) {
                    if (!right.asBool()) {
                        return ConstantValue.bool(false);
                    }
                    return left;
                }
                return ConstantValue.none();
            }

            if (!left.isKnown() || !right.isKnown()) {
                return ConstantValue.none();
            }

            if (op == TokenType.PLUS) {
                if (left.getKind() == ConstantValue.Kind.NUMBER && right.getKind() == ConstantValue.Kind.NUMBER) {
                    return ConstantValue.number(left.asNumber() + right.asNumber());
                }
                if (left.getKind() == ConstantValue.Kind.STRING || right.getKind() == ConstantValue.Kind.STRING) {
                    String l = left.getKind() == ConstantValue.Kind.STRING ? left.asString() : String.valueOf(left.asNumber());
                    String r = right.getKind() == ConstantValue.Kind.STRING ? right.asString() : String.valueOf(right.asNumber());
                    return ConstantValue.string(l + r);
                }
                return ConstantValue.none();
            }

            if (left.getKind() != ConstantValue.Kind.NUMBER || right.getKind() != ConstantValue.Kind.NUMBER) {
                if ((op == TokenType.EQEQ || op == TokenType.NEQ) && left.getKind() == right.getKind()) {
                    boolean eq = left.getKind() == ConstantValue.Kind.STRING
                            ? left.asString().equals(right.asString())
                            : left.getKind() == ConstantValue.Kind.BOOL
                            ? left.asBool() == right.asBool()
                            : Double.compare(left.asNumber(), right.asNumber()) == 0;
                    return ConstantValue.bool(op == TokenType.EQEQ ? eq : !eq);
                }
                return ConstantValue.none();
            }

            double l = left.asNumber();
            double r = right.asNumber();
            switch (op) {
                case MINUS:
                    return ConstantValue.number(l - r);
                case STAR:
                    return ConstantValue.number(l * r);
                case SLASH:
                    if (r == 0) {
                        return ConstantValue.none();
                    }
                    return ConstantValue.number(l / r);
                case LT:
                    return ConstantValue.bool(l < r);
                case LTEQ:
                    return ConstantValue.bool(l <= r);
                case GT:
                    return ConstantValue.bool(l > r);
                case GTEQ:
                    return ConstantValue.bool(l >= r);
                case EQEQ:
                    return ConstantValue.bool(Double.compare(l, r) == 0);
                case NEQ:
                    return ConstantValue.bool(Double.compare(l, r) != 0);
                default:
                    return ConstantValue.none();
            }
        }
        return ConstantValue.none();
    }

    private Expression fromConstant(int line, int column, ConstantValue cv) {
        if (!cv.isKnown()) {
            return null;
        }
        switch (cv.getKind()) {
            case NUMBER:
                return new NumberExpression(line, column, cv.asNumber());
            case STRING:
                return new StringExpression(line, column, cv.asString());
            case BOOL:
                return new BoolExpression(line, column, cv.asBool());
            default:
                return null;
        }
    }

    private boolean isPureConstant(Expression expr) {
        return evaluateConstant(expr).isKnown();
    }

    private void log(int line, int column, String message) {
        changes.add("[" + line + ":" + column + "] " + message);
    }
}
