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
 static final int SINGLE=1, CHARGING=1, ABSENT=4;
 int level=-1;
 boolean charging;
 String detail="";
 /** Ответ на приветствие: 0 принято, иначе код отказа, -1 это не такой ответ. */
 static int greeting(byte[] a){return a.length>=6&&a[0]==1&&a[1]==0&&a[2]==4&&a[3]==0?(a[4]&255)+256*(a[5]&255):-1;}
 static int code(byte[] a){return a.length>=6&&a[0]==4&&a[1]==0&&a[2]==4&&a[3]==0?(a[4]&255)+256*(a[5]&255):-1;}
 /** Заряд цельных наушников из пакета 04. true, если значение есть. */
 boolean accept(byte[] a){
  int code=code(a);detail="bytes="+a.length+" code="+(code<0?"?":Integer.toHexString(code));
  if(code!=4||a.length<7)return false;
  int n=a[6]&255;if(n<1||a.length<7+5*n)return false;
  boolean found=false;
  for(int i=0;i<n;i++){
   int at=7+5*i,part=a[at]&255,v=a[at+2]&255,status=a[at+3]&255;
   detail+=" part="+part+" level="+v+" status="+status;
   if(part==SINGLE&&status!=ABSENT&&v<=100){level=v;charging=status==CHARGING;found=true;}
  }
  return found;
 }
}
