package app.steklo.batteryhub;
import android.app.*;
import android.appwidget.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.TextPaint;
import android.text.TextUtils;
import android.util.SizeF;
import android.widget.RemoteViews;
import java.util.*;

/** Виджеты: дуги, список и панель. Имена классов сохранены, чтобы не пропали уже размещённые виджеты. */
public class Widget extends AppWidgetProvider {
 public static class rings extends Widget {}
 public static class bars extends Widget {}
 public static class wide extends Widget {}
 static final Class<?>[] KINDS={rings.class,bars.class,wide.class};
 private static final int WHITE=0xffffffff, PALE=0xffcdd5de;
 /** Что уже нарисовано, чтобы не отправлять одинаковые картинки. */
 private static final Map<Integer,String> drawn=new HashMap<>();

 /** Одна строка виджета. */
 static final class Item{
  final int v,icon;final String level,name,time;final boolean stale,charging;
  /** «Л» или «П» у раздельных наушников. */
  String side="";
  Item(int v,String level,String name,String time,int icon,boolean stale,boolean charging){this.v=v;this.level=level;this.name=name;this.time=time;this.icon=icon;this.stale=stale;this.charging=charging;}
 }

 public void onUpdate(Context c,AppWidgetManager m,int[] ids){for(int id:ids)drawn.remove(id);Hub.get(c).scan();}
 public void onAppWidgetOptionsChanged(Context c,AppWidgetManager m,int id,Bundle options){drawn.remove(id);refresh(c);}
 public void onDeleted(Context c,int[] ids){
  SharedPreferences.Editor e=Hub.get(c).p.edit();
  for(int id:ids){e.remove("walpha"+id).remove("wlist"+id);drawn.remove(id);}
  e.apply();
 }

