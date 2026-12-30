package app.steklo.batteryhub;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.os.ParcelUuid;
import android.os.SystemClock;
import java.util.*;

/** Один запрос заряда: поиск сигнала, GATT, чтение. Настройки аксессуара не меняются. */
final class Probe extends BluetoothGattCallback {
 final Hub hub;
 final BluetoothDevice original;
 final String id;
 final int mode;
 final boolean manual, wasOn;
 final P4 p4=new P4();
 private final Object token=new Object();
 private BluetoothGatt current;
 private BluetoothLeScanner scanner;
 private BluetoothGattCharacteristic send;
 private boolean jbl, waitingJbl;
 private int received;
 private String target="", jblError="";
 private final Map<String,BluetoothDevice> hits=new HashMap<>();
 private final Map<String,Integer> apple=new HashMap<>();
 private int heard;
 private final Set<String> others=new HashSet<>();
 private final Map<String,long[]> seen=new HashMap<>();

 static int byName(String name){
  String s=name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");
  return s.contains("jblgo5")?1:s.contains("airpodsmax")?2:s.contains("airpods")?3:0;
 }
 /** Модель запоминается, поэтому переименование аксессуара её не сбивает. */
 static int kind(Hub h,String id){return h.p.getInt("kind"+id,byName(h.p.getString("name"+id,"")));}

 Probe(Hub h,BluetoothDevice d,boolean manual){hub=h;original=d;id=d.getAddress();mode=kind(h,id)==3&&!Pipe.supported()?0:kind(h,id);this.manual=manual;wasOn=h.links.on(id);}

 private void later(Runnable r,long ms){hub.h.postAtTime(r,token,SystemClock.uptimeMillis()+ms);}
 private boolean alive(){return hub.active==this;}
 private String thing(){return mode==1?"Колонка":mode>=2?"Наушники":"Устройство";}

 /** Прямой канал AirPods: точный процент и зарядка. Не вышло — ищем их сигнал в эфире. */
 private Pipe pipe;
 private boolean piped;
 private void airpods(){
  piped=true;Aap aap=new Aap();
  pipe=new Pipe(m->hub.h.post(()->hub.log(m)),b->hub.h.post(()->{
   if(!alive()||pipe==null)return;
   boolean ok=aap.accept(b);if(ok)hub.log("AAP "+aap.detail);
   if(!hub.links.on(id))return;
   if(aap.battery)hub.parts(id,aap);
   if(ok){target=id;success(Rules.AIRPODS,aap.level,aap.charging);}
  }),()->hub.h.post(this::air));
  pipe.start(hub,original);later(this::air,28000);
 }
 private void air(){
  if(!alive()||pipe==null)return;
  hub.log("AAP no battery"+(mode==2?", scanning":""));hub.h.removeCallbacksAndMessages(token);pipe.stop();pipe=null;start();
 }

