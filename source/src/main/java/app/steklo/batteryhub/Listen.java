package app.steklo.batteryhub;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.os.*;
import java.util.*;

/** Диагностика: слушает ответы JBL Go 5, пока владелец меняет настройки в приложении JBL. Ничего не меняет. */
final class Listen extends BluetoothGattCallback {
 static Listen active;
 static final StringBuilder out=new StringBuilder();
 static int frames;
 final Hub hub;final Handler h=new Handler(Looper.getMainLooper());
 private final Deque<BluetoothGattCharacteristic> subscribe=new ArrayDeque<>();
 private final Deque<Integer> ask=new ArrayDeque<>();
 private final List<BluetoothDevice> queue=new ArrayList<>();
 private BluetoothGatt gatt;private BluetoothLeScanner scanner;private int tries;
 private boolean found,begun;
 /** Поля эквалайзера колонка сама не сообщает: читаем их по кругу, в отчёт попадают только изменения. */
 private static final int[] WATCH={0x0e01,0x0e02};
 private int turn;
 private final Map<String,String> last=new HashMap<>();
 String state="Подключаюсь…";

 private Listen(Hub hub){this.hub=hub;}
 static void start(Hub hub){
  if(active!=null)return;
  if(hub.active!=null)hub.active.cancel();
  out.setLength(0);frames=0;active=new Listen(hub);active.line("START");active.connect();
 }
 static void stop(){
  Listen l=active;if(l==null)return;
  l.line("STOP");active=null;l.close();l.h.removeCallbacksAndMessages(null);l.hub.changed();
 }
 void line(String s){
  out.append(android.text.format.DateFormat.format("HH:mm:ss",System.currentTimeMillis())).append('.').append(String.format("%03d ",System.currentTimeMillis()%1000)).append(s).append('\n');
  if(out.length()>400000)out.delete(0,out.length()-400000);
 }
 private void state(String s){state=s;line(s);hub.changed();}
 private void close(){
  try{if(scanner!=null)scanner.stopScan(scan);}catch(Exception ignored){}scanner=null;
  if(gatt!=null){try{gatt.close();}catch(Exception ignored){}hub.owns(gatt.getDevice().getAddress(),false);}
  gatt=null;
 }
 /** Сначала уже открытые каналы (их держит приложение JBL), затем поиск. */
 private void connect(){
  if(active!=this)return;
  subscribe.clear();ask.clear();found=false;begun=false;
  if(queue.isEmpty()&&tries==0)try{
   for(BluetoothDevice d:hub.c.getSystemService(BluetoothManager.class).getConnectedDevices(BluetoothProfile.GATT))queue.add(d);
   line("open channels="+queue.size());
  }catch(Exception e){line("channels "+e.getClass().getSimpleName());}
  if(!queue.isEmpty()){open(queue.remove(0));return;}
  if(++tries>8){state("Колонка не найдена. Остановите и начните запись снова.");return;}
  state("Ищу колонку…");
  try{
   scanner=hub.adapter().getBluetoothLeScanner();
   List<ScanFilter> f=new ArrayList<>();
   f.add(new ScanFilter.Builder().setServiceData(new ParcelUuid(Hub.uuid("fddf")),new byte[]{104,33}).build());
   f.add(new ScanFilter.Builder().setManufacturerData(87,new byte[]{104,33}).build());
   scanner.startScan(f,new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(),scan);
   h.postDelayed(()->{if(active==this&&scanner!=null){close();h.postDelayed(this::connect,1500);}},10000);
  }catch(Exception e){line("scan "+e.getClass().getSimpleName());scanner=null;h.postDelayed(this::connect,3000);}
 }
 private final ScanCallback scan=new ScanCallback(){
  public void onScanResult(int type,ScanResult r){h.post(()->{if(active==Listen.this&&scanner!=null){close();open(r.getDevice());}});}
  public void onScanFailed(int code){h.post(()->line("scan error="+code));}
 };
 private void open(BluetoothDevice d){
  try{
   hub.owns(d.getAddress(),true);
   gatt=d.connectGatt(hub.c,false,this,BluetoothDevice.TRANSPORT_LE);BluetoothGatt g=gatt;
   h.postDelayed(()->{if(active==this&&gatt==g&&!found){line("no answer");close();connect();}},9000);
  }catch(Exception e){line("open "+e.getClass().getSimpleName());close();h.postDelayed(this::connect,3000);}
 }
 private void run(BluetoothGatt g,Runnable r){h.post(()->{
  if(active!=this||gatt!=g)return;
  try{r.run();}catch(Exception e){line("error "+e.getClass().getSimpleName());}
 });}
 public void onConnectionStateChange(BluetoothGatt g,int s,int now){run(g,()->{
  line("connection="+now+" status="+s);
  if(now==2&&s==0)g.discoverServices();
  else{close();state("Связь прервалась, подключаюсь снова…");tries=Math.min(tries,5);h.postDelayed(this::connect,2000);}
 });}
 public void onServicesDiscovered(BluetoothGatt g,int s){run(g,()->{
  BluetoothGattService main=g.getService(Probe.jbl(0));
  if(main==null){line("not JBL");close();connect();return;}
  found=true;
  for(BluetoothGattService v:g.getServices())if(v.getUuid().toString().startsWith("65786365-6c70-6f69-6e74-2e63"))
   for(BluetoothGattCharacteristic c:v.getCharacteristics())if((c.getProperties()&48)!=0)subscribe.add(c);
  // Просим длинные ответы целиком, если приложение JBL этого ещё не сделало
  if(!g.requestMtu(517))begin(g);else h.postDelayed(()->run(g,()->begin(g)),3000);
 });}
 public void onMtuChanged(BluetoothGatt g,int mtu,int s){run(g,()->{line("mtu="+mtu);begin(g);});}
 private void begin(BluetoothGatt g){if(!begun&&found){begun=true;next(g);}}
 private void next(BluetoothGatt g){
  BluetoothGattCharacteristic c=subscribe.poll();
  if(c==null){
   // Только чтение: заряд, модель, эквалайзер, сигналы, Auracast. Номера из открытых описаний протокола
   last.clear();Collections.addAll(ask,13,4,0x0d00,0x0d40,0x0e01,0x0e02,0x0c40,0x2004);state("Слушаю колонку. Перейдите в приложение JBL.");question(g);return;
  }
  BluetoothGattDescriptor d=c.getDescriptor(Hub.uuid("2902"));
  boolean ok=g.setCharacteristicNotification(c,true)&&d!=null&&g.writeDescriptor(d,(c.getProperties()&16)!=0?BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE:BluetoothGattDescriptor.ENABLE_INDICATION_VALUE)==0;
  line("subscribe "+channel(c)+" "+ok);
  if(!ok)next(g);
 }
 private static String channel(BluetoothGattCharacteristic c){return c.getService().getUuid().toString().contains("636f6d")?"com":"cnl";}
 public void onDescriptorWrite(BluetoothGatt g,BluetoothGattDescriptor d,int s){run(g,()->{line("ready status="+s);next(g);});}
 private void question(BluetoothGatt g){
  Integer first=ask.poll();boolean loop=first==null;int key=loop?WATCH[turn++%WATCH.length]:first;
  BluetoothGattService v=g.getService(Probe.jbl(0));BluetoothGattCharacteristic c=v==null?null:v.getCharacteristic(Probe.jbl(2));
  if(c!=null){int rc=g.writeCharacteristic(c,new byte[]{0,(byte)221,1,0,1,0,2,0,(byte)(key&255),(byte)(key>>8)},(c.getProperties()&4)!=0?1:2);if(!loop||rc!=0)line(String.format("GET %04x status=%d",key,rc));}
  h.postDelayed(()->run(g,()->question(g)),loop?1500:900);
 }
 public void onCharacteristicChanged(BluetoothGatt g,BluetoothGattCharacteristic c,byte[] value){
  byte[] b=value.clone();String from=channel(c);
  run(g,()->{
   frames++;List<byte[]> macs=new ArrayList<>();macs.add(mac(g.getDevice().getAddress()));
   for(String id:hub.devices.keySet())macs.add(mac(id));
   String text=Frames.text(b,macs.toArray(new byte[0][]));
   // Повторный одинаковый ответ на чтение не пишем
   if(text.startsWith("cmd=1 ")){int bar=text.indexOf('(');String k=bar<0?text.substring(0,Math.min(24,text.length())):text.substring(0,bar);if(text.equals(last.put(k,text)))return;}
   line(from+" "+text);
   if(frames%5==1)hub.changed();
  });
 }
 private static byte[] mac(String s){String[] p=s.split(":");byte[] b=new byte[6];if(p.length!=6)return null;for(int i=0;i<6;i++)b[i]=(byte)Integer.parseInt(p[i],16);return b;}
}
