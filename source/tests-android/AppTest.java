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
  assertTrue(t.contains("Подключено 3 устройства"));assertTrue(t.contains("≈70%"));assertFalse("неподключённые свёрнуты",t.contains("Часы"));assertTrue(t.contains("Сопряжённые  ·  2"));assertFalse(t.contains(hub.name(Hub.PHONE)));
  shot(m,"main",390,844);m.expanded=true;m.render();t=all(m.page);assertTrue(t.contains("Часы")&&t.contains("Последний замер 3 ч назад")&&t.contains("Заряд неизвестен"));shot(m,"others",390,844);
  // Одна кнопка обновления ставит в очередь всё подключённое
  View all=byText(m.page,"Обновить заряд всех устройств");assertNotNull(all);all.performClick();for(String id:new String[]{GO,MAX})assertTrue(id,m.busy(id));assertFalse("заряд приходит от Android",m.busy(SONY));assertFalse(m.busy(WATCH));if(hub.active!=null)hub.active.cancel();hub.polls.clear();
  hub.guesses.put(GO,new Hub.Guess(50,"JBL Go 5","x",false));hub.fail(MAX,"Рядом несколько AirPods Max, не могу понять, чей это заряд. Уберите вторые и повторите.",true);m.expanded=true;hub.changed();shot(m,"states",390,1100);
  m.tab=1;m.render();shot(m,"settings",390,1100);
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
  hub.p.edit().putInt("walpha"+one,40).commit();assertEquals(90,Widget.alpha(hub,two));last.tab=1;last.render();assertTrue(all(last.page).contains("прозрачность 60%"));shot(last,"settings",390,1200);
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
  assertEquals("Кухня",hub.name(GO));assertEquals(50,hub.value(GO));assertTrue(m.amoled());assertEquals(70,Widget.alpha(hub,7));assertTrue(all(m.page).contains("Последний замер 1 ч назад"));assertEquals(1,hub.past().size());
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
 /** Имитация не знает новых вызовов Android 13, дополняем её. */
 @Implements(BluetoothGatt.class) public static class Gatt extends ShadowBluetoothGatt{
  byte[] last;@RealObject BluetoothGatt me;
  @Implementation protected boolean requestMtu(int n){getGattCallback().onMtuChanged(me,256,0);return true;}
  @Implementation protected boolean setCharacteristicNotification(BluetoothGattCharacteristic c,boolean on){return true;}
  @Implementation protected int writeDescriptor(BluetoothGattDescriptor d,byte[] v){getGattCallback().onDescriptorWrite(me,d,0);return 0;}
  @Implementation protected int writeCharacteristic(BluetoothGattCharacteristic c,byte[] v,int type){last=v;return 0;}
 }
 // Поддельная Go 5: отвечает на команды так, как настоящая в записи владельца
 Map<Integer,Integer> box=new LinkedHashMap<>();boolean stubborn;int sets;byte[] lastW;BluetoothGatt sg;
 void answer(){
  if(hub.speaker==null||sg==null)return;byte[] w=((Gatt)org.robolectric.shadow.api.Shadow.extract(sg)).last;if(w==null||w==lastW)return;lastW=w;
  Speaker s=hub.speaker;int cmd=P4.word(w,2),f=P4.word(w,8);
  if(cmd==1){
   if(f==4)s.onCharacteristicChanged(sg,rx(),MODEL);else if(f==13)s.onCharacteristicChanged(sg,rx(),level(100));
   else if(f==P4.FILTERS){byte[] y=Arrays.copyOf(b(0,221,1,0,1,0,147,0,0,0,0x7e,14,141,0),155);System.arraycopy(eqOf(box.get(0x0e01)),0,y,14,141);s.onCharacteristicChanged(sg,rx(),y);}
   else if(box.containsKey(f))s.onCharacteristicChanged(sg,rx(),frame(1,f,box.get(f)));
  }else if(f==P4.FILTERS){sets++;s.onCharacteristicChanged(sg,rx(),b(0,221,2,0,1,0,2,0,0,0));
  }else if(f==P4.SET_FILTERS){sets++;assertEquals(153,w.length);byte[] x=Arrays.copyOfRange(w,12,153);assertTrue(Arrays.equals(eqOf(x[0]&255),x));s.onCharacteristicChanged(sg,rx(),b(0,221,2,0,1,0,2,0,0,0));if(!stubborn){box.put(0x0e01,x[0]&255);note(x[0]&255);}
  }else{sets++;int v=w[12]&255;assertTrue(P4.allowed(f,v));s.onCharacteristicChanged(sg,rx(),b(0,221,2,0,1,0,2,0,0,0));if(!stubborn){box.put(f,v);s.onCharacteristicChanged(sg,rx(),frame(3,f,v));}}
 }
 static byte[] eqOf(int style){byte[] x=new byte[141];x[0]=(byte)style;for(int i=1;i<141;i++)x[i]=(byte)(style*7+i*31);return x;}
 void note(int style){byte[] x=eqOf(style),y=Arrays.copyOf(b(0,221,3,0,1,0,147,0,0,0,0x7e,14,141,0),155);System.arraycopy(x,0,y,14,141);hub.speaker.onCharacteristicChanged(sg,rx(),y);}
 static byte[] frame(int cmd,int f,int v){return b(0,221,cmd,0,1,0,7,0,0,0,f&255,f>>8,1,0,v);}
 void live(int ms){for(int i=0;i<ms;i+=50){idle(50);if(hub.speaker!=null&&sg!=null)answer();}}
 Remote control(String bind){
  BluetoothDevice d=dev(GO,"JBL Go 5");bond(d);shadowOf(d).setConnected(true);open();idle(1000);if(hub.active!=null)hub.active.cancel();
  hub.p.edit().putBoolean("remote",true).putString("bind"+GO,bind).commit();box.put(0x0d00,0x80);box.put(0x0d40,0x89);box.put(0x2006,0);box.put(0x0e01,0x80);
  Remote r=Robolectric.buildActivity(Remote.class,new Intent().putExtra("id",GO)).setup().get();
  try{java.lang.reflect.Field f=Speaker.class.getDeclaredField("hits");f.setAccessible(true);((Map)f.get(hub.speaker)).put("11:00:00:00:00:01",a.getRemoteDevice("11:00:00:00:00:01"));}catch(Exception e){throw new RuntimeException(e);}
  idle(bind.equals("11:00:00:00:00:01")?2600:6600);List<BluetoothGatt> gs=shadowOf(a.getRemoteDevice("11:00:00:00:00:01")).getBluetoothGatts();sg=gs.get(gs.size()-1);
  BluetoothGattService v=new BluetoothGattService(Probe.jbl(0),0);BluetoothGattCharacteristic rx=rx(),tx=new BluetoothGattCharacteristic(Probe.jbl(2),12,16);rx.addDescriptor(new BluetoothGattDescriptor(Hub.uuid("2902"),17));v.addCharacteristic(rx);v.addCharacteristic(tx);
  shadowOf(sg).addDiscoverableService(v);shadowOf(sg).notifyConnection("11:00:00:00:00:01");live(4000);return r;
 }
 void press(View v,String s){View t=find(v,s);assertNotNull(s,t);while(!t.isClickable())t=(View)t.getParent();assertTrue(s,t.isEnabled());t.performClick();}
 View find(View v,String s){if(v instanceof TextView&&((TextView)v).getText().toString().equals(s))return v;if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){View t=find(((ViewGroup)v).getChildAt(i),s);if(t!=null)return t;}return null;}
 void shot(Remote m,String name){float den=m.getResources().getDisplayMetrics().density;int w=(int)(390*den),h=(int)(844*den);View v=((ViewGroup)m.findViewById(android.R.id.content)).getChildAt(0);v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);c.drawColor(0xff101114);v.draw(c);save(b,name);}
 @Test @Config(qualifiers="ru-w390dp-h844dp-xxhdpi",shadows=AppTest.Gatt.class) public void controlWorks(){
  Remote r=control("11:00:00:00:00:01");Speaker s=hub.speaker;System.out.println(hub.p.getString("report",""));
  assertEquals(s.note,Speaker.READY,s.state);assertEquals(0,sets);assertEquals(100,hub.value(GO));shot(r,"control");
  press(r.page,"Заморозка");live(1500);assertEquals(0x8c,(int)box.get(0x0d40));assertEquals(1,sets);assertEquals("Колонка приняла",s.note);
  s.set(P4.LIGHT,0);live(1500);assertEquals(0,(int)box.get(0x0d00));s.set(P4.EFFECT,0x8a);s.set(P4.STYLE,0x82);live(1000);assertEquals(2,sets);
  s.set(P4.BOOST,1);live(1500);assertEquals(1,(int)box.get(0x2006));shot(r,"control2");press(r.page,"Вернуть как было");live(5000);
  assertEquals("{3328=128, 3392=137, 8198=0, 3585=128}",box.toString());assertFalse(s.changed());assertFalse(s.refused);
  stubborn=true;s.set(P4.EFFECT,0x88);live(4000);assertTrue(s.refused);assertEquals(Speaker.READY,s.state);assertEquals(0x89,(int)s.values.get(P4.EFFECT));shot(r,"control3");
  stubborn=false;s.onConnectionStateChange(sg,8,0);idle(100);assertEquals("Восстанавливаю связь…",s.note);assertEquals(0x89,(int)s.values.get(P4.EFFECT));for(int i=0;i<120;i++){idle(100);feed();answer();}assertEquals(Speaker.READY,s.state);
  shadowOf(a).setState(BluetoothAdapter.STATE_OFF);shadowOf(a).setEnabled(false);hub.scan();assertEquals(Speaker.FAILED,s.state);shot(r,"control4");
 }
 @Test @Config(qualifiers="ru-w390dp-h844dp-xxhdpi",shadows=AppTest.Gatt.class) public void equalizer(){
  ServiceController<Monitor> m=Robolectric.buildService(Monitor.class).create().startCommand(0,1);hub=m.get().hub;
  BluetoothDevice d=dev(GO,"JBL Go 5");bond(d);ActivityController<Remote> c;Remote r=control("11:00:00:00:00:01");Speaker s=hub.speaker;
  s.style(0x82);live(500);assertEquals("без записи не отправляем",0,sets);shot(r,"eq0");
  // Канал приложения JBL открыт: подключаемся к нему и получаем уведомления
  BluetoothDevice jbl=a.getRemoteDevice("11:00:00:00:00:01");shadowOf(app.getSystemService(BluetoothManager.class)).addDevice(BluetoothProfile.GATT,BluetoothProfile.STATE_CONNECTED,jbl);
  press(r.page,"Записать стили");assertTrue(s.recording);r.onStop();assertNotNull("экран закрыт, запись идёт",hub.speaker);
  for(int i=0;i<80;i++){idle(100);feed();answer();}assertEquals(Speaker.READY,s.state);assertTrue(hub.p.getString("report",""),hub.p.getString("report","").contains("shared=true"));
  for(int k:new int[]{0x02,0x82}){box.put(0x0e01,k);note(k);live(2000);}
  // Уведомления нет: стиль замечен чтением, данные получены запросом
  for(int k:new int[]{0x85,0x80}){box.put(0x0e01,k);live(7000);}
  assertEquals(4,s.styles.size());for(int k:P4.STYLES)assertTrue(Arrays.equals(eqOf(k),Speaker.saved(hub,GO,k)));
  String n=shadowOf(shadowOf(app.getSystemService(NotificationManager.class)).getNotification(1)).getContentText().toString();assertTrue(n,n.contains("4 из 4"));
  r.onStart();r.render();press(r.page,"Закончить запись");for(int i=0;i<80;i++){idle(100);feed();answer();}assertEquals(Speaker.READY,s.state);shot(r,"eq1");press(r.page,"Vocal");live(2500);assertEquals(2,(int)box.get(0x0e01));assertEquals(1,sets);assertEquals("Колонка приняла",s.note);assertTrue(s.changed());
  press(r.page,"Вернуть как было");live(3000);assertEquals(0x80,(int)box.get(0x0e01));assertFalse(s.changed());m.destroy();
 }
 @Test @Config(shadows=AppTest.Gatt.class) public void controlOnlyConfirmed(){
  Remote r=control("");assertEquals(Speaker.UNKNOWN,hub.speaker.state);assertEquals(0,sets);assertNotNull(hub.guess(GO));hub.speaker.set(P4.LIGHT,0);live(1000);assertEquals(0,sets);
 }
 /** Каждая строка настроек меняет свою настройку и показывает новое положение. */
 @Test @Config(qualifiers="ru-w390dp-h844dp-xxhdpi") public void settingsRows(){
  Main m=fill().get();m.tab=1;m.render();
  String[][] rows={{"Автообновление заряда","auto","1"},{"Предупреждения о низком заряде","alerts","1"},{"Управление устройствами","remote","0"},{"Заряд телефона","showPhone","0"},{"Сопряжённые устройства","paired","1"}};
  for(String[] r:rows)for(int k=0;k<2;k++){
   boolean was=hub.p.getBoolean(r[1],r[2].equals("1"));press(m.page,r[0]);idle(50);assertEquals(r[0],!was,hub.p.getBoolean(r[1],was));
   View row=find(m.page,r[0]);while(!row.isClickable())row=(View)row.getParent();assertEquals(r[0],!was,((Switch)((ViewGroup)row).getChildAt(((ViewGroup)row).getChildCount()-1)).isChecked());
  }
  hub.p.edit().putBoolean("monitor",true).commit();m.drawn="";m.render();assertTrue(all(m.page).contains("ждёт подключения"));press(m.page,"Фоновый мониторинг");assertFalse(hub.p.getBoolean("monitor",true));
  boolean dark=m.amoled();press(m.page,"Тема");assertEquals(!dark,m.amoled());shot(m,"settings16",390,1010);
 }
 @Test @Config(qualifiers="ru-w840dp-h700dp-xhdpi") public void settingsWide(){Main m=fill().get();m.tab=1;m.render();assertTrue(m.wide());assertTrue(all(m.page).contains("Диагностика"));shot(m,"settings16_fold",840,700);}
 /** Подтверждена другая колонка, рядом слышен незнакомый адрес: ничего не отправляем. */
 @Test @Config(shadows=AppTest.Gatt.class) public void strangerIsNotControlled(){
  dev(GO,"JBL Go 5");open();hub.record(GO,88,Rules.JBL);Remote r=control("11:00:00:00:00:99");
  assertEquals(Speaker.UNKNOWN,hub.speaker.state);assertNotNull(hub.guess(GO));hub.speaker.set(P4.LIGHT,0);hub.speaker.style(0x82);live(1000);assertEquals(0,sets);
 }
 /** Управление перешло к другому экрану: кнопки старого ничего не отправляют, и закрытие старого не рвёт новый сеанс. */
 @Test @Config(shadows=AppTest.Gatt.class) public void staleScreen(){
  Remote old=control("11:00:00:00:00:01");Speaker s=hub.speaker;View light=find(old.page,"Заморозка");assertNotNull(light);
  Remote next=Robolectric.buildActivity(Remote.class,new Intent().putExtra("id",GO)).setup().get();assertSame(s,hub.speaker);
  View t=light;while(!t.isClickable())t=(View)t.getParent();t.performClick();live(1500);assertEquals(0,sets);
  old.onStop();assertSame(s,hub.speaker);press(next.page,"Заморозка");live(1500);assertEquals(1,sets);
 }
 /** Управление выключили или колонка отключилась между нажатием и отправкой. */
 @Test @Config(shadows=AppTest.Gatt.class) public void lastCheckBeforeWrite(){
  control("11:00:00:00:00:01");Speaker s=hub.speaker;hub.p.edit().putBoolean("remote",false).commit();s.set(P4.LIGHT,0);live(500);assertEquals(0,sets);
 }
 @Test @Config(shadows=AppTest.Gatt.class) public void controlEndsWithLink(){
  control("11:00:00:00:00:01");Speaker s=hub.speaker;BluetoothDevice d=a.getRemoteDevice(GO);shadowOf(d).setConnected(false);acl(d,false,1);idle(200);
  assertEquals(Speaker.FAILED,s.state);s.set(P4.LIGHT,0);live(500);assertEquals(0,sets);
 }
 /** Без службы запись не остаётся в фоне, а забытая заканчивается сама. */
 @Test @Config(shadows=AppTest.Gatt.class) public void recordingEnds(){
  Remote r=control("11:00:00:00:00:01");Speaker s=hub.speaker;assertNull(Monitor.self);s.record(true);r.onStop();assertNull(hub.speaker);
  r.onStart();idle(100);s=hub.speaker;assertNotNull(s);s.record(true);assertTrue(s.recording);for(int i=0;i<160&&s.recording;i++){idle(6000);feed();answer();}assertFalse(s.recording);
 }
 /** Стили одной колонки не отправляются другой. Старая запись без указания колонки годится, пока Go 5 одна. */
 @Test public void stylesBelongToSpeaker(){
  BluetoothDevice d=dev(GO,"JBL Go 5");bond(d);open();StringBuilder x=new StringBuilder();for(byte b:eqOf(0x82))x.append(String.format("%02x",b));
  hub.p.edit().putString("eq130",x.toString()).commit();assertNotNull(Speaker.saved(hub,GO,0x82));
  hub.remember(dev("22:00:00:00:00:02","JBL Go 5"));assertNull(Speaker.saved(hub,GO,0x82));
  hub.p.edit().putString("eq"+GO+":130",x.toString()).commit();assertNotNull(Speaker.saved(hub,GO,0x82));assertNull(Speaker.saved(hub,"22:00:00:00:00:02",0x82));
 }
 /** Часть пропала сразу после прошлого ответа: её процент старый, хотя прошло меньше двух секунд. */
 @Test public void missingPartIsOld(){
  BluetoothDevice d=dev(MAX,"AirPods Pro");bond(d);shadowOf(d).setConnected(true);open();idle(1000);
  long now=System.currentTimeMillis();hub.record(MAX,80,Rules.AIRPODS);hub.p.edit().putString("parts"+MAX,"80,0,"+now+";82,0,"+now+";60,0,"+(now-100)+";").commit();
  long[][] p=hub.parts(MAX);assertFalse(hub.old(MAX,p[0]));assertFalse(hub.old(MAX,p[1]));assertTrue(hub.old(MAX,p[2]));
 }
 @Test public void disconnectedIsNotAskedLater(){
  BluetoothDevice go=dev(GO,"JBL Go 5"),w=dev(SONY,"WH");bond(go,w);shadowOf(go).setConnected(true);shadowOf(w).setConnected(true);open();idle(3000);if(hub.active!=null)hub.active.cancel();
  hub.ask(GO);hub.ask(SONY);assertTrue(hub.polls.asked(SONY));shadowOf(w).setConnected(false);acl(w,false,1);assertFalse(hub.polls.asked(SONY));
 }
 @Test @Config(qualifiers="ru-w390dp-h844dp-xxhdpi") public void controlEntry(){
  Main m=fill().get();assertNull(m.page.findViewWithTag("open"));View c=card(m,"JBL Go 5");assertFalse(c.isClickable()&&c.hasOnClickListeners());
  hub.p.edit().putBoolean("remote",true).commit();hub.changed();assertNotNull(m.page.findViewWithTag("open"));assertFalse(all(m.page).contains("Управление"));assertFalse(all(m.nav).contains("История"));shot(m,"main",390,844);
  c=card(m,"JBL Go 5");assertTrue(c.getContentDescription().toString().endsWith("Открыть управление"));c.performClick();assertEquals(Remote.class.getName(),shadowOf(m).getNextStartedActivity().getComponent().getClassName());
  View s=card(m,"WH-1000XM5");assertFalse("управлять нечем",s.hasOnClickListeners());assertTrue(s.performLongClick());assertNotNull(org.robolectric.shadows.ShadowAlertDialog.getLatestAlertDialog());
  // У карточки с ошибкой своя кнопка, управление не открывается
  hub.fail(GO,"Колонка не ответила.",true);hub.changed();assertNotNull(find(m.page,"Повторить"));assertFalse(card(m,"JBL Go 5").hasOnClickListeners());shot(m,"error",390,844);
  Bundle b=new Bundle();b.putInt("tab",2);Main again=Robolectric.buildActivity(Main.class).setup(b).get();assertTrue(all(again.page).contains("Фоновый мониторинг"));
 }
 void feed(){Speaker q=hub.speaker;if(q==null)return;
  try{java.lang.reflect.Field f=Speaker.class.getDeclaredField("hits");f.setAccessible(true);((Map)f.get(q)).put("11:00:00:00:00:01",a.getRemoteDevice("11:00:00:00:00:01"));f=Speaker.class.getDeclaredField("gatt");f.setAccessible(true);BluetoothGatt now=(BluetoothGatt)f.get(q);
   if(now!=null&&now!=sg){sg=now;BluetoothGattService v=new BluetoothGattService(Probe.jbl(0),0);BluetoothGattCharacteristic rx=rx(),tx=new BluetoothGattCharacteristic(Probe.jbl(2),12,16);rx.addDescriptor(new BluetoothGattDescriptor(Hub.uuid("2902"),17));v.addCharacteristic(rx);v.addCharacteristic(tx);shadowOf(sg).addDiscoverableService(v);shadowOf(sg).notifyConnection("11:00:00:00:00:01");}
  }catch(Exception e){throw new RuntimeException(e);}}
 void taps(View v,List<View> l){if(v.isClickable()&&v.isEnabled())l.add(v);if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)taps(((ViewGroup)v).getChildAt(i),l);}
 @Test @Config(shadows=AppTest.Gatt.class) public void controlStress(){
  control("11:00:00:00:00:01");hub.speaker.close();Random z=new Random(7);int shown=0;
  ActivityController<Remote> c=Robolectric.buildActivity(Remote.class,new Intent().putExtra("id",GO)).setup();
  for(int i=0;i<1500;i++){
   int k=z.nextInt(20);
   if(c.get().isFinishing()||c.get().isDestroyed()){c=Robolectric.buildActivity(Remote.class,new Intent().putExtra("id",GO)).setup();}
   if(k<11){List<View> l=new ArrayList<>();taps(c.get().page,l);if(!l.isEmpty())l.get(z.nextInt(l.size())).performClick();}
   else if(k==11&&sg!=null&&hub.speaker!=null)hub.speaker.onConnectionStateChange(sg,19,0);
   else if(k==12)c.recreate();
   else if(k==13)c.pause().stop().restart().start().resume();
   else if(k==14)stubborn=!stubborn;
   else if(k==15){boolean on=z.nextInt(3)>0;shadowOf(a).setEnabled(on);shadowOf(a).setState(on?BluetoothAdapter.STATE_ON:BluetoothAdapter.STATE_OFF);hub.scan();}
   int t=z.nextInt(40);for(int j=0;j<t;j++){idle(100);feed();if(hub.speaker!=null&&sg!=null)answer();}
   if(hub.speaker!=null&&hub.speaker.state==Speaker.READY)shown++;
  }
  System.out.println("STRESS ready="+shown+" sets="+sets);assertTrue(shown>200);
 }
 @Test public void noPermission(){
  shadowOf(app).denyPermissions("android.permission.BLUETOOTH_CONNECT","android.permission.BLUETOOTH_SCAN");
  Main m=Robolectric.buildActivity(Main.class).setup().get();idle(5000);assertTrue(all(m.page).contains("Нужен доступ"));
 }
 /** Поддельные AirPods Max: отвечают зарядом на приветствие и просьбу. */
 static class Pods implements Pipe.Link{
  final java.util.concurrent.BlockingQueue<byte[]> q=new java.util.concurrent.LinkedBlockingQueue<>();final List<byte[]> got=Collections.synchronizedList(new ArrayList<>());
  volatile boolean closed,up;boolean refuse,silent;boolean refuse85;int hello;int level=84,status=2;
  public void connect()throws java.io.IOException{if(refuse)throw new java.io.IOException("refused 11:22:33:44:55:66");}
  public java.io.InputStream in(){return new java.io.InputStream(){public int read(){return -1;}public int read(byte[] b,int o,int n)throws java.io.IOException{try{byte[] x=q.take();if(x.length==0)throw new java.io.IOException("closed");System.arraycopy(x,0,b,o,x.length);return x.length;}catch(InterruptedException e){return -1;}}};}
  public java.io.OutputStream out(){return new java.io.OutputStream(){public void write(int x){}public void write(byte[] b){got.add(b);if(b.length==11&&b[4]==9){assertTrue(Aap.allowed(b[6],b[7]));if(b[6]==0x34){box.put(0x34,(int)b[7]);return;}if(strict&&b[6]==0x0d&&b[7]==1&&box.getOrDefault(0x34,2)!=1)return;if(!stubborn){box.put((int)b[6],(int)b[7]);q.add(b.clone());}return;}if(b==Aap.HELLO&&!silent){if(++hello>1||refuse85){q.add(b(1,0,4,0,0x85,0,1,0));up=false;}else{q.add(b(1,0,4,0,0,0,1,0));up=true;}}if(b==Aap.LISTEN&&!silent&&up){q.add(b(4,0,4,0,0x1d,0,9,9));if(control)box.forEach((k,v)->q.add(b(4,0,4,0,9,0,k,v,0,0,0)));q.add(cells!=null?cells:b(4,0,4,0,4,0,1,1,1,level,status,1));}}};}
  public void close(){closed=true;q.add(new byte[0]);}
  final Map<Integer,Integer> box=new LinkedHashMap<>(Map.of(0x0d,2,0x1c,2));boolean control,stubborn,strict;byte[] cells;
 }
 void real(int ms)throws Exception{for(int i=0;i<ms;i+=50){Thread.sleep(50);idle(50);}}
 @Test public void airpodsPipe()throws Exception{
  BluetoothDevice d=dev(MAX,"AirPods Max (Nikita) - Find My");bond(d);shadowOf(d).setConnected(true);
  Pods[] pods={new Pods()};int[] opens={0};Pipe.opener=(x,y)->{opens[0]++;return pods[0];};
  try{
   Main m=open();idle(2000);real(800);
   assertEquals(hub.p.getString("report",""),84,hub.value(MAX));assertEquals("84%",hub.level(MAX));assertFalse(hub.charging(MAX));assertTrue(pods[0].closed);assertNull(hub.active);assertEquals(1,pods[0].hello);assertNull(hub.guess(MAX));
   // Зарядка
   pods[0]=new Pods();pods[0].level=85;pods[0].status=1;hub.ask(MAX);real(800);assertEquals(85,hub.value(MAX));assertTrue(hub.charging(MAX));
   // Отказ: ищем в эфире, адрес в журнал не попадает
   pods[0]=new Pods();pods[0].refuse=true;hub.ask(MAX);real(3200);idle(8000);String log=hub.p.getString("report","");
   assertTrue(log,log.contains("scanning"));assertTrue(log.contains("Наушники не передают"));assertFalse(log.contains("22:33"));assertNull(hub.active);assertEquals(85,hub.value(MAX));
   // Молчание: два захода и выход, второе приветствие в том же канале не шлём
   Pods quiet=new Pods();quiet.silent=true;pods[0]=quiet;hub.ask(MAX);real(1600);assertEquals(1,quiet.got.size());idle(28000);idle(8000);assertTrue(quiet.closed);assertNull(hub.active);
   // Отказ с кодом 85, затем удачный заход
   Pods no=new Pods();no.refuse85=true;pods[0]=no;hub.ask(MAX);real(600);assertTrue(no.closed);pods[0]=new Pods();pods[0].level=61;real(3500);assertEquals(61,hub.value(MAX));
   // Отключение во время запроса
   pods[0]=new Pods();pods[0].silent=true;hub.ask(MAX);real(400);hub.active.cancel();real(200);assertTrue(pods[0].closed);assertNull(hub.active);
   assertTrue(opens[0]>=7);
  }finally{Pipe.opener=null;}
 }
 @Test public void pipeForms(){
  BluetoothDevice d=dev(MAX,"AirPods Max");assertTrue(Pipe.fits(new Class<?>[]{BluetoothDevice.class,int.class,boolean.class},new Object[]{d,3,true}));
  assertFalse(Pipe.fits(new Class<?>[]{BluetoothDevice.class,int.class,boolean.class},new Object[]{d,true,3}));assertFalse(Pipe.supported());
 }
 @Test @Config(qualifiers="ru-w390dp-h844dp-xxhdpi") public void earsControl()throws Exception{
  BluetoothDevice d=dev(MAX,"AirPods Max");bond(d);shadowOf(d).setConnected(true);Pods[] pods={new Pods()};pods[0].control=true;Pipe.opener=(x,y)->pods[0];
  try{
   Main m=open();idle(2000);real(800);assertEquals(84,hub.value(MAX));assertFalse(m.remote(MAX));
   hub.p.edit().putBoolean("remote",true).commit();assertTrue(m.remote(MAX));pods[0]=new Pods();pods[0].control=true;
   Ears r=Robolectric.buildActivity(Ears.class,new Intent().putExtra("id",MAX)).setup().get();shotPage(r,"ears0");real(900);Phones s=hub.phones;
   assertEquals(hub.p.getString("report",""),Phones.READY,s.state);assertEquals("Подключены",s.note);assertFalse("канал остаётся открытым",pods[0].closed);shotPage(r,"ears1");
   real(3500);assertFalse(pods[0].closed);assertEquals(Phones.READY,s.state);
   press(r.page,"Прозрачность");real(300);assertEquals(3,(int)pods[0].box.get(0x0d));assertEquals("Наушники приняли",s.note);assertTrue(s.changed());shotPage(r,"ears2");
   press(r.page,"Наоборот");real(300);assertEquals(1,(int)pods[0].box.get(0x1c));
   // Кнопка на самих наушниках
   pods[0].q.add(b(4,0,4,0,9,0,0x0d,1,0,0,0));real(200);assertEquals(1,(int)s.values.get(0x0d));
   // Зарядка приходит сама
   pods[0].q.add(b(4,0,4,0,4,0,1,1,1,85,1,1));real(200);assertEquals(85,hub.value(MAX));
   press(r.page,"Вернуть как было");real(500);assertEquals("{13=2, 28=2}",new TreeMap<>(pods[0].box).toString());assertFalse(s.changed());
   // Отказ
   pods[0].stubborn=true;press(r.page,"Выключено");real(200);assertEquals(Phones.SENDING,s.state);idle(3100);assertTrue(s.refused);assertEquals(2,(int)s.values.get(0x0d));assertEquals("Наушники не приняли настройку",s.note);
   s.set(0x34,1);s.set(Aap.MODE,4);assertEquals(Phones.READY,s.state);
   // Обрыв: тихо восстанавливаемся
   Pods old=pods[0];pods[0]=new Pods();pods[0].control=true;old.close();real(500);assertEquals(Phones.SEARCH,s.state);real(6000);assertEquals(hub.p.getString("report",""),Phones.READY,s.state);
   shadowOf(a).setEnabled(false);shadowOf(a).setState(BluetoothAdapter.STATE_OFF);hub.scan();assertEquals(Phones.FAILED,s.state);shotPage(r,"ears3");
   r.onStop();assertNull(hub.phones);real(200);assertTrue(pods[0].closed);
  }finally{Pipe.opener=null;}
 }
 void shotPage(Screen m,String name){float den=m.getResources().getDisplayMetrics().density;int w=(int)(390*den),h=(int)(844*den);View v=((ViewGroup)m.findViewById(android.R.id.content)).getChildAt(0);v.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));v.layout(0,0,w,h);Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);Canvas c=new Canvas(b);c.drawColor(0xff101114);v.draw(c);save(b,name);}
 @Test public void monitorSleeps(){
  BluetoothDevice d=dev(SONY,"WH");bond(d);shadowOf(d).setConnected(true);
  ServiceController<Monitor> s=Robolectric.buildService(Monitor.class).create().startCommand(0,1);hub=s.get().hub;hub.p.edit().putBoolean("monitor",true).commit();
  idle(180000);assertFalse("есть устройство",shadowOf(s.get()).isStoppedBySelf());
  // Короткий обрыв не считается
  shadowOf(d).setConnected(false);hub.links.clear();hub.changed();idle(30000);hub.links.up(SONY,false);hub.changed();idle(90000);assertFalse(shadowOf(s.get()).isStoppedBySelf());
  hub.links.clear();hub.changed();idle(59000);assertFalse(shadowOf(s.get()).isStoppedBySelf());idle(2000);assertTrue(shadowOf(s.get()).isStoppedBySelf());s.destroy();assertNull(Monitor.self);
  // Подключение будит
  Intent up=new Intent(BluetoothDevice.ACTION_ACL_CONNECTED).putExtra(BluetoothDevice.EXTRA_DEVICE,d);while(shadowOf(app).getNextStartedService()!=null);
  new Wake().onReceive(app,up);Intent run=shadowOf(app).getNextStartedService();assertNotNull(run);assertEquals(Monitor.class.getName(),run.getComponent().getClassName());
  new Wake().onReceive(app,new Intent("other"));assertNull(shadowOf(app).getNextStartedService());
  hub.p.edit().putBoolean("monitor",false).commit();new Wake().onReceive(app,up);assertNull(shadowOf(app).getNextStartedService());
  // Прошивка не разрешила проснуться: служба остаётся, уведомление тихое
  hub.p.edit().putBoolean("monitor",true).putBoolean("asleep",true).commit();ServiceController<Monitor> q=Robolectric.buildService(Monitor.class).create().startCommand(0,1);idle(5000);hub.links.clear();hub.changed();idle(120000);
  assertFalse(shadowOf(q.get()).isStoppedBySelf());assertEquals("quiet",shadowOf(app.getSystemService(NotificationManager.class)).getNotification(1).getChannelId());
 }
 static byte[] duo(int l,int ls,int r,int rs,int c,int cs){return b(4,0,4,0,4,0,3,2,1,r,rs,1,4,1,l,ls,1,8,1,c,cs,1);}
 @Test @Config(qualifiers="ru-w390dp-h844dp-xxhdpi") public void podsPro()throws Exception{
  BluetoothDevice d=dev(MAX,"AirPods Pro (Nikita) - Find My");bond(d);shadowOf(d).setConnected(true);Pods[] pods={new Pods()};pods[0].cells=duo(84,2,82,2,60,2);Pipe.opener=(x,y)->pods[0];
  try{
   Main m=open();hub.p.edit().putBoolean("remote",true).putString("alias"+MAX,"AirPods Pro").commit();idle(2000);real(800);
   assertEquals(3,Probe.kind(hub,MAX));assertEquals(hub.p.getString("report",""),82,hub.value(MAX));assertEquals("Л 84%  П 82%  Кейс 60%",hub.split(MAX));assertTrue(m.remote(MAX));
   String text=all(m.page);for(String w:new String[]{"Левый","Правый","Кейс","84%","82%","60%"})assertTrue(text,text.contains(w));shotPage(m,"pro0");
   // Кейс закрыт: прошлое значение остаётся, но серое; левый заряжается
   ShadowSystemClock.advanceBy(3,TimeUnit.SECONDS);Thread.sleep(2100);
   pods[0]=new Pods();pods[0].cells=duo(90,1,82,2,0,4);hub.ask(MAX);real(900);long[][] a=hub.parts(MAX);
   assertEquals(90,a[0][0]);assertEquals(1,a[0][1]);assertEquals(60,a[2][0]);assertTrue(hub.old(MAX,a[2]));assertFalse(hub.old(MAX,a[0]));assertFalse(hub.charging(MAX));assertEquals("Л 90%  П 82%",hub.split(MAX));shotPage(m,"pro1");
   // Управление
   pods[0]=new Pods();pods[0].cells=duo(84,2,82,2,60,2);pods[0].control=true;pods[0].strict=true;pods[0].box.clear();pods[0].box.putAll(Map.of(0x0d,4,0x28,2));
   Ears r=Robolectric.buildActivity(Ears.class,new Intent().putExtra("id",MAX)).setup().get();real(1200);Phones s=hub.phones;assertEquals(hub.p.getString("report",""),Phones.READY,s.state);shotPage(r,"pro2");
   assertNotNull(find(r.page,"Адаптивный"));assertEquals(60,hub.parts(MAX)[2][0]);assertFalse(hub.old(MAX,hub.parts(MAX)[2]));
   press(r.page,"Шумоподавление");real(300);assertEquals(2,(int)pods[0].box.get(0x0d));s.set(Aap.TALK,1);real(300);assertEquals(1,(int)pods[0].box.get(0x28));
   press(r.page,"Выключено");real(1000);assertEquals(1,(int)pods[0].box.get(0x0d));assertFalse(s.refused);assertEquals("Наушники приняли",s.note);shotPage(r,"pro3");
   press(r.page,"Вернуть как было");real(900);assertEquals(4,(int)pods[0].box.get(0x0d));assertEquals(2,(int)pods[0].box.get(0x28));r.onStop();
   // Молчат: понятная ошибка, поиск в эфире не нужен
   pods[0]=new Pods();pods[0].refuse=true;hub.listen();hub.scan();idle(5000);hub.ask(MAX);real(3500);assertTrue(hub.p.getString("report",""),hub.p.getString("err"+MAX,"").startsWith("Наушники не сообщили"));
  }finally{Pipe.opener=null;}
  assertEquals(1,Probe.byName("JBL Go 5"));assertEquals(2,Probe.byName("AirPods Max — Никита"));assertEquals(3,Probe.byName("AirPods Pro"));assertEquals(0,Probe.byName("WH-1000XM5"));
 }
 View byText(View v,String s){if(s.contentEquals(v.getContentDescription()==null?"":v.getContentDescription()))return v;if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++){View t=byText(((ViewGroup)v).getChildAt(i),s);if(t!=null)return t;}return null;}
 View card(Main m,String name){View v=find(m.page,name);while(v.getParent()!=m.page)v=(View)v.getParent();return v;}
 String brief(int slots){StringBuilder b=new StringBuilder();for(Widget.Item i:Widget.items(hub,slots))b.append(b.length()==0?"":" ").append(i.side).append(i.v).append(i.stale?"-":"").append(i.charging?"+":"");return b.toString();}
 @Test public void widgetSplits(){
  BluetoothDevice pro=dev(MAX,"AirPods Pro"),go=dev(GO,"JBL Go 5"),sony=dev(SONY,"WH-1000XM5"),car=dev(CAR,"Автомобиль");bond(pro,go,sony,car);shadowOf(pro).setConnected(true);
  Main m=open();idle(200);hub.record(GO,95,Rules.JBL);hub.record(SONY,40,Rules.ANDROID);
  Aap x=new Aap();x.accept(duo(79,2,80,5,81,2));hub.parts(MAX,x);hub.since.put(MAX,System.currentTimeMillis()-1000);hub.record(MAX,79,Rules.AIRPODS);
  assertEquals("Л79 П80+ 81",brief(3));assertEquals("79",brief(1));assertEquals("Л79 П80+",brief(2));assertTrue(brief(4),brief(4).startsWith("Л79 П80+ 81 "));
  // Подключилась колонка: кейс уступает место
  hub.links.up(GO,false);hub.since.put(GO,System.currentTimeMillis()-1000);assertEquals("Л79 П80+ 95",brief(3));assertEquals("Л79 П80+ 81 95",brief(4));assertEquals("79 95",brief(2));
  // Устройство без заряда место не отбирает
  hub.links.up(CAR,false);assertEquals("Л79 П80+ 95",brief(3));
  hub.links.up(SONY,false);hub.since.put(SONY,System.currentTimeMillis()-1000);assertEquals("79 95 40",brief(3));assertEquals("Л79 П80+ 95 40",brief(4));
  // Отключились: одно серое число после подключённых
  hub.links.clear();hub.links.up(GO,false);assertTrue(brief(3),brief(3).startsWith("95 ")&&brief(3).contains("79-")&&!brief(3).contains("Л"));
  // Рисунки
  hub.links.clear();hub.links.up(MAX,false);android.graphics.Bitmap b;int n=0;
  for(float[] z:new float[][]{{300,84},{340,150},{170,180},{300,170}})for(boolean list:new boolean[]{false,true}){b=Widget.draw(app,Widget.items(hub,list,z[0],z[1]),list,z[0],z[1],3,80,false);save(b,"split"+n++);}
 }
 void power(int level,boolean on){app.sendStickyBroadcast(new Intent(Intent.ACTION_BATTERY_CHANGED).putExtra("level",level).putExtra("scale",100).putExtra("plugged",on?1:0));}
 String lock(){StringBuilder b=new StringBuilder();for(Lock.Item i:Lock.items(hub,false))b.append(b.length()==0?"":" ").append(i.icon==R.drawable.ic_case?"К":"").append(i.v).append(i.old?"-":"").append(i.charging?"+":"");return b.toString();}
 String lockShot(boolean tiny,String name){
  FrameLayout f=new FrameLayout(app);f.setBackgroundColor(0xff26303c);View v=Lock.views(app,Lock.items(hub,tiny)).apply(app,f);f.addView(v);
  float d=app.getResources().getDisplayMetrics().density;int w=(int)((tiny?53:119)*d),h=(int)(53*d);
  f.measure(View.MeasureSpec.makeMeasureSpec(w,View.MeasureSpec.EXACTLY),View.MeasureSpec.makeMeasureSpec(h,View.MeasureSpec.EXACTLY));f.layout(0,0,w,h);
  Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.ARGB_8888);f.draw(new Canvas(b));save(b,name);
  assertNotNull(v.findViewById(R.id.lock).getContentDescription());return all(f);
 }
 /** Экран блокировки: одно устройство, наушники с кейсом, два устройства, пусто. */
 @Test @Config(qualifiers="ru-w390dp-h844dp-xxhdpi") public void lockScreen(){
  BluetoothDevice pro=dev(MAX,"AirPods Pro"),go=dev(GO,"JBL Go 5"),sony=dev(SONY,"WH-1000XM5"),car=dev(CAR,"Автомобиль");bond(pro,go,sony,car);
  Main m=open();idle(200);hub.links.clear();
  power(84,false);assertEquals("84",lock());assertTrue(lockShot(true,"lock_phone").contains("84%"));lockShot(false,"lock_phone2");
  power(85,true);assertEquals("85+",lock());lockShot(true,"lock_phone_on");
  // Подключено устройство без известного заряда: клетка всё равно не пустая
  hub.links.up(CAR,false);assertEquals("85+",lock());hub.links.clear();
  hub.record(GO,95,Rules.JBL);hub.links.up(GO,false);hub.since.put(GO,System.currentTimeMillis()-1000);assertEquals("95",lock());lockShot(true,"lock_one");lockShot(false,"lock_one2");
  hub.links.clear();Aap x=new Aap();x.accept(duo(79,2,80,5,81,2));hub.parts(MAX,x);hub.record(MAX,79,Rules.AIRPODS);hub.links.up(MAX,false);hub.since.put(MAX,System.currentTimeMillis()-1000);
  assertEquals("79 К81",lock());assertFalse(lockShot(true,"lock_pro").contains("81%"));assertTrue(lockShot(true,"lock_pro").contains("79%"));lockShot(false,"lock_pro2");
  // Второе устройство важнее кейса, устройство без заряда места не занимает, третье не помещается
  hub.links.up(CAR,false);assertEquals("79 К81",lock());
  hub.links.up(GO,false);hub.since.put(GO,System.currentTimeMillis()-1000);assertEquals("79 95",lock());assertTrue("одно место отдаётся наушникам",lockShot(true,"lock_two").contains("79%"));lockShot(false,"lock_two2");
  hub.record(SONY,40,Rules.ANDROID);hub.links.up(SONY,false);assertEquals("79 95",lock());
  // Телефон на экран блокировки не попадает
  hub.p.edit().putBoolean("showPhone",true).commit();hub.phone();assertEquals("79 95",lock());
  // Размещённый виджет получает данные без открытого экрана
  android.appwidget.AppWidgetManager w=android.appwidget.AppWidgetManager.getInstance(app);int id=shadowOf(w).createWidget(Lock.tiny.class,R.layout.lock_arcs);
  hub.links.clear();hub.links.up(GO,false);hub.changed();assertTrue(all(shadowOf(w).getViewFor(id)),all(shadowOf(w).getViewFor(id)).contains("95%"));
  // Подключено устройство: будильник телефона не нужен. Отключено: виджет переходит на телефон, будильник обновляет его дальше
  android.app.AlarmManager al=app.getSystemService(android.app.AlarmManager.class);assertEquals(0,shadowOf(al).getScheduledAlarms().size());
  hub.links.clear();power(70,false);hub.changed();assertTrue(all(shadowOf(w).getViewFor(id)).contains("70%"));assertEquals(1,shadowOf(al).getScheduledAlarms().size());
  power(69,false);new Lock.Tick().onReceive(app,new Intent());idle(200);assertTrue(all(shadowOf(w).getViewFor(id)).contains("69%"));assertEquals(1,shadowOf(al).getScheduledAlarms().size());
 }
 /** Иконка из слоёв: форму задаёт телефон, рисунок не выходит за безопасный круг 66 из 108. */
 @Test public void launcherIcon(){
  android.graphics.drawable.Drawable d=app.getDrawable(app.getApplicationInfo().icon);
  assertTrue(d.getClass().getName(),d instanceof android.graphics.drawable.AdaptiveIconDrawable);
  android.graphics.drawable.AdaptiveIconDrawable a=(android.graphics.drawable.AdaptiveIconDrawable)d;assertNotNull(a.getMonochrome());
  for(android.graphics.drawable.Drawable layer:new android.graphics.drawable.Drawable[]{a.getForeground(),a.getMonochrome()}){
   Bitmap b=Bitmap.createBitmap(432,432,Bitmap.Config.ARGB_8888);layer.setBounds(0,0,432,432);layer.draw(new Canvas(b));int drawn=0;
   for(int y=0;y<432;y++)for(int x=0;x<432;x++)if((b.getPixel(x,y)>>>24)>8){drawn++;assertTrue(x+","+y,Math.hypot(x-215.5,y-215.5)<=132);}
   assertTrue(drawn>5000);
  }
  a.setBounds(0,0,432,432);Bitmap b=Bitmap.createBitmap(432,432,Bitmap.Config.ARGB_8888);a.draw(new Canvas(b));save(b,"icon");
 }
}
