package android.hardware.biometrics;

import android.content.Context;
import java.util.concurrent.Executor;

/** There is nobody to ask, so the answer is always no. */
public class BiometricPrompt {
    public static class AuthenticationResult {}
    public static class AuthenticationCallback {public void onAuthenticationSucceeded(AuthenticationResult r){}public void onAuthenticationError(int code,CharSequence s){}}
    public static class Builder {
        public Builder(Context c){}
        public Builder setTitle(CharSequence s){return this;}
        public Builder setAllowedAuthenticators(int n){return this;}
        public Builder setDeviceCredentialAllowed(boolean on){return this;}
        public Builder setNegativeButton(CharSequence s,Executor e,android.content.DialogInterface.OnClickListener l){return this;}
        public BiometricPrompt build(){return new BiometricPrompt();}
    }
    public void authenticate(android.os.CancellationSignal s,Executor e,AuthenticationCallback c){e.execute(()->c.onAuthenticationError(1,""));}
}
