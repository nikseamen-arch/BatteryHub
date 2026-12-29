package app.steklo.batteryhub;
import android.bluetooth.BluetoothDevice;
import android.os.SystemClock;
import java.util.*;

/** Канал управления AirPods Max, пока открыт их экран. Настройка меняется на экране, только когда наушники её подтвердили. */
final class Phones {
 static final int SEARCH=0, READY=1, SENDING=2, FAILED=3;
 final Hub hub;final String id;
 final Map<Integer,Integer> values=new HashMap<>();
 /** Что стояло при открытии экрана. */
 final Map<Integer,Integer> start=new HashMap<>();
 int state=SEARCH;String note="Подключаюсь…";boolean refused;
 private final Object token=new Object();
 private final Deque<int[]> queue=new ArrayDeque<>();
 private int[] now;
 private Pipe pipe;private Aap aap=new Aap();private boolean closed;private int again;

 Phones(Hub hub,String id){this.hub=hub;this.id=id;}
 private void later(Runnable r,long ms){hub.h.postAtTime(r,token,SystemClock.uptimeMillis()+ms);}
 private void show(int s,String text){if(state==s&&text.equals(note))return;state=s;note=text;hub.changed();}
 boolean busy(){return state==SEARCH||state==SENDING;}
 void open(){hub.phones=this;if(hub.active!=null)hub.active.cancel();connect();}
 void connect(){again=0;values.clear();refused=false;join("Подключаюсь…");}
 private void join(String text){
  drop();if(closed)return;
  BluetoothDevice d=hub.devices.get(id);
  if(d==null||!hub.enabled()||hub.link(id)==Links.OFF){show(FAILED,"Нет связи с наушниками");return;}
  show(SEARCH,text);aap=new Aap();
  Pipe[] own=new Pipe[1];
  own[0]=pipe=new Pipe(m->hub.h.post(()->hub.log(m)),b->hub.h.post(()->{if(pipe==own[0]&&!closed)packet(b);}),()->hub.h.post(()->{if(pipe==own[0]&&!closed)fail();}));
  pipe.keep=true;pipe.start(hub,d);
 }
 private void drop(){hub.h.removeCallbacksAndMessages(token);now=null;queue.clear();if(pipe!=null){pipe.stop();pipe=null;}}
 private void fail(){
  hub.log("PHONES lost state="+state);boolean was=state!=SEARCH&&hub.enabled()&&hub.link(id)!=Links.OFF;drop();
  // Короткий обрыв не выкидывает с экрана
  if(was&&again++<2){show(SEARCH,"Восстанавливаю связь…");later(()->join("Восстанавливаю связь…"),2500);return;}
  show(FAILED,"Нет связи с наушниками");
 }
 void lost(){if(closed)return;drop();show(FAILED,"Нет связи с наушниками");}
 void close(){if(closed)return;closed=true;drop();if(hub.phones==this)hub.phones=null;hub.sync();}

 private void packet(byte[] b){
  if(aap.accept(b)){hub.log("PHONES "+aap.detail);hub.record(id,aap.level,Rules.AIRPODS,aap.charging);hub.changed();}
  int[] c=Aap.control(b);
  if(c==null||c[0]!=Aap.MODE&&c[0]!=Aap.CROWN)return;
  hub.log(String.format("PHONES report %02x=%02x",c[0],c[1]));
  values.put(c[0],c[1]);start.putIfAbsent(c[0],c[1]);
  if(state==SEARCH){pipe.settled=true;show(READY,"Подключены");}
  if(now!=null&&now[0]==c[0]&&now[1]==c[1]){hub.h.removeCallbacksAndMessages(token);now=null;next();return;}
  hub.changed();
 }
 private void next(){
  if(closed||pipe==null||now!=null)return;
  now=queue.poll();
  if(now==null){again=0;show(READY,refused?"Наушники не приняли настройку":"Наушники приняли");return;}
  int[] op=now;hub.log(String.format("PHONES set %02x=%02x",op[0],op[1]));pipe.send(Aap.set(op[0],op[1]));
  later(()->{if(now!=op)return;now=null;refused=true;hub.log(String.format("PHONES set %02x refused, now=%s",op[0],values.get(op[0])));next();},3000);
 }
 /** Настройку, о которой наушники не сообщили, не меняем. */
 void set(int field,int v){
  Integer old=values.get(field);
  if(state!=READY||old==null||old==v||!Aap.allowed(field,v))return;
  refused=false;queue.add(new int[]{field,v});show(SENDING,"Отправляю…");next();
 }
 boolean changed(){for(Map.Entry<Integer,Integer> e:start.entrySet())if(!e.getValue().equals(values.get(e.getKey()))&&Aap.allowed(e.getKey(),e.getValue()))return true;return false;}
 void undo(){
  if(state!=READY||!changed())return;
  refused=false;for(Map.Entry<Integer,Integer> e:start.entrySet())if(!e.getValue().equals(values.get(e.getKey()))&&Aap.allowed(e.getKey(),e.getValue()))queue.add(new int[]{e.getKey(),e.getValue()});
  show(SENDING,"Возвращаю…");next();
 }
}
