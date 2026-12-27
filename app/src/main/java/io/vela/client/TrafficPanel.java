package io.vela.client;

import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;

final class TrafficPanel {
    private final Panels ui;
    private final TrafficHistory history;
    private final Ui.Sheet sheet;
    private final boolean en;
    private final Locale locale;
    private final Chart chart;
    private final TextView period,total,down,up,detail;
    private final View prev,next;
    private LocalDate cursor=LocalDate.now();
    private boolean month;
    private long[][] values;
    private int selected=-1;
    TrafficPanel(Panels ui){
        this.ui=ui;history=ui.app.traffic;
        en=ui.app.prefs.getBoolean("en",false);locale=en?Locale.US:Locale.forLanguageTag("ru");
        sheet=ui.new Sheet("Расход трафика");
        Ui.protectSecret(sheet.dialog.getWindow());
        LinearLayout body=sheet.body;
        Art a=ui.a;
        LinearLayout tabs=ui.row();tabs.setBackground(a.round(a.tint,24));ui.pad(tabs,3,3,3,3);
        TextView[] buttons={ui.label("День",15,a.ink,true),ui.label("Месяц",15,a.ink,true)};
        for(int i=0;i<2;i++){
            int index=i;
            TextView t=buttons[i];t.setGravity(Gravity.CENTER);
            ui.action(t,null,()->{
                for(int j=0;j<2;j++){
                    buttons[j].setSelected(index==j);
                    buttons[j].setTextColor(index==j?a.onPrimary:a.ink);
                    buttons[j].setBackground(a.ripple(index==j?a.primary:Color.TRANSPARENT,22));
                }
                month=index==1;refresh();
            });
            ui.add(tabs,t,0,42,1);
        }
        ui.fill(body,tabs);ui.space(body,12);
        LinearLayout card=ui.col();card.setBackground(a.round(a.tint,24));ui.pad(card,10,7,10,15);
        LinearLayout nav=ui.row();
        prev=ui.circle("next","Назад",a.primary,Color.TRANSPARENT,()->move(-1));prev.setRotation(180);
        next=ui.circle("next","Вперёд",a.primary,Color.TRANSPARENT,()->move(1));
        period=ui.label("",16,a.ink,true);period.setGravity(Gravity.CENTER);ui.fit(period,11,16);
        ui.add(nav,prev,44,44);ui.add(nav,period,0,44,1);ui.add(nav,next,44,44);ui.fill(card,nav);
        total=ui.label("",30,a.ink,true);total.setGravity(Gravity.CENTER);ui.add(card,total,Ui.F,46);
        LinearLayout legend=ui.row();
        down=ui.label("",14,a.primary,true);up=ui.label("",14,a.ink,true);
        for(TextView t:new TextView[]{down,up}){
            t.setGravity(Gravity.CENTER);ui.fit(t,10,14);ui.add(legend,t,0,28,1);
        }
        ui.fill(card,legend);
        chart=new Chart();ui.add(card,chart,Ui.F,170);
        detail=ui.label("",14,a.ink,true);detail.setGravity(Gravity.CENTER);ui.fit(detail,10,14);
        ui.add(card,detail,Ui.F,30);ui.fill(body,card);ui.space(body,12);
        sheet.note("Приблизительно по счётчикам VPN. Часы и дни по времени телефона. До 62 дней на устройстве, без адресов и названий серверов.");
        if(history.storageError)sheet.note("Не удалось прочитать или сохранить историю.");
        sheet.item("refresh","Обновить график",null,()->new TrafficPanel(ui));
        sheet.item("shield",history.enabled()?"Отключить и очистить историю":"Включить учёт трафика",null,()->{
            if(!history.enabled()){history.enable(true);new TrafficPanel(ui);return;}
            Ui.Sheet confirm=ui.new Sheet("Очистить историю?");
            confirm.note("Данные графиков будут удалены. Соединение и подписки сохранятся.");
            confirm.submit("Отключить и очистить",()->{history.enable(false);new TrafficPanel(ui);});confirm.show();
        });
        buttons[0].performClick();sheet.show();
    }
    private void move(int direction){
        cursor=month?cursor.plusMonths(direction):cursor.plusDays(direction);
        refresh();
    }
    private void refresh(){
        LocalDate today=LocalDate.now(),first=today.minusDays(61);
        if(cursor.isBefore(first))cursor=first;
        if(cursor.isAfter(today))cursor=today;
        prev.setEnabled(month?cursor.withDayOfMonth(1).isAfter(first):cursor.isAfter(first));
        next.setEnabled(month?cursor.withDayOfMonth(cursor.lengthOfMonth()).isBefore(today):cursor.isBefore(today));
        prev.setAlpha(prev.isEnabled()?1f:.3f);next.setAlpha(next.isEnabled()?1f:.3f);
        period.setText(cursor.format(DateTimeFormatter.ofPattern(month?"LLLL yyyy":en?"MMM d, yyyy":"d MMMM yyyy",locale)));
        values=history.series(cursor,month);
        selected=-1;
        long rx=0,tx=0;
        for(int i=0;i<values[0].length;i++){rx+=values[0][i];tx+=values[1][i];}
        total.setText(App.bytes(rx+tx,en));
        down.setText("↓ "+App.bytes(rx,en));up.setText("↑ "+App.bytes(tx,en));
        detail.setText(ui.tr(!history.enabled()?"Учёт отключён":rx+tx==0?"Пока нет данных":"Нажми на столбец для подробностей"));
        chart.setContentDescription(ui.tr("Расход трафика")+" · "+period.getText()+" · "+total.getText());
        chart.invalidate();
    }
    private final class Chart extends View {
        final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
        private float tap;
        Chart(){super(ui);setClickable(true);setFocusable(true);}
        @Override public boolean onTouchEvent(MotionEvent e){
            tap=e.getX();return super.onTouchEvent(e);
        }
        @Override public boolean performClick(){
            super.performClick();
            int n=values[0].length;
            selected=Math.max(0,Math.min(n-1,(int)((tap-ui.d(5))*n/Math.max(1,getWidth()-ui.d(10)))));
            String label=month?cursor.withDayOfMonth(selected+1).format(DateTimeFormatter.ofPattern("dd.MM",locale)):
                String.format(locale,"%02d:00",selected);
            detail.setText(label+"    ↓ "+App.bytes(values[0][selected],en)+"    ↑ "+App.bytes(values[1][selected],en));
            invalidate();return true;
        }
        @Override protected void onDraw(Canvas c){
            int n=values[0].length;long max=1;
            for(int i=0;i<n;i++)max=Math.max(max,values[0][i]+values[1][i]);
            float pad=ui.d(5),step=(getWidth()-2*pad)/n,y=getHeight()-ui.d(29),height=y-ui.d(12);
            float r=step*.34f;
            paint.setTextSize(ui.d(11));paint.setTextAlign(Paint.Align.CENTER);
            paint.setColor(ui.a.edge);
            for(int i=0;i<=3;i++)c.drawLine(pad,y-height*i/3,getWidth()-pad,y-height*i/3,paint);
            for(int i=0;i<n;i++){
                float x=pad+step*(i+.5f);
                long sum=values[0][i]+values[1][i];
                float h=sum==0?0:Math.max(ui.d(4),height*sum/max);
                if(selected==i){paint.setColor(ui.a.soft);c.drawRoundRect(x-step*.48f,y-height,x+step*.48f,y,step,step,paint);}
                paint.setColor(ui.a.primary);
                if(sum>0){
                    c.drawRoundRect(x-r,y-h,x+r,y,r,r,paint);
                    if(values[1][i]>0){
                        paint.setColor(ui.a.ink);
                        c.drawRoundRect(x-r,y-h,x+r,y-h*values[0][i]/sum,r,r,paint);
                    }
                }
                if(i%(month?7:4)==0){
                    paint.setColor(ui.a.muted);c.drawText(String.valueOf(month?i+1:i),x,y+ui.d(18),paint);
                }
            }
        }
    }
}
