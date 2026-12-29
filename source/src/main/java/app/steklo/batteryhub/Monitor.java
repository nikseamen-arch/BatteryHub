package app.steklo.batteryhub;
import android.app.*;
import android.content.*;
public class Monitor extends Service {
 static Monitor self;
 Hub hub;
 NotificationManager nm;
 public android.os.IBinder onBind(Intent i){return null;}
 Notification.Builder base(String channel){
  return new Notification.Builder(this,channel).setSmallIcon(android.R.drawable.ic_lock_idle_low_battery)
   .setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,Main.class),PendingIntent.FLAG_IMMUTABLE));
 }
 Notification summary(){
  StringBuilder b=new StringBuilder();
  for(String id:hub.live)if(hub.visible(id))b.append(hub.name(id)).append("  ").append(hub.value(id)<0?"—":hub.value(id)+"%").append("   ");
  if(b.length()==0)b.append("Ожидание подключения");
  return base("monitor").setContentTitle("Battery Hub · последние замеры").setContentText(b).setStyle(new Notification.BigTextStyle().bigText(b)).setOngoing(true).setOnlyAlertOnce(true).build();
 }
 void update(){nm.notify(1,summary());}
 void warn(String id,int v){nm.notify(id,2,base("low").setContentTitle(hub.name(id)).setContentText("Низкий заряд · "+v+"%").setAutoCancel(true).build());}
 public int onStartCommand(Intent i,int f,int n){
  hub=Hub.get(this);
  if(!hub.allowed()){stopSelf();return START_NOT_STICKY;}
  nm=getSystemService(NotificationManager.class);
  nm.createNotificationChannel(new NotificationChannel("monitor","Мониторинг",2));
  nm.createNotificationChannel(new NotificationChannel("low","Низкий заряд",3));
  startForeground(1,summary());self=this;hub.listen();hub.scan();return START_NOT_STICKY;
 }
 public void onDestroy(){self=null;if(hub!=null){hub.stop();hub.changed();}super.onDestroy();}
}
