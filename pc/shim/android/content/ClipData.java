package android.content;

public class ClipData {
    public static class Item {private final String text;Item(String t){text=t;}public CharSequence getText(){return text;}public CharSequence coerceToText(Context c){return text;}}
    private final Item item;
    private ClipData(String t){item=new Item(t);}
    public static ClipData newPlainText(CharSequence label,CharSequence text){return new ClipData(text.toString());}
    public int getItemCount(){return 1;}
    public Item getItemAt(int i){return item;}
    public ClipDescription getDescription(){return new ClipDescription(0);}
}
