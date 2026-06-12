package Semantic;

public class SymbolInfo {
    private final String name;
    private boolean initialized;
    private boolean used;
    private DataType type;
    private Integer arity;

    public SymbolInfo(String name, boolean initialized, boolean used, DataType type, Integer arity) {
        this.name = name;
        this.initialized = initialized;
        this.used = used;
        this.type = type;
        this.arity = arity;
    }

    public String getName() {
        return name;
    }

    public boolean isInitialized() {
        return initialized;
    }

    public void setInitialized(boolean initialized) {
        this.initialized = initialized;
    }

    public boolean isUsed() {
        return used;
    }

    public void setUsed(boolean used) {
        this.used = used;
    }

    public DataType getType() {
        return type;
    }

    public void setType(DataType type) {
        this.type = type;
    }

    public Integer getArity() {
        return arity;
    }

    public void setArity(Integer arity) {
        this.arity = arity;
    }
}
