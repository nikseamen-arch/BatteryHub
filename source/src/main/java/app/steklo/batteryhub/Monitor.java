package app.steklo.batteryhub;
import android.app.*;
import android.content.*;

/** Служба наблюдения: общее уведомление и предупреждения. Запускается только пользователем. */
public class Monitor extends Service {
 static Monitor self;
 Hub hub;
 NotificationManager nm;
 public android.os.IBinder onBind(Intent i){return null;}
 Notification.Builder base(String channel){
  return new Notification.Builder(this,channel).setSmallIcon(R.drawable.ic_battery)
   .setContentIntent(PendingIntent.getActivity(this,0,new Intent(this,Main.class).setAction(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),PendingIntent.FLAG_IMMUTABLE));
 }
 Notification summary(){
  java.util.List<String> ids=hub.present();
  if(hub.visible(Hub.PHONE))ids.add(Hub.PHONE);
  Notification.InboxStyle style=new Notification.InboxStyle();
  StringBuilder line=new StringBuilder();
  for(String id:ids){
   String text=hub.name(id)+"  "+hub.level(id);
   if(line.length()>0)line.append("   ");
   line.append(text);
   style.addLine(hub.value(id)<0?text:text+(hub.charging(id)?", заряжается":"")+(hub.stale(id)?", старый замер в ":", замер в ")+hub.clock(id));
  }
  if(hub.speaker!=null&&hub.speaker.recording){line.insert(0,"Запись эквалайзера: "+hub.speaker.styles.size()+" из 4   ");style.addLine("Запись эквалайзера: "+hub.speaker.styles.size()+" из 4");}
  if(ids.isEmpty()){line.append("Ничего не подключено");style.addLine(line);}
  return base("monitor").setContentTitle("Заряд устройств").setContentText(line).setStyle(style).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).build();
 }
 void update(){nm.notify(1,summary());}
 void warn(String id,int v){
  nm.notify(id,2,base("low").setContentTitle(hub.name(id)+": "+v+"%").setContentText("Пора зарядить").setColor(0xffff8a8a).setAutoCancel(true).build());
 }
 public int onStartCommand(Intent i,int f,int n){
  hub=Hub.get(this);
  nm=getSystemService(NotificationManager.class);
  nm.createNotificationChannel(new NotificationChannel("monitor","Мониторинг",2));
  nm.createNotificationChannel(new NotificationChannel("low","Низкий заряд",3));
  try{startForeground(1,summary());}
  catch(RuntimeException e){hub.log("service "+e.getClass().getSimpleName());stopSelf();return START_NOT_STICKY;}
  self=this;hub.listen();hub.scan();return START_NOT_STICKY;
 }
 public void onDestroy(){self=null;if(hub!=null){hub.stop();hub.changed();}super.onDestroy();}
}
