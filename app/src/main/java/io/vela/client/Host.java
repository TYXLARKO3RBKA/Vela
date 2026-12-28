package io.vela.client;

/** What differs between a phone and a computer. The desktop build has its own copy of this class. */
final class Host {
    /** A constant, so the compiler drops desktop branches from the APK. */
    static final boolean PC=false;
    private Host(){}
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
}
