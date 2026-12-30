package app.steklo.batteryhub;
import java.util.*;

/** Очередь запросов: ручные вперёд, фоновые по сроку, после ошибок реже. Без зависимостей от Android. */
final class Polls {
 static final long MINUTE=60000L, INTERVAL=5*MINUTE;
 private static final int[] STEPS={5,10,20,30};
 private final Set<String> manual=new LinkedHashSet<>();
 private final Map<String,Long> due=new LinkedHashMap<>();
 private final Map<String,Integer> fails=new HashMap<>();
 boolean wasManual;

 static long delay(int failures){return STEPS[Math.min(Math.max(0,failures),STEPS.length-1)]*MINUTE;}
 void watch(String id,long at){due.putIfAbsent(id,at);}
 void unwatch(String id){due.remove(id);fails.remove(id);}
 /** Устройство отключилось: ждать его очереди больше незачем. */
 void forget(String id){unwatch(id);manual.remove(id);}
 void ask(String id){manual.add(id);fails.remove(id);}
 boolean asked(String id){return manual.contains(id);}
 /** Следующее устройство или null. Самый давний срок обслуживается первым. */
 String next(long now,boolean auto){
  wasManual=!manual.isEmpty();
  if(wasManual){String id=manual.iterator().next();manual.remove(id);return id;}
  if(!auto)return null;
  String best=null;
  for(Map.Entry<String,Long> e:due.entrySet())if(e.getValue()<=now&&(best==null||e.getValue()<due.get(best)))best=e.getKey();
  return best;
 }
 void done(String id,boolean ok,long now){
  int n=ok?0:fails.getOrDefault(id,0)+1;
  if(due.containsKey(id)){fails.put(id,n);due.put(id,now+(ok?INTERVAL:delay(n-1)));}
 }
 /** Сколько ждать до ближайшего фонового запроса, -1 если ждать нечего. */
 long pause(long now){
  long best=-1;
  for(long t:due.values()){long w=Math.max(0,t-now);if(best<0||w<best)best=w;}
  return best;
 }
 void clear(){manual.clear();due.clear();fails.clear();}
}
