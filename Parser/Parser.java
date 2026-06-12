package Parser;

import Lexer.Token;
import Lexer.TokenType;
import Parser.Ast.*;

import java.util.ArrayList;
import java.util.List;

public class Parser {
    private final List<Token> tokens;
    private int position;

    public Parser(List<Token> tokens) {
        this.tokens = tokens;
        this.position = 0;
    }

    public List<Statement> parse() {
        List<Statement> statements = new ArrayList<>();

        while (!isAtEnd()) {
            statements.add(parseDeclaration());
        }

        return statements;
    }

    private Statement parseDeclaration() {
        if (match(TokenType.VAR)) {
            return parseVarDeclaration();
        }
        if (match(TokenType.FUNCTION)) {
            return parseFunctionDeclaration();
        }

        return parseStatement();
    }

    private Statement parseStatement() {
        if (match(TokenType.IF)) {
            return parseIfStatement();
        }

        if (match(TokenType.WHILE)) {
            return parseWhileStatement();
        }

        if (match(TokenType.PRINT)) {
            return parsePrintStatement();
        }

        if (match(TokenType.RETURN)) {
            return parseReturnStatement();
        }

        if (match(TokenType.LBRACE)) {
            Token open = previous();
            return new BlockStatement(open.getLine(), open.getColumn(), parseBlock());
        }

        return parseExpressionStatement();
    }

    private Statement parseVarDeclaration() {
        Token varKw = previous();
        Token name = consume(TokenType.ID, "Ожидается имя переменной.");
        Expression initializer = null;

        if (match(TokenType.EQ)) {
            initializer = parseExpression();
        }

        consume(TokenType.SEMICOLON, "Ожидается ';' после объявления переменной.");
        return new VarStatement(varKw.getLine(), varKw.getColumn(), name.getValue(), initializer);
    }

    private Statement parseFunctionDeclaration() {
        Token kw = previous();
        Token name = consume(TokenType.ID, "Ожидается имя функции.");
        consume(TokenType.LPAREN, "Ожидается '(' после имени функции.");

        List<String> parameters = new ArrayList<>();
        if (!check(TokenType.RPAREN)) {
            do {
                Token param = consume(TokenType.ID, "Ожидается имя параметра.");
                parameters.add(param.getValue());
            } while (match(TokenType.COMMA));
        }

        consume(TokenType.RPAREN, "Ожидается ')' после списка параметров.");
        consume(TokenType.LBRACE, "Ожидается '{' перед телом функции.");
        Token openBrace = previous();
        List<Statement> bodyStatements = parseBlock();
        BlockStatement body = new BlockStatement(openBrace.getLine(), openBrace.getColumn(), bodyStatements);
        return new FunctionStatement(kw.getLine(), kw.getColumn(), name.getValue(), parameters, body);
    }

    private Statement parseIfStatement() {
        Token ifKw = previous();
        consume(TokenType.LPAREN, "Ожидается '(' после 'if'.");
        Expression condition = parseExpression();
        consume(TokenType.RPAREN, "Ожидается ')' после условия 'if'.");

        Statement thenBranch = parseStatement();
        Statement elseBranch = null;

        if (match(TokenType.ELSE)) {
            elseBranch = parseStatement();
        }

        return new IfStatement(ifKw.getLine(), ifKw.getColumn(), condition, thenBranch, elseBranch);
    }

    private Statement parseWhileStatement() {
        Token whileKw = previous();
        consume(TokenType.LPAREN, "Ожидается '(' после 'while'.");
        Expression condition = parseExpression();
        consume(TokenType.RPAREN, "Ожидается ')' после условия 'while'.");

        Statement body = parseStatement();
        return new WhileStatement(whileKw.getLine(), whileKw.getColumn(), condition, body);
    }

    private Statement parsePrintStatement() {
        Token printKw = previous();
        Expression value = parseExpression();
        consume(TokenType.SEMICOLON, "Ожидается ';' после значения.");
        return new PrintStatement(printKw.getLine(), printKw.getColumn(), value);
    }

    private Statement parseReturnStatement() {
        Token retKw = previous();
        Expression value = null;
        if (!check(TokenType.SEMICOLON)) {
            value = parseExpression();
        }
        consume(TokenType.SEMICOLON, "Ожидается ';' после return.");
        return new ReturnStatement(retKw.getLine(), retKw.getColumn(), value);
    }

    private Statement parseExpressionStatement() {
        Expression expr = parseExpression();
        consume(TokenType.SEMICOLON, "Ожидается ';' после выражения.");
        return new ExpressionStatement(expr.getLine(), expr.getColumn(), expr);
    }

    private List<Statement> parseBlock() {
        List<Statement> statements = new ArrayList<>();

        while (!check(TokenType.RBRACE) && !isAtEnd()) {
            statements.add(parseDeclaration());
        }

        consume(TokenType.RBRACE, "Ожидается '}' после блока.");
        return statements;
    }

    private Expression parseExpression() {
        return parseAssignment();
    }

    private Expression parseAssignment() {
        Expression expr = parseLogicalOr();

        if (match(TokenType.EQ)) {
            Token equals = previous();
            Expression value = parseAssignment();

            if (expr instanceof VariableExpression) {
                VariableExpression varExpr = (VariableExpression) expr;
                return new AssignExpression(
                        equals.getLine(),
                        equals.getColumn(),
                        varExpr.getName(),
                        value
                );
            }

            if (expr instanceof IndexExpression) {
                IndexExpression indexExpr = (IndexExpression) expr;
                return new IndexAssignExpression(
                        equals.getLine(),
                        equals.getColumn(),
                        indexExpr.getObject(),
                        indexExpr.getIndex(),
                        value
                );
            }

            throw new RuntimeException(
                    "[Parser Error] Line " + equals.getLine() +
                            ", Col " + equals.getColumn() +
                            ": Недопустимая цель для присваивания."
            );
        }

        return expr;
    }

