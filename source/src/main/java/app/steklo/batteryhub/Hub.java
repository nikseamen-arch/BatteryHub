package app.steklo.batteryhub;
import android.bluetooth.*;
import android.content.*;
import android.os.*;
import java.util.*;
import static android.bluetooth.BluetoothDevice.*;

/** Состояние процесса: устройства, связь, замеры, очередь запросов. Работает в главном потоке. */
class Hub extends BroadcastReceiver {
 static final String VERSION="1.5.2";
 static final String LEVEL="android.bluetooth.device.action.BATTERY_LEVEL_CHANGED";
 static final String PHONE="phone";
 static Hub instance;

 /** Показание, которое владелец ещё не подтвердил. */
 static final class Guess{
  static final long LIFE=10*60000L;
  final int level;final String source,address;final boolean charging;final long at=System.currentTimeMillis();
  Guess(int v,String s,String a,boolean c){level=v;source=s;address=a;charging=c;}
 }

 final Context c;
 final SharedPreferences p;
 final Handler h=new Handler(Looper.getMainLooper());
 final LinkedHashMap<String,BluetoothDevice> devices=new LinkedHashMap<>();
 final Links links=new Links();
 final Polls polls=new Polls();
 final Map<String,Long> since=new HashMap<>();
 final Map<String,Guess> guesses=new HashMap<>();
 final Set<String> listed=new HashSet<>();
 Runnable ui;
 Probe active;
 /** Открытый экран управления колонкой. */
 Speaker speaker;
 /** Открытый экран управления наушниками. */
 Phones phones;
 boolean registered;
 private String own="";
 private long ownUntil;

 static Hub get(Context c){if(instance==null)instance=new Hub(c.getApplicationContext());return instance;}
 Hub(Context ctx){
  c=ctx;p=c.getSharedPreferences("hub",0);
  Thread.UncaughtExceptionHandler next=Thread.getDefaultUncaughtExceptionHandler();
  Thread.setDefaultUncaughtExceptionHandler((t,e)->{
   StringBuilder b=new StringBuilder("CRASH");Throwable x=e;
   for(int n=0;x!=null&&n<3;n++,x=x.getCause()){b.append(' ').append(x.getClass().getName());int k=0;for(StackTraceElement s:x.getStackTrace())if(k<12&&(k++<3||s.getClassName().startsWith("app.steklo")))b.append("\n  ").append(s);}
   try{p.edit().putString("report",p.getString("report","")+b+"\n").commit();}catch(Throwable ignored){}
   if(next!=null)next.uncaughtException(t,e);
  });
  log("=== Battery Hub "+VERSION+", "+android.text.format.DateFormat.format("dd.MM.yyyy",System.currentTimeMillis())+" ===");
 }

 // Разрешения и адаптер
 boolean allowed(){return c.checkSelfPermission("android.permission.BLUETOOTH_CONNECT")==0;}
 boolean canScan(){return c.checkSelfPermission("android.permission.BLUETOOTH_SCAN")==0;}
 BluetoothAdapter adapter(){return c.getSystemService(BluetoothManager.class).getAdapter();}
 boolean enabled(){try{return allowed()&&adapter()!=null&&adapter().isEnabled();}catch(Exception e){return false;}}
 boolean auto(){return p.getBoolean("auto",true);}

 // Сохранённые данные
 String name(String id){return p.getString("alias"+id,p.getString("name"+id,id.equals(PHONE)?Build.MODEL:"Bluetooth"));}
 int value(String id){return p.getInt("v"+id,-1);}
 long measured(String id){return p.getLong("t"+id,0);}
 /** Часы могли перевести назад: замер из будущего не свежий. */
 long age(String id){return Math.abs(System.currentTimeMillis()-measured(id));}
 String source(String id){return p.getString("source"+id,"");}
 boolean visible(String id){return !PHONE.equals(id)||p.getBoolean("showPhone",false);}
 /** Последняя ошибка, если после неё не было успешного замера. Неудача фонового запроса не заслоняет свежий замер. */
 String error(String id){return p.getLong("errt"+id,0)>measured(id)&&(p.getBoolean("errm"+id,false)||stale(id))?p.getString("err"+id,""):"";}

 /** Вопрос о привязке, пока он не устарел. */
 Guess guess(String id){
  Guess g=guesses.get(id);
  if(g!=null&&(g.at<=measured(id)||Math.abs(System.currentTimeMillis()-g.at)>Guess.LIFE)){guesses.remove(id);return null;}
  return g;
 }
 private boolean session(String id){Long from=since.get(id);return from!=null&&measured(id)>=from;}

