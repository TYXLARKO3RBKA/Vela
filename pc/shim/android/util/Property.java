package android.util;

public abstract class Property<T,V> {
    private final String name;
    public Property(Class<V> type,String name){this.name=name;}
    public String getName(){return name;}
    public abstract V get(T o);
    public void set(T o,V v){throw new UnsupportedOperationException();}
}
