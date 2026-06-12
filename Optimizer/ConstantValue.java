package Optimizer;

final class ConstantValue {
    enum Kind {
        NONE,
        NUMBER,
        STRING,
        BOOL
    }

    private final Kind kind;
    private final double number;
    private final String string;
    private final boolean bool;

    private ConstantValue(Kind kind, double number, String string, boolean bool) {
        this.kind = kind;
        this.number = number;
        this.string = string;
        this.bool = bool;
    }

    static ConstantValue none() {
        return new ConstantValue(Kind.NONE, 0, null, false);
    }

    static ConstantValue number(double n) {
        return new ConstantValue(Kind.NUMBER, n, null, false);
    }

    static ConstantValue string(String s) {
        return new ConstantValue(Kind.STRING, 0, s, false);
    }

    static ConstantValue bool(boolean b) {
        return new ConstantValue(Kind.BOOL, 0, null, b);
    }

    Kind getKind() {
        return kind;
    }

    boolean isKnown() {
        return kind != Kind.NONE;
    }

    double asNumber() {
        return number;
    }

    String asString() {
        return string;
    }

    boolean asBool() {
        return bool;
    }
}
