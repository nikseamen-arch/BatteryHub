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
 private String id,drawn="";
 private ScrollView scroll;
 private final Runnable ui=this::render;

 public void onCreate(Bundle b){
  super.onCreate(b);hub=Hub.get(this);id=getIntent().getStringExtra("id");
  if(id==null||!hub.p.getBoolean("remote",false)||Probe.kind(hub,id)!=1){finish();return;}
  scroll=new ScrollView(this);page=group(false);scroll.addView(page);setContentView(scroll);
 }
 public void onStart(){
  super.onStart();if(isFinishing())return;
  hub.ui=ui;hub.listen();
  if(hub.speaker==null||!hub.speaker.id.equals(id)){if(hub.speaker!=null)hub.speaker.close();new Speaker(hub,id).open();}
  render();
 }
 public void onStop(){
  // В тестовой сборке при включённом мониторинге канал остаётся открыт, чтобы записать стили из приложения JBL
  boolean record=getPackageName().endsWith(".debug")&&Monitor.self!=null&&!isFinishing();
  if(!isChangingConfigurations()&&!record&&hub.speaker!=null)hub.speaker.close();
  if(hub.ui==ui)hub.ui=null;
  if(!isChangingConfigurations())hub.stop();
  super.onStop();
 }
 private static int value(Speaker s,int field){Integer v=s.values.get(field);return v==null?-1:v;}
 void render(){
  Speaker s=hub.speaker;if(isFinishing()||s==null)return;
  String now=s.state+s.note+s.values+s.start+s.styles+hub.level(id)+hub.color(id)+hub.name(id);
  if(now.equals(drawn))return;
  drawn=now;int y=scroll.getScrollY();
  int side=Math.max(dp(16),(getResources().getDisplayMetrics().widthPixels-dp(600))/2),ground=amoled()?0xff000000:0xff101114;
  page.removeAllViews();page.setPadding(side,dp(8),side,dp(20));
  getWindow().getDecorView().setBackgroundColor(ground);getWindow().setStatusBarColor(ground);getWindow().setNavigationBarColor(ground);
  LinearLayout top=group(true);page.addView(top);
  ImageView back=icon(R.drawable.ic_back,INK,48);int p=dp(11);back.setPadding(p,p,p,p);back.setContentDescription("Назад");
  back.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),null,round(-1,24)));tap(back,this::finish);top.addView(back);((LinearLayout.LayoutParams)back.getLayoutParams()).leftMargin=-dp(8);
  text(top,"Управление",22,INK).setTypeface(Typeface.DEFAULT_BOLD);
  LinearLayout head=group(true);page.addView(head,new LinearLayout.LayoutParams(-1,-2));head.addView(picture(id,84,false));
  LinearLayout words=flex(group(false));head.addView(words);((LinearLayout.LayoutParams)words.getLayoutParams()).setMargins(dp(12),0,dp(12),0);
  title(words,hub.name(id),20);
  TextView state=text(words,s.note,14,s.busy()?INK:SOFT);state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  text(head,hub.level(id),26,hub.color(id)).setTypeface(Typeface.DEFAULT_BOLD);
  if(s.state==Speaker.FAILED){
   message(s.note,"Проверьте, что Go 5 включена и лежит рядом с телефоном. Если открыто приложение JBL, закройте его.","Повторить",s::connect);return;
  }
  if(s.state==Speaker.UNKNOWN){
   message(s.note,"Настройки меняются только у вашей Go 5. На главном экране ответьте, она ли это.","К вопросу",this::finish);return;
  }
  if(s.state==Speaker.READY&&s.refused){LinearLayout l=card();title(l,"Колонка не приняла настройку",18);gap(text(l,"На экране показано то, что стоит на самом деле. Если открыто приложение JBL, закройте его и нажмите ещё раз.",15,BODY),8);}
  int light=value(s,P4.LIGHT),effect=value(s,P4.EFFECT),boost=value(s,P4.BOOST);
  LinearLayout box=card();
  toggle(box,"Подсветка",null,light,light>0,()->s.set(P4.LIGHT,light>0?0:0x80));
  for(int i=0;i<4;i+=2){
   LinearLayout row=group(true);box.addView(row,new LinearLayout.LayoutParams(-1,-2));gap(row,i==0?4:8);
   for(int k=i;k<i+2;k++){
    int code=CODES[k];View v=effect(NAMES[k],ICONS[k],light>0&&effect==code);
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-1,1);if(k>i)lp.leftMargin=dp(8);row.addView(v,lp);
    boolean usable=light>0&&s.state==Speaker.READY;v.setEnabled(usable);v.setAlpha(light>0||s.busy()&&light<0?1:.45f);tap(v,()->s.set(P4.EFFECT,code));
   }
  }
  toggle(card(),"Playtime Boost","Дольше играет от батареи",boost,boost==1,()->s.set(P4.BOOST,boost==1?0:1));
  if(getPackageName().endsWith(".debug")){
   LinearLayout eq=card();title(eq,"Эквалайзер: запись для разбора",18);
   gap(text(eq,"Сейчас стиль "+(value(s,P4.STYLE)<0?"—":String.format("%02X",value(s,P4.STYLE)))+". Записано стилей: "+s.styles.size()+". "+(Monitor.self==null?"Сначала включите мониторинг в настройках.":"Не закрывая этот экран, перейдите в приложение JBL и нажмите стили по порядку."),14,SOFT),6);
  }
  TextView undo=button(page,"Вернуть как было",false,s::undo);undo.setEnabled(s.state==Speaker.READY&&s.changed());undo.setAlpha(undo.isEnabled()?1:.5f);
  scroll.post(()->scroll.scrollTo(0,y));
 }
 private void message(String head,String body,String action,Runnable r){LinearLayout l=card();title(l,head,18);gap(text(l,body,15,BODY),8);button(l,action,true,r);}
 private void toggle(LinearLayout box,String name,String hint,int value,boolean on,Runnable r){
  LinearLayout row=group(true);row.setMinimumHeight(dp(48));box.addView(row,new LinearLayout.LayoutParams(-1,-2));
  LinearLayout words=flex(group(false));row.addView(words);title(words,name,18);
  if(hint!=null)text(words,hint,14,SOFT);
  Switch s=new Switch(this);s.setChecked(on);s.setContentDescription(name);s.setEnabled(value>=0&&hub.speaker.state==Speaker.READY);s.setMinHeight(dp(48));
  // Переключатель покажет новое значение, только когда колонка его подтвердит
  s.setOnCheckedChangeListener((b,v)->{if(v!=on){drawn="";r.run();}});
  row.addView(s);
 }
 private View effect(String name,int res,boolean on){
  LinearLayout l=group(true);l.setMinimumHeight(dp(58));l.setPadding(dp(12),dp(6),dp(8),dp(6));int ink=on?0xff10231a:0xffe3e9ef;
  l.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),round(on?MINT:chipColor(),16),null));l.setSelected(on);l.setClickable(true);
  l.addView(icon(res,ink,24));TextView t=title(l,name,15);t.setTextColor(ink);((LinearLayout.LayoutParams)t.getLayoutParams()).leftMargin=dp(9);return l;
 }
}
