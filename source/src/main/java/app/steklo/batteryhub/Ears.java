package app.steklo.batteryhub;
import android.graphics.Typeface;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

/** Экран управления AirPods. */
public class Ears extends Screen {
 private static final int[] MODES={2,4,3,1}, ICONS={R.drawable.ear_quiet,R.drawable.ear_adapt,R.drawable.ear_open,R.drawable.ear_off}, CROWNS={2,1};
 private static final String[] NAMES={"Шумоподавление","Адаптивный","Прозрачность","Выключено"}, HINTS={"Глушит звуки вокруг","Подстраивается под обстановку","Слышно, что происходит рядом","Обычный звук, меньше расход"}, TURNS={"Как обычно","Наоборот"};
 private String id,drawn="";
 private TextView state,level,undo,head;private LinearLayout message,noise,crown,charge,talkCard;private Switch talk;private boolean filling,buds;
 private final View[] modes=new View[4],turns=new View[2];
 private final Runnable ui=this::render;

 public void onCreate(Bundle b){
  super.onCreate(b);hub=Hub.get(this);id=getIntent().getStringExtra("id");
  if(id==null||!hub.p.getBoolean("remote",false)||Probe.kind(hub,id)<2||!Pipe.supported()){finish();return;}
  ScrollView scroll=new ScrollView(this);page=group(false);scroll.addView(page);setContentView(scroll);
 }
 public void onStart(){
  super.onStart();if(isFinishing())return;
  hub.log("EARS open");hub.ui=ui;hub.listen();if(!hub.devices.containsKey(id))hub.scan();
  if(hub.phones==null||!hub.phones.id.equals(id)){if(hub.phones!=null)hub.phones.close();new Phones(hub,id).open();}
  session=hub.phones;session.owner=this;
  render();
 }
 public void onStop(){
  if(!isChangingConfigurations()&&mine()!=null)mine().close();
  if(hub.ui==ui)hub.ui=null;
  if(!isChangingConfigurations())hub.stop();
  super.onStop();
 }
 private Phones session;
 /** Сеанс этого экрана или null, если управление уже перешло к другому. */
 private Phones mine(){return session!=null&&session==hub.phones&&session.owner==this?session:null;}
 private void build(){
  buds=Probe.kind(hub,id)==3;TextView[] t=header(id);state=t[0];level=t[1];
  charge=card();charge.setVisibility(View.GONE);
  message=card();head=title(message,"",18);TextView body=text(message,"Подключите наушники к телефону, наденьте их и повторите.",15,BODY);gap(body,8);
  button(message,"Повторить",true,()->{if(mine()!=null)mine().connect();});
  noise=card();title(noise,"Шум вокруг",18);
  for(int i=0;i<4;i++){
   int code=MODES[i];if(code==4&&!buds)continue;
   LinearLayout l=(LinearLayout)option(NAMES[i],ICONS[i]);modes[i]=l;l.setMinimumHeight(dp(buds?60:68));l.setPadding(dp(16),dp(buds?6:8),dp(12),dp(buds?6:8));
   // Подпись под названием
   TextView name=(TextView)l.getChildAt(1);l.removeView(name);name.setTextSize(17);name.setTag("name");
   LinearLayout words=flex(group(false));words.addView(name);((LinearLayout.LayoutParams)name.getLayoutParams()).leftMargin=0;text(words,HINTS[i],14,SOFT);
   l.addView(words);((LinearLayout.LayoutParams)words.getLayoutParams()).leftMargin=dp(14);
   noise.addView(l,new LinearLayout.LayoutParams(-1,-2));gap(l,i==0?10:8);tap(l,()->{if(mine()!=null)mine().set(Aap.MODE,code);});
  }
  crown=card();title(crown,"Колёсико громкости",18);text(crown,"В какую сторону крутить, чтобы стало громче",14,SOFT);
  LinearLayout pair=group(true);crown.addView(pair,new LinearLayout.LayoutParams(-1,-2));gap(pair,10);
  for(int i=0;i<2;i++){
   int code=CROWNS[i];turns[i]=option(TURNS[i],0);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);if(i>0)lp.leftMargin=dp(8);pair.addView(turns[i],lp);
   tap(turns[i],()->{if(mine()!=null)mine().set(Aap.CROWN,code);});
  }
  talkCard=card();LinearLayout line=group(true);talkCard.addView(line,new LinearLayout.LayoutParams(-1,-2));
  LinearLayout about=flex(group(false));line.addView(about);title(about,"Разговор",18);text(about,"Убавляет музыку, когда вы говорите",14,SOFT);
  talk=new Switch(this);talk.setContentDescription("Разговор");talk.setMinHeight(dp(48));talk.setMinWidth(dp(64));line.addView(talk);
  // Свайп по переключателю у края экрана не должен срабатывать как жест «Назад»
  talk.addOnLayoutChangeListener((v,a,b,c,d,e,f,g,h)->v.setSystemGestureExclusionRects(java.util.List.of(new android.graphics.Rect(0,0,v.getWidth()+dp(40),v.getHeight()))));
  talk.setOnCheckedChangeListener((b,on)->{if(filling||mine()==null)return;mine().set(Aap.TALK,on?1:2);drawn="";render();});
  undo=button(page,"Вернуть как было",false,()->{if(mine()!=null)mine().undo();});
 }
 void render(){
  Phones s=mine();if(isFinishing()||s==null)return;
  if(state==null)build();
  String now=s.state+s.note+s.values+s.start+s.refused+hub.level(id)+hub.color(id)+hub.p.getString("parts"+id,"");
  if(now.equals(drawn))return;
  drawn=now;boolean ready=s.state==Phones.READY,failed=s.state==Phones.FAILED;
  state.setText(s.note);state.setTextColor(ready&&s.refused?0xffff8a8a:s.busy()?INK:SOFT);
  level.setText(hub.level(id));level.setTextColor(hub.color(id));
  boolean split=buds&&hub.parts(id)!=null;level.setVisibility(split?View.GONE:View.VISIBLE);charge.setVisibility(split?View.VISIBLE:View.GONE);
  if(split){charge.removeAllViews();columns(charge,id);}
  Integer chat=s.values.get(Aap.TALK);talkCard.setVisibility(!failed&&buds&&chat!=null?View.VISIBLE:View.GONE);
  filling=true;talk.setChecked(chat!=null&&chat==1);filling=false;talk.setEnabled(ready);
  head.setText(s.note);message.setVisibility(failed?View.VISIBLE:View.GONE);
  noise.setVisibility(failed?View.GONE:View.VISIBLE);undo.setVisibility(failed?View.GONE:View.VISIBLE);
  // Карточка колёсика видна, только если наушники о нём сообщили
  Integer mode=s.values.get(Aap.MODE),turn=s.values.get(Aap.CROWN);
  crown.setVisibility(failed||turn==null?View.GONE:View.VISIBLE);
  for(int i=0;i<4;i++){if(modes[i]==null)continue;boolean on=mode!=null&&mode==MODES[i];paint(modes[i],on);((TextView)((ViewGroup)((ViewGroup)modes[i]).getChildAt(1)).getChildAt(1)).setTextColor(on?0xff1f4030:SOFT);modes[i].setEnabled(ready&&mode!=null);modes[i].setAlpha(mode==null?.45f:1);}
  for(int i=0;i<2;i++){paint(turns[i],turn!=null&&turn==CROWNS[i]);turns[i].setEnabled(ready);}
  undo.setEnabled(ready&&s.changed());undo.setAlpha(undo.isEnabled()?1:.5f);
 }
}
