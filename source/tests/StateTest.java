package app.steklo.batteryhub;
import java.util.*;

/** Статусы связи, очередь, источники, привязка и подписи. */
class StateTest {
 static int n;
 static void eq(Object expected,Object actual){n++;if(!expected.equals(actual))throw new AssertionError("#"+n+": "+expected+" != "+actual);}
 static List<String> ids(String... a){return Arrays.asList(a);}
 static final int ACL=Links.ACL, HFP=1, A2DP=2;

 static void links(){
  Links l=new Links();
  eq(Links.MAYBE,l.state("a"));
  int g=l.begin(ACL,HFP,A2DP);
  l.snapshot(g,A2DP,ids("a"));eq(Links.ON,l.state("a"));
  l.snapshot(g,HFP,ids());l.snapshot(g,ACL,ids("a","w"));
  eq(2,l.count());eq(Links.OFF,l.state("x"));
  // Отключение пропустили: следующий полный опрос снимает статус
  g=l.begin(ACL,HFP,A2DP);l.snapshot(g,ACL,ids("w"));l.snapshot(g,HFP,ids());eq(Links.ON,l.state("a"));
  l.snapshot(g,A2DP,ids());eq(Links.OFF,l.state("a"));eq(Links.ON,l.state("w"));
  // Старый ответ не отменяет более новое отключение
  g=l.begin(HFP,A2DP);l.up("a",false);l.down("a",false);l.snapshot(g,A2DP,ids("a"));l.snapshot(g,HFP,ids("a"));eq(Links.OFF,l.state("a"));
  // Ответ прошлого опроса игнорируется
  int old=l.begin(A2DP);g=l.begin(A2DP);l.snapshot(old,A2DP,ids("z"));eq(Links.OFF,l.state("z"));l.snapshot(g,A2DP,ids());
  // Подключение во время опроса не теряется
  g=l.begin(ACL,A2DP);l.snapshot(g,ACL,ids());l.up("b",false);l.snapshot(g,A2DP,ids());eq(Links.ON,l.state("b"));
  // Неполный опрос даёт неопределённость
  g=l.begin(ACL,A2DP);l.snapshot(g,ACL,ids());l.finish(g);eq(Links.MAYBE,l.state("b"));
  g=l.begin(ACL,A2DP);l.snapshot(g,ACL,ids("b"));l.fail(g,A2DP);eq(Links.ON,l.state("b"));
  // Закрытие BLE-канала не отключает звук
  l=new Links();l.up("h",false);l.up("h",true);eq(false,l.down("h",true));eq(Links.ON,l.state("h"));
  l.down("h",false);eq(Links.OFF,l.present().isEmpty()?Links.OFF:Links.ON);
  l=new Links();g=l.begin(A2DP);l.snapshot(g,A2DP,ids("h"));eq(false,l.down("h",true));eq(Links.ON,l.state("h"));
  // BLE-отключение устройства, чей канал неизвестен, требует перепроверки
  l=new Links();g=l.begin(ACL);l.snapshot(g,ACL,ids("m"));eq(true,l.down("m",true));eq(Links.MAYBE,l.state("m"));
  l=new Links();l.up("m",true);eq(false,l.down("m",true));eq(0,l.count());
  // Без общего признака связи ACL-устройство без профилей не выбрасывается
  l=new Links();l.up("k",false);g=l.begin(ACL,A2DP);l.skip(g,ACL);l.snapshot(g,A2DP,ids());eq(Links.ON,l.state("k"));
  // Только LE Audio: отключение снимает статус
  Links a=new Links();int b=a.begin(Links.LE_AUDIO);a.snapshot(b,Links.LE_AUDIO,ids("x"));a.down("x",true);eq(Links.OFF,a.state("x"));
  // Отключение раньше первого ответа не теряется, новое подключение работает
  a=new Links();b=a.begin(Links.GATT);a.down("x",true);eq(Links.OFF,a.state("x"));a.snapshot(b,Links.GATT,ids("x"));eq(Links.OFF,a.state("x"));a.up("x",true);eq(Links.ON,a.state("x"));
  l.unsure();eq(Links.MAYBE,l.state("k"));l.clear();eq(Links.OFF,l.state("k"));
 }
 static void polls(){
  long m=Polls.MINUTE;
  eq(5*m,Polls.delay(0));eq(10*m,Polls.delay(1));eq(20*m,Polls.delay(2));eq(30*m,Polls.delay(3));eq(30*m,Polls.delay(9));
  Polls q=new Polls();eq(-1L,q.pause(0));
  q.watch("a",0);q.watch("b",0);q.watch("a",99*m);
  // Обе колонки обслуживаются по очереди, даже если первая не отвечает
  eq("a",q.next(0,true));q.done("a",false,0);eq("b",q.next(0,true));q.done("b",true,0);
  eq("-",Objects.toString(q.next(m,true),"-"));eq(5*m,q.pause(0));
  eq("a",q.next(6*m,true));q.done("a",false,6*m);eq("b",q.next(6*m,true));q.done("b",true,6*m);
  eq("b",q.next(15*m,true));q.done("b",true,15*m);eq("a",q.next(16*m,true));q.done("a",false,16*m);
  // Паузы после ошибок подряд: 5, 10, 20, 30, 30
  Polls e=new Polls();e.watch("x",0);long at=0;for(int w:new int[]{5,10,20,30,30}){e.done("x",false,at);eq(w*m,e.pause(at));at+=w*m;}
  e.done("x",true,at);eq(5*m,e.pause(at));e.done("x",false,at);eq(5*m,e.pause(at));
  // Ручной запрос первый, без дублей, работает без автоопроса и сбрасывает паузу
  q.ask("a");q.ask("a");eq("a",q.next(0,false));eq(true,q.wasManual);eq("-",Objects.toString(q.next(0,false),"-"));
  q.done("a",false,0);eq("-",Objects.toString(q.next(4*m,true),"-"));eq("a",q.next(5*m,true));eq(false,q.wasManual);
  q.unwatch("a");q.done("a",true,0);eq("b",q.next(99*m,true));q.clear();eq(-1L,q.pause(0));
 }
 /** Прогоняет замеры и возвращает объявленные пороги. */
 static String alarms(int... levels){
  StringBuilder b=new StringBuilder();int warned=0,old=-1;
  for(int v:levels){warned=Rules.rearm(warned,v);int t=Rules.alarm(warned,old,v);if(t>0){warned=t;b.append(t).append(' ');}old=v;}
  return b.toString().trim();
 }
 static void rules(){
  eq("20 10 5",alarms(21,20,19,11,10,6,5,4));eq("5",alarms(24,4));eq("",alarms(15,14));
  eq("20",alarms(21,20,21,20,22,19));eq("20 10",alarms(21,20,10,12,10));eq("20 20",alarms(21,20,60,20));
  eq("20 10 10",alarms(21,20,10,15,10));eq("5 20",alarms(24,4,80,20));
  long m=Polls.MINUTE;
  eq(false,Rules.accept(Rules.ANDROID,Rules.JBL,m));eq(true,Rules.accept(Rules.ANDROID,Rules.JBL,10*m));
  eq(false,Rules.accept(Rules.APPLE,Rules.ANDROID,m));eq(true,Rules.accept(Rules.BLE,Rules.ANDROID,0));eq(true,Rules.accept(Rules.ANDROID,"",0));
  long h=60*m;
  eq(Rules.WRITE,Rules.bind(true,false,false,true,-1,0,50));eq(Rules.ASK,Rules.bind(false,false,false,false,-1,0,50));
  eq(Rules.WRITE,Rules.bind(false,true,true,true,90,m,10));eq(Rules.WRITE,Rules.bind(false,true,false,false,50,5*m,45));
  eq(Rules.ASK,Rules.bind(false,true,false,false,50,5*m,90));eq(Rules.ASK,Rules.bind(false,true,false,false,50,31*m,90));
  eq(Rules.ASK,Rules.bind(false,true,false,true,50,5*m,50));eq(Rules.WRITE,Rules.bind(false,true,false,false,50,2*h,100));eq(Rules.WRITE,Rules.bind(false,true,false,false,90,24*h,10));
  eq(Rules.ASK,Rules.bind(false,true,false,false,90,h,40));
 }
 static void addresses(){
  eq(1,Rules.newest(new long[]{0,3500},new long[]{3000,6000},6000));
  eq(-1,Rules.newest(new long[]{0,3500},new long[]{5500,6000},6000));
  eq(-1,Rules.newest(new long[]{0,5000},new long[]{4900,5900},6000));
  eq(2,Rules.newest(new long[]{0,1500,3500},new long[]{1000,3000,6000},6000));
  eq(-1,Rules.newest(new long[]{0,500,3500},new long[]{1000,3000,6000},6000));
 }
 static void plan(boolean list,float w,float h,int n,String expected){Plan p=new Plan(list,w,h,n);eq(expected,p.planned+"x"+p.lines+" "+p.count+(p.names?" имя":"")+(p.times?" время":""));}
 static void plans(){
  plan(false,174,92,4,"2x1 2");plan(false,174,196,4,"2x2 4");plan(false,358,92,4,"4x1 4");plan(false,358,196,4,"4x1 4 имя время");plan(false,358,300,4,"2x2 4 имя время");
  plan(false,358,196,2,"2x1 2 имя время");plan(false,174,196,1,"1x1 1 имя время");plan(false,174,196,3,"2x2 3");
  plan(true,174,92,4,"1x2 2");plan(true,174,196,4,"1x4 4");plan(true,264,196,4,"1x4 4 имя");plan(true,358,196,4,"1x4 4 имя время");plan(true,358,50,4,"1x1 1 имя время");
  // Ничего не вылезает за край при любом размере
  for(int w=110;w<=700;w+=10)for(int h=50;h<=500;h+=10)for(int k=1;k<=4;k++)for(int l=0;l<2;l++){
   Plan p=new Plan(l==1,w,h,k);float tall=l==1?p.lines*p.size+(p.lines-1)*p.gap:p.lines*(p.size*.93f+(p.names?39:0))+(p.lines-1)*p.gap;
   if(tall>h-4||l==0&&p.planned*p.size>w-10)throw new AssertionError(w+"x"+h+" "+k+" "+l+" "+tall);
  }
  P4 q=new P4();byte[] a={0,(byte)221,1,0,1,0,7,0,0,0,13,0,1,0,(byte)(128+70)};q.accept(a);eq(true,q.charging);eq(70,q.level);a[14]=70;q.accept(a);eq(false,q.charging);
  eq("Заряжается, замер 2 мин назад",Show.note(Links.ON,18,120000,false,false,true));eq("Отключено, замер 2 мин назад",Show.note(Links.OFF,18,120000,false,true,false));
 }
 static void show(){
  long m=60000;
  eq("только что",Show.age(0));eq("2 мин назад",Show.age(2*m+5));eq("3 ч назад",Show.age(200*m));eq("2 дн. назад",Show.age(2*1440*m));
  eq("—",Show.level(-1,true));eq("≈70%",Show.level(70,true));eq("0%",Show.level(0,false));
  eq("Подключено 1 устройство",Show.connected(1));eq("Подключено 3 устройства",Show.connected(3));eq("Подключено 11 устройств",Show.connected(11));eq("Подключено 22 устройства",Show.connected(22));eq("Нет подключённых устройств",Show.connected(0));
  eq(true,Show.stale(Links.OFF,0,true,true));eq(false,Show.stale(Links.ON,9*m,true,true));eq(true,Show.stale(Links.ON,10*m,true,true));
  eq(false,Show.stale(Links.ON,90*m,false,true));eq(true,Show.stale(Links.ON,90*m,false,false));eq(true,Show.stale(Links.MAYBE,10*m,false,true));
  eq("Отключено, замер 12 мин назад",Show.note(Links.OFF,50,12*m,false,true,false));eq("Замер 5 мин назад, точность 10%",Show.note(Links.ON,70,5*m,true,false,false));
  eq("Низкий заряд, замер только что",Show.note(Links.ON,18,0,false,false,false));eq("Заряд пока неизвестен",Show.note(Links.ON,-1,0,false,true,false));
 }
 static void shares(){
  // Места в виджете: раздельные наушники уступают новым устройствам
  int[][][] share={{{3},{3},{3}},{{3},{3,1},{2,1}},{{3},{3,1,1},{1,1,1}},{{4},{3,1},{3,1}},{{4},{1,3,1},{1,2,1}},{{4},{3,3},{2,2}},{{1},{3},{1}},{{3},{2},{2}},{{3},{},{}},{{2},{1,1,3},{1,1,1}}};
  eq(-1,Plan.single(new boolean[]{false},new boolean[]{true}));eq(1,Plan.single(new boolean[]{true,true},new boolean[]{false,true}));
  eq(0,Plan.single(new boolean[]{true,false},new boolean[]{false,true}));eq(1,Plan.single(new boolean[]{false,true,true},new boolean[3]));
  // Экран блокировки: одно устройство, наушники с кейсом, два устройства, неизвестный заряд, больше двух
  eq("[]",java.util.Arrays.deepToString(Plan.lock(new boolean[0],new boolean[0])));
  eq("[]",java.util.Arrays.deepToString(Plan.lock(new boolean[]{false},new boolean[]{true})));
  eq("[[0, 0]]",java.util.Arrays.deepToString(Plan.lock(new boolean[]{true},new boolean[]{false})));
  eq("[[0, 0], [0, 1]]",java.util.Arrays.deepToString(Plan.lock(new boolean[]{true},new boolean[]{true})));
  eq("[[0, 0], [1, 0]]",java.util.Arrays.deepToString(Plan.lock(new boolean[]{true,true},new boolean[]{true,false})));
  eq("[[1, 0], [1, 1]]",java.util.Arrays.deepToString(Plan.lock(new boolean[]{false,true},new boolean[]{false,true})));
  eq("[[0, 0], [2, 0]]",java.util.Arrays.deepToString(Plan.lock(new boolean[]{true,false,true,true},new boolean[4])));
  for(int[][] q:share)eq(java.util.Arrays.toString(q[2]),java.util.Arrays.toString(Plan.share(q[0][0],q[1])));
 }
 /** Управление строже показа процента. */
 private static void control(){
  long m=60000;
  eq(Rules.WRITE,Rules.control(true,false,false,true,-1,-1,50));eq(Rules.WRITE,Rules.control(false,true,true,true,-1,-1,50));
  eq(Rules.ASK,Rules.control(false,false,false,false,70,m,70));eq(Rules.ASK,Rules.control(false,true,false,true,70,m,70));
  eq(Rules.ASK,Rules.control(false,true,false,false,-1,m,70));eq(Rules.ASK,Rules.control(false,true,false,false,70,4*60*m,70));
  eq(Rules.WRITE,Rules.control(false,true,false,false,70,m,69));eq(Rules.ASK,Rules.control(false,true,false,false,70,m,60));eq(Rules.WRITE,Rules.bind(false,true,false,false,70,m,60));
  Polls p=new Polls();p.ask("a");p.watch("a",0);p.forget("a");eq(true,p.next(1,true)==null);
 }
 public static void main(String[] args){control();links();polls();rules();addresses();show();plans();shares();System.out.println(n+" state checks passed");}
}
