package io.vela.client;

import android.content.*;
import android.graphics.*;
import android.net.Uri;
import android.util.AtomicFile;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.io.*;

/** Local presentation settings. Wallpaper uses a sampled, re-encoded private copy. */
abstract class Design extends HomeEditor {
    static final int CLIP=141;
    static File clipFile(Context context){return new File(context.getNoBackupFilesDir(),"welcome.mp4");}
    abstract void sceneChanged();
    void scene(int mode){
        app.prefs.edit().putInt("scene",mode).apply();sceneChanged();
    }
    void scenePanel(){
        Sheet s=new Sheet("Живой фон");
        int mode=app.prefs.getInt("scene",0);
        s.note("Для блока «Горы и часы». Выбери статичный фон, чтобы отключить анимацию.");
        s.item("moon","Статичный фон","Горы или выбранное фото",a.primary,mode==0?"check":null,()->scene(0));
        s.item("refresh","Горы по времени","Рассвет, день, закат и ночь",a.primary,mode==1?"check":"next",this::sunPanel);
        s.item("file","Выбрать видео","MP4 до 48 МБ · без звука · по кругу",()->{
            try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("video/mp4").addCategory(Intent.CATEGORY_OPENABLE),CLIP);}
            catch(ActivityNotFoundException e){app.message("Выбор файла недоступен");}
        });
        if(clipFile(this).isFile()){
            s.item("power","Моё видео","Затемнение видео",a.primary,mode==2?"check":"next",this::clipPanel);
            s.item("close","Удалить копию видео","Оригинал останется на устройстве",()->{
                if(mode==2)scene(0);
                if(!clipFile(this).delete())app.message("Не удалось удалить копию");
            });
        }
        s.show();
    }
    SeekBar sceneBar(Sheet s,String name,int min,int max,int value,boolean hour){
        TextView t=label("",16,a.ink,true);add(s.body,t,F,30);
        SeekBar bar=new SeekBar(this);bar.setContentDescription(tr(name));bar.setMax(max-min);
        bar.setProgress(value-min);
        Slider listener=new Slider(){
            public void onProgressChanged(SeekBar b,int v,boolean user){
                t.setText(tr(name)+"   "+(hour?String.format(Locale.ROOT,"%02d:00",v+min):(v+min)+"%"));
            }
        };
        bar.setOnSeekBarChangeListener(listener);listener.onProgressChanged(bar,bar.getProgress(),false);add(s.body,bar,F,46);return bar;
    }
    void saveSky(int sky,int sunrise,int sunset,boolean animate,Weather.City city){
        SharedPreferences.Editor e=app.prefs.edit().putInt("sunrise",sunrise).putInt("sunset",sunset)
                .putBoolean("skyMotion",animate).putInt("sky",sky);
        e.apply();app.weather.reset();
        if(city!=null||sky!=Weather.CITY)app.city.choose(app,city);
        scene(Daylight.CYCLE);
        if(minimalMode())app.message("Горы видны в простом и полном режимах");
    }
    void cityPanel(int rise,int set,boolean animate){
        Sheet s=new Sheet("Погода по городу");protectSecret(s.dialog.getWindow());
        s.note("Open-Meteo получит название города при поиске и округлённые координаты города для прогноза. Запросы идут только через подключённый защищённый VPN. Геолокация телефона не нужна.");
        s.note("Обновление раз в 30 минут при открытых горах. Выбор ручной погоды удалит сохранённый город.");
        EditText query=input("Название города",false);protectField(query);s.afterClose=()->clearField(query);query.setContentDescription(tr("Название города"));fill(s.body,query);space(s.body,10);
        TextView info=text("",14,a.muted,false);fill(s.body,info);
        LinearLayout results=col();
        LinearLayout search=button("Найти город","globe",true,()->{});
        add(s.body,search,F,49);fill(s.body,results);
        action(search,"Найти город",()->{
            String name=HomeStyle.clean(query.getText().toString(),52);
            Benchmark b=Weather.tunnel(app);
            if(name.length()<2){info.setText(tr("Введи название города"));return;}
            if(b==null){info.setText(tr("Сначала подключи защищённый VPN"));return;}
            results.removeAllViews();search.setEnabled(false);info.setText(tr("Ищем город…"));
            boolean en=app.prefs.getBoolean("en",false);
            int revision=app.weather.revision();
            app.probes.execute(()->{
                List<Weather.City> list=new ArrayList<>();
                boolean ok=true;
                try{list.addAll(Weather.search(app,b,name,en,revision));}catch(Exception failed){ok=false;}
                boolean success=ok;
                app.ui.post(()->{
                    if(isDestroyed()||sealed||s.closing||!s.dialog.isShowing())return;
                    search.setEnabled(true);
                    if(!success||revision!=app.weather.revision()||Weather.tunnel(app)!=b){info.setText(tr("Погода недоступна. Проверь подключение."));return;}
                    info.setText(tr(list.isEmpty()?"Город не найден":"Выбери город"));
                    for(Weather.City city:list){
                        TextView place=text(city.label,15,a.ink,true);pad(place,10,14,10,14);
                        place.setBackground(a.ripple(a.tint,18));space(results,5);fill(results,place);
                        action(place,null,()->s.dispatch(()->saveSky(Weather.CITY,rise,set,animate,city)));
                    }
                });
            });
        });s.show();
    }
    void sunPanel(){
        Sheet s=new Sheet("Горы по времени");
        int[] values={app.prefs.getInt("sky",Weather.CLOUD),app.prefs.getInt("sunrise",6),
                app.prefs.getInt("sunset",19),Calendar.getInstance().get(Calendar.HOUR_OF_DAY)};
        Welcome sample=new Welcome(a);add(s.body,sample,F,138);
        TextView[] chips=new TextView[5];
        TextView preview=label("",14,a.primary,true);preview.setGravity(CENTER);add(s.body,preview,F,32);
        Runnable paint=()->{
            sample.preview(values[0],values[1],values[2],values[3]);
            preview.setText(tr("Предпросмотр")+"  ·  "+String.format(Locale.ROOT,"%02d:00",values[3])+"  ·  "+
                tr(Weather.LABELS[values[0]]));
            for(int i=0;i<chips.length;i++){
                TextView chip=chips[i];if(chip==null)continue;
                boolean selected=values[0]==i;chip.setSelected(selected);
                chip.setBackground(a.ripple(selected?a.primary:a.tint,20));
                chip.setTextColor(selected?a.onPrimary:a.ink);
            }
        };
        SeekBar timeline=new SeekBar(this);timeline.setMax(23);timeline.setProgress(values[3]);timeline.setContentDescription(tr("Предпросмотр"));
        timeline.setOnSeekBarChangeListener(new Slider(){
            public void onProgressChanged(SeekBar bar,int v,boolean user){values[3]=v;paint.run();}
        });add(s.body,timeline,F,38);
        LinearLayout sky=row();
        for(int i=0;i<chips.length;i++){
            int skyIndex=i;
            TextView t=chips[i]=label(Weather.LABELS[i],13,a.ink,true);t.setGravity(CENTER);
            fit(t,10,13);action(t,null,()->{values[0]=skyIndex;paint.run();});
            add(sky,t,0,42,1);if(i+1<chips.length)space(sky,3);
        }
        add(s.body,sky,F,42);space(s.body,6);
        Switch animate=Fonts.on(new Switch(this));animate.setText(tr("Движение погоды"));
        animate.setTextColor(a.ink);animate.setChecked(app.prefs.getBoolean("skyMotion",true));
        animate.setOnCheckedChangeListener((btn,on)->{sample.previewMotion=on;sample.invalidate();});
        add(s.body,animate,F,48);
        String city=app.city.get()==null?"":app.city.get().label;
        if(!city.isEmpty())protectSecret(s.dialog.getWindow());
        if(app.privateMode())s.item("globe","Погода по городу","Приостановлено",this::privacyMode);
        else s.item("globe","Погода по городу",city.isEmpty()?"Open-Meteo · через VPN":city+(app.weather.status.isEmpty()?"":" · "+tr(app.weather.status)),
            ()->cityPanel(values[1],values[2],animate.isChecked()));
        s.note("Время берём с телефона. Ползунок под горами меняет только предпросмотр.");
        for(int j=1;j<=2;j++){
            int index=j,min=j==1?0:12;
            String name=j==1?"Рассвет":"Закат";
            TextView label=label("",15,a.ink,true);add(s.body,label,F,26);
            SeekBar hour=new SeekBar(this);hour.setMax(11);hour.setProgress(values[j]-min);hour.setContentDescription(tr(name));
            Slider change=new Slider(){
                public void onProgressChanged(SeekBar bar,int v,boolean user){
                    values[index]=v+min;
                    label.setText(tr(name)+"  ·  "+String.format(Locale.ROOT,"%02d:00",values[index]));
                    paint.run();
                }
            };
            hour.setOnSeekBarChangeListener(change);change.onProgressChanged(hour,hour.getProgress(),false);add(s.body,hour,F,38);
        }
        s.submit("Включить",()->saveSky(values[0],values[1],values[2],animate.isChecked(),null));
        s.show();
    }
    void clipPanel(){
        Sheet s=new Sheet("Моё видео");
        SeekBar shade=sceneBar(s,"Затемнение видео",0,85,app.prefs.getInt("clipShade",40),false);
        s.submit("Включить",()->{app.prefs.edit().putInt("clipShade",shade.getProgress()).apply();scene(2);});s.show();
    }
    private void importClip(Uri uri){
        if(!"content".equals(uri.getScheme()))return;
        app.message("Проверяю видео…");
        app.io.execute(()->{
            File temp=null;
            try{
                temp=File.createTempFile("clip",".mp4",getNoBackupFilesDir());
                try(InputStream in=getContentResolver().openInputStream(uri);FileOutputStream out=new FileOutputStream(temp)){
                    byte[] buf=new byte[65536];int total=0;
                    for(int n;(n=in.read(buf))!=-1;){
                        if((total+=n)>48*1024*1024)throw new IOException();
                        out.write(buf,0,n);
                    }
                }
                android.media.MediaMetadataRetriever meta=new android.media.MediaMetadataRetriever();
                try(FileInputStream in=new FileInputStream(temp)){
                    meta.setDataSource(in.getFD());
                    if(!"video/mp4".equals(meta.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_MIMETYPE))
                      ||meta.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)==null)throw new IOException();
                    Bitmap frame=meta.getScaledFrameAtTime(0,0,320,180);
                    if(frame==null)throw new IOException();
                    frame.recycle();
                }finally{meta.release();}
                if(!temp.renameTo(clipFile(this)))throw new IOException();
                app.ui.post(()->{
                    app.prefs.edit().putInt("scene",2).apply();
                    if(!isDestroyed()){sceneChanged();app.message("Моё видео");}
                });
            }catch(Exception e){app.ui.post(()->app.message("Выбери MP4 до 48 МБ"));}
            finally{if(temp!=null)temp.delete();}
        });
    }
    static final int WALL=104;
    static final String[] ROLES={"Фон","Карточки","Акцент","Текст","Успех","Ошибка"};
    private File image(){return new File(getNoBackupFilesDir(),"welcome.jpg");}
    abstract void wallChanged();
    private boolean wallRequested;
    private int wallTicket;
    void dropWall(){
        wallRequested=false;wallTicket++;app.wallpaper=null;
    }
    void readWall(){
        if(app.wallpaper!=null||wallRequested)return;
        wallRequested=true;
        int ticket=++wallTicket;
        File file=image();
        app.io.execute(()->{
            try{
                Bitmap photo=stored(file);
                if(photo==null)return;
                app.ui.post(()->{
                    if(ticket!=wallTicket||isDestroyed())return;
                    app.wallpaper=photo;wallChanged();
                });
            }catch(Exception ignored){}
        });
    }
    private static Bitmap stored(File file)throws IOException{
        AtomicFile store=new AtomicFile(file);
        if(!file.exists()&&!new File(file+".bak").exists())return null;
        BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;
        try(FileInputStream in=store.openRead()){
            if(in.getChannel().size()>10L*Profile.LIMIT)throw new IOException();
            BitmapFactory.decodeStream(in,null,o);
        }
        checkDimensions(o);
        try(FileInputStream in=store.openRead()){
            Bitmap photo=BitmapFactory.decodeStream(in,null,o);
            if(photo==null)throw new IOException();
            return photo;
        }
    }
    static final int PAPER=143;
    private File paperFile(){return new File(getNoBackupFilesDir(),"backdrop.jpg");}
    abstract Backdrop backdrop();
    /** Height for the blocks of the home screen between the header and the menu, in dp. */
    abstract int room();
    abstract void paperChanged();
    private boolean photoRequested;
    private int photoTicket;
    void dropPhoto(){
        if(!photoRequested)return;
        photoRequested=false;photoTicket++;
        if(backdrop()!=null)backdrop().photo(null,0);
    }
    void readPhoto(){
        if(photoRequested)return;
        photoRequested=true;int ticket=++photoTicket;
        loadPaper((photo,percent)->{
            if(ticket==photoTicket&&backdrop()!=null)backdrop().photo(photo,percent);
        });
    }
    /** The callback runs on the main thread. Nothing is reported if there is no photo. */
    private void loadPaper(java.util.function.ObjIntConsumer<Bitmap> ready){
        File file=paperFile();int saved=app.prefs.getInt(Backdrop.SHADE,-1),bg=a.bg,ink=a.ink;
        app.io.execute(()->{
            try{
                Bitmap photo=stored(file);
                if(photo==null)return;
                int percent=saved;
                if(percent<0||percent>85){
                    // Cover the photo only as much as the text needs.
                    Bitmap small=Bitmap.createScaledBitmap(photo,24,40,true);
                    int[] dots=new int[24*40];small.getPixels(dots,0,24,0,0,24,40);percent=Tint.shade(dots,bg,ink);
                }
                int shade=percent;
                app.ui.post(()->{if(!isDestroyed())ready.accept(photo,shade);});
            }catch(Exception ignored){}
        });
    }
    /** Reads any photo Android can open, turns it upright and drops its metadata. */
    private Bitmap open(Uri uri)throws IOException{
        if(!"content".equals(uri.getScheme()))throw new IOException();
        return ImageDecoder.decodeBitmap(ImageDecoder.createSource(getContentResolver(),uri),(decoder,info,source)->{
            int w=info.getSize().getWidth(),h=info.getSize().getHeight(),n=1;
            while(Math.max(w,h)/n>1900)n*=2;
            decoder.setTargetSampleSize(n);decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
        });
    }
    private void importPaper(Uri uri){
        app.io.execute(()->{
            AtomicFile store=new AtomicFile(paperFile());
            try{
                Bitmap photo=open(uri);int seed=seed(photo);
                FileOutputStream out=store.startWrite();
                try{if(!photo.compress(Bitmap.CompressFormat.JPEG,90,out))throw new IOException();store.finishWrite(out);}
                catch(Exception ex){store.failWrite(out);throw ex;}
                app.ui.post(()->{
                    app.prefs.edit().putInt(Backdrop.MODE,Backdrop.PHOTO).remove(Backdrop.SHADE).apply();
                    if(!isDestroyed()){dropPhoto();paperChanged();}
                    app.message("Обои изменены");offerColors(seed);
                });
            }catch(Exception ex){app.ui.post(()->app.message("Не удалось открыть изображение"));}
        });
    }
    private static int seed(Bitmap photo){
        Bitmap small=Bitmap.createScaledBitmap(photo,24,40,true);int[] dots=new int[24*40];small.getPixels(dots,0,24,0,0,24,40);return Tint.seed(dots);
    }
    private static final String QUIET="paperQuiet";
    /** After new wallpaper. Nothing changes without a question, unless the colours already follow the photo. */
    private void offerColors(int seed){
        if(isDestroyed())return;
        if(app.prefs.getInt("palette",4)==Art.PAPER){wearColors(seed);return;}
        if(!app.prefs.getBoolean(QUIET,false))colorsOf(seed);
    }
    private void wearColors(int seed){
        app.prefs.edit().putInt(Art.SEED,seed).putInt("palette",Art.PAPER).remove(QUIET).apply();Quick.update(app);recreate();
    }
    private void colorsOf(int seed){
        Sheet s=new Sheet("Цвета под обои");Art now=new Art(this,app,Art.PAPER,app.prefs.getInt("mode",0),new int[]{seed});
        LinearLayout card=row();pad(card,16,0,14,0);card.setBackground(a.plain(now.card,20));
        LinearLayout frame=col();pad(frame,14,14,14,14);frame.setBackground(a.plain(now.bg,26));
        add(card,label("Подключено",16,now.ink,true),0,W,1);
        TextView pill=label("VPN",12,now.onPrimary,true);pill.setGravity(CENTER);pill.setBackground(a.plain(now.primary,16));add(card,pill,54,30);
        add(frame,card,F,56);space(frame,10);LinearLayout dots=row();dots.setGravity(CENTER);
        for(int color:new int[]{now.primary,now.soft,now.tint,now.edge,now.ink}){View dot=new View(this);dot.setBackground(a.plain(color,15));add(dots,dot,30,30);space(dots,8);}
        fill(frame,dots);fill(s.body,frame);space(s.body,12);
        s.note("Кнопки, вкладки, карточки и график станут в цвет обоев. Светлая и тёмная тема продолжат работать.");
        s.submit("Подобрать цвета",()->wearColors(seed));
        s.item("close","Оставить как есть","Предложение останется в «Обоях»",()->app.prefs.edit().putBoolean(QUIET,true).apply());
        s.show();
    }
    private void pickImage(int request){
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("image/*").addCategory(Intent.CATEGORY_OPENABLE),request);}
        catch(ActivityNotFoundException ex){app.message("Выбор файла недоступен");}
    }
    private SeekBar bar(LinearLayout body,String name,int min,int max,int value,java.util.function.IntConsumer change){
        LinearLayout line=row();pad(line,7,10,7,0);add(line,text(name,15,a.ink,true),0,W,1);
        TextView shown=label(value+"%",15,a.primary,true);shown.setGravity(Gravity.END|MID);add(line,shown,57,26);fill(body,line);
        SeekBar bar=new SeekBar(this);bar.setContentDescription(tr(name));bar.setMax(max-min);bar.setProgress(value-min);
        bar.setOnSeekBarChangeListener(new Slider(){
            public void onProgressChanged(SeekBar b,int v,boolean user){shown.setText((v+min)+"%");if(user)change.accept(v+min);}
        });
        add(body,bar,F,44);return bar;
    }
    /** A small screen on top of real wallpaper. */
    private FrameLayout stage(Backdrop live){
        FrameLayout demo=new FrameLayout(this);
        demo.setOutlineProvider(new ViewOutlineProvider(){
            public void getOutline(View v,Outline out){out.setRoundRect(0,0,v.getWidth(),v.getHeight(),d(24));}
        });
        demo.setClipToOutline(true);demo.setBackgroundColor(a.bg);
        demo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        demo.addView(live,F,F);return demo;
    }
    static final int MOVIE=144;
    private void pickMovie(){
        try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE)
            .putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"video/mp4","video/webm","image/gif","image/webp"}),MOVIE);}
        catch(ActivityNotFoundException ex){app.message("Выбор файла недоступен");}
    }
    /** Copies a video, GIF or WebP into Vela after checking that Android can play it. */
    private void importMovie(Uri uri){
        if(!"content".equals(uri.getScheme()))return;
        app.message("Проверяю файл…");int bg=a.bg,ink=a.ink;
        app.io.execute(()->{
            File temp=null;
            try{
                temp=File.createTempFile("paper",".part",getNoBackupFilesDir());
                try(InputStream in=getContentResolver().openInputStream(uri);FileOutputStream out=new FileOutputStream(temp)){
                    byte[] buf=new byte[65536];int total=0;
                    for(int n;(n=in.read(buf))!=-1;){
                        if((total+=n)>48*1024*1024)throw new IOException();
                        out.write(buf,0,n);
                    }
                }
                byte[] head=new byte[12];
                try(DataInputStream in=new DataInputStream(new FileInputStream(temp))){in.readFully(head);}
                boolean picture=LivePaper.animation(head);Bitmap frame;
                if(picture){
                    if(temp.length()>24*1024*1024||LivePaper.decode(temp)==null)throw new IOException();
                    frame=ImageDecoder.decodeBitmap(ImageDecoder.createSource(temp),(decoder,info,source)->{
                        decoder.setTargetSize(24,40);decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    });
                }else{
                    android.media.MediaMetadataRetriever meta=new android.media.MediaMetadataRetriever();
                    try(FileInputStream in=new FileInputStream(temp)){
                        meta.setDataSource(in.getFD());
                        String type=meta.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_MIMETYPE);
                        if(!"video/mp4".equals(type)&&!"video/webm".equals(type)
                          ||meta.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)==null)throw new IOException();
                        frame=meta.getScaledFrameAtTime(0,0,240,240);
                    }finally{meta.release();}
                }
                if(frame==null)throw new IOException();
                // The first frame decides how strongly the wallpaper is covered. It can be changed later.
                Bitmap small=Bitmap.createScaledBitmap(frame,24,40,true);int[] dots=new int[24*40];small.getPixels(dots,0,24,0,0,24,40);
                int shade=Math.max(30,Tint.shade(dots,bg,ink)),seed=Tint.seed(dots);
                File target=picture?LivePaper.image(this):LivePaper.video(this),old=picture?LivePaper.video(this):LivePaper.image(this);
                if(!temp.renameTo(target))throw new IOException();
                old.delete();
                app.ui.post(()->{
                    app.prefs.edit().putInt(Backdrop.MODE,Backdrop.MOVIE).putInt(LivePaper.SHADE,shade).apply();
                    if(!isDestroyed())paperChanged();
                    app.message("Обои изменены");offerColors(seed);
                });
            }catch(Exception|OutOfMemoryError e){app.ui.post(()->app.message("Выбери MP4, WebM, GIF или живой WebP до 48 МБ"));}
            finally{if(temp!=null)temp.delete();}
        });
    }
    void paperPanel(){
        Sheet s=new Sheet("Обои");
        int[] mode={Backdrop.mode(app.prefs)},speed={Backdrop.speed(app.prefs)},shade={app.prefs.getInt(Backdrop.SHADE,-1)},cover={LivePaper.shade(app.prefs)};
        Backdrop live=new Backdrop(a,app.prefs);LivePaper movie=new LivePaper(this,a.bg,()->app.message("Не удалось показать живые обои"));movie.shade(cover[0]);
        FrameLayout demo=stage(live);demo.addView(movie,F,F);
        LinearLayout tile=row();tile.setBackground(a.round(a.card,18));pad(tile,14,0,12,0);
        TextView title=label("Подключено",20,a.ink,true),pill=label("VPN",12,a.onPrimary,true);title.setGravity(CENTER);pill.setGravity(CENTER);
        pill.setBackground(a.round(a.primary,16));add(tile,label("Амстердам",15,a.ink,true),0,W,1);add(tile,pill,50,28);
        FrameLayout.LayoutParams low=new FrameLayout.LayoutParams(F,d(52),Gravity.BOTTOM);low.setMargins(d(14),0,d(14),d(14));
        FrameLayout.LayoutParams top=new FrameLayout.LayoutParams(F,d(40),Gravity.TOP);top.topMargin=d(34);
        demo.addView(title,top);demo.addView(tile,low);add(s.body,demo,F,230);space(s.body,12);
        LinearLayout controls=col();boolean moves=android.animation.ValueAnimator.areAnimatorsEnabled();
        LinearLayout[] chips=new LinearLayout[Backdrop.LABELS.length];TextView[] words=new TextView[chips.length];
        Runnable[] paint={null};
        paint[0]=()->{
            for(int i=0;i<chips.length;i++){
                boolean on=mode[0]==i;chips[i].setSelected(on);
                chips[i].setBackground(a.ripple(on?a.primary:a.tint,20));words[i].setTextColor(on?a.onPrimary:a.ink);
            }
            live.show(mode[0],moves);movie.update(mode[0]==Backdrop.MOVIE?moves?LivePaper.RUN:LivePaper.HOLD:LivePaper.NONE);
            controls.removeAllViews();Sheet part=new Sheet(controls);
            if(Backdrop.lively(mode[0])){
                bar(controls,"Скорость",20,300,speed[0],v->{speed[0]=v;live.speed(v);});
                part.item("palette","Цвет обоев","Берётся из палитры. Можно выбрать свой",()->s.dispatch(()->{savePaper(mode[0],speed[0],shade[0]);colorPanel();}));
            }else if(mode[0]==Backdrop.PHOTO){
                SeekBar veil=bar(controls,"Приглушить фото",0,85,Math.max(0,shade[0]),v->{shade[0]=v;live.shade(v);});
                loadPaper((photo,percent)->{
                    if(s.closing)return;
                    int now=shade[0]<0?percent:shade[0];
                    live.photo(photo,now);veil.setProgress(now);
                });
                part.item("palette","Цвета под обои",app.prefs.getInt("palette",4)==Art.PAPER?"Включены. Другие цвета есть в «Палитре»":"Кнопки, вкладки и график в тон фото",()->s.dispatch(()->{
                    savePaper(mode[0],speed[0],shade[0]);File file=paperFile();
                    app.io.execute(()->{try{Bitmap photo=stored(file);if(photo==null)return;int seed=seed(photo);app.ui.post(()->{if(!isDestroyed())colorsOf(seed);});}catch(Exception ignored){}});
                }));
                part.item("file","Выбрать другое фото",null,()->s.dispatch(()->pickImage(PAPER)));
            }else if(mode[0]==Backdrop.MOVIE){
                bar(controls,"Приглушить видео",0,90,cover[0],v->{cover[0]=v;movie.shade(v);});
                part.item("file","Выбрать другой файл","MP4, WebM, GIF или WebP до 48 МБ",()->s.dispatch(this::pickMovie));
                part.item("trash","Удалить копию из Vela","Оригинал останется на телефоне",()->s.dispatch(()->{
                    LivePaper.video(this).delete();LivePaper.image(this).delete();
                    if(Backdrop.mode(app.prefs)==Backdrop.MOVIE)savePaper(Backdrop.OFF,speed[0],shade[0]);
                }));
            }
        };
        // Every tile shows a still frame of its wallpaper.
        int[] order=new int[chips.length];int n=0;
        for(int i=Backdrop.FIRST;i<=Backdrop.DAILY;i++)order[n++]=i;
        for(int i:new int[]{Backdrop.PIXELS,Backdrop.SMOOTH,Backdrop.PHOTO,Backdrop.MOVIE,Backdrop.OFF})order[n++]=i;
        for(int r=0;r*3<order.length;r++){
            LinearLayout line=row();
            for(int k=0;k<3;k++){
                if(k>0)space(line,7);
                if(r*3+k>=order.length){add(line,new Space(this),0,1,1);continue;}
                int i=order[r*3+k];LinearLayout chip=chips[i]=col();pad(chip,4,4,4,3);
                if(Backdrop.lively(i)&&i!=Backdrop.DAILY){
                    Backdrop still=new Backdrop(a,app.prefs);still.show(i,false);FrameLayout frame=stage(still);
                    frame.setOutlineProvider(new ViewOutlineProvider(){public void getOutline(View v,Outline out){out.setRoundRect(0,0,v.getWidth(),v.getHeight(),d(16));}});
                    add(chip,frame,F,74);
                }else{
                    View icon=a.icon(i==Backdrop.DAILY?"refresh":i==Backdrop.PHOTO?"file":i==Backdrop.MOVIE?"plus":"close",a.primary,28);icon.setBackground(a.round(a.bg,16));add(chip,icon,F,74);
                }
                TextView word=words[i]=label(Backdrop.LABELS[i],12,a.ink,true);word.setGravity(CENTER);pad(word,2,0,2,0);fit(word,8,12);add(chip,word,F,28);
                action(chip,Backdrop.LABELS[i],()->{
                    if(i==Backdrop.PHOTO&&!paperFile().isFile()){s.dispatch(()->pickImage(PAPER));return;}
                    if(i==Backdrop.MOVIE&&!LivePaper.ready(this)){s.dispatch(this::pickMovie);return;}
                    mode[0]=i;paint[0].run();
                });
                add(line,chip,0,109,1);
            }
            fill(s.body,line);space(s.body,7);
        }
        paint[0].run();s.body.addView(controls,2,new LinearLayout.LayoutParams(F,W));
        s.note(app.lite()?"В лёгком режиме обои скрыты.":"Обои движутся, только пока открыта Vela, и замирают при энергосбережении. Свои фото и видео хранятся внутри Vela и никуда не отправляются.");
        s.submit("Поставить",()->{app.prefs.edit().putInt(LivePaper.SHADE,cover[0]).apply();savePaper(mode[0],speed[0],shade[0]);});
        s.show();
    }
    private LinearLayout flip(LinearLayout into,String icon,String title,String about,boolean[] state,Runnable changed){
        LinearLayout line=row();pad(line,14,10,10,10);line.setBackground(a.ripple(a.tint,22));
        LinearLayout words=col();fill(words,text(title,16,a.ink,true));space(words,2);TextView tip=text(about,13,a.muted,false);tip.setLineSpacing(d(1),1);fill(words,tip);add(line,words,0,W,1);space(line,10);
        Flip key=new Flip(a,icon,state[0]);add(line,key,48,48);
        action(line,title,()->{state[0]=!state[0];key.show(state[0]);line.setSelected(state[0]);changed.run();});line.setSelected(state[0]);
        fill(into,line);space(into,5);return line;
    }
    /** Opens or closes a part of a sheet with a soft spring. */
    void unfold(View v,boolean open){
        if(open==(v.getVisibility()==View.VISIBLE))return;
        if(!android.animation.ValueAnimator.areAnimatorsEnabled()||!(v.getParent() instanceof View)||((View)v.getParent()).getWidth()==0){v.setVisibility(open?View.VISIBLE:View.GONE);return;}
        ViewGroup.LayoutParams p=v.getLayoutParams();v.setVisibility(View.VISIBLE);
        v.measure(View.MeasureSpec.makeMeasureSpec(((View)v.getParent()).getWidth(),View.MeasureSpec.AT_MOST),View.MeasureSpec.makeMeasureSpec(0,View.MeasureSpec.UNSPECIFIED));
        int full=v.getMeasuredHeight();android.animation.ValueAnimator move=android.animation.ValueAnimator.ofFloat(0,1);move.setDuration(a.ms(open?430:240));
        move.addUpdateListener(x->{
            float t=(float)x.getAnimatedValue(),part=open?Dock.spring(t):1-t;
            if(t>=1){p.height=W;v.setAlpha(1);v.setVisibility(open?View.VISIBLE:View.GONE);}
            else{p.height=Math.max(1,Math.round(full*part));v.setAlpha(Math.max(0,Math.min(1,part)));}
            v.setLayoutParams(p);
        });
        move.start();
    }
    /** Glass cards, the floating menu and the blurred wallpaper, with a small stage that shows the result at once. */
    void glassPanel(){glassPanel(false);}
    /** The same stage opens from "Transparency", then the glass is already on. */
    void glassPanel(boolean clearer){
        Sheet s=new Sheet(clearer?"Прозрачность":"Жидкое стекло");SharedPreferences p=app.prefs;
        boolean[] ice={clearer||p.getInt(Glass.ON,0)==1},dock={p.getInt(Glass.DOCK,0)==1},haze={p.getInt(Glass.HAZE,1)==1},matte={p.getInt(Glass.MATTE,0)==1};int[] look={Glass.clear(p),Glass.blur(p),Glass.keys(p),Glass.panel(p)};
        int wall=Backdrop.mode(p);boolean moves=android.animation.ValueAnimator.areAnimatorsEnabled();
        Art art=new Art(this,app);Backdrop live=new Backdrop(art,p);LivePaper movie=new LivePaper(this,art.bg,()->{});movie.shade(LivePaper.shade(p));
        Glass glass=new Glass(art,live,movie,p);
        FrameLayout demo=stage(live);demo.addView(movie,F,F);demo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        LinearLayout page=col();pad(page,14,14,14,12);LinearLayout top=row(),low=row();
        LinearLayout key=col();pad(key,14,12,12,12);View sign=a.icon("power",art.onPrimary,22);add(key,sign,40,40);spring(key);fill(key,label("Подключено",17,art.ink,true));space(key,2);fill(key,label("Амстердам",13,art.muted,false));
        View again=a.icon("refresh",art.primary,24),ping=a.icon("ping",art.primary,24);LinearLayout side=col();add(side,again,F,0,1);space(side,9);add(side,ping,F,0,1);
        add(top,key,0,F,1.75f);space(top,9);add(top,side,0,F,1);add(page,top,F,0,1);space(page,9);
        low.setGravity(MID);pad(low,14,0,14,0);add(low,label("↓ "+App.bytes(12400000,p.getBoolean("en",false)),14,art.ink,true),0,W,1);add(low,label("32 мс",14,art.good,true),W,W);
        LinearLayout menu=row();menu.setGravity(CENTER);TextView word=label("Меню",13,art.primary,true);word.setGravity(CENTER);pad(word,16,0,16,0);add(menu,word,W,34);
        for(String icon:new String[]{"server","gear"}){space(menu,12);add(menu,a.icon(icon,art.muted,19),22,22);}space(menu,8);pad(menu,6,5,10,5);
        add(page,low,F,48);space(page,9);LinearLayout center=row();center.setGravity(CENTER);add(center,menu,W,44);fill(page,center);demo.addView(page,F,F);
        Runnable paint=()->{
            art.glass=ice[0]?glass:null;key.setBackground(art.round(art.card,24));for(View v:new View[]{again,ping})v.setBackground(art.round(art.card,22));
            sign.setBackground(art.round(art.primary,20));low.setBackground(art.round(art.card,20));menu.setBackground(art.round(art.card,22));word.setBackground(art.round(art.soft,17));menu.setAlpha(dock[0]?1:.25f);
        };
        live.show(wall,moves);movie.update(wall==Backdrop.MOVIE?moves?LivePaper.RUN:LivePaper.HOLD:LivePaper.NONE);
        if(wall==Backdrop.PHOTO)loadPaper((photo,percent)->{if(!s.closing)live.photo(photo,percent);});
        add(s.body,demo,F,286);space(s.body,12);
        LinearLayout more=col();
        flip(s.body,"drop","Стекло","Карточки просвечивают и ловят свет по краям",ice,()->{paint.run();unfold(more,ice[0]);});
        Runnable fresh=()->{glass.look(look[0],look[1],look[2]);sign.invalidate();};
        flip(more,"tiles","Матовое","Ровные карточки без бликов и светлых краёв",matte,()->{glass.matte=matte[0];paint.run();});
        bar(more,"Карточки и вкладки",0,100,look[0],v->{look[0]=v;fresh.run();});
        bar(more,"Кнопки",0,100,look[2],v->{look[2]=v;fresh.run();});
        bar(more,"Окна",0,100,look[3],v->{look[3]=v;s.see(v);});
        bar(more,"Размытие",0,100,look[1],v->{look[1]=v;fresh.run();});space(more,6);fill(s.body,more);more.setVisibility(ice[0]?View.VISIBLE:View.GONE);
        flip(s.body,"dock","Меню-капля","Плавающее меню, капля перетекает к выбранной вкладке",dock,paint);
        flip(s.body,"haze","Размытые обои","Там, где серверы и настройки, обои уходят в размытие",haze,()->{});
        if(wall==Backdrop.OFF)s.item("file","Поставить обои","Без них стеклу нечего размывать",()->paperPanel());
        s.item("tiles","Плитки","Размеры меняются пальцем",this::arrange);
        s.note(app.lite()?"В лёгком режиме стекло выключено.":"Текст остаётся читаемым на любых обоях: где нужно, стекло становится плотнее.");
        paint.run();s.afterClose=glass::stop;
        s.submit("Сохранить",()->{
            SharedPreferences.Editor e=p.edit().putInt(Glass.ON,ice[0]?1:0).putInt(Glass.CLEAR,look[0]).putInt(Glass.BLUR,look[1]).putInt(Glass.DOCK,dock[0]?1:0).putInt(Glass.HAZE,haze[0]?1:0);
            // Zero is not kept, so a style without these settings still opens in older versions.
            if(look[2]>0)e.putInt(Glass.KEYS,look[2]);else e.remove(Glass.KEYS);
            if(look[3]>0)e.putInt(Glass.PANEL,look[3]);else e.remove(Glass.PANEL);
            if(matte[0])e.putInt(Glass.MATTE,1);else e.remove(Glass.MATTE);
            e.apply();recreate();
        });
        s.show();
    }
    /** Shown once after an update. */
    void glassOffer(){
        Sheet s=new Sheet("Новое: жидкое стекло");LinearLayout line=row();line.setGravity(CENTER);
        add(line,lookTile(Looks.ready(12,usualSizes())),0,W,1);space(line,10);add(line,lookTile(Looks.ready(14,usualSizes())),0,W,1);fill(s.body,line);space(s.body,12);
        s.note("Карточки из стекла, меню-капля и плитки, которые растягиваются пальцем. Кнопка VPN теперь бывает прямоугольной.");
        s.item("bolt","Выбрать готовый стиль","«Жидкое стекло», «Лёд» и «Гранат»",this::looksPanel);
        s.item("close","Оставить как есть","Включить можно в «Интерфейсе»",()->{});
        s.submit("Включить стекло",()->{
            SharedPreferences.Editor e=app.prefs.edit().putInt(Glass.ON,1).putInt(Glass.DOCK,1);
            if(Backdrop.mode(app.prefs)==Backdrop.OFF)e.putInt(Backdrop.MODE,Backdrop.SMOOTH);
            e.apply();recreate();
        });
        s.show();
    }
    /** Three sets of animations with a small stage, so each one is seen before it is chosen. */
    void effectsPanel(){
        Sheet s=new Sheet("Анимации");
        boolean moves=android.animation.ValueAnimator.areAnimatorsEnabled();
        int[] pick={Effects.choice(app.prefs,Effects.CONNECT),Effects.choice(app.prefs,Effects.PAGES),Effects.choice(app.prefs,Effects.TOUCH)};
        Effects fx=new Effects(a);
        FrameLayout demo=new FrameLayout(this){
            @Override public boolean onInterceptTouchEvent(MotionEvent e){return true;}
            @Override public boolean onTouchEvent(MotionEvent e){
                if(e.getActionMasked()==MotionEvent.ACTION_DOWN)fx.touched(pick[2],e.getX(),e.getY());
                return true;
            }
        };
        demo.setOutlineProvider(new ViewOutlineProvider(){public void getOutline(View v,Outline out){out.setRoundRect(0,0,v.getWidth(),v.getHeight(),d(24));}});
        demo.setClipToOutline(true);demo.setBackgroundColor(a.bg);demo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        LinearLayout page=col();page.setGravity(CENTER);Power key=new Power(a);key.show(App.ON,"",true);add(page,key,F,150);
        TextView state=label("Подключено",20,a.ink,true);state.setGravity(CENTER);add(page,state,F,30);space(page,8);
        LinearLayout tile=row();tile.setBackground(a.round(a.card,18));pad(tile,14,0,14,0);add(tile,label("Амстердам",15,a.ink,true),0,W,1);add(tile,label("32 мс",14,a.good,true),W,W);add(page,tile,250,46);
        demo.addView(page,F,F);demo.addView(fx,F,F);add(s.body,demo,F,270);space(s.body,6);
        if(!moves)s.note("В Android отключены анимации, поэтому эффекты не видны. Их включают в настройках для разработчиков или спецвозможностей.");
        String[] titles={"Когда VPN подключился","Переход между вкладками","Касание экрана"};
        String[][] sets={Effects.CONNECTS,Effects.PAGE,Effects.TOUCHES};
        for(int g=0;g<3;g++){
            int group=g;s.group(titles[g]);String[] names=sets[g];TextView[] chips=new TextView[names.length];
            Runnable mark=()->{for(int i=0;i<chips.length;i++){boolean on=pick[group]==i;chips[i].setSelected(on);chips[i].setBackground(a.ripple(on?a.primary:a.tint,20));chips[i].setTextColor(on?a.onPrimary:a.ink);}};
            for(int r=0;r*3<names.length;r++){
                LinearLayout line=row();
                for(int k=0;k<3;k++){
                    if(k>0)space(line,6);
                    int i=r*3+k;if(i>=names.length){add(line,new Space(this),0,1,1);continue;}
                    TextView t=chips[i]=label(names[i],14,a.ink,true);t.setGravity(CENTER);fit(t,9,14);pad(t,5,0,5,0);
                    action(t,null,()->{
                        pick[group]=i;mark.run();float x=demo.getWidth()/2f,y=d(80);
                        if(group==0)fx.connected(i,x,y);
                        else if(group==1)Effects.enter(a,page,i,1,demo.getWidth()/2f,demo.getHeight());
                        else fx.touched(i,x,y);
                    });
                    add(line,t,0,44,1);
                }
                fill(s.body,line);space(s.body,6);
            }
            mark.run();
        }
        s.item("power","Движение кнопки",Power.MOTIONS[app.prefs.getInt("powerMotion",0)],this::motionPanel);
        s.note("В лёгком режиме эффекты выключены.");
        s.submit("Сохранить",()->{app.prefs.edit().putInt(Effects.CONNECT,pick[0]).putInt(Effects.PAGES,pick[1]).putInt(Effects.TOUCH,pick[2]).apply();app.message("Анимации сохранены");});
        s.show();
    }
    private void savePaper(int mode,int speed,int shade){
        SharedPreferences.Editor e=app.prefs.edit().putInt(Backdrop.MODE,mode).putInt(Backdrop.SPEED,speed);
        if(shade>=0)e.putInt(Backdrop.SHADE,shade);
        e.apply();dropPhoto();paperChanged();
    }
    private static final String[] PARTS={"Фон","Карточки","Акцент"};
    private static final String[] SETS={"Небо","Ночь","Неон","Лес","Закат","Слива"};
    private static final int[][] TRIOS={{0xffa9acb0,0xffd3d7dc,0xff80c8ff},{0xff08141f,0xff14232f,0xff80c8ff},{0xff120b1f,0xff22133a,0xffff4fa3},
        {0xffe6f0e4,0xffffffff,0xff2f9d5f},{0xffffe9dc,0xfffff8f3,0xffff7a45},{0xffe9e3fb,0xffffffff,0xff7a55e0}};
    private static final int[] QUICK={0xffffffff,0xffa9acb0,0xff80c8ff,0xff8f6bff,0xffff6fb0,0xffffa53c,0xff2fbf83,0xff10131c};
    static void forgetTrio(SharedPreferences.Editor e){for(int i=0;i<3;i++)e.remove("tri"+i);}
    /** Three colours in, a readable theme out. Text, success and error colours follow from the three. */
    void colorPanel(){
        Sheet s=new Sheet("Свои цвета");
        boolean own=app.prefs.getInt("palette",4)==5;
        int[] pick={a.bg,a.card,own?a.primary:Backdrop.accent(a,app.prefs)};
        if(own)for(int i=0;i<3;i++)pick[i]=app.prefs.getInt("tri"+i,pick[i]);
        int[] active={2};boolean[] typing={false};
        Backdrop live=new Backdrop(a,app.prefs);
        FrameLayout demo=stage(live);
        TextView title=label("Подключено",20,a.ink,true);title.setGravity(CENTER);
        LinearLayout tile=row();pad(tile,14,0,12,0);
        TextView place=label("Амстердам",15,a.ink,true),lag=label("32 мс",14,a.good,true),pill=label("VPN",12,a.onPrimary,true);pill.setGravity(CENTER);
        add(tile,place,0,W,1);add(tile,lag,W,W);space(tile,11);add(tile,pill,50,28);
        FrameLayout.LayoutParams low=new FrameLayout.LayoutParams(F,d(52),Gravity.BOTTOM);low.setMargins(d(14),0,d(14),d(14));
        FrameLayout.LayoutParams top=new FrameLayout.LayoutParams(F,d(40),Gravity.TOP);top.topMargin=d(8);
        demo.addView(title,top);demo.addView(tile,low);add(s.body,demo,F,118);space(s.body,11);
        int wall=Backdrop.mode(app.prefs);
        live.show(wall==Backdrop.SMOOTH?wall:Backdrop.PIXELS,android.animation.ValueAnimator.areAnimatorsEnabled());
        TextView[] chips=new TextView[3];
        EditText hex=input("#RRGGBB",false);hex.setSingleLine(true);hex.setGravity(MID|Gravity.START);hex.setContentDescription(tr("Цвет HEX"));
        hex.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(7)});
        Runnable paint=()->{
            int[] c=Tint.theme(pick[0],pick[1],pick[2]);
            demo.setBackgroundColor(c[0]);live.colors(c[0],c[3],Tint.mix(c[3],c[1],.18),c[2],pick[2]);
            title.setTextColor(c[3]);place.setTextColor(c[3]);lag.setTextColor(c[4]);
            tile.setBackground(a.round(c[1],18));pill.setBackground(a.round(c[2],16));pill.setTextColor(Tint.pole(c[2]));
            for(int i=0;i<3;i++){
                boolean on=active[0]==i;TextView v=chips[i];
                android.graphics.drawable.GradientDrawable box=a.plain(pick[i],18);box.setStroke(d(on?3:1),on?a.ink:a.edge);
                v.setSelected(on);v.setText((on?"✓ ":"")+tr(PARTS[i]));v.setTextColor(Tint.pole(pick[i]));v.setBackground(box);
            }
            if(!typing[0]){typing[0]=true;hex.setText(hex(pick[active[0]]));hex.setSelection(hex.length());typing[0]=false;}
        };
        ColorField field=new ColorField(a,v->{pick[active[0]]=v;paint.run();});
        field.setContentDescription(tr("Палитра. Точный цвет можно ввести ниже"));
        Runnable jump=()->{field.show(pick[active[0]]);paint.run();};
        LinearLayout parts=row();
        for(int i=0;i<3;i++){
            int n=i;TextView v=chips[i]=label(PARTS[i],15,a.ink,true);v.setGravity(CENTER);fit(v,11,15);
            action(v,PARTS[i],()->{active[0]=n;jump.run();});
            if(i>0)space(parts,7);add(parts,v,0,54,1);
        }
        fill(s.body,parts);space(s.body,8);add(s.body,field,F,208);space(s.body,4);
        LinearLayout dots=row();
        for(int color:QUICK){
            LinearLayout cell=row();cell.setGravity(CENTER);View dot=new View(this);
            android.graphics.drawable.GradientDrawable round=a.plain(color,16);round.setStroke(Math.max(1,d(1)),a.edge);dot.setBackground(round);
            add(cell,dot,31,31);action(cell,hex(color),()->{pick[active[0]]=color;jump.run();});add(dots,cell,0,44,1);
        }
        fill(s.body,dots);space(s.body,6);
        add(s.body,hex,F,50);
        watch(hex,v->{
            if(typing[0]||!v.matches("#?[0-9a-fA-F]{6}"))return;
            pick[active[0]]=0xff000000|Integer.parseInt(v.startsWith("#")?v.substring(1):v,16);
            typing[0]=true;jump.run();typing[0]=false;
        });
        s.group("Готовые наборы");
        for(int r=0;r<2;r++){
            LinearLayout line=row();
            for(int k=0;k<3;k++){
                int i=r*3+k;LinearLayout set=row();set.setGravity(CENTER);set.setBackground(a.ripple(a.tint,18));pad(set,4,0,4,0);
                for(int color:TRIOS[i]){View dot=new View(this);dot.setBackground(a.round(color,6));add(set,dot,12,12);space(set,2);}
                space(set,3);TextView name=label(SETS[i],13,a.ink,true);name.setGravity(MID);add(set,name,W,24);
                action(set,SETS[i],()->{System.arraycopy(TRIOS[i],0,pick,0,3);jump.run();});
                if(k>0)space(line,6);add(line,set,0,46,1);
            }
            fill(s.body,line);space(s.body,6);
        }
        s.submit("Сохранить",()->{
            int[] c=Tint.theme(pick[0],pick[1],pick[2]);
            SharedPreferences.Editor e=app.prefs.edit().putInt("palette",5);
            for(int i=0;i<3;i++)e.putInt("tri"+i,pick[i]);
            for(int i=0;i<c.length;i++)e.putInt("ink"+i,c[i]);
            e.apply();Quick.update(app);recreate();
        });
        space(s.body,8);
        s.note("Цвет текста Vela подберёт сама. Если карточки или акцент сливаются с фоном, она немного их подправит.");
        s.item("edit","Редактор темы","Все шесть цветов вручную",this::editor);
        jump.run();s.show();
    }
    private static void checkDimensions(BitmapFactory.Options o)throws IOException{
        int w=o.outWidth,h=o.outHeight;
        if(w<1||h<1||w>16384||h>16384||(long)w*h>85000000L)throw new IOException();
        o.inSampleSize=1;while(Math.max(w,h)/o.inSampleSize>1900)o.inSampleSize*=2;
        o.inJustDecodeBounds=false;
    }
    void wallpaper(Uri uri){
        app.io.execute(()->{
            AtomicFile store=new AtomicFile(image());
            try{
                Bitmap result=null;
                if(uri==null)store.delete();
                else {
                    result=open(uri);
                    FileOutputStream out=store.startWrite();
                    try{if(!result.compress(Bitmap.CompressFormat.JPEG,90,out))throw new IOException();store.finishWrite(out);}
                    catch(Exception ex){store.failWrite(out);throw ex;}
                }
                Bitmap photo=result;
                app.ui.post(()->{dropWall();if(!app.lite()&&!isDestroyed()&&getWindow().getDecorView().isShown())app.wallpaper=photo;app.prefs.edit().putInt("scene",0).apply();if(!isDestroyed())sceneChanged();app.message("Обои изменены");});
            }catch(Exception ex){app.ui.post(()->app.message("Не удалось открыть изображение"));}
        });
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==CLIP&&result==RESULT_OK&&data!=null&&data.getData()!=null)importClip(data.getData());
        if(request==MOVIE&&result==RESULT_OK&&data!=null&&data.getData()!=null)importMovie(data.getData());
        if(request==PAPER&&result==RESULT_OK&&data!=null&&data.getData()!=null)importPaper(data.getData());
        if(request==WALL&&result==RESULT_OK&&data!=null&&data.getData()!=null)wallpaper(data.getData());
    }
    private void toggle(Sheet s,String name,String key,boolean fallback){
        if(Host.PC&&Host.hides(name))return;
        LinearLayout l=row();pad(l,7,0,7,0);add(l,text(name,16,a.ink,true),0,W,1);
        Switch b=Fonts.on(new Switch(this));b.setChecked(app.prefs.getBoolean(key,fallback));b.setContentDescription(name);
        b.setOnCheckedChangeListener((btn,v)->{
            app.prefs.edit().putBoolean(key,v).apply();
            if("shieldScreen".equals(key))protectWindows(s.dialog.getWindow());
            changedStyle();
        });
        add(l,b,W,52);action(l,null,b::toggle);fill(s.body,l);
    }
    abstract void changedStyle();
    void protectWindows(Window window){
        int flag=WindowManager.LayoutParams.FLAG_SECURE;
        if(noPhotos()){getWindow().addFlags(flag);window.addFlags(flag);}
        else {getWindow().clearFlags(flag);window.clearFlags(flag);}
    }
    void palettes(){
        Sheet s=new Sheet("Палитра");
        int selected=app.prefs.getInt("palette",4);
        for(int i=0;i<App.PALETTES.length;i++){
            if(i==3&&android.os.Build.VERSION.SDK_INT<31||i==Art.PAPER&&!app.prefs.contains(Art.SEED))continue;
            int index=i;
            Art sample=new Art(this,app,i);
            LinearLayout line=row();line.setGravity(MID);pad(line,14,0,14,0);
            line.setBackground(a.ripple(i==selected?a.soft:a.card,24));
            for(int color:new int[]{sample.primary,sample.soft,sample.ink}){
                View dot=new View(this);dot.setBackground(a.round(color,14));add(line,dot,22,22);space(line,4);
            }
            space(line,12);add(line,label(App.PALETTES[i],16,a.ink,true),0,W,1);
            if(i==selected)add(line,a.icon("check",a.primary,21),24,24);
            action(line,App.PALETTES[i],()->s.dispatch(()->{
                if(index==5&&(selected==5||!app.prefs.contains("ink0"))){colorPanel();return;}
                app.prefs.edit().putInt("palette",index).apply();Quick.update(app);recreate();
            }));
            add(s.body,line,F,54);space(s.body,5);
        }
        s.show();
    }
    private java.util.Map<String,Integer> usualSizes(){
        android.content.res.Configuration c=getResources().getConfiguration();
        return Looks.sizes(c.fontScale,c.screenWidthDp,c.screenHeightDp<710,room());
    }
    private Art lookArt(java.util.Map<String,Object> look){
        int type=look.get("palette") instanceof Integer?(Integer)look.get("palette"):4;int[] inks=null;
        if(type==Art.PAPER)inks=new int[]{LookView.number(look,Art.SEED)};
        if(type==5){inks=new int[6];for(int i=0;i<6;i++)inks[i]=LookView.number(look,"ink"+i);}
        return new Art(this,app,type,LookView.number(look,"mode"),inks);
    }
    /** A true miniature: the wallpaper and the blocks are drawn at full size and scaled down. */
    private View lookTile(java.util.Map<String,Object> look){
        Art art=lookArt(look);FrameLayout full=new FrameLayout(this);full.setBackgroundColor(art.bg);
        Backdrop still=new Backdrop(art,app.prefs);int accent=look.get("tri2") instanceof Integer&&LookView.number(look,"palette")==5?(Integer)look.get("tri2"):
            LookView.number(look,"palette")==5?art.primary:Tint.vivid(art.seed,art.dark);
        still.colors(art.bg,art.ink,art.muted,art.primary,accent);int wall=LookView.number(look,Backdrop.MODE);
        still.show(wall==Backdrop.PHOTO?Backdrop.OFF:wall,false);
        full.addView(still,F,F);full.addView(new LookView(art,look),F,F);
        FrameLayout frame=lookFrame(full);frame.setBackgroundColor(art.bg);
        frame.addView(full,new FrameLayout.LayoutParams(d(LookView.WIDE),d(LookView.HIGH),Gravity.LEFT|Gravity.TOP));return frame;
    }
    /** Keeps the shape of a phone at any width. */
    private FrameLayout lookFrame(View full){
        FrameLayout frame=new FrameLayout(this){
            @Override protected void onMeasure(int ws,int hs){int w=MeasureSpec.getSize(ws);super.onMeasure(ws,MeasureSpec.makeMeasureSpec(w*LookView.HIGH/LookView.WIDE,MeasureSpec.EXACTLY));}
            @Override protected void onLayout(boolean changed,int l,int t,int r,int b){
                super.onLayout(changed,l,t,r,b);if(full==null)return;
                float z=(r-l)/(float)d(LookView.WIDE);full.setPivotX(0);full.setPivotY(0);full.setScaleX(z);full.setScaleY(z);
            }
        };
        frame.setOutlineProvider(new ViewOutlineProvider(){public void getOutline(View v,Outline out){out.setRoundRect(0,0,v.getWidth(),v.getHeight(),d(16));}});
        frame.setClipToOutline(true);frame.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);return frame;
    }
    private LinearLayout lookChip(java.util.Map<String,Object> look,String name,String about,boolean on,Runnable job){
        LinearLayout chip=col();pad(chip,4,4,4,2);chip.setBackground(a.ripple(on?a.primary:a.tint,20));chip.setSelected(on);
        if(look!=null)add(chip,lookTile(look),F,W);
        else{FrameLayout empty=lookFrame(null);empty.setBackgroundColor(a.bg);empty.addView(a.icon("plus",a.primary,34),F,F);add(chip,empty,F,W);}
        TextView word=label(name,13,on?a.onPrimary:a.ink,true);word.setGravity(CENTER);pad(word,2,0,2,0);fit(word,8,13);add(chip,word,F,30);
        action(chip,about==null?name:tr(name)+". "+tr(about),job);return chip;
    }
    private void lookGrid(Sheet s,java.util.List<LinearLayout> chips){
        for(int r=0;r*3<chips.size();r++){
            LinearLayout line=row();
            for(int k=0;k<3;k++){if(k>0)space(line,7);if(r*3+k<chips.size())add(line,chips.get(r*3+k),0,W,1);else add(line,new Space(this),0,1,1);}
            fill(s.body,line);space(s.body,7);
        }
    }
    @Override void looksPanel(){
        Sheet s=new Sheet("Готовые стили");java.util.Map<String,Integer> high=usualSizes();int now=Looks.match(app.prefs,high);
        s.note("Одно нажатие меняет цвета, обои, расположение кнопок и анимации. Серверы, правила и защита останутся прежними.");
        java.util.Map<String,Object> before=Looks.read(app.prefs.getString(Looks.BACKUP,""));
        if(now>=0&&before!=null)s.item("refresh","Вернуть мой вид","Каким он был до готового стиля",()->wear(before,"Прежний вид вернулся"));
        java.util.List<LinearLayout> chips=new java.util.ArrayList<>();
        for(int i=0;i<Looks.NAMES.length;i++){
            java.util.Map<String,Object> look=Looks.ready(i,high);String done=tr("Стиль включён")+" · "+tr(Looks.NAMES[i]);
            chips.add(lookChip(look,Looks.NAMES[i],Looks.ABOUT[i],i==now,()->s.dispatch(()->wear(look,done))));
        }
        lookGrid(s,chips);
        s.group("Мои стили");chips.clear();int free=-1;String mine=Looks.write(Looks.take(app.prefs));
        for(int i=0;i<Looks.SLOTS;i++){
            int slot=i;String text=app.prefs.getString(Looks.OWN+i,"");java.util.Map<String,Object> look=Looks.read(text);
            if(look==null){if(free<0)free=i;continue;}
            LinearLayout chip=lookChip(look,tr("Мой")+" "+(i+1),"Удерживай, чтобы удалить",text.equals(mine),()->s.dispatch(()->wear(look,tr("Стиль включён")+" · "+tr("Мой")+" "+(slot+1))));
            chip.setOnLongClickListener(v->{s.dispatch(()->dropLook(slot));return true;});chips.add(chip);
        }
        if(free>=0){int slot=free;chips.add(lookChip(null,"Сохранить этот",null,false,()->s.dispatch(()->{
            app.prefs.edit().putString(Looks.OWN+slot,mine).apply();app.message("Стиль сохранён");looksPanel();
        })));}
        lookGrid(s,chips);
        if(free!=0)s.note("Удерживай свой стиль, чтобы удалить его.");
        s.item("link","Скопировать мой стиль","Код можно отправить другу",()->{
            getSystemService(android.content.ClipboardManager.class).setPrimaryClip(android.content.ClipData.newPlainText("Vela",Looks.code(Looks.take(app.prefs))));
            app.message("Код стиля скопирован");
        });
        s.item("paste","Вставить стиль из буфера",null,()->{
            android.content.ClipData clip=getSystemService(android.content.ClipboardManager.class).getPrimaryClip();
            CharSequence value=clip!=null&&clip.getItemCount()>0?clip.getItemAt(0).getText():null;
            if(value!=null&&Looks.matches(value.toString()))importLook(value.toString());else app.message("В буфере нет кода стиля Vela");
        });
        s.note(app.lite()?"В лёгком режиме обои и эффекты скрыты.":"В коде нет ника, серверов, фото и видео. Расположение кнопок видно в полном режиме.");
        s.show();
    }
    private void dropLook(int slot){
        Sheet s=new Sheet("Удалить стиль?");s.note("Стиль исчезнет из списка. Вид Vela сейчас не изменится.");
        s.submit("Удалить",()->{app.prefs.edit().remove(Looks.OWN+slot).apply();looksPanel();});s.show();
    }
    @Override void importLook(String code){
        java.util.Map<String,Object> look=Looks.decode(code);
        if(look==null){app.message("Код стиля повреждён или создан в другой версии Vela");return;}
        Sheet s=new Sheet("Применить стиль?");LinearLayout line=row();line.setGravity(CENTER);add(line,lookTile(look),150,W);fill(s.body,line);space(s.body,14);
        s.note("Изменятся только оформление и анимации. Серверы, правила и защита останутся прежними.");
        s.submit("Применить",()->wear(look,"Стиль включён"));s.show();
    }
    /** The user's own look is kept, so a ready style can always be taken off. */
    private void wear(java.util.Map<String,Object> next,String done){
        java.util.Map<String,Object> look=new java.util.HashMap<>(next);int wall=LookView.number(look,Backdrop.MODE);
        if(wall==Backdrop.MOVIE&&!LivePaper.ready(this)||wall==Backdrop.PHOTO&&!paperFile().isFile())look.put(Backdrop.MODE,Backdrop.OFF);
        SharedPreferences.Editor e=app.prefs.edit();
        if(Looks.match(app.prefs,usualSizes())<0)e.putString(Looks.BACKUP,Looks.write(Looks.take(app.prefs)));
        Looks.put(e,look);
        if(!e.commit()){app.message("Не удалось сохранить настройку");return;}
        dropPhoto();Quick.update(app);page(0);app.pendingMessage=tr(done);recreate();
    }
    private static final String BACKUP="themeBefore";
    /** Colours made of a photo travel as own colours, because the photo stays here. */
    private java.util.Map<String,Object> themeNow(){
        java.util.Map<String,Object> all=new java.util.HashMap<>(app.prefs.getAll());
        if(app.prefs.getInt("palette",4)!=Art.PAPER)return all;
        int[] inks={a.bg,a.card,a.primary,a.ink,a.good,a.bad};all.put("palette",5);
        for(int i=0;i<6;i++)all.put("ink"+i,inks[i]);
        return all;
    }
    void themeShare(){
        Sheet s=new Sheet("Тема по QR-коду");
        String code;
        try{
            code=ThemeCode.encode(themeNow());
            com.google.zxing.common.BitMatrix m=new com.google.zxing.qrcode.QRCodeWriter()
                .encode(code,com.google.zxing.BarcodeFormat.QR_CODE,0,0);
            int side=m.getWidth(),scale=Math.max(1,d(230)/side);
            Bitmap qr=Bitmap.createBitmap(side,side,Bitmap.Config.ARGB_8888);
            for(int y=0;y<side;y++)for(int x=0;x<side;x++)qr.setPixel(x,y,m.get(x,y)?Color.BLACK:Color.WHITE);
            ImageView image=new ImageView(this);image.setImageBitmap(Bitmap.createScaledBitmap(qr,side*scale,side*scale,false));
            image.setScaleType(ImageView.ScaleType.CENTER);image.setContentDescription(tr("QR-код темы"));
            image.setBackgroundColor(Color.WHITE);add(s.body,image,F,246);space(s.body,12);
        }catch(Exception e){app.message("Не удалось создать код темы");return;}
        s.note("В коде только цвета, стиль часов и анимации. Ник, своё приветствие, фото, видео, серверы и ключи в него не попадают.");
        s.item("link","Отправить код текстом",null,()->{
            try{startActivity(Intent.createChooser(new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,code),null));}
            catch(ActivityNotFoundException e){app.message("Нет приложения для отправки");}
        });
        s.item("paste","Вставить код из буфера",null,()->{
            android.content.ClipData clip=getSystemService(android.content.ClipboardManager.class).getPrimaryClip();
            CharSequence value=clip!=null&&clip.getItemCount()>0?clip.getItemAt(0).getText():null;
            if(value!=null&&ThemeCode.matches(value.toString()))importTheme(value.toString());
            else app.message("В буфере нет кода темы Vela");
        });
        String old=app.prefs.getString(BACKUP,"");
        if(!old.isEmpty())s.item("refresh","Вернуть прежнюю тему",null,()->importTheme(old));
        s.submit("Сканировать чужую тему",this::cameraScan);s.show();
    }
    @Override void importTheme(String code){
        java.util.Map<String,Integer> theme;
        try{
            theme=ThemeCode.decode(code);
            if(theme.get("palette")==5){
                int[] inks=new int[6];
                for(int i=0;i<6;i++)inks[i]=theme.get("ink"+i);
                Profile.need(readable(inks),"Цвета сливаются. Выбери более контрастную пару.");
            }
        }catch(Profile.Problem bad){app.message(bad.getMessage());return;}
        Sheet s=new Sheet("Применить тему?");
        int palette=theme.get("palette");
        s.group(tr("Палитра")+" · "+tr(App.PALETTES[palette]));
        LinearLayout dots=row();dots.setGravity(CENTER);
        Art sample=palette==5?null:new Art(this,app,palette);
        java.util.List<Integer> colors=new java.util.ArrayList<>();
        if(sample==null)for(int i=0;i<6;i++)colors.add(theme.get("ink"+i));
        else java.util.Collections.addAll(colors,sample.bg,sample.card,sample.primary,sample.ink,sample.good,sample.bad);
        for(int color:colors){View dot=new View(this);dot.setBackground(a.round(color,19));add(dots,dot,38,38);space(dots,6);}
        fill(s.body,dots);space(s.body,14);
        s.note("Изменятся только оформление и анимации. Серверы, правила и защита останутся прежними.");
        s.submit("Применить",()->{
            SharedPreferences.Editor edit=app.prefs.edit();
            try{edit.putString(BACKUP,ThemeCode.encode(themeNow()));}catch(Exception e){edit.remove(BACKUP);}
            for(java.util.Map.Entry<String,Integer> row:theme.entrySet())
                if(row.getValue()==null)edit.remove(row.getKey());else edit.putInt(row.getKey(),row.getValue());
            forgetTrio(edit);
            if(!edit.commit()){app.message("Не удалось сохранить настройку");return;}
            Quick.update(app);recreate();
        });s.show();
    }
    private int snowChoice(){return Tuning.index(app.prefs,Snowfall.KEY,Snowfall.LABELS.length);}
    void snowPanel(){
        Sheet s=new Sheet("Снег на фоне");
        for(int i=0;i<Snowfall.LABELS.length;i++){
            int pick=i;
            s.item("moon",Snowfall.LABELS[i],i==Snowfall.WINTER?"Лёгкий снег с декабря по февраль":null,a.primary,snowChoice()==i?"check":null,()->{
                app.prefs.edit().putInt(Snowfall.KEY,pick).apply();changedStyle();
            });
        }
        s.note("Снег идёт позади карточек, пока открыта Vela. Он замирает при энергосбережении и скрыт в лёгком режиме или если в Android отключены анимации.");
        s.show();
    }
    void iconPanel(){
        Sheet s=new Sheet("Иконка приложения");
        int selected=Launcher.index(this);
        for(int i=0;i<Launcher.ICONS.length;i++){
            int index=i;
            LinearLayout line=row();line.setGravity(MID);pad(line,10,5,12,5);
            line.setBackground(a.ripple(i==selected?a.soft:a.card,25));
            ImageView image=new ImageView(this);image.setImageResource(Launcher.ICONS[i]);add(line,image,52,52);space(line,16);
            add(line,label(Launcher.NAMES[i],16,a.ink,true),0,W,1);
            if(i==selected)add(line,a.icon("check",a.primary,23),26,26);
            action(line,Launcher.NAMES[i],()->s.dispatch(()->{
                try{Launcher.change(this,index);app.message("Иконка изменена");}
                catch(RuntimeException failure){app.message("Не удалось сменить иконку");}
            }));
            add(s.body,line,F,72);space(s.body,6);
        }
        s.note("Лаунчер может обновить значок с задержкой. Иногда ярлык нужно заново вынести на рабочий стол.");
        s.show();
    }
    void widgetPanel(){
        Sheet s=new Sheet("Виджет Vela");
        LinearLayout preview=row();preview.setGravity(CENTER);
        try{
            View widget=Quick.widget(app,a,240).apply(this,preview);
            widget.setOnClickListener(null);add(preview,widget,240,72);
            add(s.body,preview,F,106);
        }catch(RuntimeException ignored){}
        s.note("На виджете виден статус VPN. Нажатие переключает соединение с учётом блокировки приложения. Имя сервера скрыто.");
        s.note("Удерживай свободное место на рабочем столе и выбери «Виджеты» → Vela.");
        android.appwidget.AppWidgetManager wm=android.appwidget.AppWidgetManager.getInstance(this);
        if(wm!=null&&wm.isRequestPinAppWidgetSupported())
            s.submit("Добавить на рабочий стол",()->{
                try{if(wm.requestPinAppWidget(new ComponentName(this,Quick.class),null,null))return;}
                catch(RuntimeException ignored){}
                app.message("Выбери Vela в меню виджетов Android");
            });
        s.show();
    }
    void motionPanel(){
        Sheet s=new Sheet("Движение кнопки");
        int[] state={app.prefs.getInt("powerMotion",0),app.prefs.getInt("powerTempo",100)};
        FrameLayout sample=new FrameLayout(this);add(s.body,sample,F,181);
        TextView[] choices=new TextView[Power.MOTIONS.length];
        SeekBar speed=new SeekBar(this);speed.setMax(150);speed.setProgress(state[1]-50);
        speed.setContentDescription(tr("Скорость кнопки"));
        TextView rate=label("",15,a.ink,true);rate.setGravity(CENTER);
        Runnable paint=()->{
            sample.removeAllViews();
            Power preview=new Power(a,"main",state[0],state[1]);
            preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            preview.setClickable(false);preview.show(App.STARTING,"",true);
            sample.addView(preview,F,F);
            for(int i=0;i<choices.length;i++){
                boolean on=i==state[0];
                choices[i].setSelected(on);
                choices[i].setBackground(a.ripple(on?a.primary:a.tint,23));
                choices[i].setTextColor(on?a.onPrimary:a.ink);
            }
            speed.setEnabled(state[0]!=4);
            rate.setText(state[0]==4?tr("Без анимации"):tr("Скорость кнопки")+"  ·  "+state[1]+"%");
        };
        for(int i=0;i<choices.length;i++){
            int k=i;
            TextView t=choices[i]=label(Power.MOTIONS[i],15,a.ink,true);
            t.setGravity(CENTER);action(t,null,()->{state[0]=k;paint.run();});add(s.body,t,F,44);space(s.body,5);
        }
        add(s.body,rate,F,30);add(s.body,speed,F,42);
        speed.setOnSeekBarChangeListener(new Slider(){
            public void onProgressChanged(SeekBar bar,int v,boolean user){
                state[1]=50+v;rate.setText(tr("Скорость кнопки")+"  ·  "+state[1]+"%");
            }
            public void onStopTrackingTouch(SeekBar bar){paint.run();}
        });
        paint.run();s.submit("Сохранить",()->{
            app.prefs.edit().putInt("powerMotion",state[0]).putInt("powerTempo",state[1]).apply();
            recreate();
        });s.show();
    }
    abstract boolean mateShown();
    abstract void showMate(boolean on);
    private TextView[] chips(LinearLayout into,String[] names,int count,int[] state,Runnable changed){
        TextView[] all=new TextView[names.length];LinearLayout line=null;
        Runnable paint=()->{for(int i=0;i<all.length;i++){boolean on=state[0]==i;all[i].setSelected(on);all[i].setBackground(a.ripple(on?a.primary:a.tint,20));all[i].setTextColor(on?a.onPrimary:a.ink);}};
        for(int i=0;i<names.length;i++){
            if(i%count==0){line=row();fill(into,line);space(into,5);}else space(line,5);
            int n=i;TextView t=all[i]=label(names[i],14,a.ink,true);t.setGravity(CENTER);fit(t,10,14);pad(t,5,0,5,0);
            action(t,names[i],()->{state[0]=n;paint.run();changed.run();});add(line,t,0,44,1);
        }
        paint.run();return all;
    }
    void matePanel(){
        Sheet s=new Sheet("Морячок");
        LinearLayout frame=col();frame.setBackground(a.round(a.bg,24));pad(frame,10,8,10,10);
        Mate he=new Mate(a);he.show(App.ON);he.allowMotion(true);action(he,"Погладить морячка",he::pet);add(frame,he,F,104);fill(s.body,frame);space(s.body,8);
        s.note("Спит, пока VPN выключен, и плывёт под парусом, когда включён. Если связь пропала, грустит. Нажми, чтобы погладить.");
        boolean[] shown={mateShown()};
        flip(s.body,"person","На главном экране","В лёгком режиме и в режиме одной кнопки его нет",shown,()->{});
        int[] wear={Tuning.index(app.prefs,Mate.WEAR,Mate.WEARS.length)},coat={Tuning.index(app.prefs,Mate.COAT,Mate.COATS.length)},
            boat={Tuning.index(app.prefs,Voyage.BOAT,Voyage.BOATS.length)},place={Tuning.index(app.prefs,Voyage.PLACE,Voyage.PLACES.length)};
        int days=Voyage.days(app.prefs),next=Voyage.next(days);int[] had={wear[0],boat[0],place[0]};
        s.group(tr("Дней в море")+" · "+days);
        s.note(next==0?"Открыто всё, морячок обошёл весь свет.":tr("День засчитывается, когда VPN подключился. Следующая находка через")+" "+(next-days)+" "+tr("дн."));
        s.group("Наряд");chips(s.body,locked(Mate.WEARS,Voyage.HAT,days),3,wear,()->he.dress(wear[0],coat[0]));
        s.group("Лодка");chips(s.body,locked(Voyage.BOATS,Voyage.BOATING,days),2,boat,()->he.world(boat[0],place[0]));
        s.group("Где плывёт");chips(s.body,locked(Voyage.PLACES,Voyage.SIGHT,days),2,place,()->he.world(boat[0],place[0]));
        s.group("Цвет");chips(s.body,Mate.COATS,2,coat,()->he.dress(wear[0],coat[0]));
        s.submit("Сохранить",()->{
            // Anything may be tried on here, but only what is open is kept.
            boolean early=!Voyage.open(Voyage.HAT,wear[0],days)||!Voyage.open(Voyage.BOATING,boat[0],days)||!Voyage.open(Voyage.SIGHT,place[0],days);
            if(!Voyage.open(Voyage.HAT,wear[0],days))wear[0]=had[0];if(!Voyage.open(Voyage.BOATING,boat[0],days))boat[0]=had[1];if(!Voyage.open(Voyage.SIGHT,place[0],days))place[0]=had[2];
            app.prefs.edit().putInt(Mate.WEAR,wear[0]).putInt(Mate.COAT,coat[0]).putInt(Voyage.BOAT,boat[0]).putInt(Voyage.PLACE,place[0]).apply();
            if(early)app.pendingMessage=tr("Это ещё не открыто. Плавай дальше");
            if(shown[0]!=mateShown())showMate(shown[0]);
            recreate();
        });s.show();
    }
    private String[] locked(String[] names,int[] need,int days){
        String[] out=names.clone();for(int i=0;i<out.length;i++)if(!Voyage.open(need,i,days))out[i]=tr(names[i])+" · "+need[i]+" "+tr("дн.");return out;
    }
    void fontPanel(){
        Sheet s=new Sheet("Шрифт");int now=Fonts.choice(app);
        for(int i=0;i<Fonts.NAMES.length;i++){
            int n=i;android.graphics.Typeface[] set=Fonts.load(this,i);if(set==null)continue;
            LinearLayout line=row();pad(line,16,9,14,9);line.setBackground(a.ripple(i==now?a.soft:a.tint,22));LinearLayout words=col();
            TextView name=label(Fonts.NAMES[i],20,a.ink,true),sample=label("Амстердам · 32 мс · 1,5 ГБ",14,a.muted,false);
            name.setTypeface(set[2]);sample.setTypeface(set[0]==null?android.graphics.Typeface.DEFAULT:set[0]);
            fill(words,name);space(words,3);fill(words,sample);add(line,words,0,W,1);
            if(i==now)add(line,a.icon("check",a.primary,21),24,24);
            action(line,Fonts.NAMES[i],()->s.dispatch(()->{app.prefs.edit().putInt(Fonts.KEY,n).apply();recreate();}));fill(s.body,line);space(s.body,6);
        }
        s.note("Шрифты лежат внутри Vela. Часы на карточке, уведомления и виджет не меняются.");s.show();
    }
    void cornerPanel(){
        Sheet s=new Sheet("Форма карточек");int now=Art.edges(app);
        for(int i=0;i<Art.EDGES.length;i++){
            int n=i;LinearLayout line=row();pad(line,14,10,14,10);line.setBackground(a.ripple(i==now?a.soft:a.tint,22));
            View box=new View(this);box.setBackground(a.plain(a.primary,new float[]{7,18,28}[i]/a.curve));add(line,box,86,56);space(line,16);
            add(line,label(Art.EDGES[i],17,a.ink,true),0,W,1);if(i==now)add(line,a.icon("check",a.primary,21),24,24);
            action(line,Art.EDGES[i],()->s.dispatch(()->{app.prefs.edit().putInt(Art.CORNERS,n).apply();recreate();}));fill(s.body,line);space(s.body,6);
        }
        s.show();
    }
    void stylePanel(){
        Sheet s=new Sheet("Интерфейс");
        s.group("Оформление");
        s.item("bolt","Готовые стили","Цвета, обои, кнопки и анимации разом",this::looksPanel);
        s.item("drop","Жидкое стекло",Glass.on(app)?"Включено":"Прозрачные карточки и меню-капля",this::glassPanel);
        s.item("haze","Прозрачность","Кнопки, вкладки, карточки и окна",()->glassPanel(true));
        s.item("moon","Тема",App.THEMES[app.prefs.getInt("mode",0)],()->choices("Тема","mode",App.THEMES,"moon"));
        int type=app.prefs.getInt("palette",4);
        if(type<0||type>=App.PALETTES.length)type=4;
        s.item("palette","Палитра",type==5?"Свои цвета":App.PALETTES[type],this::palettes);
        s.item("edit","Свои цвета","Палитра и три цвета",this::colorPanel);
        s.item("file","Обои",Backdrop.LABELS[Backdrop.mode(app.prefs)],this::paperPanel);
        s.item("person","Морячок",mateShown()?"Живёт на главном экране":"Спрятан",this::matePanel);
        s.item("edit","Шрифт",Fonts.NAMES[Fonts.choice(app)],this::fontPanel);
        s.item("tiles","Форма карточек",Art.EDGES[Art.edges(app)],this::cornerPanel);
        s.item("qr","Тема по QR-коду","Поделиться своей или применить чужую",this::themeShare);
        s.item("moon","Живой фон","Карточка с часами: горы, погода и видео",this::scenePanel);
        s.item("moon","Снег на фоне",Snowfall.LABELS[snowChoice()],this::snowPanel);
        s.item("apps","Иконка приложения",Launcher.NAMES[Launcher.index(this)],this::iconPanel);
        s.item("bolt","Анимации","Подключение, вкладки и касания",this::effectsPanel);
        s.item("power","Движение кнопки",Power.MOTIONS[app.prefs.getInt("powerMotion",0)],this::motionPanel);
        s.item("bolt","Виджет Vela","Управление с рабочего стола",this::widgetPanel);
        s.item("power","Режим Vela","Одна кнопка, простой или полный",this::modePanel);
        s.item("edit","Двигать блоки","Поставь каждую кнопку куда удобно",this::arrange);
        s.item("palette","Главный экран","Приветствие, часы и ON/OFF",()->homeEditor(0));
        s.item("file","Обои приветствия","Фото в карточке с часами",()->pickImage(WALL));
        if(app.wallpaper!=null||image().isFile())s.item("refresh","Вернуть горы",null,()->wallpaper(null));
        s.item("ping","График скорости","Прозрачность и единицы скорости",this::chartSettings);
        s.group("Кнопки и приватность");
        toggle(s,"Плавающая кнопка в серверах","floating",true);
        boolean pulse=app.prefs.getBoolean(Pulse.KEY,false);
        s.item("bolt","Вибрация VPN","Разный рисунок для подключения, обрыва и отключения",a.primary,pulse?"check":null,()->{
            app.prefs.edit().putBoolean(Pulse.KEY,!pulse).apply();
            if(!pulse)Pulse.play(this,App.STARTING,App.ON,true);
            stylePanel();
        });
        if(app.prefs.getBoolean("gate",false))s.note("При защите входа снимки экрана заблокированы.");
        else toggle(s,"Блокировать снимки экрана","shieldScreen",true);
        s.group("Скорость анимаций");
        TextView speed=label("",17,a.ink,true);speed.setGravity(CENTER);add(s.body,speed,F,31);
        SeekBar slider=new SeekBar(this);slider.setContentDescription("Скорость анимаций");slider.setMax(49);
        slider.setOnSeekBarChangeListener(new Slider(){
            public void onProgressChanged(SeekBar b,int v,boolean user){speed.setText(String.format(Locale.ROOT,"%.1f×",(v+1)/10f));}
        });
        slider.setProgress(app.prefs.getInt("motion",10)-1);
        speed.setText(String.format(Locale.ROOT,"%.1f×",(slider.getProgress()+1)/10f));add(s.body,slider,F,40);
        LinearLayout presets=row();
        for(int i:new int[]{5,10,15,20,50}){
            TextView t=label(String.format(Locale.ROOT,"%.1f×",i/10f),13,a.primary,true);t.setGravity(CENTER);t.setBackground(a.ripple(a.tint,18));
            action(t,null,()->slider.setProgress(i-1));add(presets,t,0,38,1);space(presets,3);
        }
        fill(s.body,presets);
        s.submit("Сохранить скорость",()->{app.prefs.edit().putInt("motion",slider.getProgress()+1).apply();recreate();});
        s.show();
    }
    void chartSettings(){
        Sheet s=new Sheet("График скорости");
        LinearLayout frame=col();frame.setBackground(a.round(a.bg,23));pad(frame,10,10,10,10);
        Charts.Speed sample=new Charts.Speed(this);Rate.example(sample.series);
        sample.setVisibility(View.VISIBLE);add(frame,sample,F,74);fill(s.body,frame);
        boolean[] bits={app.prefs.getBoolean(Rate.BITS,true)};
        int[] values={Backdrop.graph(app),Rate.percent(app.prefs.getInt(Rate.CONTENT,0))};
        Runnable preview=()->sample.style(values[0],values[1],bits[0]);
        String[] labels={"Прозрачность фона","Прозрачность цифр и линий"};
        for(int i=0;i<2;i++){
            int index=i;
            LinearLayout line=row();pad(line,7,12,7,1);
            TextView title=text(labels[i],15,a.ink,true);add(line,title,0,W,1);
            TextView value=label(values[i]+"%",15,a.primary,true);value.setGravity(Gravity.END|MID);
            add(line,value,57,32);fill(s.body,line);
            SeekBar slider=new SeekBar(this);slider.setContentDescription(tr(labels[i]));slider.setMax(100);
            slider.setProgress(values[i]);slider.setProgressTintList(android.content.res.ColorStateList.valueOf(a.primary));
            slider.setThumbTintList(android.content.res.ColorStateList.valueOf(a.primary));
            slider.setOnSeekBarChangeListener(new Slider(){
                public void onProgressChanged(SeekBar bar,int v,boolean user){
                    values[index]=v;value.setText(v+"%");preview.run();
                }
            });
            add(s.body,slider,F,48);
        }
        s.note("При 100% прозрачности цифр и линий график скрыт.");
        s.group("Единицы скорости");
        LinearLayout units=row();TextView[] choices={label("бит/с",15,a.ink,true),label("Б/с",15,a.ink,true)};
        Runnable update=()->{
            for(int i=0;i<2;i++){
                boolean on=(i==0)==bits[0];
                choices[i].setSelected(on);choices[i].setTextColor(on?a.onPrimary:a.ink);
                choices[i].setBackground(a.ripple(on?a.primary:a.tint,23));
            }
            preview.run();
        };
        for(int i=0;i<2;i++){
            boolean bit=i==0;
            choices[i].setGravity(CENTER);action(choices[i],null,()->{bits[0]=bit;update.run();});
            if(i==1)space(units,8);add(units,choices[i],0,46,1);
        }
        update.run();fill(s.body,units);
        s.submit("Сохранить",()->{
            app.prefs.edit().putInt(Rate.BACKGROUND,values[0]).putInt(Rate.CONTENT,values[1]).putBoolean(Rate.BITS,bits[0]).apply();
            changedStyle();
        });
        s.show();
    }
    abstract static class Slider implements SeekBar.OnSeekBarChangeListener{
        public void onStartTrackingTouch(SeekBar bar){}
        public void onStopTrackingTouch(SeekBar bar){}
    }
    void editor(){
        Sheet s=new Sheet("Редактор темы");
        int[] c={a.bg,a.card,a.primary,a.ink,a.good,a.bad};
        LinearLayout demo=col();pad(demo,13,16,13,16);
        LinearLayout tile=row();pad(tile,11,0,11,0);
        TextView preview=label("Vela",19,a.ink,true),lag=label("32 мс",14,a.good,true),pill=label("VPN",12,a.onPrimary,true);
        pill.setGravity(CENTER);add(tile,preview,0,W,1);add(tile,lag,W,W);space(tile,12);add(tile,pill,53,30);add(demo,tile,F,64);
        add(s.body,demo,F,96);space(s.body,9);
        TextView[] chips=new TextView[6];int[] selected={2};
        for(int r=0;r<2;r++){LinearLayout row=row();for(int k=0;k<3;k++){
            int i=r*3+k;TextView v=chips[i]=label(ROLES[i],14,a.ink,true);v.setGravity(CENTER);fit(v,11,14);
            add(row,v,0,44,1);if(k<2)space(row,6);
        }fill(s.body,row);space(s.body,6);}
        LinearLayout line=row();EditText hex=input("#RRGGBB",false);hex.setSingleLine(true);hex.setContentDescription("Цвет HEX");
        add(line,hex,0,51,1);space(line,6);TextView apply=label("Применить",14,a.primary,true);apply.setGravity(CENTER);apply.setBackground(a.ripple(a.tint,18));add(line,apply,108,48);fill(s.body,line);
        SeekBar[] rgb=new SeekBar[3];boolean[] moving={false};
        TextView contrast=text("",13,a.muted,false);
        Runnable paint=()->{
            demo.setBackground(a.round(c[0],22));tile.setBackground(a.round(c[1],16));
            preview.setTextColor(c[3]);lag.setTextColor(c[4]);pill.setTextColor(Art.foreground(c[2]));pill.setBackground(a.round(c[2],20));
            for(int i=0;i<6;i++){
                TextView v=chips[i];v.setText((selected[0]==i?"✓ ":"")+ROLES[i]);v.setTextColor(Art.foreground(c[i]));v.setBackground(a.round(c[i],14));
            }
            hex.setText(String.format(Locale.ROOT,"#%06X",c[selected[0]]&0xffffff));
            contrast.setText(readable(c)?"Цвета текста различимы на фоне и карточках.":"Усиль контраст текста и акцента с фоном и карточками.");
        };
        Runnable select=()->{moving[0]=true;for(int i=0;i<3;i++)rgb[i].setProgress((c[selected[0]]>>(16-8*i))&255);moving[0]=false;paint.run();};
        for(int i=0;i<3;i++){
            LinearLayout l=row();TextView t=label("RGB".substring(i,i+1),14,a.ink,true);t.setGravity(CENTER);add(l,t,32,45);
            SeekBar bar=rgb[i]=new SeekBar(this);bar.setContentDescription(t.getText());bar.setMax(255);
            bar.setOnSeekBarChangeListener(new Slider(){public void onProgressChanged(SeekBar b,int v,boolean user){
                if(moving[0])return;c[selected[0]]=Color.rgb(rgb[0].getProgress(),rgb[1].getProgress(),rgb[2].getProgress());paint.run();
            }});add(l,bar,0,44,1);fill(s.body,l);
        }
        action(apply,null,()->{String v=hex.getText().toString().trim();if(!v.matches("#?[0-9a-fA-F]{6}")){hex.setError("Например #6750A4");return;}
            c[selected[0]]=Color.parseColor(v.startsWith("#")?v:"#"+v);select.run();});
        for(int i=0;i<6;i++){int n=i;action(chips[i],null,()->{selected[0]=n;select.run();});}
        fill(s.body,contrast);space(s.body,9);select.run();
        LinearLayout more=button("Приветствие, часы и ON/OFF",null,false,()->homeEditor(0));
        add(s.body,more,F,46);space(s.body,8);
        add(s.body,button("Сохранить тему",null,true,()->{
            if(!readable(c)){contrast.setText("Цвета сливаются. Выбери более контрастную пару.");return;}
            SharedPreferences.Editor prefs=app.prefs.edit();
            for(int i=0;i<c.length;i++)prefs.putInt("ink"+i,c[i]);
            forgetTrio(prefs);prefs.putInt("palette",5).apply();Quick.update(app);s.dialog.dismiss();recreate();
        }),F,52);
        s.show();
    }
    static boolean readable(int[] c){
        for(int i:new int[]{0,1})for(int j:new int[]{2,3}){
            double x=Color.luminance(c[i])+.05,y=Color.luminance(c[j])+.05;
            if(Math.max(x,y)/Math.min(x,y)<(j==2?3:4.5))return false;
        }
        return true;
    }
}
