package app.steklo.batteryhub;
class PacketTest {
 static int n;
 static void check(int expected,int actual){if(expected!=actual)throw new AssertionError(expected+" != "+actual);n++;}
 static byte[] b(int... a){byte[] x=new byte[a.length];for(int i=0;i<a.length;i++)x[i]=(byte)a[i];return x;}
 public static void main(String[] args){
  check(1,Packet.go(b(104,33,12))?1:0);
  check(0,Packet.go(b(33,104))?1:0);
  Packet p=new Packet();
  check(-1,p.add(b(170,18,3,0)));check(55,p.add(b(68,55)));
  check(10,new Packet().add(b(170,18,3,0,68,138)));
  check(100,new Packet().add(b(170,18,6,0,66,33,104,68,100)));
  check(0,new Packet().add(b(170,0,0,170,18,3,0,68,0)));
  check(-1,new Packet().add(b(170,18,3,0,68,127)));
  check(-1,new Packet().add(b(170,18,5,0,193,2,68,55)));
  check(-1,new Packet().add(b(170,18,4,0,77,68,55)));
  byte[] x=new byte[27];x[0]=7;x[1]=25;x[2]=1;x[4]=32;x[6]=7;
  for(int m:new int[]{10,31,45}){x[3]=(byte)m;check(70,Packet.max(x));}
  x[6]=15;check(-1,Packet.max(x));x[6]=10;check(100,Packet.max(x));
  x[3]=20;check(-1,Packet.max(x));check(-1,Packet.max(b(7,25)));
  P4 q=new P4();
  check(13,P4.read(13)[8]);check(4,P4.read(4)[8]);
  check(55,q.parse(b(0,221,1,0,1,0,7,0,0,0,13,0,1,0,55)));
  check(10,q.parse(b(0,221,1,0,1,0,5,0,13,0,1,0,138)));
  check(-1,q.parse(b(0,221,1,0,1,0,5,0,13,0,1,0,127)));
  check(-1,q.parse(b(0,221,1,0,1,0,6,0,4,0,2,0,104,33)));
  check(-1,q.parse(b(0,221,1,0,1,0,6,0,13,0,1,0,55)));
  check(-1,q.parse(b(0,221,3,0,1,0,5,0,13,0,1,0,55)));
  check(-1,q.parse(b(0,221,1,0,2,0,5,0,13,0,1,0,55)));
  byte[] model=b(0,221,1,0,1,0,8,0,0,0,4,0,2,0,104,33), level=b(0,221,1,0,1,0,7,0,0,0,13,0,1,0,50);
  P4 session=new P4();check(-1,session.accept(level));check(50,session.accept(model));
  session=new P4();check(-1,session.accept(model));level[14]=(byte)178;check(50,session.accept(level));
  session=new P4();model[14]=0;check(-1,session.accept(model));check(-1,session.accept(level));
  System.out.println(n+" packet checks passed");
 }
}
