package io.vela.client;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.os.*;
import android.view.View;
import android.widget.*;

/** Shows why Vela stopped. Runs in a process of its own and uses nothing that could have failed in the main one.
 * The report is never saved or sent by itself. */
public final class Crash extends Activity {
    private static final String REPORT="report";
    /** The screen appears only for a failure in front of the user. Background failures stay with Android. */
    static void watch(App app){
        Thread.UncaughtExceptionHandler system=Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread,error)->{
            boolean shown=false;
            try{
                ActivityManager.RunningAppProcessInfo me=new ActivityManager.RunningAppProcessInfo();
                ActivityManager.getMyMemoryState(me);
                if(me.importance==ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND){
                    String device=Build.MANUFACTURER+" "+Build.MODEL+" · Android "+Build.VERSION.RELEASE+" · API "+Build.VERSION.SDK_INT;
                    app.startActivity(new Intent(app,Crash.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        .putExtra(REPORT,report(version(app),device,error)));
                    shown=true;
                }
            }catch(Throwable ignored){}
            if(!shown&&system!=null){system.uncaughtException(thread,error);return;}
            android.os.Process.killProcess(android.os.Process.myPid());System.exit(10);
        });
    }
    private static String version(Context c){
        try{return c.getPackageManager().getPackageInfo(c.getPackageName(),0).versionName;}
        catch(Exception e){return "?";}
    }
    /** Class names and code lines. A message can hold an address or a key, so it is kept only where Android itself writes it. */
    static String report(String version,String device,Throwable error){
        StringBuilder s=new StringBuilder("Vela ").append(version).append('\n').append(device).append('\n');
        Throwable t=error;
        for(int depth=0;t!=null&&depth<4;depth++,t=t.getCause()==t?null:t.getCause()){
            s.append(depth==0?"\n":"\nCaused by ").append(t.getClass().getName());
            if((t instanceof LinkageError||t instanceof SecurityException)&&t.getMessage()!=null){
                String m=t.getMessage();s.append(": ").append(m.length()>300?m.substring(0,300):m);
            }
            StackTraceElement[] lines=t.getStackTrace();
            for(int i=0;i<Math.min(depth==0?30:14,lines.length);i++)s.append("\n  ").append(lines[i]);
        }
        return s.toString();
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        String report=getIntent().getStringExtra(REPORT);
        if(report==null){finish();return;}
        boolean english=!java.util.Locale.getDefault().getLanguage().matches("ru|uk|be|kk|uz");
        float d=getResources().getDisplayMetrics().density;int pad=Math.round(22*d);
        LinearLayout page=new LinearLayout(this);page.setOrientation(LinearLayout.VERTICAL);
        page.setPadding(pad,pad,pad,pad);page.setBackgroundColor(0xffffe2ec);page.setFitsSystemWindows(true);
        page.addView(line(say("Vela остановилась",english),26,0xff391625));
        page.addView(line(say("Отправь этот отчёт разработчику: по нему видно причину. В нём модель телефона, версия Android и место сбоя в коде. Адресов, ключей и подписок нет.",english),16,0xff391625));
        TextView text=line(report,12,0xff5b3a48);text.setTextIsSelectable(true);
        ScrollView scroll=new ScrollView(this);scroll.addView(text);
        page.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        page.addView(button(say("Отправить отчёт",english),()->startActivity(Intent.createChooser(
            new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,report),null))));
        page.addView(button(say("Скопировать",english),()->getSystemService(ClipboardManager.class).setPrimaryClip(ClipData.newPlainText("Vela",report))));
        page.addView(button(say("Открыть Vela снова",english),()->{
            startActivity(new Intent(this,Main.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TASK));finish();
        }));
        setContentView(page);
    }
    private static String say(String text,boolean english){return english?Lang.english(text):text;}
    private TextView line(String text,float size,int color){
        TextView t=new TextView(this);t.setText(text);t.setTextSize(size);t.setTextColor(color);
        t.setPadding(0,0,0,Math.round(14*getResources().getDisplayMetrics().density));return t;
    }
    private View button(String text,Runnable job){
        Button b=new Button(this);b.setText(text);b.setAllCaps(false);b.setTextSize(16);b.setTextColor(Color.WHITE);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff703049));
        b.setOnClickListener(v->{try{job.run();}catch(RuntimeException ignored){}});return b;
    }
}
