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
  shadowOf(car).setBluetoothClass(cls(0x540));value(GO,50,2,"JBL Go 5");value(MAX,70,5,"Apple BLE ≈");value(SONY,18,1,"Android");value(WATCH,42,190,"BLE");
  for(String id:new String[]{GO,MAX,SONY})hub.since.put(id,now-60*60000L);
  hub.changed();idle(50);last=c.get();return c;
 }
 BluetoothClass cls(int c){try{java.lang.reflect.Constructor<BluetoothClass> k=BluetoothClass.class.getDeclaredConstructor(int.class);k.setAccessible(true);return k.newInstance(c);}catch(Exception e){throw new RuntimeException(e);}}

 @Test @Config(qualifiers="ru-w390dp-h844dp-xxhdpi") public void screens(){
  ActivityController<Main> c=fill();Main m=c.get();String t=all(m.page);System.out.println(t);
  assertTrue(t.contains("Подключено 3 устройства"));assertTrue(t.contains("≈70%"));assertTrue(t.contains("Отключено, замер 3 ч назад"));assertFalse(t.contains(hub.name(Hub.PHONE)));
  shot(m,"main",390,844);
  hub.guesses.put(GO,new Hub.Guess(50,"JBL Go 5","x",false));hub.fail(MAX,"Рядом несколько AirPods Max, не могу понять, чей это заряд. Уберите вторые и повторите.",true);m.expanded=true;hub.changed();shot(m,"states",390,1100);
  m.tab=1;m.render();shot(m,"history",390,844);m.tab=2;m.render();shot(m,"settings",390,1100);
  hub.p.edit().putInt("theme",1).putBoolean("showPhone",true).commit();hub.phone();m.tab=0;hub.changed();assertTrue(all(m.page).contains(hub.name(Hub.PHONE)));shot(m,"amoled",390,1200);
 }
 @Test @Config(qualifiers="ru-w390dp-h844dp-xxhdpi",fontScale=1.6f) public void big(){fill();shot((Main)hubMain(),"bigfont",390,1000);}
 Main last;Activity hubMain(){return last;}
 @Test @Config(qualifiers="ru-w840dp-h900dp-xhdpi") public void fold(){Main m=fill().get();shot(m,"fold",840,900);}

 List<Widget.Item> demo(){return Arrays.asList(new Widget.Item(50,"50%","JBL Go 5","07:12",R.drawable.ic_speaker,false,true),new Widget.Item(70,"≈70%","AirPods Max","07:09",R.drawable.ic_headphones,false,false),new Widget.Item(18,"18%","WH-1000XM5","07:13",R.drawable.ic_headphones,false,false),new Widget.Item(42,"42%","Часы","04:10",R.drawable.ic_watch,true,false));}
 @Test @Config(qualifiers="ru-w390dp-h844dp-xxhdpi") public void widgetPictures(){
  save(Widget.draw(app,demo(),false,174,196,3,100,false),"p_rings");save(Widget.draw(app,demo(),true,174,196,3,100,false),"p_bars");save(Widget.draw(app,demo(),false,358,92,3,100,false),"p_wide");
  int[][] z={{174,92},{174,196},{264,196},{358,92},{358,196},{358,300},{130,60},{640,196}};
  for(int l=0;l<2;l++)for(int i=0;i<z.length;i++)save(Widget.draw(app,demo(),l==1,z[i][0],z[i][1],2,75,false),"w"+l+"_"+i);
  for(int n=0;n<4;n++)save(Widget.draw(app,demo().subList(0,n),n==3,174,196,2,20,false),"n"+n);
  save(Widget.draw(app,demo().subList(0,2),false,358,196,2,20,true),"n4");
 }
 @Test @Config(qualifiers="ru-w390dp-h844dp-xxhdpi") public void widgetSetup(){
  fill();ShadowAppWidgetManager sm=shadowOf(android.appwidget.AppWidgetManager.getInstance(app));
  int one=sm.createWidget(Widget.rings.class,R.layout.widget),two=sm.createWidget(Widget.bars.class,R.layout.widget);
  assertEquals(2,Widget.placed(app).size());assertEquals(90,Widget.alpha(hub,one));assertFalse(Widget.list(hub,one,0));assertTrue(Widget.list(hub,two,1));
  Setup st=Robolectric.buildActivity(Setup.class,new Intent().putExtra("appWidgetId",one)).setup().get();assertFalse(st.isFinishing());
  View v=((ViewGroup)st.findViewById(android.R.id.content)).getChildAt(0);int w=390*3,h=844*3;v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);c.drawColor(0xff101114);v.draw(c);save(b,"setup");
  click(v,"Список");assertTrue(Widget.list(hub,one,0));SeekBar k=find(v,SeekBar.class);k.setProgress(60);
  hub.p.edit().putInt("walpha"+one,40).commit();assertEquals(90,Widget.alpha(hub,two));last.tab=2;last.render();assertTrue(all(last.page).contains("Список, прозрачность 60%"));shot(last,"settings",390,1200);
  new Widget().onDeleted(app,new int[]{one});assertFalse(hub.p.contains("walpha"+one));
  assertTrue(Robolectric.buildActivity(Setup.class,new Intent().putExtra("appWidgetId",999)).create().get().isFinishing());
 }
 <T> T find(View v,Class<T> k){if(k.isInstance(v))return k.cast(v);if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){T t=find(((ViewGroup)v).getChildAt(i),k);if(t!=null)return t;}return null;}
 boolean click(View v,String s){if(v instanceof Button&&((Button)v).getText().toString().equals(s)){v.performClick();return true;}if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)if(click(((ViewGroup)v).getChildAt(i),s))return true;return false;}
 @Test @Config(qualifiers="ru-w390dp-h844dp-xxhdpi") public void charging(){
  BluetoothDevice d=dev(GO,"JBL Go 5");bond(d);shadowOf(d).setConnected(true);Main m=Robolectric.buildActivity(Main.class).setup().get();hub=m.hub;idle(1700);
  Probe p=jblReady(d);p.onCharacteristicChanged(g,rx(),MODEL);p.onCharacteristicChanged(g,rx(),level(128+70));idle(0);
  assertEquals(70,hub.value(GO));assertTrue(hub.charging(GO));assertTrue(all(m.page).contains("Заряжается"));shot(m,"charging",390,400);
  hub.ask(GO);p=jblReady(d);p.onCharacteristicChanged(g,rx(),MODEL);p.onCharacteristicChanged(g,rx(),level(70));idle(0);assertFalse(hub.charging(GO));
  hub.record(GO,70,Rules.JBL,true);acl(d,false,BluetoothDevice.TRANSPORT_BREDR);assertFalse("отключена",hub.charging(GO));
 }
 @Test public void upgradeFrom112(){
  app.getSharedPreferences("hub",0).edit().putString("name"+GO,"JBL Go 5").putString("alias"+GO,"Кухня").putInt("v"+GO,50).putLong("t"+GO,now-3600000).putString("source"+GO,"JBL Go 5").putString("log"+GO,(now-3600000)+",50;").putInt("theme",1).putInt("alpha",70).putBoolean("alerts",false).commit();
  BluetoothDevice d=dev(GO,"JBL Go 5");bond(d);Main m=Robolectric.buildActivity(Main.class).setup().get();hub=m.hub;idle(5000);
  assertEquals("Кухня",hub.name(GO));assertEquals(50,hub.value(GO));assertTrue(m.amoled());assertEquals(70,Widget.alpha(hub,7));assertTrue(all(m.page).contains("Отключено, замер 1 ч назад"));assertEquals(1,m.logged().size());
 }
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
  hub.confirm(GO,hub.guess(GO),true);assertEquals(64,hub.value(GO));assertEquals("",hub.error(GO));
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
 /** Часы имитации не идут вместе с таймерами, поэтому возраст задаётся явно. */
 Hub.Guess aged(int v,long ms){Hub.Guess g=new Hub.Guess(v,"JBL Go 5","x",true);try{java.lang.reflect.Field f=Hub.Guess.class.getDeclaredField("at");f.setAccessible(true);f.set(g,System.currentTimeMillis()-ms);}catch(Exception e){throw new RuntimeException(e);}hub.guesses.put(GO,g);return g;}
 void shift(String id,long ms){hub.p.edit().putLong("t"+id,hub.measured(id)-ms).commit();}
 boolean warned(){return shadowOf(app.getSystemService(NotificationManager.class)).getNotification(SONY,2)!=null;}
 Main open(){Main m=Robolectric.buildActivity(Main.class).setup().get();hub=m.hub;return m;}
 @Test public void oldQuestion(){
  BluetoothDevice d=dev(GO,"JBL Go 5");bond(d);shadowOf(d).setConnected(true);ActivityController<Main> c=Robolectric.buildActivity(Main.class).setup();hub=c.get().hub;idle(1700);
  // Ушли в приложение JBL на 3 минуты и вернулись: вопрос на месте, пишется время самого замера
  aged(50,180000);c.pause().stop();idle(180000);c.restart().start().resume();
  Hub.Guess g=hub.guess(GO);assertNotNull(g);hub.confirm(GO,g,true);assertEquals(50,hub.value(GO));assertTrue(hub.age(GO)>=170000);
  // Более свежий замер снимает вопрос, старая кнопка ничего не пишет
  g=aged(50,1000);hub.record(GO,35,Rules.JBL);assertNull(hub.guess(GO));hub.confirm(GO,g,true);assertEquals(35,hub.value(GO));
  aged(60,11*60000);shift(GO,20*60000);assertNull(hub.guess(GO));
 }
 @Test public void noBatteryIsNotRepeated(){
  BluetoothDevice d=dev(WATCH,"Mouse");shadowOf(d).setType(BluetoothDevice.DEVICE_TYPE_LE);bond(d);shadowOf(d).setConnected(true);open();idle(1700);
  assertNotNull(hub.active);hub.p.edit().putInt("ble"+WATCH,0).commit();hub.finished(hub.active,false);
  for(int i=0;i<180;i++){idle(60000);assertNull(hub.active);}
  hub.ask(WATCH);assertNotNull("вручную можно",hub.active);
 }
 @Test public void reconnectReadsAgain(){
  BluetoothDevice d=dev(GO,"JBL Go 5");bond(d);shadowOf(d).setConnected(true);open();idle(1000);hub.record(GO,70,Rules.JBL,true);assertTrue(hub.charging(GO));
  acl(d,false,1);assertFalse(hub.charging(GO));idle(90000);shift(GO,90000);acl(d,true,1);assertFalse("молния до нового замера",hub.charging(GO));idle(3000);assertNotNull("запрос сразу",hub.active);
 }
 @Test public void warningsStayUseful(){
  BluetoothDevice d=dev(SONY,"WH");bond(d);shadowOf(d).setConnected(true);ServiceController<Monitor> s=Robolectric.buildService(Monitor.class).create().startCommand(0,1);hub=s.get().hub;idle(5000);
  hub.record(SONY,24,"Android");idle(86400000);hub.record(SONY,4,"Android");assertTrue(warned());hub.record(SONY,4,"Android",true);assertFalse(warned());s.destroy();
 }
 @Test public void disconnectStopsManual(){
  BluetoothDevice d=dev(GO,"JBL Go 5");bond(d);shadowOf(d).setConnected(true);open();idle(5000);if(hub.active!=null)hub.finished(hub.active,true);hub.ask(GO);assertTrue(hub.active.manual);acl(d,false,1);assertNull(hub.active);
 }
 @Test public void noPermission(){
  shadowOf(app).denyPermissions("android.permission.BLUETOOTH_CONNECT","android.permission.BLUETOOTH_SCAN");
  Main m=Robolectric.buildActivity(Main.class).setup().get();idle(5000);assertTrue(all(m.page).contains("Нужен доступ"));
 }
}