 // Настройки экземпляра
 static int alpha(Hub hub,int id){return hub.p.getInt("walpha"+id,hub.p.getInt("alpha",90));}
 static boolean list(Hub hub,int id,int kind){return hub.p.getBoolean("wlist"+id,kind==1);}
 /** Размещённые виджеты: номер и вид. */
 static Map<Integer,Integer> placed(Context c){
  Map<Integer,Integer> all=new LinkedHashMap<>();AppWidgetManager m=AppWidgetManager.getInstance(c);
  for(int k=0;k<KINDS.length;k++){int[] ids=m.getAppWidgetIds(new ComponentName(c,KINDS[k]));if(ids!=null)for(int id:ids)all.put(id,k);}
  return all;
 }
 /** Все размеры, которые может занять виджет: у Fold они разные на двух экранах. */
 static List<SizeF> sizes(AppWidgetManager m,int id,int kind){
  Bundle o=m.getAppWidgetOptions(id);
  List<SizeF> l=o==null?null:o.getParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES,SizeF.class);
  if(l!=null&&!l.isEmpty())return l;
  l=new ArrayList<>();
  int w=o==null?0:o.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH),h=o==null?0:o.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT);
  l.add(w>0&&h>0?new SizeF(w,h):kind==2?new SizeF(340,90):new SizeF(170,180));
  return l;
 }

 /**
  * Что показать на стольких местах: подключённые с известным зарядом, телефон (если включён), затем остальные и недавние.
  * Если место остаётся, подключённые AirPods делятся на левый, правый и кейс.
  */
 static List<Item> items(Hub hub,int slots){
  List<String> main=new ArrayList<>(),rest=new ArrayList<>();
  for(String id:hub.present())(hub.value(id)>=0?main:rest).add(id);
  if(hub.visible(Hub.PHONE)&&hub.value(Hub.PHONE)>=0)main.add(Hub.PHONE);
  int[] can=new int[main.size()];
  for(int i=0;i<can.length;i++){long[][] a=hub.parts(main.get(i));can[i]=a==null||a[0][0]<0||a[1][0]<0?1:a[2][0]<0?2:3;}
  int[] got=Plan.share(slots,can);List<Item> out=new ArrayList<>();
  for(int i=0;i<can.length;i++){
   String id=main.get(i);if(got[i]==1){out.add(whole(hub,id));continue;}
   long[][] a=hub.parts(id);
   for(int k=0;k<got[i];k++){
    boolean old=hub.old(id,a[k]);
    Item part=new Item((int)a[k][0],a[k][0]+"%",Hub.PARTS[k],hub.clock(a[k][2]),PART_ICONS[k],old,a[k][1]==1&&!old);
    part.side=k==0?"Л":k==1?"П":"";out.add(part);
   }
  }
  rest.addAll(hub.past());for(String id:rest)out.add(whole(hub,id));
  return out.subList(0,Math.min(slots,out.size()));
 }
 private static final int[] PART_ICONS={R.drawable.ic_bud_left,R.drawable.ic_bud_right,R.drawable.ic_case};
 private static Item whole(Hub hub,String id){return new Item(hub.value(id),hub.level(id),hub.name(id),hub.clock(id),hub.icon(id),hub.stale(id),hub.charging(id));}
 static List<Item> items(Hub hub,boolean list,float w,float h){return items(hub,Plan.slots(list,w,h));}
 /** Нарисовать заново, даже если данные те же. */
 static void forget(int id){drawn.remove(id);}
 static void refresh(Context c){
  Map<Integer,Integer> all=placed(c);
  if(all.isEmpty())return;
  AppWidgetManager m=AppWidgetManager.getInstance(c);
  Hub hub=Hub.get(c);boolean black=hub.p.getInt("theme",0)!=0;StringBuilder state=new StringBuilder();
  // Состав зависит от числа мест, поэтому в признак изменений входят все варианты
  for(int n=1;n<=4;n++)for(Item i:items(hub,n))state.append(i.side).append(i.level).append(i.name).append(i.time).append(i.icon).append(i.stale).append(i.charging).append('|');
  all.forEach((id,kind)->{
   boolean list=list(hub,id,kind);int alpha=alpha(hub,id);List<SizeF> sizes=sizes(m,id,kind);
   String key=state+""+list+alpha+black+sizes;
   if(key.equals(drawn.get(id)))return;
   // Общий объём картинок ограничен системой, поэтому на много размеров масштаб чуть меньше
   float area=0;for(SizeF s:sizes)area+=s.getWidth()*s.getHeight();
   float scale=Math.min(c.getResources().getDisplayMetrics().density,(float)Math.sqrt(2400000/Math.max(1,area)));
   // Отказ одного виджета не должен оставлять без обновления остальные
   for(float k:new float[]{1,.6f})try{send(c,m,hub,id,list,sizes,scale*k,alpha,black);drawn.put(id,key);break;}
   catch(RuntimeException e){hub.log("widget "+e.getClass().getSimpleName()+" scale="+k);}
  });
 }
 private static void send(Context c,AppWidgetManager m,Hub hub,int id,boolean list,List<SizeF> sizes,float scale,int alpha,boolean black){
  Map<SizeF,RemoteViews> views=new LinkedHashMap<>();
  for(SizeF s:sizes){
   if(views.size()==16)break;
   RemoteViews rv=new RemoteViews(c.getPackageName(),R.layout.widget);
   List<Item> items=items(hub,list,s.getWidth(),s.getHeight());StringBuilder spoken=new StringBuilder("Battery Hub");
   for(Item i:items)spoken.append(". ").append(i.name).append(' ').append(i.level).append(i.charging?", заряжается":"").append(i.stale?", старый замер":"");
   rv.setImageViewBitmap(R.id.image,draw(c,items,list,s.getWidth(),s.getHeight(),scale,alpha,black));
   rv.setContentDescription(R.id.image,spoken);
   rv.setOnClickPendingIntent(R.id.image,PendingIntent.getActivity(c,0,new Intent(c,Main.class),PendingIntent.FLAG_IMMUTABLE));
   views.put(s,rv);
  }
  m.updateAppWidget(id,views.size()==1?views.values().iterator().next():new RemoteViews(views));
 }

 // Рисование. Все размеры в dp, холст заранее увеличен
 private static final Path BOLT=new Path();
 static{BOLT.moveTo(13.5f,2);BOLT.lineTo(5,13.5f);BOLT.lineTo(10.5f,13.5f);BOLT.lineTo(9.5f,22);BOLT.lineTo(19,9.5f);BOLT.lineTo(13,9.5f);BOLT.close();}

 static Bitmap draw(Context c,List<Item> items,boolean list,float w,float h,float scale,int alpha,boolean black){
  Bitmap bitmap=Bitmap.createBitmap(Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)),Bitmap.Config.ARGB_8888);
  Canvas canvas=new Canvas(bitmap);canvas.scale(scale,scale);
  new Widget.Painter(c,canvas,alpha<60).paint(items,list,w,h,(black?0x000000:0x1d2026)|(alpha*255/100)<<24);
  return bitmap;
 }
 private static final class Painter{
  final Context c;final Canvas canvas;final boolean clear;final TextPaint p=new TextPaint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
  final int track;
  Painter(Context c,Canvas canvas,boolean clear){this.c=c;this.canvas=canvas;this.clear=clear;track=clear?0x8c14181e:0xff434a55;}

  void paint(List<Item> items,boolean list,float w,float h,int ground){
   p.setColor(ground);canvas.drawRoundRect(0,0,w,h,Math.min(28,h/2),Math.min(28,h/2),p);
   if(items.isEmpty()){text("Нет измерений",w/2,h/2+5,14,WHITE,false,Paint.Align.CENTER,w-16);return;}
   Plan plan=new Plan(list,w,h,items.size());
   if(list)rows(items,plan,w,h);else arcs(items,plan,w,h);
  }
  void text(String s,float x,float y,float size,int color,boolean bold,Paint.Align align,float room){
   p.setStyle(Paint.Style.FILL);p.setTextSize(size);p.setColor(color);p.setTextAlign(align);
   p.setTypeface(Typeface.create(bold?"sans-serif-medium":"sans-serif",bold&&size>13.5f?Typeface.BOLD:Typeface.NORMAL));
   if(clear)p.setShadowLayer(2,0,1,0xc0000000);
   canvas.drawText(TextUtils.ellipsize(s,p,Math.max(1,room),TextUtils.TruncateAt.END).toString(),x,y,p);
   p.clearShadowLayer();
  }
  float width(String s,float size){p.setTextSize(size);p.setTypeface(Typeface.create("sans-serif-medium",Typeface.BOLD));return p.measureText(s);}
  void icon(int res,float x,float y,float size,int color){
   Drawable d=c.getDrawable(res).mutate();d.setTint(color);d.setBounds(0,0,96,96);
   canvas.save();canvas.translate(x-size/2,y-size/2);canvas.scale(size/96,size/96);d.draw(canvas);canvas.restore();
  }
  /** Без подписей имён левый и правый различаются буквой. */
  String label(Item it,Plan plan){return plan.names||it.side.isEmpty()?it.level:it.side+" "+it.level;}
  void bolt(float x,float y,float size,int color){
   canvas.save();canvas.translate(x-size/2,y-size/2);canvas.scale(size/24,size/24);
   p.setStyle(Paint.Style.FILL);p.setColor(color);canvas.drawPath(BOLT,p);canvas.restore();
  }
  void arcs(List<Item> items,Plan plan,float w,float h){
   float g=plan.size,words=plan.names?39:0,cell=(w-20)/plan.planned;
   float total=plan.lines*(g*.93f+words)+(plan.lines-1)*plan.gap,top=(h-total)/2;
   for(int i=0;i<plan.count;i++){
    Item it=items.get(i);int row=i/plan.planned,inRow=Math.min(plan.planned,plan.count-row*plan.planned);
    float x=w/2+(i%plan.planned-(inRow-1)/2f)*cell,y=top+row*(g*.93f+words+plan.gap),r=g*.42f,cy=y+g/2,stroke=g*.1f;
    int ink=it.stale?0xffc3cbd4:WHITE;
    p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeWidth(stroke);p.setColor(track);
    canvas.drawArc(x-r,cy-r,x+r,cy+r,150,240,false,p);
    if(it.v>0){p.setColor(it.stale?0xffa3adb8:Rules.color(it.v));canvas.drawArc(x-r,cy-r,x+r,cy+r,150,2.4f*it.v,false,p);}
    icon(it.icon,x,y+g*.42f,g*.36f,ink);
    float size=Math.min(20,Math.max(9,g*.21f)),shift=it.charging?size*.4f:0,base=y+g*.93f;String level=label(it,plan);
    text(level,x+shift,base,size,ink,true,Paint.Align.CENTER,cell);
    if(it.charging)bolt(x+shift-width(level,size)/2-size*.45f,base-size*.36f,size*.95f,ink);
    if(plan.names){
     text(it.name,x,base+18,13,WHITE,true,Paint.Align.CENTER,cell-4);
     text(it.time,x,base+34,12,PALE,false,Paint.Align.CENTER,cell-4);
    }
   }
  }
  void rows(List<Item> items,Plan plan,float w,float h){
   float bar=plan.size,total=plan.count*bar+(plan.count-1)*plan.gap,y=(h-total)/2,left=10,right=w-10,round=Math.min(20,bar/2);
   for(int i=0;i<plan.count;i++,y+=bar+plan.gap){
    Item it=items.get(i);float mid=y+bar/2,size=Math.min(15,bar*.5f);
    Path shape=new Path();shape.addRoundRect(left,y,right,y+bar,round,round,Path.Direction.CW);
    p.setStyle(Paint.Style.FILL);p.setColor(track);canvas.drawPath(shape,p);
    if(it.v>0){
     Path part=new Path();part.addRect(left,y,left+(right-left)*it.v/100f,y+bar,Path.Direction.CW);part.op(shape,Path.Op.INTERSECT);
     p.setColor(it.stale?0xff66707c:it.v<=20?0xffb9474c:0xff23805d);canvas.drawPath(part,p);
    }
    icon(it.icon,left+21,mid,Math.min(22,bar*.7f),WHITE);
    float edge=right-12;
    String level=label(it,plan);
    text(level,edge,mid+size*.36f,size,WHITE,true,Paint.Align.RIGHT,w);
    edge-=width(level,size);
    if(it.charging){bolt(edge-size*.5f,mid,size,WHITE);edge-=size;}
    edge=Math.min(edge,right-12-38)-8;
    if(plan.times){text(it.time,edge,mid+4.3f,12,0xffe3e9ef,false,Paint.Align.RIGHT,60);edge-=40;}
    if(plan.names)text(it.name,left+40,mid+5,14,WHITE,true,Paint.Align.LEFT,edge-left-40);
   }
  }
 }
}
