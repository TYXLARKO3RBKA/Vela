package android.security.keystore;

public class KeyInfo implements java.security.spec.KeySpec {public int getSecurityLevel(){return KeyProperties.SECURITY_LEVEL_SOFTWARE;}public boolean isInsideSecureHardware(){return false;}}
