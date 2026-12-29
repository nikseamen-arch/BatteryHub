package app.steklo.batteryhub;
import android.app.*;
import android.bluetooth.*;
import android.content.*;
import android.os.*;
import java.util.*;
import static android.bluetooth.BluetoothDevice.*;

class Hub extends BroadcastReceiver {
 static final String LEVEL="android.bluetooth.device.action.BATTERY_LEVEL_CHANGED";
 static final String PHONE="phone";
 static Hub instance;
 final Context c;
 final SharedPreferences p;
 final Handler h=new Handler(Looper.getMainLooper());
 final LinkedHashMap<String,BluetoothDevice> devices=new LinkedHashMap<>();
 final Set<String> live=new LinkedHashSet<>();
 Runnable ui;
 String status="";
 Probe active;
 int generation;
 static Hub get(Context c){if(instance==null)instance=new Hub(c.getApplicationContext());return instance;}
 Hub(Context ctx){c=ctx;p=c.getSharedPreferences("hub",0);live.add(PHONE);}
 boolean allowed(){return c.checkSelfPermission("android.permission.BLUETOOTH_CONNECT")==0;}
 BluetoothAdapter adapter(){return c.getSystemService(BluetoothManager.class).getAdapter();}
 boolean enabled(){try{return allowed()&&adapter()!=null&&adapter().isEnabled();}catch(Exception e){return false;}}
 String name(String id){return p.getString("alias"+id,p.getString("name"+id,id.equals(PHONE)?Build.MODEL:"Bluetooth"));}
 int value(String id){return p.getInt("v"+id,-1);}
 String time(String id){return android.text.format.DateFormat.format("dd.MM HH:mm",p.getLong("t"+id,0)).toString();}
 void save(String id,int v){
  if(!visible(id)||v<0||v>100)return;
  int old=value(id);
  long now=System.currentTimeMillis();
  SharedPreferences.Editor edit=p.edit().putInt("v"+id,v).putLong("t"+id,now);
  if(old!=v){
   String history=now+","+v+";"+p.getString("log"+id,"");
   String[] rows=history.split(";");
   edit.putString("log"+id,String.join(";",Arrays.copyOf(rows,Math.min(100,rows.length)))+";");
   int threshold=Rules.cross(old,v);
   if(threshold>0&&Monitor.self!=null&&p.getBoolean("alerts",true))Monitor.self.warn(id,v);
  }
  edit.apply();
 }
 boolean visible(String id){return !PHONE.equals(id)||p.getBoolean("showPhone",false);}
 void phone(){Intent i=c.registerReceiver(null,new IntentFilter(Intent.ACTION_BATTERY_CHANGED));if(i!=null)battery(i);}
 void battery(Intent i){int scale=i.getIntExtra("scale",100);if(scale>0)save(PHONE,100*i.getIntExtra("level",-1)/scale);}
 void changed(){if(ui!=null)ui.run();Widget.refresh(c);if(Monitor.self!=null)Monitor.self.update();}
 void remember(BluetoothDevice d){
  String id=d.getAddress();devices.put(id,d);
  try{String n=d.getName();if(n!=null)p.edit().putString("name"+id,n).apply();}catch(SecurityException ignored){}
 }
 void scan(){
  int token=++generation;
  phone();
  if(!enabled()){attempted.clear();devices.clear();live.clear();live.add(PHONE);changed();return;}
  try{
   BluetoothAdapter a=adapter();
   for(BluetoothDevice d:a.getBondedDevices())remember(d);
   for(BluetoothDevice d:c.getSystemService(BluetoothManager.class).getConnectedDevices(BluetoothProfile.GATT)){remember(d);live.add(d.getAddress());}
   for(int profile:new int[]{1,2,22})a.getProfileProxy(c,new BluetoothProfile.ServiceListener(){
    public void onServiceDisconnected(int type){}
    public void onServiceConnected(int type,BluetoothProfile proxy){
     try{if(token==generation&&enabled())for(BluetoothDevice d:proxy.getConnectedDevices()){remember(d);live.add(d.getAddress());}}
     catch(Exception ignored){}finally{a.closeProfileProxy(type,proxy);}changed();auto();
    }
   },profile);
  }catch(Exception e){status="Часть профилей Bluetooth недоступна";}
  changed();
 }
 boolean registered;
 final Runnable refreshJbl=new Runnable(){
  public void run(){
   if(!registered)return;
   if(enabled()&&canScan()&&active==null&&p.getBoolean("auto",true)){
    for(String id:live)if(Probe.kind(Hub.this,id)==1&&devices.containsKey(id)){read(devices.get(id));break;}
   }
   h.postDelayed(this,300000);
  }
 };
 void listen(){
  if(registered)return;
  registered=true;h.postDelayed(refreshJbl,300000);
  IntentFilter f=new IntentFilter();
  for(String a:new String[]{Intent.ACTION_BATTERY_CHANGED,LEVEL,ACTION_ACL_CONNECTED,ACTION_ACL_DISCONNECTED,BluetoothAdapter.ACTION_STATE_CHANGED})f.addAction(a);
  c.registerReceiver(this,f,Context.RECEIVER_EXPORTED);
 }
 void stop(){if(ui==null&&Monitor.self==null&&registered){c.unregisterReceiver(this);registered=false;h.removeCallbacks(refreshJbl);attempted.clear();live.clear();live.add(PHONE);}}
 public void onReceive(Context ctx,Intent i){
  String a=i.getAction();
  if(Intent.ACTION_BATTERY_CHANGED.equals(a)){battery(i);changed();return;}
  if(BluetoothAdapter.ACTION_STATE_CHANGED.equals(a)){scan();return;}
  BluetoothDevice d=i.getParcelableExtra(EXTRA_DEVICE,BluetoothDevice.class);
  if(d==null||!allowed())return;
  remember(d);String id=d.getAddress();
  if((ACTION_ACL_CONNECTED.equals(a)||ACTION_ACL_DISCONNECTED.equals(a))&&i.getIntExtra("android.bluetooth.device.extra.TRANSPORT",0)==TRANSPORT_LE&&Probe.kind(this,id)!=0)return;
  if(ACTION_ACL_DISCONNECTED.equals(a)){live.remove(id);if(active==null||!active.id.equals(id))attempted.remove(id);}
  else {live.add(id);if(ACTION_ACL_CONNECTED.equals(a))h.postDelayed(this::auto,1600);if(LEVEL.equals(a)){int v=i.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL",-1);if(v>=0&&v<=100){p.edit().putString("source"+id,"Android").apply();save(id,v);}}}
  changed();
 }
 static UUID uuid(String code){return UUID.fromString("0000"+code+"-0000-1000-8000-00805f9b34fb");}
 final Set<String> attempted=new HashSet<>();
 boolean canScan(){return c.checkSelfPermission("android.permission.BLUETOOTH_SCAN")==0;}
 void log(String msg){
  String s=p.getString("report","")+android.text.format.DateFormat.format("HH:mm:ss",System.currentTimeMillis())+" "+msg+"\n";
  p.edit().putString("report",s.substring(Math.max(0,s.length()-24000))).apply();
 }
 void auto(){
  if(active!=null||!registered||!enabled()||!p.getBoolean("auto",true))return;
  for(String id:live){
   BluetoothDevice d=devices.get(id);
   if(d==null||attempted.contains(id))continue;
   try{if(d.getBondState()!=BOND_BONDED)continue;}catch(Exception e){continue;}
   if(Probe.kind(this,id)!=0&&!canScan())continue;
   read(d);return;
  }
 }
 void read(BluetoothDevice d){
  if(active!=null||d==null||!enabled())return;
  attempted.add(d.getAddress());active=new Probe(this,d);active.start();
 }
}
