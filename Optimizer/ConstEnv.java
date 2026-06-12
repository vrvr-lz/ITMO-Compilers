package Optimizer;

import java.util.HashMap;
import java.util.Map;

final class ConstEnv {
    private final ConstEnv parent;
    private final Map<String, ConstantValue> bindings = new HashMap<>();

    ConstEnv() {
        this.parent = null;
    }

    private ConstEnv(ConstEnv parent) {
        this.parent = parent;
    }

    ConstEnv child() {
        return new ConstEnv(this);
    }

    void set(String name, ConstantValue value) {
        bindings.put(name, value);
    }

    void remove(String name) {
        bindings.remove(name);
    }

    ConstantValue get(String name) {
        ConstantValue local = bindings.get(name);
        if (local != null) {
            return local;
        }
        if (parent != null) {
            return parent.get(name);
        }
        return null;
    }
}
