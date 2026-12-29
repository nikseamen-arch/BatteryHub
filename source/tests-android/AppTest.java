package app.steklo.batteryhub;
import static org.junit.Assert.*;
import static org.robolectric.Shadows.shadowOf;
import android.app.*;import android.bluetooth.*;import android.bluetooth.le.*;import android.content.*;import android.graphics.*;import android.os.*;import android.view.*;import android.widget.*;
import java.util.*;import java.util.concurrent.TimeUnit;
import org.junit.*;import org.junit.runner.RunWith;import org.robolectric.*;import org.robolectric.annotation.*;import org.robolectric.shadows.*;import org.robolectric.android.controller.*;
@RunWith(RobolectricTestRunner.class) @Config(sdk=34) @GraphicsMode(GraphicsMode.Mode.NATIVE) @LooperMode(LooperMode.Mode.PAUSED)
public class AppTest {
 static final String GO="AA:00:00:00:00:01",MAX="AA:00:00:00:00:02",SONY="AA:00:00:00:00:03",WATCH="AA:00:00:00:00:04",CAR="AA:00:00:00:00:05";
 Application app;BluetoothAdapter a;Hub hub;long now;
 BluetoothDevice dev(String mac,String name){BluetoothDevice d=a.getRemoteDevice(mac);ShadowBluetoothDevice s=shadowOf(d);s.setName(name);s.setBondState(BluetoothDevice.BOND_BONDED);return d;}
 void idle(long ms){shadowOf(Looper.getMainLooper()).idleFor(ms,TimeUnit.MILLISECONDS);}
 @Before public void up(){
  app=RuntimeEnvironment.getApplication();Hub.instance=null;Monitor.self=null;
  shadowOf(app).grantPermissions("android.permission.BLUETOOTH_CONNECT","android.permission.BLUETOOTH_SCAN","android.permission.POST_NOTIFICATIONS");
  a=app.getSystemService(BluetoothManager.class).getAdapter();shadowOf(a).setEnabled(true);shadowOf(a).setState(BluetoothAdapter.STATE_ON);
  now=System.currentTimeMillis();
 }
 void bond(BluetoothDevice... d){shadowOf(a).setBondedDevices(new LinkedHashSet<>(Arrays.asList(d)));}
 void acl(BluetoothDevice d,boolean on,int transport){Intent i=new Intent(on?BluetoothDevice.ACTION_ACL_CONNECTED:BluetoothDevice.ACTION_ACL_DISCONNECTED).putExtra(BluetoothDevice.EXTRA_DEVICE,d).putExtra(BluetoothDevice.EXTRA_TRANSPORT,transport);shadowOf(d).setConnected(on);hub.onReceive(app,i);}
 void value(String id,int v,long minutes,String source){app.getSharedPreferences("hub",0).edit().putInt("v"+id,v).putLong("t"+id,now-minutes*60000).putString("source"+id,source).putString("log"+id,(now-minutes*60000)+","+v+";"+(now-90*60000)+","+Math.min(100,v+9)+";").commit();}
 String all(View v){StringBuilder b=new StringBuilder();if(v instanceof TextView)b.append(((TextView)v).getText()).append('\n');if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)b.append(all(((ViewGroup)v).getChildAt(i)));return b.toString();}
 void shot(Main m,String name,int wdp,int hdp){
  float den=m.getResources().getDisplayMetrics().density;int w=(int)(wdp*den),h=(int)(hdp*den);View v=((ViewGroup)m.findViewById(android.R.id.content)).getChildAt(0);
  v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);
  Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);c.drawColor(m.amoled()?0xff000000:0xff101114);v.draw(c);save(b,name);
 }
 static void save(Bitmap b,String n){try(java.io.FileOutputStream o=new java.io.FileOutputStream("shots/"+n+".png")){b.compress(Bitmap.CompressFormat.PNG,100,o);}catch(Exception e){throw new RuntimeException(e);}}
 ActivityController<Main> fill(){
  BluetoothDevice go=dev(GO,"JBL Go 5"),max=dev(MAX,"AirPods Max"),sony=dev(SONY,"WH-1000XM5"),watch=dev(WATCH,"Часы"),car=dev(CAR,"Автомобиль");
  bond(go,max,sony,watch,car);
  for(BluetoothDevice d:new BluetoothDevice[]{go,max,sony})shadowOf(d).setConnected(true);
  shadowOf(watch).setBluetoothClass(cls(0x704));shadowOf(sony).setBluetoothClass(cls(0x404));
  ActivityController<Main> c=Robolectric.buildActivity(Main.class).setup();hub=c.get().hub;idle(100);
  value(GO,50,2,"JBL Go 5");value(MAX,70,5,"Apple BLE ≈");value(SONY,18,1,"Android");value(WATCH,42,190,"BLE");
  for(String id:new String[]{GO,MAX,SONY})hub.since.put(id,now-60*60000L);
  hub.changed();idle(50);last=c.get();return c;
 }
 BluetoothClass cls(int c){try{java.lang.reflect.Constructor<BluetoothClass> k=BluetoothClass.class.getDeclaredConstructor(int.class);k.setAccessible(true);return k.newInstance(c);}catch(Exception e){throw new RuntimeException(e);}}

 @Test @Config(qualifiers="ru-w390dp-h844dp-xxhdpi") public void screens(){
  ActivityController<Main> c=fill();Main m=c.get();String t=all(m.page);System.out.println(t);
  assertTrue(t.contains("Подключено 3 устройства"));assertTrue(t.contains("≈70%"));assertTrue(t.contains("Отключено, замер 3 ч назад"));assertFalse(t.contains(hub.name(Hub.PHONE)));
  shot(m,"main",390,844);
  for(int k=0;k<3;k++)save(Widget.draw(hub,k),"widget"+k);
  hub.guesses.put(GO,new Hub.Guess(50,"JBL Go 5","x"));hub.fail(MAX,"Рядом несколько AirPods Max, не могу понять, чей это заряд. Уберите вторые и повторите.",true);m.expanded=true;hub.changed();shot(m,"states",390,1100);
  m.tab=1;m.render();shot(m,"history",390,844);m.tab=2;m.render();shot(m,"settings",390,1100);
  hub.p.edit().putInt("theme",1).putBoolean("showPhone",true).commit();hub.phone();m.tab=0;hub.changed();assertTrue(all(m.page).contains(hub.name(Hub.PHONE)));shot(m,"amoled",390,1200);
 }
 @Test @Config(qualifiers="ru-w390dp-h844dp-xxhdpi",fontScale=1.6f) public void big(){fill();shot((Main)hubMain(),"bigfont",390,1000);}
 Main last;Activity hubMain(){return last;}
 @Test @Config(qualifiers="ru-w840dp-h900dp-xhdpi") public void fold(){Main m=fill().get();shot(m,"fold",840,900);}

 @Test public void leCloseKeepsAudio(){
  BluetoothDevice d=dev(SONY,"WH");bond(d);shadowOf(d).setConnected(true);
  Main m=Robolectric.buildActivity(Main.class).setup().get();hub=m.hub;idle(5000);
  assertEquals(Links.ON,hub.link(SONY));acl(d,true,BluetoothDevice.TRANSPORT_LE);acl(d,false,BluetoothDevice.TRANSPORT_LE);
  shadowOf(d).setConnected(true);hub.scan();idle(5000);assertEquals(Links.ON,hub.link(SONY));
  acl(d,false,BluetoothDevice.TRANSPORT_BREDR);assertEquals(Links.OFF,hub.link(SONY));
 }
 @Test public void missedDisconnect(){
  BluetoothDevice d=dev(SONY,"WH");bond(d);shadowOf(d).setConnected(true);
  hub=Robolectric.buildActivity(Main.class).setup().get().hub;idle(5000);assertEquals(Links.ON,hub.link(SONY));
  shadowOf(d).setConnected(false);hub.scan();idle(5000);assertNotEquals(Links.ON,hub.link(SONY));
 }
 void services(BluetoothGatt g,boolean jbl,boolean std){
  List<BluetoothGattService> l=new ArrayList<>();
  if(jbl){BluetoothGattService s=new BluetoothGattService(Probe.jbl(0),0);BluetoothGattCharacteristic rx=new BluetoothGattCharacteristic(Probe.jbl(1),16,1),tx=new BluetoothGattCharacteristic(Probe.jbl(2),4,16);rx.addDescriptor(new BluetoothGattDescriptor(Hub.uuid("2902"),17));s.addCharacteristic(rx);s.addCharacteristic(tx);l.add(s);}
  if(std){BluetoothGattService s=new BluetoothGattService(Hub.uuid("180f"),0);s.addCharacteristic(new BluetoothGattCharacteristic(Hub.uuid("2a19"),2,1));l.add(s);}
  for(BluetoothGattService s:l)shadowOf(g).addDiscoverableService(s);
 }
 static byte[] b(int... x){byte[] r=new byte[x.length];for(int i=0;i<r.length;i++)r[i]=(byte)x[i];return r;}
 static final byte[] MODEL=b(0,221,1,0,1,0,8,0,0,0,4,0,2,0,104,33);static byte[] level(int v){return b(0,221,1,0,1,0,7,0,0,0,13,0,1,0,v);}
 BluetoothGattCharacteristic rx(){return new BluetoothGattCharacteristic(Probe.jbl(1),16,1);}
 Probe jblReady(BluetoothDevice d){
  Probe p=hub.active;assertNotNull(p);idle(6100);
  List<BluetoothGatt> gs=shadowOf(d).getBluetoothGatts();assertFalse("gatt",gs.isEmpty());BluetoothGatt g=gs.get(gs.size()-1);
  try{java.lang.reflect.Field w=Probe.class.getDeclaredField("waitingJbl");w.setAccessible(true);w.set(p,true);}catch(Exception e){throw new RuntimeException(e);}
  this.g=g;return p;
 }
 BluetoothGatt g;
 @Test public void jblReadAndLateFrames(){
  BluetoothDevice d=dev(GO,"JBL Go 5");bond(d);shadowOf(d).setConnected(true);
  hub=Robolectric.buildActivity(Main.class).setup().get().hub;idle(1700);
  Probe p=jblReady(d);
  p.onCharacteristicChanged(g,rx(),level(50));idle(0);assertEquals(-1,hub.value(GO));
  p.onCharacteristicChanged(g,rx(),MODEL);idle(0);assertEquals(50,hub.value(GO));assertNull(hub.active);
  p.onCharacteristicChanged(g,rx(),level(99));idle(0);assertEquals(50,hub.value(GO));
  idle(4*60000);assertNull(hub.active);idle(70000);assertNotNull("автоопрос через 5 минут",hub.active);
  shadowOf(a).setState(BluetoothAdapter.STATE_OFF);shadowOf(a).setEnabled(false);hub.scan();assertNull(hub.active);assertEquals(50,hub.value(GO));idle(3600000);assertNull(hub.active);
  System.out.println(hub.p.getString("report",""));assertFalse(hub.p.getString("report","").contains("AA:00"));
 }
 void hit(String mac){try{java.lang.reflect.Field f=Probe.class.getDeclaredField("hits");f.setAccessible(true);((Map)f.get(hub.active)).put(mac,a.getRemoteDevice(mac));}catch(Exception e){throw new RuntimeException(e);}}
 @Test public void neighbours(){
  BluetoothDevice d=dev(GO,"JBL Go 5");bond(d);shadowOf(d).setConnected(true);
  Main m=Robolectric.buildActivity(Main.class).setup().get();hub=m.hub;idle(1700);
  hit("11:00:00:00:00:01");hit("11:00:00:00:00:02");idle(6100);
  assertNull(hub.active);assertTrue(all(m.page).contains("Рядом несколько колонок"));assertEquals(-1,hub.value(GO));
  hub.ask(GO);assertTrue(hub.active.manual);hit("11:00:00:00:00:01");
  Probe p=jblReady(a.getRemoteDevice("11:00:00:00:00:01"));p.onCharacteristicChanged(g,rx(),MODEL);p.onCharacteristicChanged(g,rx(),level(64));idle(0);
  assertEquals(-1,hub.value(GO));assertTrue(all(m.page).contains("заряд 64%"));
  hub.confirm(GO,true);assertEquals(64,hub.value(GO));assertEquals("",hub.error(GO));
 }
 @Test public void stopEndsBackground(){
  BluetoothDevice d=dev(GO,"JBL Go 5");bond(d);shadowOf(d).setConnected(true);
  ActivityController<Main> c=Robolectric.buildActivity(Main.class).setup();hub=c.get().hub;idle(1700);assertNotNull(hub.active);
  c.pause().stop();assertNull(hub.active);idle(3600000);assertNull(hub.active);assertFalse(hub.registered);
  c.restart().start().resume();idle(1700);assertNotNull(hub.active);
 }
 @Test public void classicIsNotProbed(){
  BluetoothDevice d=dev(SONY,"WH");bond(d);shadowOf(d).setConnected(true);
  hub=Robolectric.buildActivity(Main.class).setup().get().hub;idle(60000);assertTrue(shadowOf(d).getBluetoothGatts().isEmpty());
  hub.onReceive(app,new Intent(Hub.LEVEL).putExtra(BluetoothDevice.EXTRA_DEVICE,d).putExtra("android.bluetooth.device.extra.BATTERY_LEVEL",80));assertEquals(80,hub.value(SONY));
 }
 @Test public void alertsAndService(){
  BluetoothDevice d=dev(SONY,"WH");bond(d);shadowOf(d).setConnected(true);
  ServiceController<Monitor> s=Robolectric.buildService(Monitor.class).create().startCommand(0,1);hub=s.get().hub;idle(5000);
  ShadowNotificationManager n=shadowOf(app.getSystemService(NotificationManager.class));
  for(int v:new int[]{30,21,20,21,20})hub.record(SONY,v,"Android");assertNotNull(n.getNotification(SONY,2));
  app.getSystemService(NotificationManager.class).cancel(SONY,2);hub.record(SONY,21,"Android");hub.record(SONY,20,"Android");assertNull(n.getNotification(SONY,2));
  hub.record(SONY,9,"Android");assertNotNull(n.getNotification(SONY,2));
  hub.record(Hub.PHONE,3,"Android");assertEquals(-1,hub.value(Hub.PHONE));s.destroy();assertFalse(hub.registered);
 }
 @Test public void quietAutoFailure(){
  BluetoothDevice d=dev(GO,"JBL Go 5");bond(d);shadowOf(d).setConnected(true);hub=Robolectric.buildActivity(Main.class).setup().get().hub;
  hub.record(GO,60,Rules.JBL);hub.p.edit().putLong("t"+GO,System.currentTimeMillis()-60000).commit();hub.fail(GO,"нет ответа",false);
  assertEquals("",hub.error(GO));hub.fail(GO,"нет ответа",true);assertEquals("нет ответа",hub.error(GO));assertEquals(60,hub.value(GO));
 }
 @Test public void renamedSpeakerKeepsModel(){
  BluetoothDevice d=dev(GO,"JBL Go 5");bond(d);hub=Robolectric.buildActivity(Main.class).setup().get().hub;shadowOf(d).setName("Кухня");hub.scan();
  assertEquals("Кухня",hub.name(GO));assertEquals(1,Probe.kind(hub,GO));
 }
 @Test public void noPermission(){
  shadowOf(app).denyPermissions("android.permission.BLUETOOTH_CONNECT","android.permission.BLUETOOTH_SCAN");
  Main m=Robolectric.buildActivity(Main.class).setup().get();idle(5000);assertTrue(all(m.page).contains("Нужен доступ"));
 }
}
