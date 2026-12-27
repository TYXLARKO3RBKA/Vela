package io.vela.client;

import android.content.Intent;
import android.graphics.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;
import java.io.*;

/** Single optional outbound link. The image ships inside the APK. */
final class SupportCard extends LinearLayout {
    static final String CHANNEL="https://t.me/velaclient";
    SupportCard(Ui ui){
        super(ui);
        Art a=ui.a;
        setOrientation(VERTICAL);
        setBackground(a.round(a.soft,24));
        setClipToOutline(true);
        setForeground(a.ripple(Color.TRANSPARENT,24));
        try(InputStream in=ui.getAssets().open("feed_cat.jpg")){
            BitmapFactory.Options options=new BitmapFactory.Options();
            options.inSampleSize=2;
            Bitmap cat=BitmapFactory.decodeStream(in,null,options);
            if(cat!=null){
                ImageView photo=new ImageView(ui){
                    @Override protected void onMeasure(int ws,int hs){
                        int width=MeasureSpec.getSize(ws);
                        setMeasuredDimension(width,Math.round(width*.49f));
                    }
                };
                photo.setImageBitmap(cat);photo.setScaleType(ImageView.ScaleType.CENTER_CROP);
                photo.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
                ui.fill(this,photo);
            }
        }catch(IOException ignored){}
        LinearLayout row=ui.row(),words=ui.col();
        ui.pad(row,19,12,14,12);
        ui.fill(words,ui.text("Кормить разраба",18,a.ink,true));ui.space(words,2);
        ui.fill(words,ui.text("Telegram · @velaclient",14,a.muted,false));
        ui.add(row,words,0,Ui.W,1);ui.space(row,8);
        View plane=new View(ui){
            final Paint brush=new Paint(Paint.ANTI_ALIAS_FLAG);
            final Path path=new Path();
            {
                brush.setColor(a.onPrimary);
                path.moveTo(6,21);path.lineTo(35,9);path.lineTo(29,35);
                path.lineTo(18,26);path.lineTo(29,15);path.lineTo(14,24);path.close();
            }
            @Override protected void onDraw(Canvas c){
                c.save();c.scale(getWidth()/44f,getHeight()/44f);c.drawPath(path,brush);c.restore();
            }
        };
        plane.setBackground(a.round(a.primary,22));ui.add(row,plane,44,44);ui.fill(this,row);
        ui.action(this,ui.tr("Кормить разраба")+" · Telegram · @velaclient",()->{
            try{ui.startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(CHANNEL)).addCategory(Intent.CATEGORY_BROWSABLE));}
            catch(android.content.ActivityNotFoundException|SecurityException ex){
                ui.app.message(ui.tr("Открой в браузере")+" "+CHANNEL);
            }
        });
    }
}
