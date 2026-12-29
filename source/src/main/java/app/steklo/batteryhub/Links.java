package app.steklo.batteryhub;
import java.util.*;

/** Кто сейчас подключён. Собирает снимки профилей за один опрос и события Android. Без зависимостей от Android. */
final class Links {
 static final int OFF=0, MAYBE=1, ON=2;
 /** Псевдопрофиль: общий признак связи от самой системы. */
 static final int ACL=0;
 /** Номера профилей Android. */
 static final int GATT=7, LE_AUDIO=22;
 private final Map<String,Integer> state=new LinkedHashMap<>();
 private final Map<String,Long> came=new HashMap<>(), gone=new HashMap<>();
 private final Set<String> classic=new HashSet<>(), le=new HashSet<>(), found=new HashSet<>(), profiled=new HashSet<>();
 private final Set<Integer> waiting=new HashSet<>();
 private int generation;
 private long clock, began;
 private boolean failed, aclAnswered, ready;

 int state(String id){Integer s=state.get(id);return s!=null?s:ready||gone.containsKey(id)?OFF:MAYBE;}
 boolean on(String id){return state(id)==ON;}
 List<String> present(){return new ArrayList<>(state.keySet());}
 int count(){int n=0;for(int s:state.values())if(s==ON)n++;return n;}

 int begin(Integer... profiles){
  waiting.clear();waiting.addAll(Arrays.asList(profiles));
  found.clear();failed=false;aclAnswered=false;began=++clock;
  return ++generation;
 }
 /** Ответ профиля. Ответ на прошлый опрос отбрасывается, более новое отключение не отменяется. */
 void snapshot(int g,int profile,Collection<String> ids){
  if(g!=generation||!waiting.remove(profile))return;
  if(profile==ACL)aclAnswered=true;
  for(String id:ids){
   Long left=gone.get(id);
   if(left!=null&&left>began)continue;
   found.add(id);state.put(id,ON);
   if(profile!=ACL&&profile!=GATT){(profile==LE_AUDIO?le:classic).add(id);profiled.add(id);}
  }
  if(waiting.isEmpty())settle();
 }
 /** Профиля на телефоне нет: это не ошибка опроса. */
 void skip(int g,int profile){if(g==generation&&waiting.remove(profile)&&waiting.isEmpty())settle();}
 void fail(int g,int profile){
  if(g!=generation||!waiting.remove(profile))return;
  failed=true;if(waiting.isEmpty())settle();
 }
 /** Время ожидания вышло: неполный опрос даёт неопределённость, а не отключение. */
 void finish(int g){
  if(g!=generation||waiting.isEmpty())return;
  waiting.clear();failed=true;settle();
 }
 private void settle(){
  ready=true;
  for(String id:present()){
   Long t=came.get(id);
   if(found.contains(id)||t!=null&&t>began)continue;
   if(failed)state.put(id,MAYBE);
   else if(aclAnswered||profiled.contains(id))drop(id);
  }
 }
 private void drop(String id){state.remove(id);classic.remove(id);le.remove(id);}
 void up(String id,boolean overLe){(overLe?le:classic).add(id);came.put(id,++clock);state.put(id,ON);}
 /** Возвращает true, если для ответа нужен новый опрос. */
 boolean down(String id,boolean overLe){
  boolean known=(overLe?le:classic).remove(id);
  if((overLe?classic:le).contains(id))return false;
  if(overLe&&!known){
   if(!state.containsKey(id)){gone.put(id,++clock);return false;}
   state.put(id,MAYBE);return true;
  }
  gone.put(id,++clock);drop(id);return false;
 }
 /** Перестали слушать события: прежние подключения больше нельзя утверждать. */
 void unsure(){generation++;waiting.clear();le.clear();classic.clear();for(String id:present())state.put(id,MAYBE);}
 void clear(){generation++;waiting.clear();for(String id:present())drop(id);ready=true;}
}
