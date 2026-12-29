package app.steklo.batteryhub;
import java.util.Arrays;
final class Packet {
 static boolean go(byte[] b){return b!=null&&b.length>=2&&b[0]==104&&b[1]==33;}
 static int max(byte[] b){
  if(b==null||b.length<27||b[0]!=7||b[1]!=25||b[2]!=1||b[4]!=32)return -1;
  if(b[3]!=10&&b[3]!=31&&b[3]!=45)return -1;
  int n=b[6]&15;return n<=10?n*10:-1;
 }
 byte[] pending=new byte[0];
 int frames;
 int add(byte[] part){
  if(part==null||part.length>512)return -1;
  byte[] data=Arrays.copyOf(pending,pending.length+part.length);
  System.arraycopy(part,0,data,pending.length,part.length);
  int i=0;
  while(i<data.length){
   if(data[i]!=(byte)170){i++;continue;}
   if(data.length-i<3)break;
   int cmd=data[i+1]&255;
   boolean big=cmd==146||cmd==150||(cmd>=151&&cmd<=153);
   int start=i+(big?4:3);if(start>data.length)break;
   int end=start+(big?((data[i+2]&255)*256+(data[i+3]&255)):(data[i+2]&255));
   if(end>data.length)break;
   frames++;
   if(cmd==18&&start<end&&data[start]==0){
    int pos=start+1;
    while(pos<end){
     int key=data[pos++]&255;
     if(key==68&&pos<end){int v=data[pos]&127;if(v<=100)return v;break;}
     if(key>=128&&pos<end){int size=data[pos++]&255;pos+=size;}
     else if(key==66)pos+=2;
     else if(key==72)pos+=6;
     else if(key==67||key==70||key==71)pos++;
     else break;
    }
   }
   i=end;
  }
  pending=data.length-i>1024?new byte[0]:Arrays.copyOfRange(data,i,data.length);
  return -1;
 }
}
