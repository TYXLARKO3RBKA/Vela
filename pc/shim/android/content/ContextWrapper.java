package android.content;

public class ContextWrapper extends Context {
    private final Context base;
    public ContextWrapper(Context c){base=c;}
    @Override public Context getApplicationContext(){return base==null?application:base.getApplicationContext();}
}
