package app.steklo.batteryhub;
import android.app.*;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.view.*;
import android.widget.*;

/** Общие элементы экранов приложения. */
abstract class Screen extends Activity {
 static final int MINT=0xff70dfae, INK=0xfff3f6fb, SOFT=0xffafb8c5, BODY=0xffc3cad4;
 Hub hub;
 LinearLayout page;
 /** Имя на экране управления. */
 private TextView label;

 // Кирпичики
 int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
 boolean amoled(){return hub.p.getInt("theme",0)!=0;}
 int cardColor(){return amoled()?0xff101112:0xff1d2026;}
 int quietColor(){return amoled()?0xff0a0b0c:0xff17191e;}
 int chipColor(){return amoled()?0xff1f2226:0xff2a2e36;}
 GradientDrawable round(int color,float radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 LinearLayout group(boolean row){LinearLayout l=new LinearLayout(this);l.setOrientation(row?0:1);if(row)l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 TextView text(ViewGroup parent,CharSequence s,float size,int color){
  TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);parent.addView(t);return t;
 }
 TextView title(ViewGroup parent,CharSequence s,float size){TextView t=text(parent,s,size,INK);t.setTypeface(Typeface.create("sans-serif-medium",0));return t;}
 <T extends View> T flex(T v){v.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));return v;}
 void gap(View v,int top){((LinearLayout.LayoutParams)v.getLayoutParams()).topMargin=dp(top);}
 LinearLayout card(int color){
  LinearLayout l=group(false);l.setPadding(dp(16),dp(14),dp(16),dp(14));l.setBackground(round(color,24));
  page.addView(l,new LinearLayout.LayoutParams(-1,-2));gap(l,10);return l;
 }
 LinearLayout card(){return card(cardColor());}
 void tap(View v,Runnable r){v.setOnClickListener(x->r.run());}
 TextView button(LinearLayout parent,String s,boolean strong,Runnable r){
  TextView t=new Button(this,null,0,android.R.style.Widget_Material_Button_Borderless);
  t.setText(s);t.setAllCaps(false);t.setTextSize(16);t.setTypeface(Typeface.create("sans-serif-medium",0));
  t.setTextColor(strong?0xff10231a:MINT);t.setMinHeight(dp(48));t.setGravity(Gravity.CENTER);
  t.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),round(strong?MINT:chipColor(),16),null));
  parent.addView(t,new LinearLayout.LayoutParams(-1,-2));gap(t,10);tap(t,r);return t;
 }
 ImageView icon(int res,int color,int size){ImageView v=new ImageView(this);v.setImageResource(res);v.setImageTintList(ColorStateList.valueOf(color));v.setLayoutParams(new LinearLayout.LayoutParams(dp(size),dp(size)));return v;}
 ImageView chip(int res,int color){ImageView v=icon(res,color,44);int p=dp(10);v.setPadding(p,p,p,p);v.setBackground(round(chipColor(),14));v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return v;}
 /** Рисунок устройства. Для незнакомого типа остаётся значок. */
 ImageView picture(String id,int size,boolean quiet){
  int res=hub.icon(id),pic=res==R.drawable.ic_speaker?R.drawable.pic_speaker:res==R.drawable.ic_watch?R.drawable.pic_watch:res==R.drawable.ic_phone?R.drawable.pic_phone
   :res!=R.drawable.ic_headphones?0:Probe.kind(hub,id)==3?R.drawable.pic_buds:Probe.kind(hub,id)==2?R.drawable.pic_headphones_light:R.drawable.pic_headphones_dark;
  ImageView v;
  if(pic==0){v=chip(res,quiet?Show.GRAY:INK);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(44),dp(44));p.setMargins(dp((size-44)/2f),dp((size-44)/2f),dp((size-44)/2f),dp((size-44)/2f));v.setLayoutParams(p);return v;}
  v=new ImageView(this);v.setImageResource(pic);v.setLayoutParams(new LinearLayout.LayoutParams(dp(size),dp(size)));v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  if(quiet){android.graphics.ColorMatrix m=new android.graphics.ColorMatrix();m.setSaturation(0);v.setColorFilter(new android.graphics.ColorMatrixColorFilter(m));v.setImageAlpha(150);}
  return v;
 }
 void rename(String id){
  EditText e=new EditText(this);e.setText(hub.name(id));e.setSingleLine();
  FrameLayout box=new FrameLayout(this);box.setPadding(dp(20),dp(8),dp(20),0);box.addView(e);
  new AlertDialog.Builder(this).setTitle("Название устройства").setView(box).setPositiveButton("Сохранить",(d,w)->{
   String s=e.getText().toString().trim();hub.p.edit().putString("alias"+id,s.isEmpty()?null:s).apply();if(label!=null)label.setText(hub.name(id));hub.changed();
  }).setNegativeButton("Отмена",null).show();
 }
 /** Верх экрана управления: «Назад», рисунок, имя. Возвращает строку состояния и процент. */
 TextView[] header(String id){
  int side=Math.max(dp(16),(getResources().getDisplayMetrics().widthPixels-dp(600))/2),ground=amoled()?0xff000000:0xff101114;
  page.setPadding(side,dp(8),side,dp(20));
  getWindow().getDecorView().setBackgroundColor(ground);getWindow().setStatusBarColor(ground);getWindow().setNavigationBarColor(ground);
  LinearLayout top=group(true);page.addView(top);
  ImageView back=icon(R.drawable.ic_back,INK,48);int p=dp(11);back.setPadding(p,p,p,p);back.setContentDescription("Назад");
  back.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),null,round(-1,24)));tap(back,this::finish);top.addView(back);((LinearLayout.LayoutParams)back.getLayoutParams()).leftMargin=-dp(8);
  text(top,"Управление",22,INK).setTypeface(Typeface.DEFAULT_BOLD);
  LinearLayout row=group(true);page.addView(row,new LinearLayout.LayoutParams(-1,-2));row.addView(picture(id,84,false));
  LinearLayout words=flex(group(false));row.addView(words);((LinearLayout.LayoutParams)words.getLayoutParams()).setMargins(dp(12),0,dp(12),0);
  label=title(words,hub.name(id),20);label.setMaxLines(2);label.setEllipsize(android.text.TextUtils.TruncateAt.END);
  TextView state=text(words,"",14,SOFT);state.setLines(2);state.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
  TextView level=text(row,"",26,INK);level.setTypeface(Typeface.DEFAULT_BOLD);
  ImageView pen=icon(R.drawable.ic_pen,MINT,48);int q=dp(13);pen.setPadding(q,q,q,q);pen.setContentDescription("Переименовать");
  pen.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),null,round(-1,24)));tap(pen,()->rename(id));row.addView(pen);((LinearLayout.LayoutParams)pen.getLayoutParams()).rightMargin=-dp(10);
  return new TextView[]{state,level};
 }
 /** Три колонки: левый, правый, кейс. Прошлый замер серый и со временем. */
 LinearLayout columns(LinearLayout parent,String id){
  LinearLayout l=group(true);l.setGravity(Gravity.TOP);parent.addView(l,new LinearLayout.LayoutParams(-1,-2));l.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_YES);
  long[][] a=hub.parts(id);if(a==null)return l;
  StringBuilder say=new StringBuilder();
  for(int i=0;i<3;i++){
   boolean old=hub.old(id,a[i]),plug=a[i][1]==1&&!old;int v=(int)a[i][0],color=old?Show.GRAY:Rules.color(v);
   LinearLayout c=flex(group(false));l.addView(c);if(i>0)((LinearLayout.LayoutParams)c.getLayoutParams()).leftMargin=dp(14);
   String when=old&&v>=0&&!hub.stale(id)?", "+(android.text.format.DateUtils.isToday(a[i][2])?android.text.format.DateFormat.format("HH:mm",a[i][2]):android.text.format.DateFormat.format("dd.MM",a[i][2])):"";
   TextView n=text(c,Hub.PARTS[i]+when,14,SOFT);n.setMaxLines(1);
   LinearLayout row=group(true);c.addView(row);TextView t=text(row,v<0?"—":v+"%",21,color);t.setTypeface(Typeface.DEFAULT_BOLD);
   if(plug)row.addView(icon(R.drawable.ic_bolt,color,18));
   ProgressBar bar=bar(v,color);c.addView(bar,new LinearLayout.LayoutParams(-1,dp(6)));gap(bar,4);
   say.append(Hub.PARTS[i]).append(' ').append(v<0?"неизвестно":v+"%").append(plug?", заряжается":old&&v>=0?", прошлый замер":"").append(". ");
  }
  l.setContentDescription(say);return l;
 }
 ProgressBar bar(int v,int color){
  ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
  LayerDrawable track=new LayerDrawable(new Drawable[]{round(0xff363b45,4),new ClipDrawable(round(color,4),Gravity.START,ClipDrawable.HORIZONTAL)});
  track.setId(0,android.R.id.background);track.setId(1,android.R.id.progress);
  bar.setProgressDrawable(track);bar.setProgress(Math.max(0,v));bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);return bar;
 }
 View option(String name,int res){
  LinearLayout l=group(true);l.setMinimumHeight(dp(58));l.setPadding(dp(12),dp(6),dp(8),dp(6));l.setClickable(true);
  ImageView i=icon(res==0?R.drawable.ic_settings:res,INK,24);l.addView(i);TextView t=title(l,name,15);((LinearLayout.LayoutParams)t.getLayoutParams()).leftMargin=dp(res==0?0:9);
  if(res==0){i.setVisibility(View.GONE);l.setGravity(Gravity.CENTER);l.setMinimumHeight(dp(48));}
  paint(l,false);return l;
 }
 /** Выбранный вариант зелёный. */
 void paint(View v,boolean on){
  if(v.getTag()!=null&&(Boolean)v.getTag()==on)return;
  v.setTag(on);v.setSelected(on);int ink=on?0xff10231a:0xffe3e9ef;LinearLayout l=(LinearLayout)v;
  l.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),round(on?MINT:chipColor(),16),null));
  ((ImageView)l.getChildAt(0)).setImageTintList(ColorStateList.valueOf(ink));View n=l.getChildAt(1);((TextView)(n instanceof ViewGroup?((ViewGroup)n).getChildAt(0):n)).setTextColor(ink);
 }
}
