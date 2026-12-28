package android.widget;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.drawable.*;
import android.view.Gravity;

public class Button extends TextView {
    public Button(Context c){super(c);gravity=Gravity.CENTER;setClickable(true);setFocusable(true);face=android.graphics.Typeface.create("sans-serif-medium",0);
        int p=(int)dp(16);setPadding(p,(int)dp(10),p,(int)dp(10));setMinHeight((int)dp(48));}
    public void setBackgroundTintList(ColorStateList c){
        GradientDrawable g=new GradientDrawable(),m=new GradientDrawable();g.setColor(c.color);g.setCornerRadius(dp(20));m.setColor(-1);m.setCornerRadius(dp(20));
        setBackground(new RippleDrawable(ColorStateList.valueOf(0x24ffffff),g,m));
    }
}
