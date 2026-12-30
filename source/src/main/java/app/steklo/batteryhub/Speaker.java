package app.steklo.batteryhub;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.os.ParcelUuid;
import android.os.SystemClock;
import java.util.*;

/** Канал управления подтверждённой JBL Go 5, пока открыт её экран. Каждая запись проверяется чтением. */
final class Speaker extends BluetoothGattCallback {
 static final int SEARCH=0, READY=1, SENDING=2, FAILED=3, UNKNOWN=4;
 private static final class Op{final int field,value;final boolean set;byte[] raw;int tries;Op(int f,int v,boolean s){field=f;value=v;set=s;}}
 final Hub hub;final String id;
 final Map<Integer,Integer> values=new HashMap<>();
 /** Что стояло при открытии экрана. */
 final Map<Integer,Integer> start=new HashMap<>();
 final Set<Integer> styles=new LinkedHashSet<>();
 /** Идёт запись стилей: канал живёт и без экрана. */
 boolean recording;private int mtu=23;
 int state=SEARCH;String note="Ищу колонку…";boolean refused;
 private final Object token=new Object();
 private final Deque<Op> ops=new ArrayDeque<>();
 private final Map<String,BluetoothDevice> hits=new HashMap<>();private final Map<String,long[]> seen=new HashMap<>();
 private Op now;private BluetoothGatt gatt;private BluetoothLeScanner scanner;private BluetoothGattCharacteristic send;
 private P4 identity=new P4();private boolean known,closed;private String target="";

 Speaker(Hub hub,String id){this.hub=hub;this.id=id;}
 private void later(Runnable r,long ms){hub.h.postAtTime(r,token,SystemClock.uptimeMillis()+ms);}
 private void show(int s,String text){if(state==s&&text.equals(note))return;state=s;note=text;hub.changed();}
 boolean busy(){return state==SEARCH||state==SENDING;}