 // Единое представление
 int link(String id){return PHONE.equals(id)?Links.ON:links.state(id);}
 boolean approx(String id){return Rules.rank(source(id).isEmpty()?Rules.ANDROID:source(id))==0;}
 boolean stale(String id){
  if(value(id)<0)return true;
  return Show.stale(link(id),age(id),!PHONE.equals(id)&&Rules.polled(source(id)),PHONE.equals(id)||session(id));
 }
 /** Заряжается сейчас. Старый замер и замер до переподключения об этом ничего не говорят. */
 boolean charging(String id){return p.getBoolean("chg"+id,false)&&!stale(id)&&(PHONE.equals(id)||links.on(id)&&session(id));}
 int color(String id){return stale(id)?Show.GRAY:Rules.color(value(id));}
 String level(String id){return Show.level(value(id),approx(id));}
 String note(String id){return Show.note(link(id),value(id),age(id),approx(id),stale(id),charging(id));}
 /** Время замера для виджета и шторки: в отличие от «N мин назад», не врёт между обновлениями. */
 String clock(String id){return value(id)<0?"":clock(measured(id));}
 String clock(long t){
  return android.text.format.DateUtils.isToday(t)?android.text.format.DateFormat.format("HH:mm",t).toString():android.text.format.DateFormat.format("dd.MM",t).toString();
 }
 int icon(String id){
  if(PHONE.equals(id))return R.drawable.ic_phone;
  int kind=Probe.kind(this,id),type=p.getInt("class"+id,0);
  if(kind==1||type==0x414||type==0x41c)return R.drawable.ic_speaker;
  if(kind>=2||type==0x404||type==0x408||type==0x418)return R.drawable.ic_headphones;
  if((type&0x1f00)==0x700)return R.drawable.ic_watch;
  return R.drawable.ic_device;
 }
 /** Подключённые или, возможно, подключённые аксессуары. */
 List<String> present(){List<String> l=links.present();l.retainAll(devices.keySet());return l;}
 /** Отключённые устройства с замерами, свежие первыми. */
 List<String> past(){
  List<String> now=present(),l=new ArrayList<>();
  for(String key:p.getAll().keySet())if(key.startsWith("log")){
   String id=key.substring(3);
   if(!PHONE.equals(id)&&!now.contains(id)&&(devices.isEmpty()||devices.containsKey(id)))l.add(id);
  }
  l.sort((a,b)->Long.compare(measured(b),measured(a)));
  return l;
 }

 // Раздельный заряд: левый, правый, кейс
 static final String[] PARTS={"Левый","Правый","Кейс"};
 /** Запоминает части из ответа. Часть, которой в ответе нет, сохраняет прежнее значение и время. */
 void parts(String id,Aap a){
  if(a.parts[0]<0&&a.parts[1]<0&&a.parts[2]<0)return;
  long[][] old=parts(id);StringBuilder b=new StringBuilder();long now=System.currentTimeMillis();
  for(int i=0;i<3;i++){
   if(a.parts[i]>=0)b.append(a.parts[i]).append(',').append(a.plugged[i]?1:0).append(',').append(now);
   else b.append(old==null?"-1,0,0":old[i][0]+",0,"+old[i][2]);
   b.append(';');
  }
  p.edit().putString("parts"+id,b.toString()).apply();
 }
 /** По каждой части: процент или -1, заряжается ли, время. null у цельных устройств. */
 long[][] parts(String id){
  String s=p.getString("parts"+id,"");if(s.isEmpty())return null;
  try{long[][] r=new long[3][];String[] a=s.split(";");for(int i=0;i<3;i++){String[] x=a[i].split(",");r[i]=new long[]{Long.parseLong(x[0]),Long.parseLong(x[1]),Long.parseLong(x[2])};}return r;}
  catch(RuntimeException e){return null;}
 }
 /** Часть не попала в последний замер или устарел весь замер. */
 boolean old(String id,long[] part){
  if(part[0]<0||stale(id)||part[2]<measured(id)-2000)return true;
  long[][] a=parts(id);if(a!=null)for(long[] x:a)if(x[2]>part[2])return true;
  return false;
 }
 /** Заряд одной строкой для шторки. */
 String split(String id){
  long[][] a=parts(id);if(a==null)return level(id);
  StringBuilder b=new StringBuilder();String[] n={"Л","П","Кейс"};
  for(int i=0;i<3;i++)if(a[i][0]>=0&&(stale(id)||!old(id,a[i])))b.append(b.length()==0?"":"  ").append(n[i]).append(' ').append(a[i][0]).append('%');
  return b.length()==0?level(id):b.toString();
 }

