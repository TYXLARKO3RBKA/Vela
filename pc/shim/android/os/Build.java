package android.os;

/** Shared code asks for features by this number, so it gets the newest look. */
public final class Build {
    public static final class VERSION {
        public static final int SDK_INT=35;
        public static final String RELEASE=System.getProperty("os.version","");
    }
    public static final String BRAND="",MANUFACTURER="",MODEL=System.getProperty("os.name","PC")+" "+System.getProperty("os.arch","");
    public static final String[] SUPPORTED_ABIS={System.getProperty("os.arch","")};
}
