package app.steklo.batteryhub;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.*;
import android.widget.RemoteViews;
import java.util.*;
public class Widget extends AppWidgetProvider {
 public static class rings extends Widget {}
 public static class bars extends Widget {}
 public static class wide extends Widget {}
 public void onUpdate(Context c,AppWidgetManager m,int[] ids){Hub.get(c).phone();refresh(c);}
 public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,android.os.Bundle options){refresh(c);}
 static void refresh(Context c){
  AppWidgetManager m=AppWidgetManager.getInstance(c);
  for(Class<?> k:new Class[]{rings.class,bars.class,wide.class}){
   int[] ids=m.getAppWidgetIds(new ComponentName(c,k));if(ids.length==0)continue;
   Hub hub=Hub.get(c);
   ArrayList<String> list=new ArrayList<>(hub.live);
   List<String> past=new ArrayList<>();
   for(String key:hub.p.getAll().keySet())if(key.startsWith("log")&&!list.contains(key.substring(3)))past.add(key.substring(3));
   past.sort((a,b)->Long.compare(hub.p.getLong("t"+b,0),hub.p.getLong("t"+a,0)));list.addAll(past);
   boolean wideMode=k==wide.class,bar=k==bars.class;
   int w=wideMode?880:480,height=wideMode?210:480;
   Bitmap bitmap=Bitmap.createBitmap(w,height,Bitmap.Config.ARGB_8888);Canvas canvas=new Canvas(bitmap);Paint p=new Paint(3);
   p.setColor(hub.p.getInt("theme",0)==0?0xff252930:0xff000000);p.setAlpha(hub.p.getInt("alpha",90)*255/100);canvas.drawRoundRect(0,0,w,height,56,56,p);
   list.removeIf(id->!hub.visible(id));
   int n=Math.min(4,list.size());
   if(n==0){p.setColor(Color.WHITE);p.setTextAlign(Paint.Align.CENTER);p.setTextSize(31);canvas.drawText("Нет измерений",w/2,height/2+10,p);}
   for(int i=0;i<n;i++){
    String id=list.get(i);int v=hub.value(id);
    float x=wideMode?w*(i+.5f)/n:bar?240:n==1?240:120+240*(i%2);
    float y=wideMode?82:bar?height*(i+.5f)/n:n<=2?220:108+226*(i/2);
    p.setStrokeCap(Paint.Cap.ROUND);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(13);
    for(int pass=0;pass<2;pass++){
     p.setColor(pass==0?0xff454d58:Rules.color(v));float fraction=pass==0?1:Math.max(0,v)/100f;
     if(fraction>0){if(bar)canvas.drawLine(40,y+25,40+400*fraction,y+25,p);else canvas.drawArc(x-60,y-60,x+60,y+60,-90,360*fraction,false,p);}
    }
    p.setStyle(Paint.Style.FILL);p.setTextAlign(bar?Paint.Align.RIGHT:Paint.Align.CENTER);p.setTextSize(35);p.setColor(Color.WHITE);
    canvas.drawText(v<0?"—":v+"%",bar?440:x,bar?y-10:y+12,p);
    p.setTextSize(28);p.setTextAlign(bar?Paint.Align.LEFT:Paint.Align.CENTER);p.setColor(0xffd0dae4);
    String name=hub.name(id);int len=p.breakText(name,true,bar?268:182,null);
    canvas.drawText(len<name.length()?name.substring(0,len)+"…":name,bar?40:x,bar?y-10:y+102,p);
   }
   RemoteViews rv=new RemoteViews(c.getPackageName(),R.layout.widget);
   rv.setImageViewBitmap(R.id.image,bitmap);
   rv.setOnClickPendingIntent(R.id.image,PendingIntent.getActivity(c,0,new Intent(c,Main.class),PendingIntent.FLAG_IMMUTABLE));
   m.updateAppWidget(ids,rv);
  }
 }
}