 // Запись результата
 void record(String id,int v,String source){record(id,v,source,false);}
 void record(String id,int v,String source,boolean charging){record(id,v,source,charging,System.currentTimeMillis());}
 /** now — время самого замера. */
 private void record(String id,int v,String source,boolean charging,long now){
  if(!visible(id)||v<0||v>100||!Rules.accept(source,source(id),age(id)))return;
  int old=value(id);
  SharedPreferences.Editor edit=p.edit().putInt("v"+id,v).putLong("t"+id,now).putString("source"+id,source).putBoolean("chg"+id,charging).remove("err"+id).remove("errt"+id).remove("errm"+id);
  if(old!=v){
   String[] rows=(now+","+v+";"+p.getString("log"+id,"")).split(";");
   edit.putString("log"+id,String.join(";",Arrays.copyOf(rows,Math.min(100,rows.length)))+";");
  }
  int warned=Rules.rearm(p.getInt("warn"+id,0),v);
  int threshold=Rules.alarm(warned,old,v);
  if(threshold>0&&!charging&&Monitor.self!=null&&p.getBoolean("alerts",true)){warned=threshold;Monitor.self.warn(id,v);}
  edit.putInt("warn"+id,warned).apply();
  if(charging)c.getSystemService(android.app.NotificationManager.class).cancel(id,2);
 }
 void fail(String id,String text,boolean manual){p.edit().putString("err"+id,text).putBoolean("errm"+id,manual).putLong("errt"+id,System.currentTimeMillis()).apply();}
 void phone(){Intent i=c.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));if(i!=null)battery(i);}
 void battery(Intent i){
  int scale=i.getIntExtra("scale",100),level=i.getIntExtra("level",-1);
  if(scale>0&&level>=0)record(PHONE,100*level/scale,Rules.ANDROID,i.getIntExtra("plugged",0)!=0);
 }
 void changed(){
  if(ui!=null)ui.run();
  try{Widget.refresh(c);}catch(RuntimeException e){log("widget "+e.getClass().getSimpleName());}
  try{Lock.refresh(c);}catch(RuntimeException e){log("lock "+e.getClass().getSimpleName());}
  if(Monitor.self!=null)Monitor.self.update();
  fade();
 }
 private final Runnable faded=this::changed;
 /** Замер стареет и без событий: виджет и шторку надо перерисовать в тот момент, когда он перестал быть свежим. */
 private void fade(){
  h.removeCallbacks(faded);if(ui==null&&Monitor.self==null)return;
  long wait=Long.MAX_VALUE;
  for(String id:present())if(Rules.polled(source(id))&&!stale(id))wait=Math.min(wait,2*Polls.INTERVAL-age(id));
  if(wait<Long.MAX_VALUE)h.postDelayed(faded,Math.max(1000,wait+500));
 }
 void log(String msg){
  String s=p.getString("report","")+android.text.format.DateFormat.format("HH:mm:ss",System.currentTimeMillis())+" "+msg+"\n";
  p.edit().putString("report",s.substring(Math.max(0,s.length()-24000))).apply();
 }

 // Подтверждение привязки
 void confirm(String id,Guess shown,boolean mine){
  if(guess(id)!=shown){changed();return;}
  guesses.remove(id);
  if(mine){p.edit().putString("bind"+id,shown.address).remove("crowd"+id).apply();record(id,shown.level,shown.source,shown.charging,shown.at);}
  else fail(id,"Показание было чужим. Выключите соседнее устройство и повторите.",true);
  log(mine?"BIND confirmed":"BIND rejected");changed();
 }
 /** Сутки после того, как рядом были видны два одинаковых устройства сразу. */
 boolean crowd(String id){return System.currentTimeMillis()-p.getLong("crowd"+id,0)<24*3600000L;}

 // Связь
 void remember(BluetoothDevice d){
  String id=d.getAddress();devices.put(id,d);
  try{
   String n=d.getName();BluetoothClass k=d.getBluetoothClass();SharedPreferences.Editor e=p.edit();
   if(n!=null){e.putString("name"+id,n);int kind=Probe.byName(n);if(kind>0)e.putInt("kind"+id,kind);}
   if(k!=null)e.putInt("class"+id,k.getDeviceClass());
   e.apply();
  }catch(SecurityException ignored){}
 }
 /** Скрытые методы Android. null, если прошивка их не даёт. */
 static Object system(BluetoothDevice d,String method){try{return BluetoothDevice.class.getMethod(method).invoke(d);}catch(Exception e){return null;}}

 void scan(){
  phone();
  if(!enabled()){off();changed();return;}
  int g=links.begin(Links.ACL,BluetoothProfile.HEADSET,BluetoothProfile.A2DP,BluetoothProfile.LE_AUDIO,BluetoothProfile.GATT);
  h.postDelayed(()->{links.finish(g);sync();},4000);
  try{
   BluetoothAdapter a=adapter();
   Set<String> bonded=new HashSet<>();
   for(BluetoothDevice d:a.getBondedDevices()){remember(d);bonded.add(d.getAddress());}
   for(String id:new ArrayList<>(devices.keySet()))if(!bonded.contains(id)){devices.remove(id);since.remove(id);guesses.remove(id);polls.forget(id);}
   List<String> acl=new ArrayList<>();boolean answered=true;
   for(BluetoothDevice d:devices.values()){
    Object on=system(d,"isConnected");
    if(!(on instanceof Boolean))answered=false;
    else if((Boolean)on&&!own(d.getAddress()))acl.add(d.getAddress());
   }
   for(String id:devices.keySet())if(own(id)&&links.on(id))acl.add(id);
   if(listed.add("acl"))log("acl="+answered);
   if(answered)links.snapshot(g,Links.ACL,acl);else links.skip(g,Links.ACL);
   List<String> gatt=new ArrayList<>();
   for(BluetoothDevice d:c.getSystemService(BluetoothManager.class).getConnectedDevices(BluetoothProfile.GATT))
    if(bonded.contains(d.getAddress())&&!own(d.getAddress()))gatt.add(d.getAddress());
   links.snapshot(g,BluetoothProfile.GATT,gatt);
   for(int profile:new int[]{BluetoothProfile.HEADSET,BluetoothProfile.A2DP,BluetoothProfile.LE_AUDIO})ask(a,g,profile);
  }catch(Exception e){log("scan "+e.getClass().getSimpleName());links.finish(g);}
  sync();
 }
 private void ask(BluetoothAdapter a,int g,int profile){
  boolean started=a.getProfileProxy(c,new BluetoothProfile.ServiceListener(){
   public void onServiceDisconnected(int type){}
   public void onServiceConnected(int type,BluetoothProfile proxy){
    try{
     List<String> ids=new ArrayList<>();
     for(BluetoothDevice d:proxy.getConnectedDevices())ids.add(d.getAddress());
     links.snapshot(g,type,ids);
    }catch(Exception e){links.fail(g,type);}
    finally{try{a.closeProfileProxy(type,proxy);}catch(Exception ignored){}}
    sync();
   }
  },profile);
  if(!started){if(profile==BluetoothProfile.LE_AUDIO)links.skip(g,profile);else links.fail(g,profile);}
 }
 void off(){
  if(speaker!=null)speaker.lost();
  if(phones!=null)phones.lost();
  if(active!=null)active.cancel();
  polls.clear();links.clear();since.clear();guesses.clear();h.removeCallbacks(pump);
 }
 void listen(){
  if(registered)return;
  registered=true;
  IntentFilter f=new IntentFilter();
  for(String a:new String[]{Intent.ACTION_BATTERY_CHANGED,LEVEL,ACTION_ACL_CONNECTED,ACTION_ACL_DISCONNECTED,BluetoothAdapter.ACTION_STATE_CHANGED})f.addAction(a);
  c.registerReceiver(this,f,Context.RECEIVER_EXPORTED);
 }
 /** Экран закрыт и службы нет: фоновой работы не остаётся. */
 void stop(){
  if(ui!=null||Monitor.self!=null||!registered)return;
  c.unregisterReceiver(this);registered=false;
  if(active!=null)active.cancel();
  h.removeCallbacks(pump);h.removeCallbacks(faded);polls.clear();links.unsure();since.clear();
 }
 /** Адрес нашей служебной GATT-сессии: её события не означают подключение аксессуара. */
 void owns(String address,boolean open){own=address;ownUntil=open?Long.MAX_VALUE:SystemClock.elapsedRealtime()+3000;}
 private boolean own(String id){return own.equals(id)&&SystemClock.elapsedRealtime()<ownUntil;}

 public void onReceive(Context ctx,Intent i){
  String a=i.getAction();
  if(Intent.ACTION_BATTERY_CHANGED.equals(a)){battery(i);changed();return;}
  if(BluetoothAdapter.ACTION_STATE_CHANGED.equals(a)){scan();return;}
  BluetoothDevice d=i.getParcelableExtra(EXTRA_DEVICE,BluetoothDevice.class);
  if(d==null||!allowed())return;
  try{if(d.getBondState()!=BOND_BONDED)return;}catch(SecurityException e){return;}
  remember(d);String id=d.getAddress();
  boolean le=i.getIntExtra(EXTRA_TRANSPORT,0)==TRANSPORT_LE;
  if(ACTION_ACL_CONNECTED.equals(a)){if(!le||!own(id))links.up(id,le);}
  else if(ACTION_ACL_DISCONNECTED.equals(a)){
   // Закрылся наш служебный канал: само подключение перепроверяем, когда его метка погаснет
   if(le&&own(id)){h.postDelayed(()->{if(registered)scan();},3500);return;}
   if(links.down(id,le)){scan();return;}
  }else if(LEVEL.equals(a)){
   int v=i.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL",-1);
   if(v>=0&&v<=100){record(id,v,Rules.ANDROID);if(!links.on(id)){scan();return;}}
  }
  sync();
 }

 // Очередь запросов
 private final Runnable pump=this::pump;
 /** Приводит очередь в соответствие со связью. */
 void sync(){
  long now=SystemClock.elapsedRealtime();
  for(String id:devices.keySet()){
   int s=links.state(id);
   if(s==Links.ON){
    if(!since.containsKey(id)){since.put(id,System.currentTimeMillis());h.postDelayed(()->{if(links.on(id)){seed(id);changed();}},1600);}
    if(pollable(id))polls.watch(id,now+first(id));else polls.unwatch(id);
   }else if(s==Links.OFF){if(since.remove(id)!=null)polls.forget(id);else polls.unwatch(id);guesses.remove(id);}
  }
  if(active!=null&&(!active.manual||active.wasOn)&&links.state(active.id)==Links.OFF)active.cancel();
  if(speaker!=null&&links.state(speaker.id)==Links.OFF)speaker.lost();
  if(phones!=null&&links.state(phones.id)==Links.OFF)phones.lost();
  changed();pump();
 }
 /** Android мог узнать заряд до запуска приложения. */
 private void seed(String id){
  BluetoothDevice d=devices.get(id);Long from=since.get(id);
  if(d==null||from==null||measured(id)>=from)return;
  Object v=system(d,"getBatteryLevel");
  if(v instanceof Integer)record(id,(Integer)v,Rules.ANDROID);
 }
 private long first(String id){
  long age=age(id);
  // Новое подключение: проверяем сразу, но не чаще раза в минуту
  if(!session(id))return age<Polls.MINUTE?Math.max(1600,Polls.MINUTE-age):1600;
  return Rules.polled(source(id))&&age<Polls.INTERVAL?Polls.INTERVAL-age:1600;
 }
 /** Фоном опрашиваются только модели и сервисы, у которых заряд действительно читается. */
 boolean pollable(String id){
  if(Probe.kind(this,id)!=0)return canScan()&&Probe.kind(this,id)!=3||Pipe.supported()&&Probe.kind(this,id)>=2;
  int ble=p.getInt("ble"+id,-1);
  if(ble>=0)return ble==1;
  BluetoothDevice d=devices.get(id);
  try{
   if(d==null)return false;
   if(d.getType()==DEVICE_TYPE_LE)return true;
   ParcelUuid[] all=d.getUuids();
   if(all!=null)for(ParcelUuid u:all)if(u.getUuid().equals(uuid("180f")))return true;
  }catch(SecurityException ignored){}
  return false;
 }
 void ask(String id){
  if(!devices.containsKey(id)||!enabled()||active!=null&&active.id.equals(id))return;
  guesses.remove(id);polls.ask(id);changed();pump();
 }
 private void pump(){
  h.removeCallbacks(pump);
  if(!registered||active!=null||speaker!=null||phones!=null||!enabled())return;
  long now=SystemClock.elapsedRealtime();
  for(String id;(id=polls.next(now,auto()))!=null;){
   BluetoothDevice d=devices.get(id);
   if(d==null||!polls.wasManual&&(links.state(id)==Links.OFF||!pollable(id))){polls.unwatch(id);continue;}
   active=new Probe(this,d,polls.wasManual);active.start();return;
  }
  long wait=auto()?polls.pause(now):-1;
  if(wait>=0)h.postDelayed(pump,Math.max(500,wait));
 }
 void finished(Probe probe,boolean ok){
  if(active!=probe)return;
  active=null;polls.done(probe.id,ok,SystemClock.elapsedRealtime());
  if(!pollable(probe.id))polls.unwatch(probe.id);
  changed();h.removeCallbacks(pump);h.postDelayed(pump,800);
 }
 static UUID uuid(String code){return UUID.fromString("0000"+code+"-0000-1000-8000-00805f9b34fb");}
}
