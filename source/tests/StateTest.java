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
  eq("b",q.next(6*m,true));q.done("b",true,6*m);eq("a",q.next(10*m,true));q.done("a",false,10*m);eq(true,q.next(29*m,true).equals("b"));
  q.done("b",true,29*m);eq("a",q.next(30*m,true));
  // Ручной запрос первый, без дублей, работает без автоопроса и сбрасывает паузу
  q.ask("a");q.ask("a");eq("a",q.next(0,false));eq(true,q.wasManual);eq("-",Objects.toString(q.next(0,false),"-"));
  q.done("a",false,0);eq("-",Objects.toString(q.next(9*m,true),"-"));eq("a",q.next(10*m,true));eq(false,q.wasManual);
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
  eq(Rules.WRITE,Rules.bind(true,false,false,-1,0,50));eq(Rules.ASK,Rules.bind(false,false,false,-1,0,50));
  eq(Rules.WRITE,Rules.bind(false,true,true,90,m,10));eq(Rules.WRITE,Rules.bind(false,true,false,50,5*m,48));
  eq(Rules.ASK,Rules.bind(false,true,false,50,5*m,90));eq(Rules.WRITE,Rules.bind(false,true,false,50,300*m,90));
 }
 static void addresses(){
  eq(1,Rules.newest(new long[]{0,3500},new long[]{3000,6000},6000));
  eq(-1,Rules.newest(new long[]{0,3500},new long[]{5500,6000},6000));
  eq(-1,Rules.newest(new long[]{0,5000},new long[]{4900,5900},6000));
  eq(2,Rules.newest(new long[]{0,1500,3500},new long[]{1000,3000,6000},6000));
  eq(-1,Rules.newest(new long[]{0,500,3500},new long[]{1000,3000,6000},6000));
 }
 static void show(){
  long m=60000;
  eq("только что",Show.age(0));eq("2 мин назад",Show.age(2*m+5));eq("3 ч назад",Show.age(200*m));eq("2 дн. назад",Show.age(2*1440*m));
  eq("—",Show.level(-1,true));eq("≈70%",Show.level(70,true));eq("0%",Show.level(0,false));
  eq("Подключено 1 устройство",Show.connected(1));eq("Подключено 3 устройства",Show.connected(3));eq("Подключено 11 устройств",Show.connected(11));eq("Подключено 22 устройства",Show.connected(22));eq("Ничего не подключено",Show.connected(0));
  eq(true,Show.stale(Links.OFF,0,true,true));eq(false,Show.stale(Links.ON,9*m,true,true));eq(true,Show.stale(Links.ON,10*m,true,true));
  eq(false,Show.stale(Links.ON,90*m,false,true));eq(true,Show.stale(Links.ON,90*m,false,false));eq(true,Show.stale(Links.MAYBE,10*m,false,true));
  eq("Отключено, замер 12 мин назад",Show.note(Links.OFF,50,12*m,false,true));eq("Замер 5 мин назад, точность 10%",Show.note(Links.ON,70,5*m,true,false));
  eq("Низкий заряд, замер только что",Show.note(Links.ON,18,0,false,false));eq("Заряд пока неизвестен",Show.note(Links.ON,-1,0,false,true));
 }
 public static void main(String[] args){links();polls();rules();addresses();show();System.out.println(n+" state checks passed");}
}
