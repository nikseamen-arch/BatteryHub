package app.steklo.batteryhub;

/** Единые подписи и признак давности для карточки, виджета и шторки. */
final class Show {
 static final int GRAY=0xff98a2ad;

 static String age(long ms){
  long m=ms/60000;
  if(m<1)return "только что";
  if(m<60)return m+" мин назад";
  if(m<24*60)return m/60+" ч назад";
  return m/1440+" дн. назад";
 }
 static String level(int v,boolean approx){return v<0?"—":(approx?"≈":"")+v+"%";}
 /** session — замер сделан после текущего подключения. */
 static boolean stale(int link,long age,boolean polled,boolean session){
  if(link==Links.OFF)return true;
  if(age<2*Polls.INTERVAL)return false;
  return polled||link!=Links.ON||!session;
 }
 static String note(int link,int v,long age,boolean approx,boolean stale,boolean charging){
  if(v<0)return link==Links.OFF?"Отключено, замеров нет":"Заряд пока неизвестен";
  String when="замер "+age(age);
  if(link==Links.OFF)return "Отключено, "+when;
  if(link==Links.MAYBE)return "Связь не подтверждена, "+when;
  if(stale)return "Мог устареть, "+when;
  if(charging)return "Заряжается, "+when;
  if(v<=20)return "Низкий заряд, "+when;
  return "З"+when.substring(1)+(approx?", точность 10%":"");
 }
 static String plural(int n,String one,String few,String many){
  int a=n%100,b=n%10;
  return a>10&&a<20?many:b==1?one:b>1&&b<5?few:many;
 }
 static String connected(int n){
  return n==0?"Нет подключённых устройств":"Подключено "+n+" "+plural(n,"устройство","устройства","устройств");
 }
}