 void start(){
  hub.log("START mode="+mode+" manual="+manual+" scan="+hub.canScan()+(mode>=2?" system="+hub.system(original,"getBatteryLevel"):""));
  hub.changed();
  if(mode==0||mode==1&&!hub.canScan()){connect(original);return;}
  if(mode>=2&&Pipe.supported()&&!piped&&hub.links.on(id)){airpods();return;}
  if(mode==3){fail(piped?"Наушники не сообщили заряд. Наденьте их и повторите.":"Подключите наушники к телефону и повторите.");return;}
  if(!hub.canScan()){fail("Для AirPods Max нужен доступ к поиску устройств рядом.");return;}
  try{
   scanner=hub.adapter().getBluetoothLeScanner();
   List<ScanFilter> filters=new ArrayList<>();
   if(mode==1){
    filters.add(new ScanFilter.Builder().setServiceData(new ParcelUuid(Hub.uuid("fddf")),new byte[]{104,33}).build());
    filters.add(new ScanFilter.Builder().setManufacturerData(87,new byte[]{104,33}).build());
   }
   // Для AirPods фильтра нет: Samsung с фильтром по Apple пакеты не отдаёт. Отбираем сами
   scanner.startScan(filters,new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),callback);
   later(this::select,6000);
  }catch(Exception e){
   hub.log("scan "+e.getClass().getSimpleName());stopScan();
   if(mode==1)connect(original);else fail("Не удалось начать поиск наушников.");
  }
 }
 private final ScanCallback callback=new ScanCallback(){
  public void onScanFailed(int code){hub.h.post(()->{if(scanner!=null){hub.log("scan error="+code);select();}});}
  public void onScanResult(int type,ScanResult result){hub.h.post(()->{
   if(scanner==null||!alive())return;
   heard++;ScanRecord r=result.getScanRecord();if(r==null)return;
   String address=result.getDevice().getAddress();
   if(mode==1){
    if(!Packet.go(r.getServiceData(new ParcelUuid(Hub.uuid("fddf"))))&&!Packet.go(r.getManufacturerSpecificData(87)))return;
   }else{
    byte[] raw=r.getManufacturerSpecificData(76);int v=Packet.max(raw);
    // Только служебные байты: модель и состояние, без зашифрованной части
    if(raw!=null&&raw.length>1&&raw[0]==7&&!apple.containsKey(address)&&others.add(address)&&others.size()<=8){StringBuilder s=new StringBuilder("Apple bytes="+raw.length+" rssi="+result.getRssi()+" |");for(int i=0;i<Math.min(9,raw.length);i++)s.append(String.format(" %02x",raw[i]));hub.log(s.toString());}
    if(v<0)return;
    if(apple.put(address,v)==null){byte[] b=r.getManufacturerSpecificData(76);hub.log("Apple battery="+Integer.toHexString(b[6]&255)+" status="+Integer.toHexString(b[7]&255));}
   }
   hits.put(address,result.getDevice());
   long at=Math.min(SystemClock.elapsedRealtime(),result.getTimestampNanos()/1000000);
   long[] t=seen.computeIfAbsent(address,k->new long[]{at,at});t[0]=Math.min(t[0],at);t[1]=Math.max(t[1],at);
  });}
 };
 private void stopScan(){try{if(scanner!=null)scanner.stopScan(callback);}catch(Exception ignored){}scanner=null;}
 private String bound(){return hub.p.getString("bind"+id,"");}
 private void select(){
  if(!alive()||scanner==null)return;
  stopScan();hub.log("BLE candidates="+hits.size()+" heard="+heard);
  BluetoothDevice pick=hits.get(id);
  long[] known=seen.get(bound());
  // Сверенный сигнал берём, только если он ещё звучит, а не остался от прежнего адреса
  if(pick==null&&known!=null&&SystemClock.elapsedRealtime()-known[1]<2000)pick=hits.get(bound());
  if(pick==null&&hits.size()>1)pick=latest();
  if(pick==null&&hits.size()>1){
   hub.p.edit().putLong("crowd"+id,System.currentTimeMillis()).apply();
   fail(mode==1?"Рядом несколько колонок Go 5, не могу понять, чей это заряд. Выключите вторую и повторите.":"Рядом несколько AirPods Max, не могу понять, чей это заряд. Уберите вторые и повторите.");
   return;
  }
  if(pick==null&&hits.size()==1)pick=hits.values().iterator().next();
  if(mode==2){
   if(pick==null)fail("Наушники не передают заряд. Поднесите их к телефону и повторите.");
   else if(!hub.links.on(id))fail("Подключите наушники к телефону и повторите.");
   else{target=pick.getAddress();success(Rules.APPLE,apple.get(target));}
   return;
  }
  connect(pick==null?original:pick);
 }
 /** Один аксессуар, сменивший адрес во время поиска. */
 private BluetoothDevice latest(){
  List<String> ids=new ArrayList<>(hits.keySet());long[] first=new long[ids.size()],last=new long[ids.size()];
  for(int i=0;i<first.length;i++){long[] t=seen.get(ids.get(i));if(t==null)return null;first[i]=t[0];last[i]=t[1];}
  int n=Rules.newest(first,last,SystemClock.elapsedRealtime());
  hub.log("address change="+(n>=0));
  return n<0?null:hits.get(ids.get(n));
 }
 private void connect(BluetoothDevice d){
  target=d.getAddress();
  try{
   hub.owns(target,true);
   current=d.connectGatt(hub.c,false,this,BluetoothDevice.TRANSPORT_LE);
   if(current==null){fail("Канал для чтения заряда недоступен.");return;}
   later(()->fail(thing()+" не ответил"+(mode==1?"а":mode==2?"и":"о")+"."),15000);
  }catch(Exception e){hub.log("GATT "+e.getClass().getSimpleName());fail("Не удалось открыть канал для чтения заряда.");}
 }

 // Завершение
 private void close(){
  hub.h.removeCallbacksAndMessages(token);stopScan();if(pipe!=null){pipe.stop();pipe=null;}
  if(current!=null){try{current.close();}catch(Exception ignored){}current=null;hub.owns(target,false);}
  else if(!target.isEmpty()&&mode<2)hub.owns(target,false);
 }
 private void success(String source,int v){success(source,v,false);}
 private void success(String source,int v,boolean charging){
  if(!alive())return;
  close();
  boolean same=target.equals(id),confirmed=!bound().isEmpty();
  int verdict=Rules.bind(same,confirmed,target.equals(bound()),hub.crowd(id),hub.value(id),hub.age(id),v);
  hub.log("END "+source+" value="+v+" charging="+charging+" same="+same+" confirmed="+confirmed+" ask="+(verdict==Rules.ASK));
  if(verdict==Rules.ASK)hub.guesses.put(id,new Hub.Guess(v,source,target,charging));
  else hub.record(id,v,source,charging);
  hub.finished(this,true);
 }
 private void fail(String text){
  if(!alive())return;
  close();hub.log("FAIL "+text);hub.fail(id,text,manual);hub.finished(this,false);
 }
 /** Связь пропала или приложение закрыто: ни результата, ни ошибки. */
 void cancel(){
  if(!alive())return;
  close();hub.log("CANCEL");hub.finished(this,false);
 }

 private void run(BluetoothGatt g,Runnable r){hub.h.post(()->{
  if(!alive()||current!=g)return;
  try{r.run();}catch(Exception e){hub.log("error "+e.getClass().getSimpleName());fail("Чтение заряда прервано.");}
 });}
 public void onConnectionStateChange(BluetoothGatt g,int s,int state){run(g,()->{
  hub.log("connection="+state+" status="+s);
  if(s!=0||state==0){fail(thing()+" не ответил"+(mode==1?"а":mode==2?"и":"о")+".");return;}
  if(state==2&&!g.discoverServices())fail("Список сервисов недоступен.");
 });}
 static UUID jbl(int n){return UUID.fromString("65786365-6c70-6f69-6e74-2e636f6d000"+n);}
 public void onServicesDiscovered(BluetoothGatt g,int s){run(g,()->{
  if(s!=0){hub.log("services status="+s);fail("Список сервисов недоступен.");return;}
  if(hub.listed.add(id)){
   StringBuilder b=new StringBuilder("services");
   for(BluetoothGattService service:g.getServices()){
    b.append("\n  ").append(service.getUuid());
    for(BluetoothGattCharacteristic ch:service.getCharacteristics())b.append("\n    ").append(ch.getUuid()).append(" props=").append(ch.getProperties());
   }
   hub.log(b.toString());
  }
  BluetoothGattService svc=g.getService(jbl(0));
  if(mode!=2&&svc!=null){
   BluetoothGattCharacteristic rx=svc.getCharacteristic(jbl(1));send=svc.getCharacteristic(jbl(2));
   BluetoothGattDescriptor desc=rx==null?null:rx.getDescriptor(Hub.uuid("2902"));
   if(desc!=null&&send!=null&&g.setCharacteristicNotification(rx,true)){
    byte[] val=(rx.getProperties()&16)!=0?BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE:BluetoothGattDescriptor.ENABLE_INDICATION_VALUE;
    if(g.writeDescriptor(desc,val)==0)return;
   }
   jblError="Колонка не разрешила чтение заряда.";hub.log("JBL subscription unavailable");
  }else if(mode==1){jblError="У колонки не найден сервис JBL.";hub.log("JBL service missing");}
  standard();
 });}
 private void standard(){
  waitingJbl=false;
  // Сигнал с чужого адреса, который не подтвердил модель, не читаем
  if(mode==1&&!target.equals(id)&&!p4.go5){fail(jblError.isEmpty()?"Модель колонки не подтверждена, заряд не записан.":jblError);return;}
  BluetoothGattService svc=current.getService(Hub.uuid("180f"));
  BluetoothGattCharacteristic ch=svc==null?null:svc.getCharacteristic(Hub.uuid("2a19"));
  if(ch==null){
   if(mode==0&&!jbl)hub.p.edit().putInt("ble"+id,0).apply();
   fail(jblError.isEmpty()?"Устройство не передаёт заряд по BLE.":jblError);
  }else if(!current.readCharacteristic(ch))fail("Чтение заряда отклонено.");
 }
 private int writeType(){return (send.getProperties()&4)!=0?1:2;}
 public void onDescriptorWrite(BluetoothGatt g,BluetoothGattDescriptor d,int s){run(g,()->{
  hub.log("CCCD status="+s);
  if(s!=0){jblError="Колонка не разрешила чтение заряда.";standard();return;}
  jbl=true;waitingJbl=true;
  int result=g.writeCharacteristic(send,P4.read(13),writeType());
  hub.log("P4 GET 13 status="+result);
  if(result!=0){jblError="Колонка отклонила запрос.";standard();return;}
  later(()->run(g,()->{if(waitingJbl)hub.log("P4 GET 4 status="+g.writeCharacteristic(send,P4.read(4),writeType()));}),2000);
  later(()->run(g,()->{if(waitingJbl){jblError=silence();hub.log("JBL "+jblError);standard();}}),5500);
 });}
 /** Почему фирменный канал не дал процент. */
 private String silence(){
  if(received==0)return "Колонка не ответила.";
  if(p4.level>=0)return "Модель колонки не подтверждена, заряд не записан.";
  return p4.go5?"Колонка не сообщила заряд.":"Формат ответа колонки не поддерживается. Сохраните диагностику.";
 }
 public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic ch,int s){run(g,()->hub.log("write status="+s));}
 public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic ch,byte[] value){
  byte[] b=value.clone();
  run(g,()->{
   if(!waitingJbl||!ch.getUuid().equals(jbl(1)))return;
   received++;
   int v=p4.accept(b);
   hub.log("RX "+p4.detail);
   if(v>=0){hub.p.edit().putInt("kind"+id,1).apply();success(Rules.JBL,v,p4.charging);}
  });
 }
 public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic ch,byte[] b,int s){run(g,()->{
  if(!ch.getUuid().equals(Hub.uuid("2a19")))return;
  int v=s==0&&b.length==1?b[0]&255:255;
  if(v<=100){if(mode==0)hub.p.edit().putInt("ble"+id,1).apply();success(Rules.BLE,v);}
  else{hub.log("2A19 status="+s+" bytes="+b.length);fail("Устройство вернуло некорректный заряд.");}
 });}
}
