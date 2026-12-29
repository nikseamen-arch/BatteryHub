package app.steklo.batteryhub;

/** Диагностика: разбирает ответ колонки для отчёта и прячет имя, серийный номер и адреса. */
final class Frames {
 private static boolean letter(byte b){return b>='0'&&b<='9'||b>='A'&&b<='Z'||b>='a'&&b<='z'||b==' '||b=='-'||b=='_'||b=='.'||b<0;}
 private static boolean mac(byte[] a,int from,byte[] m){
  if(m==null||from+6>a.length)return false;
  boolean x=true,y=true;
  for(int i=0;i<6;i++){x&=a[from+i]==m[i];y&=a[from+i]==m[5-i];}
  return x||y;
 }
 /** Байты в шестнадцатеричном виде. Строки от 6 знаков и адреса заменяются длиной. */
 static String hex(byte[] a,int from,int to,byte[]... macs){
  StringBuilder b=new StringBuilder();
  for(int i=from;i<to;){
   int run=i;while(run<to&&letter(a[run]))run++;
   boolean plain=false;for(int k=i;k<run;k++)plain|=a[k]>='A';
   boolean hidden=false;
   for(byte[] m:macs)if(i+6<=to&&mac(a,i,m)){b.append("[адрес]");i+=6;hidden=true;break;}
   if(hidden)continue;
   if(run-i>=6&&plain){b.append("[текст ").append(run-i).append("]");i=run;continue;}
   b.append(String.format("%02x",a[i++]));if(i<to)b.append(' ');
  }
  return b.toString().trim();
 }
 static String text(byte[] a,byte[]... macs){
  if(!P4.header(a)||a.length<8)return "raw "+a.length+": "+hex(a,0,a.length,macs);
  int cmd=P4.word(a,2),len=P4.word(a,6);
  StringBuilder b=new StringBuilder("cmd="+cmd+" part="+(a[5]&255)+"/"+(a[4]&255)+" size="+len);
  int at=8;
  if(a[4]!=1||a.length!=8+len)return b+" data: "+hex(a,8,a.length,macs);
  // Ответ со статусом: поля начинаются после двух байт
  if(!fits(a,at)&&a.length>=10){b.append(" status=").append(P4.word(a,8));at=10;}
  if(!fits(a,at))return b+" data: "+hex(a,8,a.length,macs);
  while(at<a.length){
   int id=P4.word(a,at),n=P4.word(a,at+2);at+=4;
   b.append(String.format(" | %04x(%d)",id,n));
   if(n>0)b.append(' ').append(hex(a,at,at+n,macs));
   at+=n;
  }
  return b.toString();
 }
 private static boolean fits(byte[] a,int at){
  if(at==a.length)return true;
  int k=at;boolean zero=false;
  while(k<a.length){
   if(k+4>a.length)return false;
   zero|=P4.word(a,k)==0;
   k+=4+P4.word(a,k+2);
  }
  return k==a.length&&!zero;
 }
}
