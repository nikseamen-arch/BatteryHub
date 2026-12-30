package app.steklo.batteryhub;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.view.*;
import android.widget.*;

/** Экран управления JBL Go 5. */
public class Remote extends Screen {
 private static final int[] CODES={0x89,0x88,0x8b,0x8c}, ICONS={R.drawable.fx_bounce,R.drawable.fx_loop,R.drawable.fx_switch,R.drawable.fx_freeze};
 private static final String[] NAMES={"Отскок","Петля","Переключение","Заморозка"};
 private static final String[] STYLE_NAMES={"Signature","Vocal","Energetic","Chill"};
 private String id,drawn="";
 /** В отчёте видно, закрыл ли экран жест «Назад». */
 @Override public void onBackPressed(){hub.log("SCREEN back");super.onBackPressed();}
 private ScrollView scroll;
 private final Runnable ui=this::render;

 public void onCreate(Bundle b){
  super.onCreate(b);hub=Hub.get(this);id=getIntent().getStringExtra("id");
  if(id==null||!hub.p.getBoolean("remote",false)||Probe.kind(hub,id)!=1){finish();return;}
  scroll=new ScrollView(this);page=group(false);scroll.addView(page);setContentView(scroll);
 }
 public void onStart(){
  super.onStart();if(isFinishing())return;
  hub.log("SCREEN open");
  hub.ui=ui;hub.listen();
  if(hub.speaker==null||!hub.speaker.id.equals(id)){if(hub.speaker!=null)hub.speaker.close();session=new Speaker(hub,id);session.owner=this;session.shown=true;session.open();}
  else{session=hub.speaker;session.owner=this;session.shown=true;}
  render();
 }
 public void onStop(){
  // Чужой сеанс, открытый другим экраном, не трогаем
  Speaker s=mine();if(s!=null)s.shown=false;
  // Без службы запись в фоне не живёт
  if(!isChangingConfigurations()&&s!=null&&(!s.recording||Monitor.self==null))s.close();
  if(hub.ui==ui)hub.ui=null;
  if(!isChangingConfigurations())hub.stop();
  if(hub!=null)hub.log("SCREEN close finishing="+isFinishing()+" rotate="+isChangingConfigurations());
  super.onStop();
 }
 private Speaker session;
 /** Сеанс этого экрана или null, если управление уже перешло к другому. */
 private Speaker mine(){return session!=null&&session==hub.speaker&&session.owner==this?session:null;}
 private static int value(Speaker s,int field){Integer v=s.values.get(field);return v==null?-1:v;}
 private int mode=-1;
 private TextView state,level,eq,undo,record;private final View[] styles=new View[4];private Switch light,boost;private LinearLayout message;private TextView head,body;private Button action;
 private final View[] effects=new View[4];
 private final java.util.List<View> controls=new java.util.ArrayList<>();
 private boolean filling;

