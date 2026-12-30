package app.steklo.batteryhub;

/** Пороги, источники и доверие к показаниям. */
class Rules {
 static final String JBL="JBL Go 5", BLE="BLE", ANDROID="Android", APPLE="Apple BLE ≈", AIRPODS="AirPods";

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

 /**
  * Аксессуар меняет BLE-адрес, и во время поиска виден то старый, то новый. Если прежний сигнал пропал
  * раньше, чем появился следующий, и молчит не меньше 2 секунд, это одно устройство.
  * Возвращает номер самого нового сигнала или -1, если устройств действительно несколько.
  */
 static int newest(long[] first,long[] last,long now){
  int best=0;
  for(int i=1;i<first.length;i++)if(first[i]>first[best])best=i;
  for(int i=0;i<first.length;i++)if(i!=best&&(last[i]>=first[best]||now-last[i]<2000))return -1;
  for(int i=0;i<first.length;i++)for(int j=0;j<i;j++)if(first[i]<=last[j]&&first[j]<=last[i])return -1;
  return best;
 }

 static final int WRITE=0, ASK=1;
 /**
  * Можно ли записать показание, полученное по найденному рядом сигналу.
  * same — сигнал с адреса самого устройства; confirmed — владелец уже сверил показание; known — тот же сигнал, что при сверке;
  * crowd — недавно рядом были видны два таких устройства сразу; old и age — прошлый замер.
  * Незнакомый адрес принимается, только если заряд мог так измениться: до 40 пунктов в час вверх и до 25 вниз, плюс 15.
  */
 static int bind(boolean same,boolean confirmed,boolean known,boolean crowd,int old,long age,int v){
  if(same||confirmed&&known)return WRITE;
  if(!confirmed||crowd)return ASK;
  if(old<0||age<0)return WRITE;
  double room=15+age/3600000d*(v>old?40:25);
  return Math.abs(old-v)>room?ASK:WRITE;
 }
 /**
  * То же для управления. Процент не доказывает, что колонка та самая, поэтому с незнакомого адреса нужен близкий и недавний замер:
  * не старше 3 часов и расхождение не больше 5 пунктов плюс 10 в час. Иначе спрашиваем владельца.
  */
 static int control(boolean same,boolean confirmed,boolean known,boolean crowd,int old,long age,int v){
  if(same||confirmed&&known)return WRITE;
  if(!confirmed||crowd||old<0||age<0||age>3*3600000L)return ASK;
  return Math.abs(old-v)>5+age/360000d?ASK:WRITE;
 }
}
