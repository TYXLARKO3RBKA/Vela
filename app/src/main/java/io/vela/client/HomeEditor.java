package io.vela.client;

import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.text.*;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.function.*;

/** Edits stay in a private draft until Save. Back cancels the draft. */
abstract class HomeEditor extends Panels {
    abstract void applyHome();
    void homeEditor(int tab){new Studio(tab);}
    static String hex(int color){return String.format(Locale.ROOT,"#%06X",color&0xffffff);}
    void watch(EditText field,Consumer<String> job){
        field.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int p,int c,int a){}
            public void onTextChanged(CharSequence s,int p,int b,int c){}
            public void afterTextChanged(Editable s){job.accept(s.toString());}
        });
    }
    private void segments(LinearLayout parent,String[] names,int initial,IntConsumer change){
        LinearLayout bar=row();bar.setBackground(a.round(a.tint,24));pad(bar,3,3,3,3);
        TextView[] buttons=new TextView[names.length];
        IntConsumer select=choice->{
            for(int i=0;i<names.length;i++){
                boolean active=choice==i;
                buttons[i].setSelected(active);buttons[i].setBackground(a.ripple(active?a.primary:Color.TRANSPARENT,22));
                buttons[i].setTextColor(active?a.onPrimary:a.ink);
            }
        };
        for(int i=0;i<names.length;i++){
            int n=i;TextView v=buttons[i]=label(names[i],14,a.ink,true);
            v.setGravity(CENTER);pad(v,3,0,3,0);fit(v,10,14);
            action(v,null,()->{select.accept(n);change.accept(n);});add(bar,v,0,42,1);
        }
        select.accept(initial);fill(parent,bar);
    }
    private View preview(HomeStyle draft,boolean badges){
        if(!badges){Welcome banner=new Welcome(a,draft);banner.restyle(draft);return banner;}
        View pair=new View(this){
            final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.SUBPIXEL_TEXT_FLAG);
            @Override protected void onDraw(Canvas c){
                float z=Math.min(getWidth()/166f,getHeight()/67f);
                for(int i=0;i<2;i++){
                    c.save();c.translate(getWidth()*(i==0?.26f:.74f),getHeight()*.49f);
                    c.scale(z,z);c.rotate(i==0?-9:9);
                    Power.drawBadge(c,paint,draft,i==0?App.ON:App.OFF);c.restore();
                }
            }
        };
        pair.setContentDescription("Пример плашек включённого и выключенного VPN");
        pair.setBackground(a.round(a.bg,26));return pair;
    }
    private void refresh(View view,HomeStyle draft){
        if(view instanceof Welcome)((Welcome)view).restyle(draft);else view.invalidate();
    }
    private View swatch(int color,boolean selected){
        GradientDrawable bg=a.plain(color,32);bg.setStroke(Math.max(1,d(1)),a.edge);
        View v=selected?a.icon("check",Art.foreground(color),17):new View(this);
        v.setBackground(bg);return v;
    }
    private final class Studio {
        final HomeStyle draft=new HomeStyle(a,app.prefs);
        final Sheet sheet=new Sheet("Главный экран");
        final LinearLayout body=col(),colors=col();
        final TextView message=text("",13,a.muted,false);
        int tab;
        View sample;
        Studio(int start){
            segments(sheet.body,new String[]{"Текст","Часы","ON/OFF"},start,this::render);
            fill(sheet.body,body);render(start);
            pad(message,5,8,4,0);fill(sheet.body,message);
            LinearLayout bottom=row();space(sheet.body,13);
            add(bottom,button("Сбросить",null,false,()->{
                for(int i=first();i<end();i++)draft.override[i]=0;
                if(tab==0){draft.greeting=0;draft.date=0;draft.hideName=false;draft.shade=45;}
                else if(tab==1)draft.clock=0;
                else draft.badge=0;
                render(tab);
            }),0,50,1);space(bottom,8);
            add(bottom,button("Сохранить",null,true,()->{
                if(draft.greeting==2&&HomeStyle.clean(draft.phrase,36).isEmpty())draft.greeting=3;
                draft.save(app.prefs);sheet.dispatch(HomeEditor.this::applyHome);
            }),0,50,1.35f);fill(sheet.body,bottom);sheet.show();
        }
        int first(){return tab==0?0:tab==1?4:6;}
        int end(){return tab==0?4:tab==1?6:10;}
        void section(String title){TextView v=text(title,14,a.primary,true);pad(v,5,12,5,7);fill(body,v);}
        void repaint(){
            refresh(sample,draft);message.setTextColor(a.muted);
            message.setText(tab==0?"Зажми карточку на главном экране, чтобы вернуться сюда.":
                    tab==1?"Нажми на часы на главном экране для быстрой настройки.":
                    draft.badge==2?"Плашка скрыта. Состояние VPN видно под кнопкой.":
                    "Нажатие на плашку открывает настройки. Кнопка питания управляет VPN.");
            if(tab==2)for(int role:new int[]{HomeStyle.ON_BG,HomeStyle.OFF_BG}){
                if(HomeStyle.contrast(draft.color(role),draft.color(role+1))<3){
                    message.setText("Текст плашки сливается с фоном. Выбери другой цвет или нажми «По теме» в цвете текста.");
                    message.setTextColor(a.bad);break;
                }
            }
        }
        void colorGrid(){
            colors.removeAllViews();
            for(int i=first();i<end();i+=2){
                LinearLayout line=row();
                for(int j=0;j<2;j++){
                    int role=i+j;
                    LinearLayout chip=row(),labels=col();pad(chip,10,5,8,5);chip.setBackground(a.ripple(a.tint,18));
                    add(chip,swatch(draft.color(role),false),27,27);space(chip,8);
                    TextView name=label(HomeStyle.LABELS[role],14,a.ink,true);fit(name,10,14);add(labels,name,F,20);
                    add(labels,label(draft.override[role]==0?"По теме":hex(draft.color(role)),11,a.muted,false),F,17);
                    add(chip,labels,0,W,1);
                    action(chip,"Цвет · "+HomeStyle.LABELS[role],()->picker(draft,role,()->{colorGrid();repaint();}));
                    if(j==1)space(line,7);add(line,chip,0,54,1);
                }
                fill(colors,line);if(i+2<end())space(colors,7);
            }
        }
        EditText field(String hint,String value,int size,Consumer<String> setter){
            EditText field=input(hint,false);field.setSingleLine(true);field.setGravity(MID|Gravity.START);
            field.setContentDescription(hint);field.setText(value);
            field.setFilters(new InputFilter[]{new InputFilter.LengthFilter(size)});
            watch(field,v->{setter.accept(v);repaint();});
            return field;
        }
        void render(int selected){
            tab=selected;body.removeAllViews();
            space(body,12);sample=preview(draft,tab==2);add(body,sample,F,tab==2?112:128);
            space(body,12);colorGrid();fill(body,colors);
            if(tab==0){
                section("Приветствие");
                EditText phrase=field("Свой текст",draft.phrase,36,v->draft.phrase=v);
                segments(body,new String[]{"English","Русский","Своё","Скрыть"},draft.greeting,v->{
                    draft.greeting=v;phrase.setVisibility(v==2?View.VISIBLE:View.GONE);repaint();
                });
                phrase.setVisibility(draft.greeting==2?View.VISIBLE:View.GONE);add(body,phrase,F,51);
                LinearLayout line=row();space(body,9);
                EditText nick=field("Твой ник",draft.nickname,24,v->draft.nickname=v);
                add(line,nick,0,50,1);space(line,10);
                Switch show=Fonts.on(new Switch(HomeEditor.this));show.setText("Ник  ");show.setTextColor(a.ink);
                show.setChecked(!draft.hideName);show.setContentDescription("Показывать ник");
                show.setOnCheckedChangeListener((b,v)->{draft.hideName=!v;repaint();});
                add(line,show,W,48);fill(body,line);
                section("Дата");
                segments(body,new String[]{"С днём недели","Числа","Скрыть"},draft.date,v->{draft.date=v;repaint();});
                if(app.wallpaper!=null){
                    section("Затемнение обоев");
                    LinearLayout opacity=row();TextView value=label(draft.shade+"%",14,a.primary,true);
                    SeekBar shade=new SeekBar(HomeEditor.this);shade.setMax(85);shade.setProgress(draft.shade);
                    shade.setContentDescription("Затемнение обоев");
                    shade.setOnSeekBarChangeListener(new Design.Slider(){
                        public void onProgressChanged(SeekBar s,int v,boolean user){draft.shade=v;value.setText(v+"%");repaint();}
                    });
                    add(opacity,shade,0,40,1);add(opacity,value,44,40);fill(body,opacity);
                }
            }else if(tab==1){
                section("Расположение часов");
                segments(body,new String[]{"В два ряда","В строку","Скрыть"},draft.clock,v->{draft.clock=v;repaint();});
            }else{
                section("Плашка на кнопке");
                segments(body,new String[]{"ON / OFF","ВКЛ / ВЫКЛ","Скрыть"},draft.badge,v->{draft.badge=v;repaint();});
            }
            repaint();
        }
    }
    private void picker(HomeStyle draft,int role,Runnable updated){
        Sheet s=new Sheet(HomeStyle.LABELS[role]);
        HomeStyle sample=new HomeStyle(draft);
        if(role==HomeStyle.HELLO&&sample.message(12).isEmpty())sample.greeting=0;
        if(role==HomeStyle.NAME)sample.hideName=false;
        if((role==HomeStyle.DATE||role==HomeStyle.DATE_BG)&&sample.date==2)sample.date=0;
        if((role==HomeStyle.TIME_A||role==HomeStyle.TIME_B)&&sample.clock==2)sample.clock=0;
        boolean badge=role>=HomeStyle.ON_BG;
        View view=preview(sample,badge);
        add(s.body,view,F,badge?115:128);space(s.body,12);
        LinearLayout colors=row(),val=row(),actions=row();
        View now=new View(this);EditText code=input("#RRGGBB",false);
        code.setContentDescription("Цвет HEX");code.setSingleLine(true);code.setGravity(MID|Gravity.START);
        code.setFilters(new InputFilter[]{new InputFilter.LengthFilter(7)});
        add(val,now,43,43);space(val,9);add(val,code,0,50,1);space(val,9);
        TextView auto=label("По теме",14,a.primary,true);auto.setGravity(CENTER);auto.setBackground(a.ripple(a.tint,24));add(val,auto,85,46);
        space(s.body,4);fill(s.body,colors);space(s.body,10);fill(s.body,val);space(s.body,9);
        SeekBar[] rgb=new SeekBar[3];boolean[] updating={false};
        TextView[] numbers=new TextView[3];
        Consumer<Boolean> paint=retype->{
            updating[0]=true;
            int color=sample.color(role);
            GradientDrawable bg=a.plain(color,17);bg.setStroke(d(1),a.edge);now.setBackground(bg);
            if(retype){code.setText(hex(color));code.setSelection(code.length());}
            for(int i=0;i<3;i++){
                int level=(color>>(16-i*8))&255;
                rgb[i].setProgress(level);numbers[i].setText(String.valueOf(level));
            }
            auto.setText(sample.override[role]==0?"✓ По теме":"По теме");
            refresh(view,sample);updating[0]=false;
        };
        for(int color:new int[]{Color.WHITE,0xfffcabcf,0xffd0b1ff,0xff92ccff,0xff87e5c4,0xffffce80,a.primary,0xff11131c}){
            LinearLayout b=row();b.setGravity(CENTER);add(b,swatch(color,false),29,29);
            action(b,hex(color),()->{sample.override[role]=color;paint.accept(true);});
            add(colors,b,0,42,1);
        }
        for(int i=0;i<3;i++){
            int index=i;
            LinearLayout l=row();TextView t=label("RGB".substring(i,i+1),14,a.ink,true);t.setGravity(CENTER);
            add(l,t,28,44);SeekBar bar=rgb[i]=new SeekBar(this);
            bar.setContentDescription("RGB".substring(i,i+1));bar.setMax(255);
            bar.setOnSeekBarChangeListener(new Design.Slider(){
                public void onProgressChanged(SeekBar s,int v,boolean user){
                    if(updating[0])return;
                    int shift=(2-index)*8;
                    sample.override[role]=(sample.color(role)&~(255<<shift))|(v<<shift);paint.accept(true);
                }
            });
            add(l,bar,0,44,1);numbers[i]=label("",13,a.muted,true);numbers[i].setGravity(CENTER);
            add(l,numbers[i],36,44);fill(s.body,l);
        }
        watch(code,value->{
            if(updating[0])return;
            code.setError(null);
            if(value.matches("#?[0-9a-fA-F]{6}")){
                sample.override[role]=Color.parseColor(value.startsWith("#")?value:"#"+value);paint.accept(false);
            }
        });
        action(auto,null,()->{sample.override[role]=0;paint.accept(true);});
        paint.accept(true);space(s.body,12);
        add(actions,button("Отмена",null,false,s.dialog::dismiss),0,50,1);space(actions,9);
        add(actions,button("Применить",null,true,()->{
            if(!code.getText().toString().matches("#?[0-9a-fA-F]{6}")){code.setError("Например #6750A4");return;}
            draft.override[role]=sample.override[role];s.dispatch(updated);
        }),0,50,1.3f);fill(s.body,actions);s.show();
    }
}
