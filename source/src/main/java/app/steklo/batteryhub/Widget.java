package app.steklo.batteryhub;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.widget.RemoteViews;
import java.util.*;

public class Widget extends AppWidgetProvider {
 static final int RINGS=0, BARS=1, WIDE=2;
 private static final int INK=0xfff3f6fb, SOFT=0xffb9c2cd, TRACK=0xff454d58;
 public static class rings extends Widget {}
 public static class bars extends Widget {}
 public static class wide extends Widget {}

 public void onUpdate(Context c,AppWidgetManager m,int[] ids){Hub.get(c).scan();}
 public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,android.os.Bundle options){refresh(c);}

 /** До четырёх устройств: подключённые, телефон (если включён), затем недавние. */
 static List<String> ids(Hub hub){
  List<String> l=hub.present();
  if(hub.visible(Hub.PHONE)&&hub.value(Hub.PHONE)>=0)l.add(Hub.PHONE);
  l.addAll(hub.past());
  return l.subList(0,Math.min(4,l.size()));
 }
 static void refresh(Context c){
  AppWidgetManager m=AppWidgetManager.getInstance(c);
  Class<?>[] kinds={rings.class,bars.class,wide.class};
  for(int k=0;k<kinds.length;k++){
   int[] ids=m.getAppWidgetIds(new ComponentName(c,kinds[k]));
   if(ids==null||ids.length==0)continue;
   Hub hub=Hub.get(c);
   StringBuilder spoken=new StringBuilder("Battery Hub");
   for(String id:ids(hub))spoken.append(". ").append(hub.name(id)).append(' ').append(hub.note(id)).append(' ').append(hub.level(id));
   RemoteViews rv=new RemoteViews(c.getPackageName(),R.layout.widget);
   rv.setImageViewBitmap(R.id.image,draw(hub,k));
   rv.setContentDescription(R.id.image,spoken);
   rv.setOnClickPendingIntent(R.id.image,PendingIntent.getActivity(c,0,new Intent(c,Main.class),PendingIntent.FLAG_IMMUTABLE));
   m.updateAppWidget(ids,rv);
  }
 }
 private static void text(Canvas c,Paint p,String s,float x,float y,float size,int color,Paint.Align align,boolean bold){
  p.setStyle(Paint.Style.FILL);p.setTextSize(size);p.setColor(color);p.setTextAlign(align);p.setTypeface(bold?Typeface.DEFAULT_BOLD:Typeface.DEFAULT);
  c.drawText(s,x,y,p);
 }
 private static void line(Canvas c,Paint p,float x1,float x2,float y,float width,int v,int color){
  p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(width);
  p.setColor(TRACK);c.drawLine(x1,y,x2,y,p);
  if(v>0){p.setColor(color);c.drawLine(x1,y,x1+(x2-x1)*v/100f,y,p);}
 }
 private static void icon(Canvas c,Hub hub,String id,float x,float y,int size,int color){
  Drawable d=hub.c.getDrawable(hub.icon(id)).mutate();
  int l=Math.round(x-size/2f),t=Math.round(y-size/2f);
  d.setBounds(l,t,l+size,t+size);d.setTint(color);d.draw(c);
 }
 static Bitmap draw(Hub hub,int kind){
  int w=kind==WIDE?880:480,h=kind==WIDE?230:480;
  Bitmap bitmap=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);
  Canvas c=new Canvas(bitmap);Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  p.setColor(hub.p.getInt("theme",0)==0?0xff252930:0xff000000);p.setAlpha(hub.p.getInt("alpha",90)*255/100);
  c.drawRoundRect(0,0,w,h,64,64,p);
  List<String> list=ids(hub);int n=list.size();
  if(n==0)text(c,p,"Нет измерений",w/2f,h/2f+12,34,INK,Paint.Align.CENTER,false);
  for(int i=0;i<n;i++){
   String id=list.get(i),level=hub.level(id),when=hub.clock(id);
   int v=hub.value(id),color=hub.color(id),ink=hub.stale(id)?0xffa9b3be:INK;
   if(kind==RINGS){
    float x=n==1?240:120+240*(i%2)+(i%2==0?8:-8),y=(n<=2?240:126+228*(i/2))-16,r=n==1?120:76,s=r/76;
    p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(14*s);
    p.setColor(TRACK);c.drawCircle(x,y,r,p);
    if(v>0){p.setColor(color);c.drawArc(x-r,y-r,x+r,y+r,-90,3.6f*v,false,p);}
    icon(c,hub,id,x,y-24*s,Math.round(50*s),ink);
    text(c,p,level,x,y+38*s,39*s,ink,Paint.Align.CENTER,true);
    text(c,p,when,x,y+r+40*Math.min(s,1.2f),30*Math.min(s,1.2f),SOFT,Paint.Align.CENTER,false);
   }else if(kind==BARS){
    float y=24+432*(i+.5f)/n;
    icon(c,hub,id,62,y,60,ink);
    text(c,p,when,112,y-4,31,SOFT,Paint.Align.LEFT,false);
    text(c,p,level,440,y-4,40,ink,Paint.Align.RIGHT,true);
    line(c,p,120,432,y+24,16,v,color);
   }else{
    float cell=816f/n,x=32+cell*(i+.5f),half=Math.min(82,cell/2-14);
    icon(c,hub,id,x,48,62,ink);
    text(c,p,level,x,130,56,color,Paint.Align.CENTER,true);
    line(c,p,x-half,x+half,154,13,v,color);
    text(c,p,when,x,202,31,SOFT,Paint.Align.CENTER,false);
   }
  }
  return bitmap;
 }
}
