package Semantic;

import java.util.Collection;
import java.util.HashMap;
import java.util.Map;

public class SemanticEnvironment {
    private final SemanticEnvironment parent;
    private final Map<String, SymbolInfo> variables;

    public SemanticEnvironment() {
        this(null);
    }

    public SemanticEnvironment(SemanticEnvironment parent) {
        this.parent = parent;
        this.variables = new HashMap<>();
    }

    public boolean defineFunction(String name, int arity) {
        if (variables.containsKey(name)) {
            return false;
        }

        SymbolInfo symbol = new SymbolInfo(name, true, true, DataType.Function, arity);
        variables.put(name, symbol);
        return true;
    }

    public boolean defineVariable(String name, boolean isInitialized, DataType type) {
        if (variables.containsKey(name)) {
            return false;
        }

        SymbolInfo symbol = new SymbolInfo(name, isInitialized, false, type, null);
        variables.put(name, symbol);
        return true;
    }

    public boolean isVariableDefined(String name) {
        if (variables.containsKey(name)) {
            return true;
        }
        return parent != null && parent.isVariableDefined(name);
    }

    public SymbolInfo getVariable(String name) {
        SymbolInfo symbol = variables.get(name);
        if (symbol != null) {
            return symbol;
        }
        return parent != null ? parent.getVariable(name) : null;
    }

    public void setInitialized(String name) {
        SymbolInfo symbol = getVariable(name);
        if (symbol != null) {
            symbol.setInitialized(true);
        }
    }

    public Collection<SymbolInfo> getLocalVariables() {
        return variables.values();
    }
}
