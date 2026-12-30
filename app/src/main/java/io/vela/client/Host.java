package io.vela.client;

/** What differs between a phone and a computer. The desktop build has its own copy of this class. */
final class Host {
    /** A constant, so the compiler drops desktop branches from the APK. */
    static final boolean PC=false;
    private Host(){}
    /** The APK for 32-bit processors is a file of its own, so its news are too. */
    static String feed(){return Ota.feed(android.os.Build.SUPPORTED_ABIS);}
    /** The desktop build speaks of the computer where the phone speaks of Android. */
    static String word(String text,boolean english){return english?Lang.english(text):text;}
    /** Lines of the menus that make no sense on a computer. */
    static boolean hides(String title){return false;}
    static String refuse(App app,Profile p){return null;}
    static String failure(String usual){return usual;}
    static String state(App app){return "";}
    static boolean locked(App app){return app.lockdown;}
    static void settings(Ui ui,Ui.Sheet page){}
    static void guard(Ui ui){}
    /** False where only programs with a proxy setting are protected. */
    static boolean everything(App app){return true;}
    /** Vela itself is always outside its tunnel on a phone. */
    static boolean tun(App app){return false;}
    /** The wide home screen exists only on a computer. */
    static boolean deck(Main m){return false;}
    static Object deck(Main m,android.widget.LinearLayout body){return null;}
    static void tick(Object deck){}
    static void resized(Object deck){}
    /** Shows where a TV remote or a keyboard is. A touch never moves this focus. */
    static void focus(android.view.View v,Art a){
        android.graphics.drawable.GradientDrawable line=new android.graphics.drawable.GradientDrawable();
        line.setColor(0);line.setCornerRadius(a.dp(18*a.curve));line.setStroke(Math.round(a.dp(3)),a.primary);
        android.graphics.drawable.StateListDrawable s=new android.graphics.drawable.StateListDrawable();
        s.addState(new int[]{android.R.attr.state_focused},line);v.setForeground(s);
    }
}
