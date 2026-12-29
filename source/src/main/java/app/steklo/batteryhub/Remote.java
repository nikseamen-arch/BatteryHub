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
  if(hub.speaker==null||!hub.speaker.id.equals(id)){if(hub.speaker!=null)hub.speaker.close();new Speaker(hub,id).open();}
  render();
 }
 public void onStop(){
  boolean record=hub.speaker!=null&&hub.speaker.recording;
  if(!isChangingConfigurations()&&!record&&hub.speaker!=null)hub.speaker.close();
  if(hub.ui==ui)hub.ui=null;
  if(!isChangingConfigurations())hub.stop();
  if(hub!=null)hub.log("SCREEN close finishing="+isFinishing()+" rotate="+isChangingConfigurations());
  super.onStop();
 }
 private static int value(Speaker s,int field){Integer v=s.values.get(field);return v==null?-1:v;}
 private int mode=-1;
 private TextView state,level,eq,undo,record;private final View[] styles=new View[4];private Switch light,boost;private LinearLayout message;private TextView head,body;private Button action;
 private final View[] effects=new View[4];
 private final java.util.List<View> controls=new java.util.ArrayList<>();
 private boolean filling;

 /** Экран строится один раз, дальше меняются только надписи и цвета: ничего не прыгает. */
 private void build(){
  int side=Math.max(dp(16),(getResources().getDisplayMetrics().widthPixels-dp(600))/2),ground=amoled()?0xff000000:0xff101114;
  page.setPadding(side,dp(8),side,dp(20));
  getWindow().getDecorView().setBackgroundColor(ground);getWindow().setStatusBarColor(ground);getWindow().setNavigationBarColor(ground);
  LinearLayout top=group(true);page.addView(top);
  ImageView back=icon(R.drawable.ic_back,INK,48);int p=dp(11);back.setPadding(p,p,p,p);back.setContentDescription("Назад");
  back.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),null,round(-1,24)));tap(back,this::finish);top.addView(back);((LinearLayout.LayoutParams)back.getLayoutParams()).leftMargin=-dp(8);
  text(top,"Управление",22,INK).setTypeface(Typeface.DEFAULT_BOLD);
  LinearLayout row=group(true);page.addView(row,new LinearLayout.LayoutParams(-1,-2));row.addView(picture(id,84,false));
  LinearLayout words=flex(group(false));row.addView(words);((LinearLayout.LayoutParams)words.getLayoutParams()).setMargins(dp(12),0,dp(12),0);
  title(words,hub.name(id),20);
  state=text(words,"",14,SOFT);state.setLines(2);state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  level=text(row,"",26,INK);level.setTypeface(Typeface.DEFAULT_BOLD);

  message=card();head=title(message,"",18);body=text(message,"",15,BODY);gap(body,8);action=(Button)button(message,"",true,()->{});
  LinearLayout box=card();controls.add(box);
  light=toggle(box,"Подсветка",null,v->hub.speaker.set(P4.LIGHT,v?0x80:0));
  for(int i=0;i<4;i+=2){
   LinearLayout pair=group(true);box.addView(pair,new LinearLayout.LayoutParams(-1,-2));gap(pair,i==0?4:8);
   for(int k=i;k<i+2;k++){
    int code=CODES[k];effects[k]=effect(NAMES[k],ICONS[k]);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);if(k>i)lp.leftMargin=dp(8);pair.addView(effects[k],lp);
    tap(effects[k],()->{if(hub.speaker!=null)hub.speaker.set(P4.EFFECT,code);});
   }
  }
  LinearLayout play=card();controls.add(play);
  boost=toggle(play,"Playtime Boost","Дольше играет от батареи",v->hub.speaker.set(P4.BOOST,v?1:0));
  LinearLayout e=card();controls.add(e);title(e,"Эквалайзер",18);
  for(int i=0;i<4;i+=2){
   LinearLayout pair=group(true);e.addView(pair,new LinearLayout.LayoutParams(-1,-2));gap(pair,i==0?10:8);
   for(int k=i;k<i+2;k++){
    int code=P4.STYLES[k];styles[k]=effect(STYLE_NAMES[k],0);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);if(k>i)lp.leftMargin=dp(8);pair.addView(styles[k],lp);
    tap(styles[k],()->{if(hub.speaker!=null)hub.speaker.style(code);});
   }
  }
  eq=text(e,"",14,SOFT);gap(eq,10);record=button(e,"",false,this::record);
  undo=button(page,"Вернуть как было",false,()->{if(hub.speaker!=null)hub.speaker.undo();});controls.add(undo);
 }
 void render(){
  Speaker s=hub.speaker;if(isFinishing()||s==null)return;
  if(state==null)build();
  String now=s.recording+""+s.state+s.note+s.values+s.start+s.styles+hub.level(id)+hub.color(id)+(Monitor.self!=null);
  if(now.equals(drawn))return;
  drawn=now;boolean ready=s.state==Speaker.READY;
  state.setText(s.note);state.setTextColor(s.state==Speaker.READY&&s.refused?0xffff8a8a:s.busy()?INK:SOFT);
  level.setText(hub.level(id));level.setTextColor(hub.color(id));
  int m=s.state==Speaker.FAILED?1:s.state==Speaker.UNKNOWN?2:0;
  if(m!=mode){
   mode=m;message.setVisibility(m==0?View.GONE:View.VISIBLE);for(View v:controls)v.setVisibility(m==0?View.VISIBLE:View.GONE);
   if(m==1){action.setText("Повторить");tap(action,s::connect);}
   if(m==2){body.setText("Настройки меняются только у вашей Go 5. На главном экране ответьте, она ли это.");action.setText("К вопросу");tap(action,this::finish);}
  }
  if(m>0)head.setText(s.note);
  if(m==1)body.setText("Проверьте, что Go 5 включена и лежит рядом с телефоном. Если открыто приложение JBL, закройте его.");
  int on=value(s,P4.LIGHT),fx=value(s,P4.EFFECT),extra=value(s,P4.BOOST);
  filling=true;light.setChecked(on>0);boost.setChecked(extra==1);filling=false;
  boolean usable=ready&&!s.recording;light.setEnabled(usable&&on>=0);boost.setEnabled(usable&&extra>=0);
  for(int k=0;k<4;k++){paint(effects[k],on>0&&fx==CODES[k]);effects[k].setEnabled(usable&&on>0);effects[k].setAlpha(on==0?.45f:1);}
  int style=value(s,P4.STYLE),have=0;
  for(int k=0;k<4;k++){boolean ok=s.canStyle(P4.STYLES[k]);if(Speaker.saved(hub,P4.STYLES[k])!=null)have++;paint(styles[k],style==P4.STYLES[k]);styles[k].setEnabled(ready&&ok&&!s.recording);styles[k].setAlpha(ok||style==P4.STYLES[k]?1:.45f);}
  eq.setVisibility(have==4&&!s.recording?View.GONE:View.VISIBLE);
  eq.setText(s.recording?ready?"Записано "+s.styles.size()+" из 4. Вернитесь в приложение JBL и нажмите Vocal, Energetic, Chill, Signature с паузой 10 секунд. Счётчик виден и в шторке.":"Подождите несколько секунд…":"Приложению нужно один раз запомнить стили вашей колонки. Записано "+have+" из 4. Сначала откройте страницу Go 5 в приложении JBL, вернитесь сюда и нажмите «Записать стили».");
  record.setText(s.recording?"Закончить запись":have==4?"Записать стили заново":"Записать стили");record.setEnabled(ready||s.recording);
  undo.setEnabled(usable&&s.changed());undo.setAlpha(undo.isEnabled()?1:.5f);
 }
 private void record(){
  Speaker s=hub.speaker;if(s==null)return;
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
  s.setOnCheckedChangeListener((b,v)->{if(filling||hub.speaker==null)return;c.to(v);drawn="";render();});
  row.addView(s);return s;
 }
 private View effect(String name,int res){
  LinearLayout l=group(true);l.setMinimumHeight(dp(58));l.setPadding(dp(12),dp(6),dp(8),dp(6));l.setClickable(true);
  ImageView i=icon(res==0?R.drawable.ic_settings:res,INK,24);l.addView(i);TextView t=title(l,name,15);((LinearLayout.LayoutParams)t.getLayoutParams()).leftMargin=dp(res==0?0:9);
  if(res==0){i.setVisibility(View.GONE);l.setGravity(Gravity.CENTER);l.setMinimumHeight(dp(48));}
  paint(l,false);return l;
 }
 private void paint(View v,boolean on){
  if(v.getTag()!=null&&(Boolean)v.getTag()==on)return;
  v.setTag(on);v.setSelected(on);int ink=on?0xff10231a:0xffe3e9ef;LinearLayout l=(LinearLayout)v;
  l.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),round(on?MINT:chipColor(),16),null));
  ((ImageView)l.getChildAt(0)).setImageTintList(ColorStateList.valueOf(ink));((TextView)l.getChildAt(1)).setTextColor(ink);
 }
}