    private Expression parseLogicalOr() {
        Expression expr = parseLogicalAnd();

        while (match(TokenType.OR)) {
            Token opTok = previous();
            Expression right = parseLogicalAnd();
            expr = new BinaryExpression(opTok.getLine(), opTok.getColumn(), expr, opTok.getType(), right);
        }

        return expr;
    }

    private Expression parseLogicalAnd() {
        Expression expr = parseEquality();

        while (match(TokenType.AND)) {
            Token opTok = previous();
            Expression right = parseEquality();
            expr = new BinaryExpression(opTok.getLine(), opTok.getColumn(), expr, opTok.getType(), right);
        }

        return expr;
    }

    private Expression parseEquality() {
        Expression expr = parseComparison();

        while (match(TokenType.EQEQ, TokenType.NEQ)) {
            Token opTok = previous();
            Expression right = parseComparison();
            expr = new BinaryExpression(opTok.getLine(), opTok.getColumn(), expr, opTok.getType(), right);
        }

        return expr;
    }

    private Expression parseComparison() {
        Expression expr = parseTerm();

        while (match(TokenType.LT, TokenType.LTEQ, TokenType.GT, TokenType.GTEQ)) {
            Token opTok = previous();
            Expression right = parseTerm();
            expr = new BinaryExpression(opTok.getLine(), opTok.getColumn(), expr, opTok.getType(), right);
        }

        return expr;
    }

    private Expression parseTerm() {
        Expression expr = parseFactor();

        while (match(TokenType.PLUS, TokenType.MINUS)) {
            Token opTok = previous();
            Expression right = parseFactor();
            expr = new BinaryExpression(opTok.getLine(), opTok.getColumn(), expr, opTok.getType(), right);
        }

        return expr;
    }

    private Expression parseFactor() {
        Expression expr = parseUnary();

        while (match(TokenType.STAR, TokenType.SLASH)) {
            Token opTok = previous();
            Expression right = parseUnary();
            expr = new BinaryExpression(opTok.getLine(), opTok.getColumn(), expr, opTok.getType(), right);
        }

        return expr;
    }

    private Expression parseUnary() {
        if (match(TokenType.EXCL, TokenType.MINUS)) {
            Token opTok = previous();
            Expression right = parseUnary();
            return new UnaryExpression(opTok.getLine(), opTok.getColumn(), opTok.getType(), right);
        }

        return parsePostfix();
    }

    private Expression parsePostfix() {
        Expression expr = parsePrimary();

        while (match(TokenType.LBRACKET)) {
            Token bracket = previous();
            Expression index = parseExpression();
            consume(TokenType.RBRACKET, "Ожидается ']' после индекса.");
            expr = new IndexExpression(bracket.getLine(), bracket.getColumn(), expr, index);
        }

        return expr;
    }

    private Expression parsePrimary() {
        if (match(TokenType.NUMBER)) {
            Token t = previous();
            double value = Double.parseDouble(t.getValue());
            return new NumberExpression(t.getLine(), t.getColumn(), value);
        }

        if (match(TokenType.STRING)) {
            Token t = previous();
            return new StringExpression(t.getLine(), t.getColumn(), t.getValue());
        }

        if (match(TokenType.ID)) {
            Token nameTok = previous();
            if (match(TokenType.LPAREN)) {
                return finishCall(nameTok);
            }
            return new VariableExpression(nameTok.getLine(), nameTok.getColumn(), nameTok.getValue());
        }

        if (match(TokenType.LBRACKET)) {
            Token open = previous();
            List<Expression> elements = new ArrayList<>();
            if (!check(TokenType.RBRACKET)) {
                do {
                    elements.add(parseExpression());
                } while (match(TokenType.COMMA));
            }
            consume(TokenType.RBRACKET, "Ожидается ']' после элементов массива.");
            return new ArrayExpression(open.getLine(), open.getColumn(), elements);
        }

        if (match(TokenType.LPAREN)) {
            Expression expr = parseExpression();
            consume(TokenType.RPAREN, "Ожидается ')' после выражения.");
            return expr;
        }

        Token token = peek();
        throw new RuntimeException(
                "[Parser Error] Line " + token.getLine() +
                        ", Col " + token.getColumn() +
                        ": Ожидается выражение."
        );
    }

    private Expression finishCall(Token nameTok) {
        List<Expression> arguments = new ArrayList<>();
        if (!check(TokenType.RPAREN)) {
            do {
                arguments.add(parseExpression());
            } while (match(TokenType.COMMA));
        }
        consume(TokenType.RPAREN, "Ожидается ')' после аргументов.");
        return new CallExpression(nameTok.getLine(), nameTok.getColumn(), nameTok.getValue(), arguments);
    }

    private boolean match(TokenType... types) {
        for (TokenType type : types) {
            if (check(type)) {
                advance();
                return true;
            }
        }
        return false;
    }

    private boolean check(TokenType type) {
        if (isAtEnd()) {
            return false;
        }
        return peek().getType() == type;
    }

    private Token advance() {
        if (!isAtEnd()) {
            position++;
        }
        return previous();
    }

    private boolean isAtEnd() {
        return peek().getType() == TokenType.EOF;
    }

    private Token peek() {
        return tokens.get(position);
    }

    private Token previous() {
        return tokens.get(position - 1);
    }

    private Token consume(TokenType type, String message) {
        if (check(type)) {
            return advance();
        }

        Token token = peek();
        throw new RuntimeException(
                "[Parser Error] Line " + token.getLine() +
                        ", Col " + token.getColumn() +
                        ": " + message
        );
    }
}
