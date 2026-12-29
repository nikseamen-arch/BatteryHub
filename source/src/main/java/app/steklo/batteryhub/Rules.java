package app.steklo.batteryhub;

/** Пороги, источники и доверие к показаниям. */
class Rules {
 static final String JBL="JBL Go 5", BLE="BLE", ANDROID="Android", APPLE="Apple BLE ≈";

 static int cross(int old,int v){
  for(int t:new int[]{5,10,20})if(old>t&&v<=t)return t;
  return 0;
 }
 /** Порог для предупреждения с защитой от колебаний, 0 если молчать. warned — последний объявленный порог. */
 static int alarm(int warned,int old,int v){
  int t=cross(old,v);
  return t>0&&(warned==0||t<warned)?t:0;
 }
 /** Снова разрешает предупреждение, когда заряд вырос на 5 пунктов выше порога. */
 static int rearm(int warned,int v){
  if(warned==0)return 0;
  for(int t:new int[]{5,10,20})if(v<t+5)return Math.max(warned,t);
  return 0;
 }
 static int color(int v){return v<0?0xff98a2ad:v<=20?0xffff8a8a:0xff70dfae;}

 static int rank(String source){return source.startsWith("Apple")?0:source.equals(ANDROID)?1:2;}
 static boolean polled(String source){return !source.isEmpty()&&!source.equals(ANDROID);}
 /** Грубое значение не затирает свежее точное, иначе процент скачет между источниками. */
 static boolean accept(String source,String old,long oldAge){
  return old.isEmpty()||rank(source)>=rank(old)||oldAge<0||oldAge>=2*Polls.INTERVAL;
 }

 static final int WRITE=0, ASK=1;
 /**
  * Можно ли записать показание, полученное по найденному рядом сигналу.
  * same — сигнал с адреса самого устройства; confirmed — владелец уже сверил показание;
  * known — тот же сигнал, что при сверке; old и age — прошлый замер.
  */
 static int bind(boolean same,boolean confirmed,boolean known,int old,long age,int v){
  if(same||confirmed&&known)return WRITE;
  if(!confirmed)return ASK;
  boolean recent=old>=0&&age>=0&&age<30*Polls.MINUTE;
  return recent&&Math.abs(old-v)>15?ASK:WRITE;
 }
}
