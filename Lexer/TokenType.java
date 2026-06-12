package Lexer;

public enum TokenType {
    NUMBER,
    ID,
    STRING,
    VAR,

    PRINT,
    IF, ELSE,
    WHILE,
    FUNCTION,
    RETURN,

    PLUS, MINUS, STAR, SLASH,
    EQ, EQEQ, EXCL, NEQ,
    LT, GT, LTEQ, GTEQ,
    AND, OR,

    LPAREN, RPAREN,
    LBRACKET, RBRACKET,
    LBRACE, RBRACE,
    COMMA,
    SEMICOLON,

    EOF
}