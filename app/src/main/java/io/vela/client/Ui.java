package io.vela.client;

import android.app.*;
import android.animation.*;
import android.view.animation.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;
import android.os.*;
import android.text.*;
import android.view.inputmethod.EditorInfo;
import static android.view.ViewGroup.LayoutParams.*;

abstract class Ui extends Activity {
    App app; Art a;
    final java.util.Set<EditText> privateFields=new java.util.HashSet<>();
    final java.util.Set<Dialog> sheets=new java.util.HashSet<>();
    String tr(String value){return Host.word(value,app.prefs.getBoolean("en",false));}
    final static int F=MATCH_PARENT,W=WRAP_CONTENT;
    final static int MID=Gravity.CENTER_VERTICAL, CENTER=Gravity.CENTER;
    int d(float n){return a.dp(n);}
    @Override protected void onCreate(Bundle b){
        super.onCreate(b);
        app=(App)getApplication();Fonts.use(this,Fonts.choice(app));a=new Art(this,app);
        if(Build.VERSION.SDK_INT>=33)setRecentsScreenshotEnabled(false);
        if(noPhotos())getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if(Build.VERSION.SDK_INT>=30)getWindow().setDecorFitsSystemWindows(false);
        else getWindow().getDecorView().setSystemUiVisibility(1280|View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        status(getWindow());
    }
    boolean noPhotos(){return app.prefs.getBoolean("shieldScreen",true)||app.prefs.getBoolean("gate",false);}
    // Public since API 30. On Android 10 the call fails with NoSuchMethodError.
    static void noCapture(View v,boolean children){
        if(Build.VERSION.SDK_INT>=30)v.setImportantForContentCapture(children?View.IMPORTANT_FOR_CONTENT_CAPTURE_NO_EXCLUDE_DESCENDANTS:View.IMPORTANT_FOR_CONTENT_CAPTURE_NO);
    }
    static void protectSecret(Window w){
        w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        if(Build.VERSION.SDK_INT>=31)try{w.setHideOverlayWindows(true);}catch(SecurityException ignored){}
    }
    void protectField(EditText field){
        field.setImeOptions(field.getImeOptions()|EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING|EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        field.setFilterTouchesWhenObscured(true);
        field.setSaveEnabled(false);
        privateFields.add(field);
    }
    void clearField(EditText field){
        if(field!=null){field.getText().clear();privateFields.remove(field);}
    }
    @Override protected void onStop(){
        for(EditText field:new java.util.ArrayList<>(privateFields))field.getText().clear();
        super.onStop();
    }
    void status(Window w){
        if(Build.VERSION.SDK_INT>=30) {
            int mask=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            WindowInsetsController c=w.getDecorView().getWindowInsetsController();
            if(c!=null)c.setSystemBarsAppearance(a.dark?0:mask,mask);
        }else {
            int f=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
            View v=w.getDecorView();v.setSystemUiVisibility(a.dark?v.getSystemUiVisibility()&~f:v.getSystemUiVisibility()|f);
        }
    }
    LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setGravity(MID);return r;}
    LinearLayout col(){LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);return c;}
    void pad(View v,int l,int t,int r,int b){v.setPadding(d(l),d(t),d(r),d(b));}
    int measure(int i){return i<0?i:d(i);}
    void add(LinearLayout target,View child,int w,int h,float weight){target.addView(child,new LinearLayout.LayoutParams(measure(w),measure(h),weight));}
    void add(LinearLayout target,View child,int w,int h){add(target,child,w,h,0);}
    void fill(LinearLayout target,View child){add(target,child,F,W);}
    void space(LinearLayout target,int n){add(target,new Space(this),n,n);}
    void spring(LinearLayout target){add(target,new Space(this),0,1,1);}
    TextView text(String s,float size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(tr(s));t.setTextSize(size*Fonts.scale);t.setTextColor(color);t.setIncludeFontPadding(false);
        if(bold)t.setTypeface(Fonts.medium);else Fonts.on(t);
        return t;
    }
    TextView label(String s,float size,int color,boolean bold){
        TextView t=text(s,size,color,bold);t.setSingleLine();t.setHorizontallyScrolling(false);t.setEllipsize(TextUtils.TruncateAt.END);return t;
    }
    void fit(TextView t,int lo,int hi){
        t.setAutoSizeTextTypeUniformWithConfiguration(lo,hi,1,android.util.TypedValue.COMPLEX_UNIT_SP);
    }
    void easeInto(View v,long delay){
        if(!ValueAnimator.areAnimatorsEnabled())return;
        v.setAlpha(0f);v.setTranslationY(v.getResources().getDisplayMetrics().density*11);
        v.animate().setStartDelay(a.ms(delay)).alpha(1).translationY(0).setDuration(a.ms(320))
                .setInterpolator(new PathInterpolator(.15f,.76f,.17f,1)).start();
    }
    void touchEffect(View v){
        StateListAnimator s=new StateListAnimator();
        for(int i=0;i<2;i++){
            boolean pressed=i==0;
            float target=pressed?.948f:1;
            ObjectAnimator anim=ObjectAnimator.ofPropertyValuesHolder(v,PropertyValuesHolder.ofFloat(View.SCALE_X,target),
                    PropertyValuesHolder.ofFloat(View.SCALE_Y,target));
            anim.setDuration(a.ms(pressed?96:275));
            anim.setInterpolator(pressed?new DecelerateInterpolator():new OvershootInterpolator(1.45f));
            s.addState(pressed?new int[]{android.R.attr.state_pressed}:new int[]{},anim);
        }
        v.setStateListAnimator(s);
    }
    void action(View v,String hint,Runnable job){
        if(hint!=null)v.setContentDescription(tr(hint));
        if(v instanceof LinearLayout||v instanceof Art.Mark||v instanceof Welcome||v instanceof Mate)touchEffect(v);
        v.setFilterTouchesWhenObscured(true);
        if(v.getForeground()==null)Host.focus(v,a);
        v.setFocusable(true);v.setOnClickListener(it->{
            if(Ui.this instanceof Features&&((Features)Ui.this).sealed)return;
            job.run();
        });
    }
    View circle(String icon,String name,int fg,int bg,Runnable onClick){
        View v=a.icon(icon,fg,24);v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
        v.setBackground(a.ripple(bg,50));action(v,name,onClick);return v;
    }
    LinearLayout button(String title,String icon,boolean primary,Runnable onClick){
        int bg=primary?a.primary:a.soft,fg=primary?a.onPrimary:a.primary;
        LinearLayout l=row();l.setGravity(CENTER);pad(l,10,0,10,0);l.setBackground(a.ripple(bg,40));
        if(icon!=null){add(l,a.icon(icon,fg,21),22,22);space(l,9);}
        TextView t=label(title,16,fg,true);t.setGravity(CENTER);fit(t,11,16);add(l,t,W,F);
        action(l,title,onClick);return l;
    }
    EditText input(String hint,boolean multi){
        EditText e=Fonts.on(new EditText(this));
        e.setTextSize(16);e.setTextColor(a.ink);e.setHintTextColor(a.muted);
        e.setInputType(InputType.TYPE_CLASS_TEXT|InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS|(multi?InputType.TYPE_TEXT_FLAG_MULTI_LINE:0));
        e.setMaxLines(multi?5:1);e.setMinLines(multi?3:1);
        e.setHint(tr(hint));e.setGravity(Gravity.TOP|Gravity.START);
        noCapture(e,false);
        e.setSaveEnabled(false);e.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO);
        e.setImeOptions(EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING);
        e.setBackground(a.round(a.tint,18));pad(e,16,15,16,15);
        return e;
    }
    private static final Object ROW=new Object();
    /** Rows that follow one another become one group: large corners outside, small ones and thin gaps inside. */
    void gather(LinearLayout list,int color){
        if(a.glass==null)return;
        for(int i=0;i<list.getChildCount();i++){
            View v=list.getChildAt(i);if(v.getTag()!=ROW)continue;
            boolean first=i==0||list.getChildAt(i-1).getTag()!=ROW,last=i==list.getChildCount()-1||list.getChildAt(i+1).getTag()!=ROW;
            v.setBackground(a.ripple(color,first?25:7,last?25:7));pad(v,13,10,12,10);
            LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)v.getLayoutParams();p.topMargin=first?d(4):d(2.5f);if(last)p.bottomMargin=d(6);
        }
    }
    class Sheet {
        final Dialog dialog;
        boolean closing;
        Runnable beforeClose,afterClose;
        void dispatch(Runnable job){
            if(dialog!=null){if(closing)return;dialog.dismiss();}
            job.run();
        }
        final LinearLayout body;
        private View face;private boolean clear;
        /** Shows another transparency of this window before it is saved. */
        void see(int percent){
            if(face==null)return;
            int color=a.card&0xffffff|Glass.sheet(percent,a.dark,clear)<<24;
            if(a.glass!=null)face.setBackground(a.glass.pane(Glass.SHEET,color,30,30));else face.setBackground(a.plain(color,30));
        }
        Sheet(LinearLayout embedded){body=embedded;dialog=null;}
        Sheet(String title){
            body=col();
            dialog=new Dialog(Ui.this,android.R.style.Theme_Material_Light_NoActionBar){
                boolean leaving;
                @Override public void dismiss(){
                    if(beforeClose!=null){Runnable job=beforeClose;beforeClose=null;job.run();}
                    if(!isShowing()||!ValueAnimator.areAnimatorsEnabled()||isFinishing()||isDestroyed()){super.dismiss();return;}
                    if(leaving)return;
                    closing=true;leaving=true;View panel=getWindow().getDecorView().findViewById(android.R.id.content);
                    if(panel==null){super.dismiss();return;}
                    panel.animate().cancel();panel.animate().translationY(d(50)).alpha(0).setDuration(a.ms(155))
                        .withEndAction(()->super.dismiss()).start();
                }
            };
            Window w=dialog.getWindow();if(noPhotos())w.addFlags(WindowManager.LayoutParams.FLAG_SECURE);
            dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
            w.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));w.setGravity(Gravity.BOTTOM);w.setWindowAnimations(0);
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);w.setDimAmount(.34f);
            w.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
            dialog.setCanceledOnTouchOutside(true);
            LinearLayout panel=col();panel.setBackground(a.round(a.card,30));face=panel;
            if(a.glass!=null){
                // Where Android can blur the screen behind a window, the sheet is clear glass too.
                clear=Build.VERSION.SDK_INT>=31&&getWindowManager().isCrossWindowBlurEnabled();
                if(clear){
                    WindowManager.LayoutParams p=w.getAttributes();p.setBlurBehindRadius(d(24));w.setAttributes(p);
                    w.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND);w.setDimAmount(.2f);
                }
                see(Glass.panel(app.prefs));
            }
            pad(panel,17,10,17,12);
            View handle=new View(Ui.this);handle.setBackground(a.round(a.edge,4));
            LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(d(38),d(4));hp.gravity=CENTER;panel.addView(handle,hp);
            LinearLayout top=row();
            TextView t=label(title,23,a.ink,true);fit(t,15,23);
            t.setGravity(MID);pad(t,6,0,4,0);add(top,t,0,F,1);add(top,circle("close","Закрыть",a.muted,Color.TRANSPARENT,dialog::dismiss),46,46);
            add(panel,top,F,60);
            ScrollView scroll=new ScrollView(Ui.this);scroll.setVerticalScrollBarEnabled(false);
            scroll.addView(body,F,W);
            pad(body,1,2,1,10);add(panel,scroll,F,W,1);
            FrameLayout frame=new FrameLayout(Ui.this);pad(frame,8,18,8,8);
            frame.addView(panel,new FrameLayout.LayoutParams(F,W,Gravity.BOTTOM));
            if(Build.VERSION.SDK_INT>=30){
                w.setDecorFitsSystemWindows(false);
                frame.setOnApplyWindowInsetsListener((view,insets)->{
                    Insets sys=insets.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                    view.setPadding(d(8)+sys.left,d(18)+sys.top,d(8)+sys.right,d(8)+sys.bottom);return insets;
                });
            }
            frame.setFilterTouchesWhenObscured(true);
            noCapture(frame,true);
            frame.setImportantForAutofill(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS);
            dialog.setContentView(frame);dialog.setOnShowListener(x->{
                status(w);
                if(ValueAnimator.areAnimatorsEnabled()){
                    panel.setTranslationY(d(68));panel.setAlpha(0f);panel.setScaleX(.95f);panel.setScaleY(.95f);
                    panel.animate().translationY(0).alpha(1).scaleX(1).scaleY(1).setDuration(a.ms(300))
                        .setInterpolator(new PathInterpolator(.14f,.8f,.17f,1)).start();
                }
                for(int i=0;i<Math.min(10,body.getChildCount());i++){
                    View child=body.getChildAt(i);
                    if(!(child instanceof Space))easeInto(child,30+i*16L);
                }
            });
        }
        void note(String desc){
            TextView t=text(desc,14,a.muted,false);t.setLineSpacing(d(2),1);pad(t,7,0,7,14);fill(body,t);
        }
        void group(String title){TextView t=text(title,14,a.primary,true);pad(t,7,14,7,5);fill(body,t);}
        void item(String icon,String title,String desc,Runnable job){item(icon,title,desc,a.primary,"next",job);}
        void item(String icon,String title,String desc,int color,String end,Runnable job){
            if(Host.PC&&Host.hides(title))return;
            LinearLayout line=row();line.setTag(ROW);line.setMinimumHeight(d(60));line.setBackground(a.ripple(Color.TRANSPARENT,17));
            pad(line,7,9,7,9);
            View symbol=a.icon(icon,color,22);symbol.setBackground(a.round(color==a.bad?Art.mix(a.card,color,.13f):a.tint,22));
            add(line,symbol,40,40);space(line,13);
            LinearLayout content=col();TextView t=text(title,16,color==a.bad?color:a.ink,true);fill(content,t);
            if(desc!=null&&!desc.isEmpty()){
                space(content,2);
                TextView subtitle=job==null||Host.PC?text(desc,14,a.muted,false):label(desc,13,a.muted,false);
                if(job==null||Host.PC)subtitle.setLineSpacing(d(2),1);
                fill(content,subtitle);
            }
            add(line,content,0,W,1);
            if(end!=null)add(line,a.icon(end,end.equals("check")?a.primary:a.muted,19),23,24);
            if(job!=null)action(line,null,()->dispatch(job));fill(body,line);
        }
        void submit(String label,Runnable job){
            space(body,12);add(body,button(label,null,true,()->dispatch(job)),F,52);
        }
        void show(){
            if(isFinishing()||isDestroyed())return;
            gather(body,a.tint);
            sheets.add(dialog);dialog.setOnDismissListener(d->{sheets.remove(dialog);if(afterClose!=null)afterClose.run();});
            dialog.show();if(Ui.this instanceof Features&&((Features)Ui.this).sealed)dialog.hide();Window w=dialog.getWindow();w.setLayout(Math.min(getResources().getDisplayMetrics().widthPixels,d(540)),W);
        }
    }
}
