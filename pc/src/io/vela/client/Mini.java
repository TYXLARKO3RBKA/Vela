package io.vela.client;

import android.view.*;
import android.widget.*;

/** A small window above the others: the sailor, the server, the speed and one button. */
final class Mini implements Host.Panel {
    static final int WIDE=340,HIGH=124;
    private static final int F=-1,W=-2;
    private final Main m;private final Art a;private final TextView name,line,speed;private final Deck.Sign play;
    private final long[][] now=new long[2][3];
    Mini(Main main,LinearLayout body){
        m=main;a=m.a;
        // The main screen writes into these, but here they have no place.
        m.title=m.stateTitle();m.hint=m.text("",13,a.bad,false);m.chip();
        LinearLayout all=m.row();all.setBackground(a.round(a.card,24));m.pad(all,8,8,8,8);
        FrameLayout sea=new FrameLayout(m);
        if(m.mate!=null)sea.addView(m.mate,new FrameLayout.LayoutParams(F,F));else sea.addView(a.icon("logo",a.primary,44),new FrameLayout.LayoutParams(F,F));
        m.add(all,sea,112,F);m.space(all,10);
        LinearLayout words=m.col();words.setGravity(Gravity.CENTER_VERTICAL);
        name=m.label("",16,a.ink,true);line=m.label("",12.5f,a.muted,false);speed=m.label("",12.5f,a.primary,true);
        m.fill(words,name);m.space(words,3);m.fill(words,line);m.space(words,5);m.fill(words,speed);m.add(all,words,0,F,1);m.space(all,6);
        LinearLayout keys=m.col();keys.setGravity(Gravity.CENTER);
        play=new Deck.Sign(m,"play",a.onPrimary);play.setBackground(a.ripple(a.primary,24));m.action(play,"Подключить",()->{if(m.app.data.current()==null)Desk.mini(false);else m.primaryAction();});m.add(keys,play,50,46);m.space(keys,6);
        m.add(keys,m.circle("tiles","Большое окно",a.muted,android.graphics.Color.TRANSPARENT,()->Desk.mini(false)),36,34);m.add(all,keys,54,F);
        m.pad(body,8,8,8,8);body.setGravity(Gravity.CENTER);m.add(body,all,F,HIGH-16);
    }
    @Override public void resized(){}
    private static void put(TextView t,String s){if(!s.contentEquals(t.getText()))t.setText(s);}
    @Override public void tick(){
        App app=m.app;Vault.Entry e=app.data.current();boolean run=app.started!=0,en=app.prefs.getBoolean("en",false);
        put(name,e==null?m.tr("Добавить сервер"):Main.split(e)[1]);
        put(line,m.hint.getVisibility()==View.VISIBLE&&m.hint.length()>0&&app.state!=App.ON?m.hint.getText().toString():m.title.getText()+(run?" · "+app.elapsed():""));
        now[0][2]=now[1][2]=0;if(run)app.flow.fill(now,android.os.SystemClock.elapsedRealtime());boolean bits=app.prefs.getBoolean(Rate.BITS,true);
        put(speed,run?"↓ "+Rate.label(now[0][2],bits,en)+"   ↑ "+Rate.label(now[1][2],bits,en):app.delay(e==null?"":e.id));
        play.show(app.state==App.OFF||app.state==App.PAUSED?"play":"pause");if(m.power!=null)play.setContentDescription(m.power.getContentDescription());
    }
}
