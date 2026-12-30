package app.steklo.batteryhub;
import android.app.*;
import android.content.*;

/** Служба наблюдения: общее уведомление и предупреждения. Включает её владелец, после паузы возвращает Wake. */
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
   String text=hub.name(id)+"  "+hub.split(id);
   if(line.length()>0)line.append("   ");
   line.append(text);
   style.addLine(hub.value(id)<0?text:text+(hub.charging(id)?", заряжается":"")+(hub.stale(id)?", старый замер в ":", замер в ")+hub.clock(id));
  }
  if(hub.speaker!=null&&hub.speaker.recording){line.insert(0,"Запись эквалайзера: "+hub.speaker.styles.size()+" из 4   ");style.addLine("Запись эквалайзера: "+hub.speaker.styles.size()+" из 4");}
  if(ids.isEmpty()){line.append("Ничего не подключено");style.addLine(line);}
  return base(hub.p.getBoolean("asleep",false)&&idle()?"quiet":"monitor").setContentTitle("Заряд устройств").setContentText(line).setStyle(style).setOngoing(true).setOnlyAlertOnce(true).setShowWhen(false).build();
 }
 void update(){nm.notify(1,summary());watch();}
 private boolean idle(){return hub.present().isEmpty()&&hub.speaker==null&&hub.phones==null;}
 private boolean waiting;
 private final Runnable leave=()->{
  waiting=false;
  if(self!=this||!idle()||hub.p.getBoolean("asleep",false))return;
  hub.log("MONITOR sleep");stopSelf();
 };
 /** Ничего не подключено минуту: служба останавливается вместе с уведомлением. Вернёт её Wake. */
 private void watch(){
  if(self!=this)return;
  if(idle()){if(!waiting){waiting=true;hub.h.postDelayed(leave,60000);}}
  else if(waiting){waiting=false;hub.h.removeCallbacks(leave);}
 }
 void warn(String id,int v){
  nm.notify(id,2,base("low").setContentTitle(hub.name(id)+": "+v+"%").setContentText("Пора зарядить").setColor(0xffff8a8a).setAutoCancel(true).build());
 }
 public int onStartCommand(Intent i,int f,int n){
  hub=Hub.get(this);
  nm=getSystemService(NotificationManager.class);
  nm.createNotificationChannel(new NotificationChannel("monitor","Мониторинг",2));
  nm.createNotificationChannel(new NotificationChannel("quiet","Ничего не подключено",1));
  nm.createNotificationChannel(new NotificationChannel("low","Низкий заряд",3));
  try{startForeground(1,summary());}
  catch(RuntimeException e){hub.log("service "+e.getClass().getSimpleName());stopSelf();return START_NOT_STICKY;}
  self=this;hub.listen();hub.scan();watch();
  // Если Android выгрузит процесс, пусть попробует вернуть службу
  return hub.p.getBoolean("monitor",false)?START_STICKY:START_NOT_STICKY;
 }
 public void onDestroy(){self=null;if(hub!=null){if(hub.speaker!=null&&!hub.speaker.shown)hub.speaker.close();hub.h.removeCallbacks(leave);hub.stop();hub.changed();}super.onDestroy();}
}
