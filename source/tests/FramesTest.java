package app.steklo.batteryhub;
class FramesTest {
 static byte[] b(int... a){byte[] x=new byte[a.length];for(int i=0;i<a.length;i++)x[i]=(byte)a[i];return x;}
 static void has(String s,String part,boolean want){if(s.contains(part)!=want)throw new AssertionError(s+" / "+part);}
 public static void main(String[] x){
  byte[] mac=b(0xAA,0xBB,0xCC,0x11,0x22,0x33);
  has(Frames.text(b(0,221,1,0,1,0,7,0,0,0,13,0,1,0,178)),"status=0 | 000d(1) b2",true);
  has(Frames.text(b(0,221,3,0,1,0,6,0,0,0,2,0,0,0)),"0002(0)",true);
  has(Frames.text(b(0,221,3,0,1,0,6,0,0x31,0x0e,2,0,5,1)),"| 0e31(2) 05 01",true);
  String name=Frames.text(b(0,221,1,0,1,0,14,0,0,0,6,0,8,0,'N','i','k','i','t','a','G','o'));has(name,"[текст 8]",true);has(name,"4e",false);
  String m=Frames.text(b(0,221,1,0,1,0,12,0,0,0,0x48,0,6,0,0x33,0x22,0x11,0xCC,0xBB,0xAA),mac);has(m,"[адрес]",true);has(m,"cc",false);
  has(Frames.text(b(170,18,3,0,68,55)),"raw 6: aa 12 03 00 44 37",true);
  String part=Frames.text(b(0,221,1,0,2,0,40,0,'S','N','1','2','3','4','5','6',1));has(part,"[текст 8]",true);
  System.out.println("frames ok");
 }
}
