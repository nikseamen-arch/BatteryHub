package app.steklo.batteryhub;
import android.app.PendingIntent;
import android.appwidget.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.view.View;
import android.widget.RemoteViews;
import java.util.*;

/**
 * Виджеты для строки под часами на экране блокировки One UI: 1×1 и 2×1. Объявление — res/xml/lock_*.xml.
 * Только белый цвет: оттенок задаёт сама система. Показаны подключённые устройства с известным зарядом:
 * в 1×1 одно (у наушников общий заряд), в 2×1 до двух.
 */
public class Lock extends AppWidgetProvider {
 public static class tiny extends Lock {}
 public static class small extends Lock {}
 private static final int WHITE=0xffffffff, FAINT=0x40ffffff, OLD=0x80ffffff;
 private static final int[] CELL={R.id.cell_1,R.id.cell_2}, ARC={R.id.arc_1,R.id.arc_2}, TEXT={R.id.text_1,R.id.text_2};
 /** Что уже отправлено: класс виджета и состояние. */
 private static final Map<String,String> sent=new HashMap<>();

 static final class Item{
  final int v,icon;final String name;final boolean old,charging;
  Item(int v,int icon,String name,boolean old,boolean charging){this.v=v;this.icon=icon;this.name=name;this.old=old;this.charging=charging;}
  public String toString(){return v+","+icon+","+name+","+old+","+charging;}
 }

 public void onUpdate(Context c,AppWidgetManager m,int[] ids){sent.clear();Hub.get(c).scan();}

 static List<Item> items(Hub hub,boolean tiny){
  List<String> ids=hub.present();int n=ids.size();
  boolean[] known=new boolean[n],cases=new boolean[n],ears=new boolean[n];
  for(int i=0;i<n;i++){long[][] a=hub.parts(ids.get(i));known[i]=hub.value(ids.get(i))>=0;cases[i]=a!=null&&a[2][0]>=0;ears[i]=hub.icon(ids.get(i))==R.drawable.ic_headphones;}
  List<Item> l=new ArrayList<>();
  if(tiny){int i=Plan.single(known,ears);if(i>=0)l.add(whole(hub,ids.get(i)));return l;}
  for(int[] x:Plan.lock(known,cases)){
   String id=ids.get(x[0]);
   if(x[1]==0){l.add(whole(hub,id));continue;}
   long[] box=hub.parts(id)[2];boolean old=hub.old(id,box);
   l.add(new Item((int)box[0],R.drawable.ic_case,"Кейс",old,box[1]==1&&!old));
  }
  return l;
 }

 private static Item whole(Hub hub,String id){return new Item(hub.value(id),hub.icon(id),hub.name(id),hub.stale(id),hub.charging(id));}

 static void refresh(Context c){
  AppWidgetManager m=AppWidgetManager.getInstance(c);
  for(Class<?> type:new Class<?>[]{tiny.class,small.class}){
   int[] ids=m.getAppWidgetIds(new ComponentName(c,type));
   if(ids==null||ids.length==0){sent.remove(type.getName());continue;}
   List<Item> items=items(Hub.get(c),type==tiny.class);
   String state=Arrays.toString(ids)+items;
   if(state.equals(sent.get(type.getName())))continue;
   m.updateAppWidget(ids,views(c,items));
   sent.put(type.getName(),state);
  }
 }

 /** Дуга со значком внутри и процентом под ней. */
 static RemoteViews views(Context c,List<Item> items){
  RemoteViews rv=new RemoteViews(c.getPackageName(),R.layout.lock_arcs);
  StringBuilder spoken=new StringBuilder();
  for(int i=0;i<2;i++){
   if(i>=items.size()){rv.setViewVisibility(CELL[i],View.GONE);continue;}
   Item it=items.get(i);int color=it.old?OLD:WHITE;
   rv.setViewVisibility(CELL[i],View.VISIBLE);
   rv.setImageViewBitmap(ARC[i],arc(c,it,color));
   rv.setTextViewText(TEXT[i],it.v+"%");rv.setTextColor(TEXT[i],color);
   if(spoken.length()>0)spoken.append(". ");
   spoken.append(it.name).append(' ').append(it.v).append('%').append(it.charging?", заряжается":"").append(it.old?", старый замер":"");
  }
  rv.setContentDescription(R.id.lock,spoken.length()==0?"Ничего не подключено":spoken);
  rv.setOnClickPendingIntent(R.id.lock,PendingIntent.getActivity(c,0,new Intent(c,Main.class),PendingIntent.FLAG_IMMUTABLE));
  return rv;
 }

 private static Bitmap canvas(Context c,float dp){int px=Math.round(dp*c.getResources().getDisplayMetrics().density);return Bitmap.createBitmap(px,px,Bitmap.Config.ARGB_8888);}
 private static void icon(Context c,Canvas canvas,int id,float x,float y,float size,int color){
  Drawable d=c.getDrawable(id).mutate();d.setTint(color);
  d.setBounds(Math.round(x-size/2),Math.round(y-size/2),Math.round(x+size/2),Math.round(y+size/2));d.draw(canvas);
 }
 /** Дуга на 270° с разрывом внизу, внутри значок. Молния заряда стоит в разрыве. */
 private static Bitmap arc(Context c,Item it,int color){
  Bitmap b=canvas(c,44);Canvas canvas=new Canvas(b);float s=b.getWidth(),line=s*.1f;
  Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(line);p.setStrokeCap(Paint.Cap.ROUND);
  RectF box=new RectF(line/2,line/2,s-line/2,s-line/2);
  p.setColor(FAINT);canvas.drawArc(box,135,270,false,p);
  if(it.v>0){p.setColor(color);canvas.drawArc(box,135,270*it.v/100f,false,p);}
  icon(c,canvas,it.icon,s/2,s*.48f,s*.46f,color);
  if(it.charging)icon(c,canvas,R.drawable.ic_bolt,s/2,s*.88f,s*.26f,color);
  return b;
 }
}
