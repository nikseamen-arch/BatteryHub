package app.steklo.batteryhub;
class PacketTest {
 static int n;
 static void check(int expected,int actual){if(expected!=actual)throw new AssertionError(expected+" != "+actual);n++;}
 static byte[] b(int... a){byte[] x=new byte[a.length];for(int i=0;i<a.length;i++)x[i]=(byte)a[i];return x;}
 static void same(byte[] a,byte[] c){if(!java.util.Arrays.equals(a,c))throw new AssertionError(java.util.Arrays.toString(c));n++;}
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
  // Управление: точные кадры, посторонние значения не собираются
  same(b(0,221,2,0,1,0,5,0,0,13,1,0,0x80),P4.set(P4.LIGHT,0x80));same(b(0,221,2,0,1,0,5,0,0x40,13,1,0,0x8b),P4.set(P4.EFFECT,0x8b));
  same(b(0,221,2,0,1,0,5,0,6,32,1,0,1),P4.set(P4.BOOST,1));same(b(0,221,1,0,1,0,2,0,0x40,13),P4.get(P4.EFFECT));
  int ok=0;for(int f=0;f<65536;f++)for(int v=0;v<256;v++)if(P4.allowed(f,v)){ok++;P4.set(f,v);}check(8,ok);
  for(int[] bad:new int[][]{{P4.LIGHT,1},{P4.EFFECT,0x8a},{P4.BOOST,2},{P4.STYLE,0x80},{0x000c,0}})try{P4.set(bad[0],bad[1]);throw new AssertionError("allowed");}catch(IllegalArgumentException e){n++;}
  check(0x8c,P4.fields(b(0,221,3,0,1,0,7,0,0,0,0x40,13,1,0,0x8c)).get(P4.EFFECT)[0]&255);
  check(0,P4.fields(b(0,221,3,0,1,0,7,0,0,0,0x40,13,9,0,0x8c)).size());check(0,P4.fields(b(0,221,1,0,1,0,7,0,1,0,0x40,13,1,0,0x8c)).size());
  check(0,P4.written(b(0,221,2,0,1,0,2,0,0,0)));check(3,P4.written(b(0,221,2,0,1,0,2,0,3,0)));check(-1,P4.written(b(0,221,1,0,1,0,2,0,0,0)));
  byte[] eq=new byte[141];eq[0]=(byte)0x82;eq[140]=7;byte[] w=P4.style(eq);check(153,w.length);same(b(0,221,2,0,1,0,0x91,0,0x7f,14,0x8d,0,0x82),java.util.Arrays.copyOf(w,13));check(7,w[152]);
  eq[0]=(byte)0x81;for(byte[] bad:new byte[][]{eq,new byte[140],null})try{P4.style(bad);throw new AssertionError("allowed");}catch(IllegalArgumentException e){n++;}
  // AirPods: цельные наушники, зарядка, чужие и повреждённые пакеты
  Aap m=new Aap();check(1,m.accept(b(4,0,4,0,4,0,1,1,1,84,2,1))?1:0);check(84,m.level);check(0,m.charging?1:0);
  check(1,m.accept(b(4,0,4,0,4,0,1,1,1,85,1,1))?1:0);check(85,m.level);check(1,m.charging?1:0);
  for(byte[] bad:new byte[][]{{},b(4,0,4,0),b(4,0,4,0,4,0),b(4,0,4,0,4,0,1,1,1,84,2),b(4,0,4,0,9,0,1,1,1,84,2,1),b(4,0,4,0,4,0,1,1,1,101,2,1),b(4,0,4,0,4,0,1,1,1,84,4,1),b(4,0,4,0,4,0,1,8,1,60,2,1),b(4,0,4,0,4,0,2,4,1,84,4,1,2,1,83,4,1)})check(0,new Aap().accept(bad)?1:0);
  check(0,Aap.greeting(b(1,0,4,0,0,0,1,0,3)));check(0x85,Aap.greeting(b(1,0,4,0,0x85,0,1,0,3)));check(-1,Aap.greeting(b(4,0,4,0,4,0,1)));check(-1,Aap.greeting(b(1,0,4,0)));
  Aap duo=new Aap();check(1,duo.accept(b(4,0,4,0,4,0,3,2,1,100,2,1,4,1,99,1,1,8,1,17,2,1))?1:0);check(99,duo.level);check(99,duo.parts[0]);check(100,duo.parts[1]);check(17,duo.parts[2]);check(1,duo.plugged[0]&&!duo.plugged[1]&&!duo.charging?1:0);
  check(1,duo.accept(b(4,0,4,0,4,0,3,2,1,80,1,1,4,1,81,1,1,8,1,0,4,1))?1:0);check(80,duo.level);check(-1,duo.parts[2]);check(1,duo.charging?1:0);
  // Настоящие ответы Pro 3: наушник в открытом кейсе, затем крышка закрыта
  duo=new Aap();check(1,duo.accept(b(4,0,4,0,4,0,3,4,1,79,2,1,2,1,80,5,1,8,1,81,2,1))?1:0);check(1,duo.plugged[1]&&!duo.plugged[0]&&!duo.charging?1:0);check(79,duo.level);
  check(1,duo.accept(b(4,0,4,0,4,0,3,4,1,79,2,1,2,1,0,4,1,8,1,0,4,1))?1:0);check(-1,duo.parts[1]);check(79,duo.level);
  same(b(4,0,4,0,9,0,0x0d,3,0,0,0),Aap.set(Aap.MODE,3));same(b(4,0,4,0,9,0,0x1c,1,0,0,0),Aap.set(Aap.CROWN,1));
  int can=0;for(int f=0;f<256;f++)for(int v=0;v<256;v++)if(Aap.allowed(f,v))can++;check(10,can);
  for(int[] bad:new int[][]{{Aap.MODE,0},{Aap.MODE,5},{Aap.CROWN,3},{0x34,0}})try{Aap.set(bad[0],bad[1]);throw new AssertionError("allowed");}catch(IllegalArgumentException e){n++;}
  check(2,Aap.control(b(4,0,4,0,9,0,0x0d,2,0,0,0))[1]);check(1,Aap.control(b(4,0,4,0,9,0,0x0d))==null&&Aap.control(b(4,0,4,0,4,0,0x0d,2))==null?1:0);
  check(0x1d,Aap.code(b(4,0,4,0,0x1d,0,1)));
  // Сообщение не о заряде не выдаёт прошлые части за новые
  Aap last=new Aap();check(1,last.accept(b(4,0,4,0,4,0,1,1,1,84,2,1))&&last.battery?1:0);check(0,last.accept(b(4,0,4,0,9,0,0x0d,2,0,0,0))||last.battery?1:0);
  // Ответ на запись с чужим номером не засчитывается
  check(0,P4.written(b(0,221,2,0,1,0,2,0,0,0)));check(-1,P4.written(b(0,221,2,0,2,0,2,0,0,0)));check(-1,P4.written(b(0,221,2,0,1,1,2,0,0,0)));
  System.out.println(n+" packet checks passed");
 }
}
