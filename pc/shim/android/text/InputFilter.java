package android.text;

public interface InputFilter {
    /** Null keeps the text, anything else takes its place. */
    CharSequence filter(CharSequence src,int start,int end,Spanned dst,int lo,int hi);
    class LengthFilter implements InputFilter {
        private final int max;
        public LengthFilter(int n){max=n;}
        @Override public CharSequence filter(CharSequence s,int a,int b,Spanned d,int lo,int hi){
            int free=max-(d.length()-(hi-lo));return free<=0?"":free>=b-a?null:s.subSequence(a,a+free);
        }
    }
}
