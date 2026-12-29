package app.steklo.batteryhub;
import android.bluetooth.BluetoothDevice;
import android.content.*;

/** Возвращает мониторинг, когда подключилось сопряжённое устройство. Работает, только если владелец его включил. */
public class Wake extends BroadcastReceiver {
 private static long tried;
 public void onReceive(Context c,Intent i){
  if(!BluetoothDevice.ACTION_ACL_CONNECTED.equals(i.getAction()))return;
  BluetoothDevice d=i.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE,BluetoothDevice.class);
  Hub hub=Hub.get(c);
  try{if(d==null||!hub.allowed()||d.getBondState()!=BluetoothDevice.BOND_BONDED)return;}catch(SecurityException e){return;}
  if(!hub.p.getBoolean("monitor",false)||Monitor.self!=null)return;
  start(hub,true);
 }
 static void start(Hub hub,boolean background){
  long now=android.os.SystemClock.elapsedRealtime();
  if(!background&&tried>0&&now-tried<30000)return;
  tried=now;
  try{hub.c.startForegroundService(new Intent(hub.c,Monitor.class));hub.log("WAKE background="+background);if(background)hub.p.edit().remove("asleep").apply();}
  catch(IllegalStateException|SecurityException e){
   hub.log("WAKE refused "+e.getClass().getSimpleName());
   // Прошивка не даёт проснуться: больше не засыпаем, а прячем уведомление вниз шторки
   if(background)hub.p.edit().putBoolean("asleep",true).apply();
  }
 }
}
