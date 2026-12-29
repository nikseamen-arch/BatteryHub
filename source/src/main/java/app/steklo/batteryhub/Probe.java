package app.steklo.batteryhub;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.os.ParcelUuid;
import java.util.*;
final class Probe extends BluetoothGattCallback {
 final Hub hub;
 final BluetoothDevice original;
 final String id;
 final int mode;
 final P4 p4=new P4();

 final Packet decoder=new Packet();
 BluetoothGatt current;
 BluetoothLeScanner scanner;
 BluetoothGattCharacteristic send;
 boolean triedJbl;
 String phase;
 final Map<String,BluetoothDevice> hits=new HashMap<>();
 int apple=-1;
 static int kind(Hub h,String id){
  String s=h.p.getString("name"+id,"").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]","");
  return s.contains("jblgo5")?1:s.contains("airpodsmax")?2:0;
 }
 Probe(Hub h,BluetoothDevice d){hub=h;original=d;id=d.getAddress();mode=kind(h,id);}
 void stage(String s){phase=s;hub.log(s);hub.status=hub.name(id)+" · "+s;hub.changed();}
 void start(){
  hub.log("START mode="+mode+" scan="+hub.canScan());
  if(mode==0||!hub.canScan()){connect(original);return;}
  stage(mode==1?"Поиск JBL Go 5 · 6 с":"Поиск AirPods Max · 6 с");
  try{
   scanner=hub.adapter().getBluetoothLeScanner();
   List<ScanFilter> filters=new ArrayList<>();
   if(mode==1){
    filters.add(new ScanFilter.Builder().setServiceData(new ParcelUuid(Hub.uuid("fddf")),new byte[]{104,33}).build());
    filters.add(new ScanFilter.Builder().setManufacturerData(87,new byte[]{104,33}).build());
   }else filters.add(new ScanFilter.Builder().setManufacturerData(76,new byte[]{7,25}).build());
   scanner.startScan(filters,new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),callback);
   hub.h.postDelayed(this::select,6000);
  }catch(Exception e){hub.log("scan "+e.getClass().getSimpleName());stopScan();connect(original);}
 }
 final ScanCallback callback=new ScanCallback(){
  public void onScanFailed(int code){hub.h.post(()->{if(scanner!=null){hub.log("scan error="+code);select();}});}
  public void onScanResult(int type,ScanResult result){
   hub.h.post(()->{
    if(scanner==null||hub.active!=Probe.this)return;
    ScanRecord r=result.getScanRecord();if(r==null)return;
    if(mode==1){
     if(!Packet.go(r.getServiceData(new ParcelUuid(Hub.uuid("fddf"))))&&!Packet.go(r.getManufacturerSpecificData(87)))return;
    }else{
     int v=Packet.max(r.getManufacturerSpecificData(76));if(v<0)return;apple=v;
    }
    hits.put(result.getDevice().getAddress(),result.getDevice());
   });
  }
 };
 void stopScan(){try{if(scanner!=null)scanner.stopScan(callback);}catch(Exception ignored){}scanner=null;}
 void select(){
  if(hub.active!=this||scanner==null)return;stopScan();hub.log("BLE candidates="+hits.size());
  if(hits.size()>1){done("Несколько устройств рядом. Оставьте одно и повторите",-1);return;}
  if(mode==2&&apple>=0&&hub.live.contains(id)){done("Apple BLE ≈",apple);return;}
  connect(hits.isEmpty()?original:hits.values().iterator().next());
 }
 void connect(BluetoothDevice d){
  stage("Подключение GATT");
  try{
   current=d.connectGatt(hub.c,false,this,BluetoothDevice.TRANSPORT_LE);
   if(current==null){done("GATT недоступен",-1);return;}
   hub.h.postDelayed(()->{if(hub.active==this)done("Тайм-аут · "+phase,-1);},15000);
  }catch(Exception e){done("GATT "+e.getClass().getSimpleName(),-1);}
 }
 void done(String s,int v){
  if(hub.active!=this)return;

  stopScan();hub.active=null;
  if(current!=null)try{current.close();}catch(Exception ignored){}
  if(v>=0){hub.save(id,v);hub.p.edit().putString("source"+id,s).apply();}
  hub.log("END "+s+" value="+v+" frames="+decoder.frames);
  hub.status=hub.name(id)+" · "+s+(v>=0?" "+v+"%":"");
  hub.changed();hub.h.postDelayed(hub::auto,800);
 }
 void run(BluetoothGatt g,Runnable r){hub.h.post(()->{
  if(hub.active!=this||current!=g)return;
  try{r.run();}catch(Exception e){done(phase+" · "+e.getClass().getSimpleName(),-1);}
 });}
 public void onConnectionStateChange(BluetoothGatt g,int s,int state){run(g,()->{
  hub.log("connection="+state+" status="+s);
  if(s!=0||state==0){done("Соединение GATT прервано · "+s,-1);return;}
  if(state==2){stage("Поиск сервисов");if(!g.discoverServices())done("Поиск сервисов отклонён",-1);}
 });}
 static UUID jbl(int n){return UUID.fromString("65786365-6c70-6f69-6e74-2e636f6d000"+n);}
 public void onServicesDiscovered(BluetoothGatt g,int s){run(g,()->{
  if(s!=0){done("Ошибка списка сервисов · "+s,-1);return;}
  StringBuilder b=new StringBuilder();
  for(BluetoothGattService service:g.getServices()){
   b.append("\nService ").append(service.getUuid());
   for(BluetoothGattCharacteristic ch:service.getCharacteristics())b.append("\n  ").append(ch.getUuid()).append(" props=").append(ch.getProperties());
  }
  hub.log(b.toString());
  BluetoothGattService svc=g.getService(jbl(0));
  if(mode==1&&svc!=null){
   BluetoothGattCharacteristic rx=svc.getCharacteristic(jbl(1));send=svc.getCharacteristic(jbl(2));
   BluetoothGattDescriptor desc=rx==null?null:rx.getDescriptor(Hub.uuid("2902"));
   if(desc!=null&&send!=null&&g.setCharacteristicNotification(rx,true)){
    stage("Подписка JBL");
    byte[] val=(rx.getProperties()&16)!=0?BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE:BluetoothGattDescriptor.ENABLE_INDICATION_VALUE;
    if(g.writeDescriptor(desc,val)==0)return;
   }
   hub.log("JBL subscription unavailable");
  }else if(mode==1)hub.log("JBL service missing");
  standard();
 });}
 void standard(){
  stage("Стандартный BLE");
  BluetoothGattService svc=current.getService(Hub.uuid("180f"));
  if(svc==null){done(triedJbl?"JBL · заряд не подтверждён, сохраните TXT":"Нет сервиса 180F · сохраните отчёт",-1);return;}
  BluetoothGattCharacteristic ch=svc.getCharacteristic(Hub.uuid("2a19"));
  if(ch==null)done("Нет характеристики 2A19",-1);
  else if(!current.readCharacteristic(ch))done("Чтение 2A19 отклонено",-1);
 }
 public void onDescriptorWrite(BluetoothGatt g,BluetoothGattDescriptor d,int s){run(g,()->{
  hub.log("CCCD status="+s);
  if(s!=0){standard();return;}
  stage("Запрос батареи JBL");triedJbl=true;
  int result=g.writeCharacteristic(send,P4.read(13),(send.getProperties()&4)!=0?1:2);
  hub.log("P4 GET 13");
  hub.h.postDelayed(()->run(g,()->{
   if(phase.equals("Запрос батареи JBL"))hub.log("P4 GET 4 status="+g.writeCharacteristic(send,P4.read(4),(send.getProperties()&4)!=0?1:2));
  }),2000);
  hub.log("JBL request status="+result);
  if(result!=0){standard();return;}
  hub.h.postDelayed(()->{if(hub.active==this&&phase.equals("Запрос батареи JBL")){hub.log("JBL no battery token");standard();}},5500);
 });}
 public void onCharacteristicWrite(BluetoothGatt g,BluetoothGattCharacteristic ch,int s){run(g,()->hub.log("write status="+s));}
 public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic ch,byte[] b){run(g,()->{
  if(!triedJbl||!ch.getUuid().equals(jbl(1)))return;
  int candidate=p4.accept(b);
  hub.log("RX "+p4.detail);
  if(candidate>=0){done("JBL Go 5",candidate);return;}
  if(P4.header(b))return;
  int v=decoder.add(b);hub.log("JBL bytes="+b.length+" frames="+decoder.frames);
  if(v>=0)done("JBL",v);
 });}
 public void onCharacteristicRead(BluetoothGatt g,BluetoothGattCharacteristic ch,byte[] b,int s){run(g,()->{
  int v=s==0&&b.length==1?b[0]&255:255;
  if(v<=100)done("BLE",v);else done("Ошибка 2A19 · "+s,-1);
 });}
}
