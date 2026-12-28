package android.text;

public interface Editable extends Spanned {
    void clear();
    void getChars(int from,int to,char[] out,int at);
}