 /** Каналы, уже открытые другими приложениями. Об эквалайзере колонка сообщает только в канал того, кто его меняет. */
 private final Deque<BluetoothDevice> shared=new ArrayDeque<>();
 private boolean attached,noFilters;
 private int asked=-1;
 private String logged="";
 static final long RECORD_LIMIT=15*60000L;
 /** Забытая запись не держит канал и службу бесконечно. */
 private final Runnable limit=this::enough;
 private void enough(){if(!recording||closed)return;hub.log("RECORD limit");if(shown)record(false);else end("Запись остановлена");}
 /** Экран колонки сейчас виден. */
 boolean shown;
 /** Канала больше нет. Запись при этом заканчивается, а без экрана сеанс закрывается, чтобы не мешать обычным замерам. */
 private void end(String text){
  boolean cut=recording;recording=false;again=0;hub.h.removeCallbacks(limit);
  if(cut)hub.log("RECORD ended "+styles.size());
  show(FAILED,text);if(!shown)close();if(cut)service();
 }
 /** Служба, запущенная только ради записи, больше не нужна. */
 private void service(){if(!hub.p.getBoolean("monitor",false)&&Monitor.self!=null)Monitor.self.stopSelf();}
 /** Экран, который открыл сеанс. Кнопки другого экрана в этот сеанс не попадают. */
 Object owner;
 void record(boolean on){
  if(on==recording)return;
  recording=on;hub.log("RECORD "+(on?"start":"stop "+styles.size()));hub.h.removeCallbacks(limit);
  if(on)hub.h.postDelayed(limit,RECORD_LIMIT);
  // До нового канала кнопки не работают: отправлять команду ещё некуда
  if(!on){drop();attached=false;now=null;ops.clear();show(SEARCH,"Восстанавливаю связь…");connect(true);service();return;}
  styles.clear();asked=-1;noFilters=false;shared.clear();drop();now=null;ops.clear();
  show(SEARCH,"Подключаюсь к каналу приложения JBL…");
  // Даём закрыться своему каналу, чтобы не принять его за чужой
  later(()->{
   try{for(BluetoothDevice d:hub.c.getSystemService(BluetoothManager.class).getConnectedDevices(BluetoothProfile.GATT))shared.add(d);}catch(Exception e){hub.log("channels "+e.getClass().getSimpleName());}
   hub.log("RECORD open channels="+shared.size());attach();
  },1500);
 }
 private void attach(){
  drop();known=false;identity=new P4();BluetoothDevice d=shared.poll();attached=d!=null;
  if(d==null){hub.log("RECORD own channel");connect(true);return;}
  target=d.getAddress();
  try{
   hub.owns(target,true);gatt=d.connectGatt(hub.c,false,this,BluetoothDevice.TRANSPORT_LE);
   if(gatt==null){hub.owns(target,false);attach();}else later(()->{if(!known)attach();},6000);
  }catch(Exception e){hub.log("attach "+e.getClass().getSimpleName());attach();}
 }
 /** Во время записи следим за стилем и просим его данные чтением, если колонка не прислала их сама. */
 private void watch(){
  if(!recording||closed||gatt==null)return;
  if(now==null&&ops.isEmpty()&&state==READY){
   Integer style=values.get(P4.STYLE);
   if(style!=null&&!noFilters&&!styles.contains(style)&&asked!=style){asked=style;ops.add(new Op(P4.FILTERS,-1,false));}
   else ops.add(new Op(P4.STYLE,-1,false));
   step();
  }
  later(this::watch,1500);
 }
 void open(){
  hub.speaker=this;
  if(hub.active!=null)hub.active.cancel();
  connect();
 }
 void connect(){connect(false);}
 private void connect(boolean quiet){
  if(closed)return;
  drop();now=null;ops.clear();if(!quiet)values.clear();hits.clear();seen.clear();known=false;refused=false;identity=new P4();
  if(!hub.enabled()){end("Bluetooth выключен");return;}
  if(!hub.canScan()){end("Нет доступа к поиску устройств рядом");return;}
  if(!hub.devices.containsKey(id)||hub.link(id)==Links.OFF){end("Колонка отключена");return;}
  attached=false;if(!quiet)show(SEARCH,"Ищу колонку…");
  try{
   scanner=hub.adapter().getBluetoothLeScanner();
   List<ScanFilter> f=new ArrayList<>();
   f.add(new ScanFilter.Builder().setServiceData(new ParcelUuid(Hub.uuid("fddf")),new byte[]{104,33}).build());
   f.add(new ScanFilter.Builder().setManufacturerData(87,new byte[]{104,33}).build());
   scanner.startScan(f,new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),scan);
   later(()->select(false),2500);later(()->select(true),6500);
  }catch(Exception e){hub.log("control scan "+e.getClass().getSimpleName());known=false;fail("Не удалось найти колонку");}
 }
 private final ScanCallback scan=new ScanCallback(){
  public void onScanResult(int type,ScanResult r){hub.h.post(()->{
   if(closed||scanner==null)return;
   String a=r.getDevice().getAddress();long at=Math.min(SystemClock.elapsedRealtime(),r.getTimestampNanos()/1000000);
   hits.put(a,r.getDevice());long[] t=seen.computeIfAbsent(a,k->new long[]{at,at});t[0]=Math.min(t[0],at);t[1]=Math.max(t[1],at);
  });}
  public void onScanFailed(int code){hub.h.post(()->{if(scanner!=null){hub.log("control scan error="+code);fail("Не удалось найти колонку");}});}
 };
 /** Через 2,5 с хватает одного сигнала, при нескольких ждём до конца поиска. */
 private void select(boolean last){
  if(closed||scanner==null||!last&&hits.size()!=1)return;
  BluetoothDevice pick=hits.get(id);
  // Незнакомый адрес: слушаем эфир до конца, вдруг рядом вторая такая же
  if(!last&&pick==null&&!hits.containsKey(hub.p.getString("bind"+id,"")))return;
  if(pick==null&&hits.size()==1)pick=hits.values().iterator().next();
  if(pick==null&&hits.size()>1){
   List<String> ids=new ArrayList<>(hits.keySet());long[] a=new long[ids.size()],b=new long[ids.size()];
   for(int i=0;i<a.length;i++){a[i]=seen.get(ids.get(i))[0];b[i]=seen.get(ids.get(i))[1];}
   int n=Rules.newest(a,b,SystemClock.elapsedRealtime());
   if(n<0){hub.p.edit().putLong("crowd"+id,System.currentTimeMillis()).apply();fail("Рядом несколько Go 5, выключите вторую");return;}
   pick=hits.get(ids.get(n));
  }
  stopScan();
  BluetoothDevice d=pick==null?hub.devices.get(id):pick;
  if(d==null){fail("Нет связи с колонкой");return;}
  target=d.getAddress();
  try{
   hub.owns(target,true);gatt=d.connectGatt(hub.c,false,this,BluetoothDevice.TRANSPORT_LE);
   if(gatt==null){hub.owns(target,false);fail("Нет связи с колонкой");}else later(()->{if(!known)fail("Нет связи с колонкой");},12000);
  }catch(Exception e){hub.log("control "+e.getClass().getSimpleName());fail("Нет связи с колонкой");}
 }
 private void stopScan(){try{if(scanner!=null)scanner.stopScan(scan);}catch(Exception ignored){}scanner=null;}
 private void drop(){
  hub.h.removeCallbacksAndMessages(token);stopScan();send=null;mtu=23;
  if(gatt!=null){try{gatt.close();}catch(Exception ignored){}gatt=null;hub.owns(target,false);}
 }
 private int again;
 private void fail(String text){
  if(closed)return;
  // Чужой канал не подошёл: пробуем следующий
  if(recording&&attached&&!known){attach();return;}
  hub.log("CONTROL "+text+" state="+state);boolean was=known&&hub.enabled()&&hub.link(id)!=Links.OFF;
  drop();now=null;ops.clear();
  // Короткий обрыв не выкидывает с экрана: дважды подключаемся сами
  if(was&&again++<(recording?20:2)){show(SEARCH,"Восстанавливаю связь…");later(()->connect(true),1200);return;}
  end(text);
 }
 void lost(){if(state!=FAILED&&state!=UNKNOWN)fail("Нет связи с колонкой");}
 void close(){if(closed)return;closed=true;hub.h.removeCallbacks(limit);drop();if(hub.speaker==this)hub.speaker=null;hub.sync();}

 private void run(BluetoothGatt g,Runnable r){hub.h.post(()->{
  if(closed||gatt!=g)return;
  try{r.run();}catch(Exception e){hub.log("control "+e.getClass().getSimpleName());fail("Нет связи с колонкой");}
 });}
 public void onConnectionStateChange(BluetoothGatt g,int s,int st){run(g,()->{
  hub.log("control connection="+st+" status="+s);
  if(s!=0||st==0)fail("Нет связи с колонкой");else if(st==2&&!g.discoverServices())fail("Нет связи с колонкой");
 });}
 public void onServicesDiscovered(BluetoothGatt g,int s){run(g,()->{
  BluetoothGattService v=g.getService(Probe.jbl(0));
  if(s!=0||v==null){fail("Колонка не открыла управление");return;}
  if(!g.requestMtu(517))subscribe(g);else later(()->run(g,()->subscribe(g)),2500);
 });}
 public void onMtuChanged(BluetoothGatt g,int size,int s){run(g,()->{if(s==0)mtu=size;subscribe(g);});}
 private void subscribe(BluetoothGatt g){
  if(send!=null)return;
  BluetoothGattService v=g.getService(Probe.jbl(0));
  BluetoothGattCharacteristic rx=v==null?null:v.getCharacteristic(Probe.jbl(1));send=v==null?null:v.getCharacteristic(Probe.jbl(2));
  BluetoothGattDescriptor d=rx==null?null:rx.getDescriptor(Hub.uuid("2902"));
  if(send==null||d==null||!g.setCharacteristicNotification(rx,true)||g.writeDescriptor(d,(rx.getProperties()&16)!=0?BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE:BluetoothGattDescriptor.ENABLE_INDICATION_VALUE)!=0)fail("Колонка не открыла управление");
 }
 public void onDescriptorWrite(BluetoothGatt g,BluetoothGattDescriptor d,int s){run(g,()->{
  if(s!=0){fail("Колонка не открыла управление");return;}
  // Сначала убеждаемся, что это Go 5 владельца, и только потом читаем настройки
  put(P4.read(4));level(g,0);later(()->{if(!known)fail("Колонка не ответила");},5000);
 });}
 /** Канал ещё может быть занят прошлой записью, поэтому запрос процента повторяем. */
 private void level(BluetoothGatt g,int n){later(()->run(g,()->{if(!known&&send!=null&&put(P4.read(13))!=0&&n<4)level(g,n+1);}),400);}
 private int put(byte[] b){return gatt.writeCharacteristic(send,b,(send.getProperties()&4)!=0?1:2);}

 public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] value){
  byte[] b=value.clone();
  run(g,()->{
   if(!c.getUuid().equals(Probe.jbl(1)))return;
   if(!known){int v=identity.accept(b);if(v>=0)meet(v);return;}
   int st=P4.written(b);
   if(st>=0&&now!=null&&now.set){if(st!=0||now.raw!=null)hub.log("SET status="+st);done();return;}
   Map<Integer,byte[]> f=P4.fields(b);boolean fresh=false;
   for(Map.Entry<Integer,byte[]> e:f.entrySet()){
    byte[] x=e.getValue();
    if(x.length==1&&e.getKey()!=2){fresh|=!Integer.valueOf(x[0]&255).equals(values.put(e.getKey(),x[0]&255));}
    if(e.getKey()==P4.FILTERS&&P4.filters(x)){
     int style=x[0]&255;hub.log(String.format("STYLE %02x",style));values.put(P4.STYLE,style);fresh=true;
     if(recording&&styles.add(style)){hub.log("EQ bytes="+x.length);hub.p.edit().putString("eq"+id+":"+style,hex(x)).apply();}
    }
   }
   if(fresh&&recording&&f.containsKey(P4.STYLE))hub.log(String.format("STYLE now %02x",values.get(P4.STYLE)));
   if(now!=null&&!now.set&&answers(f.get(now.field),now.field))done();
   // Поле 0 означает, что запрошенного поля у колонки нет
   else if(now!=null&&!now.set&&f.containsKey(0)){now.tries=9;expired(now);}
   if(fresh)hub.changed();
  });
 }
 /** Ответ на чтение засчитывается, только если в нём есть само значение. */
 private static boolean answers(byte[] x,int field){return x!=null&&(field==P4.FILTERS?P4.filters(x):x.length==1);}
 private static String hex(byte[] a){StringBuilder s=new StringBuilder();for(byte x:a)s.append(String.format("%02x",x));return s.toString();}
 private static byte[] bytes(String s){
  if(s.length()%2!=0)return null;byte[] b=new byte[s.length()/2];
  try{for(int i=0;i<b.length;i++)b[i]=(byte)Integer.parseInt(s.substring(2*i,2*i+2),16);}catch(NumberFormatException e){return null;}
  return b;
 }
 /** Записанный с этой колонки стиль или null. До 1.6 колонка в записи не указана: такая запись годится, только пока Go 5 одна. */
 static byte[] saved(Hub hub,String id,int style){
  String s=hub.p.getString("eq"+id+":"+style,"");
  if(s.isEmpty()){int n=0;for(String d:hub.devices.keySet())if(Probe.kind(hub,d)==1)n++;if(n==1)s=hub.p.getString("eq"+style,"");}
  byte[] b=bytes(s);return P4.filters(b)&&(b[0]&255)==style?b:null;
 }
 private void meet(int level){
  known=true;hub.log("CONTROL level="+level);boolean same=target.equals(id);String bound=hub.p.getString("bind"+id,"");
  if(Rules.control(same,!bound.isEmpty(),target.equals(bound),hub.crowd(id),hub.value(id),hub.age(id),level)!=Rules.WRITE){
   hub.guesses.put(id,new Hub.Guess(level,Rules.JBL,target,identity.charging));hub.log("CONTROL not confirmed");
   drop();show(UNKNOWN,"Сначала подтвердите колонку");return;
  }
  hub.record(id,level,Rules.JBL,identity.charging);
  for(int f:new int[]{P4.LIGHT,P4.EFFECT,P4.BOOST,P4.STYLE})ops.add(new Op(f,-1,false));
  if(recording){hub.log("RECORD shared="+attached);later(this::watch,1500);}
  step();
 }

 // Очередь: по одной команде, после записи обязательно чтение
 private void step(){
  if(closed||gatt==null||send==null||now!=null)return;
  now=ops.poll();
  if(now==null){
   if(start.isEmpty())for(int f:new int[]{P4.LIGHT,P4.EFFECT,P4.BOOST,P4.STYLE})if(values.containsKey(f))start.put(f,values.get(f));
   if(!ops.isEmpty())return;
   again=0;String line="CONTROL ready "+values;if(state!=READY||!line.equals(logged))hub.log(line);logged=line;show(READY,refused?"Колонка не приняла настройку":state==SENDING?"Колонка приняла":"Подключена");return;
  }
  Op op=now;
  // Последняя проверка перед записью: за время в очереди всё могло измениться
  if(op.set&&!mayWrite()){now=null;ops.clear();hub.log("SET cancelled");fail("Нет связи с колонкой");return;}
  if(op.set)hub.log(String.format("SET %04x=%02x mtu=%d",op.raw!=null?P4.SET_FILTERS:op.field,op.value,mtu));
  int rc=put(!op.set?P4.get(op.field):op.raw!=null?P4.style(op.raw):P4.set(op.field,op.value));
  if(rc!=0){
   now=null;
   if(++op.tries<4){ops.addFirst(op);later(this::step,350);}else fail("Колонка не ответила");
   return;
  }
  later(()->{if(now==op)expired(op);},2500);
 }
 private boolean mayWrite(){return !recording&&hub.speaker==this&&hub.p.getBoolean("remote",false)&&hub.enabled()&&hub.link(id)!=Links.OFF;}
 private void expired(Op op){
  now=null;
  if(op.set){hub.log("SET no reply");step();return;}
  if(++op.tries<2)ops.addFirst(op);
  else if(op.value>=0)refuse(op);
  // Неизвестное значение просто не показываем
  else{values.remove(op.field);if(op.field==P4.FILTERS){noFilters=true;hub.log("EQ read unsupported");}}
  step();
 }
 private void done(){
  Op op=now;now=null;
  if(!op.set&&op.value>=0&&!Integer.valueOf(op.value).equals(values.get(op.field))){
   // Новое значение может появиться не сразу: перечитываем ещё раз
   if(++op.tries<2){ops.addFirst(op);later(this::step,700);return;}
   refuse(op);
  }
  // Колонке нужно мгновение, чтобы применить запись
  if(op.set)later(this::step,250);else step();
 }
 private void refuse(Op op){refused=true;hub.log(String.format("SET %04x=%02x refused, now=%s",op.field,op.value,values.get(op.field)));}
 private void queue(int field,int v){ops.add(new Op(field,v,true));ops.add(new Op(field,v,false));}
 /** Меняет одну настройку. Недопустимое значение не отправляется. */
 void set(int field,int v){
  if(state!=READY||!P4.allowed(field,v)||Integer.valueOf(v).equals(values.get(field)))return;
  refused=false;queue(field,v);show(SENDING,"Отправляю…");step();
 }
 /** Стиль эквалайзера, только если он записан и длинная команда проходит целиком. */
 boolean canStyle(int style){return mtu>=12+P4.FILTER_SIZE+3&&saved(hub,id,style)!=null;}
 private void queueStyle(int style){Op o=new Op(P4.STYLE,style,true);o.raw=saved(hub,id,style);ops.add(o);ops.add(new Op(P4.STYLE,style,false));}
 void style(int style){
  if(state!=READY||recording||!canStyle(style)||Integer.valueOf(style).equals(values.get(P4.STYLE)))return;
  refused=false;queueStyle(style);show(SENDING,"Отправляю…");step();
 }
 boolean changed(){for(Map.Entry<Integer,Integer> e:start.entrySet())if(!e.getValue().equals(values.get(e.getKey()))&&(e.getKey()!=P4.STYLE||canStyle(e.getValue())))return true;return false;}
 void undo(){
  if(state!=READY||!changed())return;
  refused=false;
  Integer light=start.get(P4.LIGHT);
  // Эффект возвращаем при включённом свете, выключаем в самом конце
  if(light!=null&&light!=0&&!light.equals(values.get(P4.LIGHT))&&P4.allowed(P4.LIGHT,light))queue(P4.LIGHT,light);
  for(int f:new int[]{P4.EFFECT,P4.BOOST}){Integer v=start.get(f);if(v!=null&&!v.equals(values.get(f))&&P4.allowed(f,v))queue(f,v);}
  Integer style=start.get(P4.STYLE);if(style!=null&&!style.equals(values.get(P4.STYLE))&&canStyle(style))queueStyle(style);
  if(light!=null&&light==0&&!light.equals(values.get(P4.LIGHT)))queue(P4.LIGHT,0);
  if(ops.isEmpty())return;
  show(SENDING,"Возвращаю…");step();
 }
}
