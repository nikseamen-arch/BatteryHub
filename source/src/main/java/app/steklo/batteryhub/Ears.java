package app.steklo.batteryhub;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

/** Экран управления AirPods Max. */
public class Ears extends Screen {
 private static final int[] MODES={2,3,1}, ICONS={R.drawable.ear_quiet,R.drawable.ear_open,R.drawable.ear_off}, CROWNS={2,1};
 private static final String[] NAMES={"Шумоподавление","Прозрачность","Выключено"}, HINTS={"Глушит звуки вокруг","Слышно, что происходит рядом","Обычный звук, меньше расход"}, TURNS={"Как обычно","Наоборот"};
 private String id,drawn="";
 private TextView state,level,undo,head,body;private LinearLayout message,noise,crown;
 private final View[] modes=new View[3],turns=new View[2];
 private final Runnable ui=this::render;

 public void onCreate(Bundle b){
  super.onCreate(b);hub=Hub.get(this);id=getIntent().getStringExtra("id");
  if(id==null||!hub.p.getBoolean("remote",false)||Probe.kind(hub,id)!=2||!Pipe.supported()){finish();return;}
  ScrollView scroll=new ScrollView(this);page=group(false);scroll.addView(page);setContentView(scroll);
 }
 public void onStart(){
  super.onStart();if(isFinishing())return;
  hub.log("EARS open");hub.ui=ui;hub.listen();if(!hub.devices.containsKey(id))hub.scan();
  if(hub.phones==null||!hub.phones.id.equals(id)){if(hub.phones!=null)hub.phones.close();new Phones(hub,id).open();}
  render();
 }
 public void onStop(){
  if(!isChangingConfigurations()&&hub.phones!=null)hub.phones.close();
  if(hub.ui==ui)hub.ui=null;
  if(!isChangingConfigurations())hub.stop();
  super.onStop();
 }
 private void build(){
  TextView[] t=header(id);state=t[0];level=t[1];
  message=card();head=title(message,"",18);body=text(message,"Подключите AirPods Max к телефону, наденьте их и повторите.",15,BODY);gap(body,8);
  button(message,"Повторить",true,()->{if(hub.phones!=null)hub.phones.connect();});
  noise=card();title(noise,"Шум вокруг",18);
  for(int i=0;i<3;i++){
   int code=MODES[i];LinearLayout l=(LinearLayout)option(NAMES[i],ICONS[i]);modes[i]=l;l.setMinimumHeight(dp(68));l.setPadding(dp(16),dp(8),dp(12),dp(8));
   // Подпись под названием
   TextView name=(TextView)l.getChildAt(1);l.removeView(name);name.setTextSize(17);name.setTag("name");
   LinearLayout words=flex(group(false));words.addView(name);((LinearLayout.LayoutParams)name.getLayoutParams()).leftMargin=0;text(words,HINTS[i],14,SOFT);
   l.addView(words);((LinearLayout.LayoutParams)words.getLayoutParams()).leftMargin=dp(14);
   noise.addView(l,new LinearLayout.LayoutParams(-1,-2));gap(l,i==0?10:8);tap(l,()->{if(hub.phones!=null)hub.phones.set(Aap.MODE,code);});
  }
  crown=card();title(crown,"Колёсико громкости",18);text(crown,"В какую сторону крутить, чтобы стало громче",14,SOFT);
  LinearLayout pair=group(true);crown.addView(pair,new LinearLayout.LayoutParams(-1,-2));gap(pair,10);
  for(int i=0;i<2;i++){
   int code=CROWNS[i];turns[i]=option(TURNS[i],0);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);if(i>0)lp.leftMargin=dp(8);pair.addView(turns[i],lp);
   tap(turns[i],()->{if(hub.phones!=null)hub.phones.set(Aap.CROWN,code);});
  }
  undo=button(page,"Вернуть как было",false,()->{if(hub.phones!=null)hub.phones.undo();});
 }
 void render(){
  Phones s=hub.phones;if(isFinishing()||s==null)return;
  if(state==null)build();
  String now=s.state+s.note+s.values+s.start+s.refused+hub.level(id)+hub.color(id);
  if(now.equals(drawn))return;
  drawn=now;boolean ready=s.state==Phones.READY,failed=s.state==Phones.FAILED;
  state.setText(s.note);state.setTextColor(ready&&s.refused?0xffff8a8a:s.busy()?INK:SOFT);
  level.setText(hub.level(id));level.setTextColor(hub.color(id));
  head.setText(s.note);message.setVisibility(failed?View.VISIBLE:View.GONE);
  noise.setVisibility(failed?View.GONE:View.VISIBLE);undo.setVisibility(failed?View.GONE:View.VISIBLE);
  // Карточка колёсика видна, только если наушники о нём сообщили
  Integer mode=s.values.get(Aap.MODE),turn=s.values.get(Aap.CROWN);
  crown.setVisibility(failed||turn==null?View.GONE:View.VISIBLE);
  for(int i=0;i<3;i++){boolean on=mode!=null&&mode==MODES[i];paint(modes[i],on);((TextView)((ViewGroup)((ViewGroup)modes[i]).getChildAt(1)).getChildAt(1)).setTextColor(on?0xff1f4030:SOFT);modes[i].setEnabled(ready&&mode!=null);modes[i].setAlpha(mode==null?.45f:1);}
  for(int i=0;i<2;i++){paint(turns[i],turn!=null&&turn==CROWNS[i]);turns[i].setEnabled(ready);}
  undo.setEnabled(ready&&s.changed());undo.setAlpha(undo.isEnabled()?1:.5f);
 }
}