 /** Экран строится один раз, дальше меняются только надписи и цвета: ничего не прыгает. */
 private void build(){
  TextView[] t=header(id);state=t[0];level=t[1];
  message=card();head=title(message,"",18);body=text(message,"",15,BODY);gap(body,8);action=(Button)button(message,"",true,()->{});
  LinearLayout box=card();controls.add(box);
  light=toggle(box,"Подсветка",null,v->mine().set(P4.LIGHT,v?0x80:0));
  for(int i=0;i<4;i+=2){
   LinearLayout pair=group(true);box.addView(pair,new LinearLayout.LayoutParams(-1,-2));gap(pair,i==0?4:8);
   for(int k=i;k<i+2;k++){
    int code=CODES[k];effects[k]=option(NAMES[k],ICONS[k]);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);if(k>i)lp.leftMargin=dp(8);pair.addView(effects[k],lp);
    tap(effects[k],()->{if(mine()!=null)mine().set(P4.EFFECT,code);});
   }
  }
  LinearLayout play=card();controls.add(play);
  boost=toggle(play,"Playtime Boost","Дольше играет от батареи",v->mine().set(P4.BOOST,v?1:0));
  LinearLayout e=card();controls.add(e);title(e,"Эквалайзер",18);
  for(int i=0;i<4;i+=2){
   LinearLayout pair=group(true);e.addView(pair,new LinearLayout.LayoutParams(-1,-2));gap(pair,i==0?10:8);
   for(int k=i;k<i+2;k++){
    int code=P4.STYLES[k];styles[k]=option(STYLE_NAMES[k],0);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);if(k>i)lp.leftMargin=dp(8);pair.addView(styles[k],lp);
    tap(styles[k],()->{if(mine()!=null)mine().style(code);});
   }
  }
  eq=text(e,"",14,SOFT);gap(eq,10);record=button(e,"",false,this::record);
  undo=button(page,"Вернуть как было",false,()->{if(mine()!=null)mine().undo();});controls.add(undo);
 }
 void render(){
  Speaker s=mine();if(isFinishing()||s==null)return;
  if(state==null)build();
  String now=s.recording+""+s.state+s.note+s.values+s.start+s.styles+hub.level(id)+hub.color(id)+(Monitor.self!=null);
  if(now.equals(drawn))return;
  drawn=now;boolean ready=s.state==Speaker.READY;
  state.setText(s.note);state.setTextColor(s.state==Speaker.READY&&s.refused?0xffff8a8a:s.busy()?INK:SOFT);
  level.setText(hub.level(id));level.setTextColor(hub.color(id));
  int m=s.state==Speaker.FAILED?1:s.state==Speaker.UNKNOWN?2:0;
  if(m!=mode){
   mode=m;message.setVisibility(m==0?View.GONE:View.VISIBLE);for(View v:controls)v.setVisibility(m==0?View.VISIBLE:View.GONE);
   if(m==1){action.setText("Повторить");tap(action,()->{if(mine()!=null)mine().connect();});}
   if(m==2){body.setText("Настройки меняются только у вашей Go 5. На главном экране ответьте, она ли это.");action.setText("К вопросу");tap(action,this::finish);}
  }
  if(m>0)head.setText(s.note);
  if(m==1)body.setText("Проверьте, что Go 5 включена и лежит рядом с телефоном. Если открыто приложение JBL, закройте его.");
  int on=value(s,P4.LIGHT),fx=value(s,P4.EFFECT),extra=value(s,P4.BOOST);
  filling=true;light.setChecked(on>0);boost.setChecked(extra==1);filling=false;
  boolean usable=ready&&!s.recording;light.setEnabled(usable&&on>=0);boost.setEnabled(usable&&extra>=0);
  for(int k=0;k<4;k++){paint(effects[k],on>0&&fx==CODES[k]);effects[k].setEnabled(usable&&on>0);effects[k].setAlpha(on==0?.45f:1);}
  int style=value(s,P4.STYLE),have=0;
  for(int k=0;k<4;k++){boolean ok=s.canStyle(P4.STYLES[k]);if(Speaker.saved(hub,id,P4.STYLES[k])!=null)have++;paint(styles[k],style==P4.STYLES[k]);styles[k].setEnabled(ready&&ok&&!s.recording);styles[k].setAlpha(ok||style==P4.STYLES[k]?1:.45f);}
  eq.setVisibility(have==4&&!s.recording?View.GONE:View.VISIBLE);
  eq.setText(s.recording?ready?"Записано "+s.styles.size()+" из 4. Вернитесь в приложение JBL и нажмите Vocal, Energetic, Chill, Signature с паузой 10 секунд. Счётчик виден и в шторке.":"Подождите несколько секунд…":"Приложению нужно один раз запомнить стили вашей колонки. Записано "+have+" из 4. Сначала откройте страницу Go 5 в приложении JBL, вернитесь сюда и нажмите «Записать стили».");
  record.setText(s.recording?"Закончить запись":have==4?"Записать стили заново":"Записать стили");record.setEnabled(ready||s.recording);
  undo.setEnabled(usable&&s.changed());undo.setAlpha(undo.isEnabled()?1:.5f);
 }
 private void record(){
  Speaker s=mine();if(s==null)return;
  if(!s.recording&&Monitor.self==null)try{startForegroundService(new android.content.Intent(this,Monitor.class));}catch(IllegalStateException|SecurityException e){hub.log("FGS "+e.getClass().getSimpleName());}
  s.record(!s.recording);
  drawn="";hub.changed();
 }
 private interface Change{void to(boolean on);}
 private Switch toggle(LinearLayout box,String name,String hint,Change c){
  LinearLayout row=group(true);row.setMinimumHeight(dp(48));box.addView(row,new LinearLayout.LayoutParams(-1,-2));
  LinearLayout words=flex(group(false));row.addView(words);title(words,name,18);
  if(hint!=null)text(words,hint,14,SOFT);
  Switch s=new Switch(this);s.setContentDescription(name);s.setMinHeight(dp(48));s.setMinWidth(dp(64));
  // Свайп по переключателю у края экрана не должен срабатывать как жест «Назад»
  s.addOnLayoutChangeListener((v,a,b,d,e,f,g,h,i)->v.setSystemGestureExclusionRects(java.util.List.of(new android.graphics.Rect(0,0,v.getWidth()+dp(40),v.getHeight()))));
  // Новое положение остаётся, только если колонка его подтвердила
  s.setOnCheckedChangeListener((b,v)->{if(filling||mine()==null)return;c.to(v);drawn="";render();});
  row.addView(s);return s;
 }
}
