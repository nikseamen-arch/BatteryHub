package app.steklo.batteryhub;

/** Разбор сообщений служебного канала AirPods. Факты о формате: описания протокола LibrePods и PairFree, код свой. */
final class Aap {
 static final int PSM=0x1001;
 /** Приветствие, без него наушники молчат. */
 static final byte[] HELLO={0,0,4,0,1,0,2,0,0,0,0,0,0,0,0,0};
 /** Просьба присылать состояние: заряд, режим шума и другое. Настройки не меняет. */
 static final byte[] LISTEN={4,0,4,0,15,0,-1,-1,-1,-1};
 /** Сообщает возможности телефона, идёт перед просьбой. */
 static final byte[] ABILITIES={4,0,4,0,77,0,-1,0,0,0,0,0,0,0};
 static final int SINGLE=1, RIGHT=2, LEFT=4, BOX=8, CHARGING=1, ABSENT=4, HELD=5;
 /** 5 — оптимизированная зарядка: наушник на зарядке, но Apple придерживает её около 80%. */
 static boolean charging(int status){return status==CHARGING||status==HELD;}
 /** Режим шума: 1 выключено, 2 шумоподавление, 3 прозрачность, 4 адаптивный. Остальные: 1 да, 2 нет; у колёсика 1 наоборот. */
 static final int MODE=0x0d, CROWN=0x1c, TALK=0x28, ALLOW_OFF=0x34;
 static boolean allowed(int field,int v){return field==MODE?v>=1&&v<=4:(field==CROWN||field==TALK||field==ALLOW_OFF)&&(v==1||v==2);}
 static byte[] set(int field,int v){
  if(!allowed(field,v))throw new IllegalArgumentException();
  return new byte[]{4,0,4,0,9,0,(byte)field,(byte)v,0,0,0};
 }
 /** Сообщение о настройке: номер и значение, иначе null. */
 static int[] control(byte[] a){return code(a)==9&&a.length>=8?new int[]{a[6]&255,a[7]&255}:null;}
 int level=-1;
 boolean charging;
 String detail="";
 /** Последнее сообщение действительно было о заряде. Остальные поля после других сообщений хранят прошлое. */
 boolean battery;
 /** Ответ на приветствие: 0 принято, иначе код отказа, -1 это не такой ответ. */
 static int greeting(byte[] a){return a.length>=6&&a[0]==1&&a[1]==0&&a[2]==4&&a[3]==0?(a[4]&255)+256*(a[5]&255):-1;}
 static int code(byte[] a){return a.length>=6&&a[0]==4&&a[1]==0&&a[2]==4&&a[3]==0?(a[4]&255)+256*(a[5]&255):-1;}
 /** Левый, правый, кейс: процент или -1, если часть сейчас не на связи. */
 final int[] parts={-1,-1,-1};
 final boolean[] plugged=new boolean[3];
 /** Пакет заряда 04. true, если известен заряд самих наушников: у раздельных берётся меньший. */
 boolean accept(byte[] a){
  battery=false;int code=code(a);detail="bytes="+a.length+" code="+(code<0?"?":Integer.toHexString(code));
  if(code!=4||a.length<7)return false;
  int n=a[6]&255;if(n<1||a.length<7+5*n)return false;
  battery=true;java.util.Arrays.fill(parts,-1);java.util.Arrays.fill(plugged,false);boolean found=false;
  for(int i=0;i<n;i++){
   int at=7+5*i,part=a[at]&255,v=a[at+2]&255,status=a[at+3]&255;
   detail+=" part="+part+" level="+v+" status="+status;
   if(status==ABSENT||v>100)continue;
   if(part==SINGLE){level=v;charging=charging(status);found=true;}
   int k=part==LEFT?0:part==RIGHT?1:part==BOX?2:-1;
   if(k>=0){parts[k]=v;plugged[k]=charging(status);}
  }
  if(!found&&(parts[0]>=0||parts[1]>=0)){
   level=parts[0]<0?parts[1]:parts[1]<0?parts[0]:Math.min(parts[0],parts[1]);
   charging=(parts[0]<0||plugged[0])&&(parts[1]<0||plugged[1]);found=true;
  }
  return found;
 }
}
