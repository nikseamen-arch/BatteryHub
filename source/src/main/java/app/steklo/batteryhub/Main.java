package app.steklo.batteryhub;
import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public class Main extends Activity {
 private static final int MINT=0xff70dfae, INK=0xfff3f6fb, SOFT=0xffafb8c5, BODY=0xffc3cad4;
 private static final String CONNECT="android.permission.BLUETOOTH_CONNECT", SCAN="android.permission.BLUETOOTH_SCAN", NOTIFY="android.permission.POST_NOTIFICATIONS";
 Hub hub;
 LinearLayout page,nav;
 ScrollView scroll;
 int tab,restore=-1;
 boolean expanded;
 String pending,drawn="";
 private final Runnable ui=this::render;
 private final Handler clock=new Handler(Looper.getMainLooper());
 private final Runnable tick=new Runnable(){public void run(){render();clock.postDelayed(this,30000);}};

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
   :res!=R.drawable.ic_headphones?0:Probe.kind(hub,id)==2?R.drawable.pic_headphones_light:R.drawable.pic_headphones_dark;
  ImageView v;
  if(pic==0){v=chip(res,quiet?Show.GRAY:INK);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(dp(44),dp(44));p.setMargins(dp((size-44)/2f),dp((size-44)/2f),dp((size-44)/2f),dp((size-44)/2f));v.setLayoutParams(p);return v;}
  v=new ImageView(this);v.setImageResource(pic);v.setLayoutParams(new LinearLayout.LayoutParams(dp(size),dp(size)));v.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  if(quiet){android.graphics.ColorMatrix m=new android.graphics.ColorMatrix();m.setSaturation(0);v.setColorFilter(new android.graphics.ColorMatrixColorFilter(m));v.setImageAlpha(150);}
  return v;
 }
 ImageView refresh(String id){
  ImageView v=icon(R.drawable.ic_refresh,MINT,48);int p=dp(12);v.setPadding(p,p,p,p);
  v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),null,round(-1,24)));
  v.setContentDescription("Обновить заряд, "+hub.name(id));tap(v,()->request(id));return v;
 }

 // Жизненный цикл
 public void onCreate(Bundle b){
  super.onCreate(b);hub=Hub.get(this);
  if(b!=null){tab=b.getInt("tab");expanded=b.getBoolean("expanded");restore=b.getInt("scroll");pending=b.getString("pending");}
  LinearLayout root=group(false);
  scroll=new ScrollView(this);page=group(false);scroll.addView(page);
  root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  nav=group(true);nav.setPadding(dp(8),dp(6),dp(8),dp(8));root.addView(nav,new LinearLayout.LayoutParams(-1,-2));
  setContentView(root);
 }
 protected void onSaveInstanceState(Bundle b){
  b.putInt("tab",tab);b.putBoolean("expanded",expanded);b.putInt("scroll",scroll.getScrollY());b.putString("pending",pending);
  super.onSaveInstanceState(b);
 }
 public void onStart(){super.onStart();hub.ui=ui;hub.listen();hub.scan();clock.postDelayed(tick,30000);}
 public void onStop(){
  clock.removeCallbacks(tick);
  if(hub.ui==ui)hub.ui=null;
  if(!isChangingConfigurations())hub.stop();
  super.onStop();
 }

 // Разрешения и действия
 public void onRequestPermissionsResult(int code,String[] names,int[] results){
  super.onRequestPermissionsResult(code,names,results);
  if(code==2&&hub.allowed())try{startForegroundService(new Intent(this,Monitor.class));}
  catch(IllegalStateException|SecurityException e){hub.log("FGS "+e.getClass().getSimpleName());Toast.makeText(this,"Не удалось включить мониторинг, попробуйте ещё раз",Toast.LENGTH_LONG).show();}
  hub.scan();
  if(code==3&&pending!=null){String id=pending;pending=null;hub.ask(id);}
 }
 void request(String id){
  if(!hub.canScan()&&Probe.kind(hub,id)!=0){pending=id;requestPermissions(new String[]{SCAN,CONNECT},3);}
  else hub.ask(id);
 }
 void export(){
  startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_TITLE,"BatteryHub-"+Hub.VERSION+".txt"),9);
 }
 protected void onActivityResult(int code,int result,Intent data){
  super.onActivityResult(code,result,data);
  if(code!=9&&code!=10||result!=RESULT_OK||data==null||data.getData()==null)return;
  try(java.io.OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
   String report="Battery Hub "+Hub.VERSION+" / Android "+Build.VERSION.SDK_INT+" / "+Build.MODEL+"\n"+hub.p.getString("report","Нет запросов");
   if(code==10)report="JBL Go 5 / Android "+Build.VERSION.SDK_INT+"\n"+Listen.out;
   out.write(report.getBytes(java.nio.charset.StandardCharsets.UTF_8));
   Toast.makeText(this,"Отчёт сохранён",Toast.LENGTH_SHORT).show();
  }catch(Exception e){Toast.makeText(this,"Не удалось сохранить отчёт",Toast.LENGTH_LONG).show();}
 }
 void rename(String id){
  EditText e=new EditText(this);e.setText(hub.name(id));e.setSingleLine();
  FrameLayout box=new FrameLayout(this);box.setPadding(dp(20),dp(8),dp(20),0);box.addView(e);
  new AlertDialog.Builder(this).setTitle("Название устройства").setView(box).setPositiveButton("Сохранить",(d,w)->{
   String s=e.getText().toString().trim();hub.p.edit().putString("alias"+id,s.isEmpty()?null:s).apply();hub.changed();
  }).setNegativeButton("Отмена",null).show();
 }

 // Экран
 /** Всё, что видно на вкладке. Одинаковый снимок не перерисовывается и не сбивает нажатия. */
 private String snapshot(){
  StringBuilder b=new StringBuilder().append(tab).append(expanded).append(hub.p.getInt("theme",0)).append(hub.allowed()).append(hub.canScan()).append(hub.enabled()).append(Monitor.self!=null);
  if(tab==1){for(String id:logged())b.append(hub.name(id)).append(hub.p.getString("log"+id,""));return b.toString();}
  if(tab==2)return b.append(hub.p.getBoolean("showPhone",false)).append(widgets()).append(Listen.active==null?"":Listen.active.state).append(Listen.frames).toString();
  List<String> all=new ArrayList<>(hub.present());all.addAll(hub.devices.keySet());all.addAll(hub.past());all.add(Hub.PHONE);
  b.append(hub.visible(Hub.PHONE)).append(hub.p.getBoolean("paired",true));
  for(String id:all)b.append('|').append(hub.name(id)).append(hub.level(id)).append(hub.color(id)).append(status(id)).append(hub.error(id)).append(asked(id)).append(busy(id));
  return b.toString();
 }
 String asked(String id){Hub.Guess g=hub.guess(id);return g==null?"":g.level+"@"+g.at;}
 boolean busy(String id){return hub.active!=null&&hub.active.id.equals(id)||hub.polls.asked(id);}
 String status(String id){return hub.active!=null&&hub.active.id.equals(id)?"Читаю заряд…":hub.polls.asked(id)?"В очереди…":hub.note(id);}
 List<String> logged(){
  List<String> l=new ArrayList<>();
  for(String key:hub.p.getAll().keySet())if(key.startsWith("log")&&hub.visible(key.substring(3)))l.add(key.substring(3));
  l.sort((a,b)->Long.compare(hub.measured(b),hub.measured(a)));return l;
 }
 void render(){
  if(isFinishing())return;
  String now=snapshot();
  if(now.equals(drawn))return;
  drawn=now;
  int y=restore>=0?restore:scroll.getScrollY();restore=-1;
  page.removeAllViews();nav.removeAllViews();
  int side=Math.max(dp(16),(getResources().getDisplayMetrics().widthPixels-dp(600))/2);
  page.setPadding(side,dp(20),side,dp(16));
  int ground=amoled()?0xff000000:0xff101114;
  getWindow().getDecorView().setBackgroundColor(ground);getWindow().setStatusBarColor(ground);
  nav.setBackgroundColor(quietColor());getWindow().setNavigationBarColor(quietColor());
  tab(0,"Устройства",R.drawable.ic_battery);tab(1,"История",R.drawable.ic_history);tab(2,"Настройки",R.drawable.ic_settings);
  TextView head=text(page,tab==0?"Battery Hub":tab==1?"История":"Настройки",28,INK);
  head.setTypeface(Typeface.DEFAULT_BOLD);head.setPadding(dp(4),0,dp(4),0);
  if(tab==0)devices();else if(tab==1)history();else settings();
  scroll.post(()->scroll.scrollTo(0,y));
 }
 void tab(int index,String name,int res){
  boolean on=tab==index;int color=on?MINT:SOFT;
  LinearLayout l=group(false);l.setGravity(Gravity.CENTER);l.setMinimumHeight(dp(52));l.setSelected(on);
  l.addView(icon(res,color,24));TextView t=text(l,name,13,color);t.setTypeface(Typeface.create("sans-serif-medium",0));t.setGravity(Gravity.CENTER);
  l.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22ffffff),null,round(-1,16)));
  nav.addView(flex(l));tap(l,()->{if(tab!=index){tab=index;restore=0;render();}});
 }
 void devices(){
  if(!hub.allowed()){
   message("Нужен доступ к устройствам рядом","Без него Android не покажет наушники и колонки. Местоположение не используется.","Разрешить",()->requestPermissions(new String[]{CONNECT,SCAN},1));
   phone();return;
  }
  if(!hub.enabled()){
   message("Bluetooth выключен","Включите его, чтобы видеть заряд устройств.","Открыть настройки Bluetooth",()->startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)));
  }else{
   TextView t=text(page,Show.connected(hub.links.count()),14,SOFT);t.setPadding(dp(4),dp(2),dp(4),dp(4));
   if(!hub.canScan())message("Разрешите поиск рядом","Он нужен, чтобы читать заряд JBL Go 5 и AirPods Max.","Разрешить",()->requestPermissions(new String[]{SCAN,CONNECT},1));
   for(String id:hub.present())device(id);
  }
  phone();
  List<String> past=hub.past(),rest=new ArrayList<>(hub.devices.keySet());
  rest.removeAll(hub.present());rest.removeAll(past);
  if(hub.enabled()&&hub.present().isEmpty()&&past.isEmpty())message("Подключите наушники или колонку","Сопрягите устройство в настройках Android, и оно появится здесь.","Открыть настройки Bluetooth",()->startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)));
  for(String id:past)quiet(id);
  if(!rest.isEmpty()&&hub.p.getBoolean("paired",true)){
   LinearLayout row=group(true);row.setMinimumHeight(dp(48));row.setPadding(dp(4),0,dp(8),0);page.addView(row,new LinearLayout.LayoutParams(-1,-2));gap(row,6);
   TextView t=flex(text(row,"Другие сопряжённые: "+rest.size(),15,SOFT));t.setTypeface(Typeface.create("sans-serif-medium",0));
   ImageView arrow=icon(R.drawable.ic_chevron,SOFT,24);if(expanded)arrow.setRotation(180);row.addView(arrow);
   tap(row,()->{expanded=!expanded;render();});
   if(expanded){
    LinearLayout box=card(quietColor());box.setPadding(dp(16),dp(4),dp(6),dp(4));
    for(String id:rest){
     LinearLayout l=group(true);l.setMinimumHeight(dp(52));box.addView(l);
     LinearLayout words=flex(group(false));l.addView(words);
     name(words,id,16);
     if(busy(id)||!hub.error(id).isEmpty())text(words,busy(id)?status(id):hub.error(id),14,SOFT);
     l.addView(refresh(id));
    }
   }
  }
 }
 void phone(){if(hub.visible(Hub.PHONE))device(Hub.PHONE);}
 void message(String head,String body,String action,Runnable r){
  LinearLayout l=card();title(l,head,18);TextView t=text(l,body,15,BODY);gap(t,8);button(l,action,true,r);
 }
 TextView name(ViewGroup parent,String id,float size){
  TextView t=title(parent,hub.name(id),size);t.setMaxLines(2);t.setEllipsize(android.text.TextUtils.TruncateAt.END);
  tap(t,()->rename(id));return t;
 }
 void device(String id){
  boolean phone=id.equals(Hub.PHONE);
  int v=hub.value(id),color=hub.color(id);
  Hub.Guess guess=hub.guess(id);String error=busy(id)||guess!=null?"":hub.error(id);
  LinearLayout box=card(),row=group(true);box.addView(row);
  row.addView(picture(id,76,false));
  TextView n=flex(name(row,id,18));((LinearLayout.LayoutParams)n.getLayoutParams()).setMargins(dp(12),0,dp(12),0);
  if(hub.charging(id)&&error.isEmpty()&&guess==null)row.addView(icon(R.drawable.ic_bolt,color,28));
  text(row,hub.level(id),34,error.isEmpty()?color:Show.GRAY).setTypeface(Typeface.DEFAULT_BOLD);
  if(guess!=null){
   String level=Show.level(guess.level,Rules.rank(guess.source)==0);
   gap(text(box,Probe.kind(hub,id)==2?"Рядом нашлись одни AirPods Max, заряд "+level+". Это ваши наушники?":"Рядом нашлась одна такая колонка, заряд "+level+". Сверьте с приложением JBL: она ваша?",15,BODY),8);
   button(box,Probe.kind(hub,id)==2?"Да, мои":"Да, моя",true,()->hub.confirm(id,guess,true));button(box,"Нет",false,()->hub.confirm(id,guess,false));return;
  }
  if(!error.isEmpty()){
   gap(text(box,error+(v<0?"":" Показан прошлый замер, "+Show.age(hub.age(id))+"."),15,BODY),8);
   button(box,"Повторить",false,()->request(id));return;
  }
  ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
  LayerDrawable track=new LayerDrawable(new Drawable[]{round(0xff363b45,4),new ClipDrawable(round(color,4),Gravity.START,ClipDrawable.HORIZONTAL)});
  track.setId(0,android.R.id.background);track.setId(1,android.R.id.progress);
  bar.setProgressDrawable(track);bar.setProgress(Math.max(0,v));bar.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
  box.addView(bar,new LinearLayout.LayoutParams(-1,dp(8)));gap(bar,8);
  LinearLayout foot=group(true);foot.setMinimumHeight(dp(phone?32:48));box.addView(foot,new LinearLayout.LayoutParams(-1,-2));
  flex(text(foot,status(id),14,SOFT)).setPadding(0,dp(8),0,dp(8));
  if(!phone&&!busy(id))foot.addView(refresh(id));
  box.setPadding(dp(16),dp(14),dp(phone?16:10),dp(phone?10:4));
  if(!phone){row.setPadding(0,0,dp(6),0);((LinearLayout.LayoutParams)bar.getLayoutParams()).rightMargin=dp(6);}
 }
 /** Отключённое устройство с прошлым замером. */
 void quiet(String id){
  LinearLayout l=card(quietColor());l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);l.setPadding(dp(16),dp(12),dp(16),dp(12));
  l.addView(picture(id,56,true));
  LinearLayout words=flex(group(false));l.addView(words);((LinearLayout.LayoutParams)words.getLayoutParams()).setMargins(dp(12),0,dp(12),0);
  name(words,id,16).setTextColor(0xffd0d6de);text(words,status(id),14,Show.GRAY);
  title(l,hub.level(id),24).setTextColor(Show.GRAY);
 }
 void history(){
  for(String id:logged()){
   LinearLayout box=card();title(box,hub.name(id),18);
   for(String entry:hub.p.getString("log"+id,"").split(";")){
    String[] f=entry.split(",");if(f.length!=2)continue;
    LinearLayout line=group(true);line.setMinimumHeight(dp(32));box.addView(line);
    flex(text(line,android.text.format.DateFormat.format("d MMMM, HH:mm",Long.parseLong(f[0])),14,SOFT));
    title(line,f[1]+"%",16).setTextColor(Rules.color(Integer.parseInt(f[1])));
   }
  }
  if(page.getChildCount()==1)text(card(),"Пока нет измерений",16,SOFT);
 }
 void settings(){
  LinearLayout rec=card();title(rec,"Запись ответов JBL (тест)",18);
  gap(text(rec,Listen.active!=null?Listen.active.state+" Получено ответов: "+Listen.frames:Monitor.self==null?"Сначала включите мониторинг ниже, иначе Android усыпит запись.":Listen.out.length()>0?"Запись остановлена. Получено ответов: "+Listen.frames:"Откройте Go 5 в приложении JBL, вернитесь сюда и нажмите «Начать».",15,BODY),6);
  if(Listen.active!=null)button(rec,"Остановить запись",true,Listen::stop);
  else{
   if(Monitor.self!=null)button(rec,"Начать запись",true,()->{Listen.start(hub);render();});
   if(Listen.out.length()>0)button(rec,"Сохранить запись TXT",false,()->startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_TITLE,"JBL-Go5.txt"),10));
  }
  LinearLayout display=card();title(display,"Отображение",18);
  toggle(display,"Показывать заряд телефона","showPhone");
  toggle(display,"Другие сопряжённые устройства","paired");
  LinearLayout box=card();title(box,"Фоновое наблюдение",18);
  gap(text(box,"Показывает заряд в шторке и предупреждает о низком. После перезагрузки телефона включите снова.",14,SOFT),6);
  toggle(box,"Автозапрос, примерно каждые 5 минут","auto");
  toggle(box,"Предупреждения 20, 10 и 5%","alerts");
  button(box,Monitor.self==null?"Включить мониторинг":"Остановить мониторинг",Monitor.self==null,()->{
   if(Monitor.self!=null)stopService(new Intent(this,Monitor.class));
   else requestPermissions(new String[]{CONNECT,SCAN,NOTIFY},2);
  });
  LinearLayout style=card();title(style,"Оформление",18);
  button(style,amoled()?"Тема: AMOLED":"Тема: графит",false,()->{hub.p.edit().putInt("theme",amoled()?0:1).apply();hub.changed();});
  LinearLayout desk=card();title(desk,"Виджеты",18);
  Map<Integer,String> placed=widgets();
  gap(text(desk,placed.isEmpty()?"Добавьте виджет на рабочий стол, и здесь появятся его вид и прозрачность.":"Размер меняется на рабочем столе: удерживайте виджет и потяните за край.",14,SOFT),6);
  placed.forEach((id,label)->button(desk,label,false,()->startActivity(new Intent(this,Setup.class).putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID,id))));
  LinearLayout report=card();title(report,"Диагностика",18);
  gap(text(report,"В отчёте нет имён, адресов и серийных номеров.",14,SOFT),6);
  button(report,"Сохранить отчёт TXT",false,this::export);
  button(report,"Очистить журнал",false,()->new AlertDialog.Builder(this).setTitle("Очистить журнал?").setMessage("История заряда останется.").setPositiveButton("Очистить",(d,w)->{
   hub.p.edit().remove("report").apply();hub.log("=== Battery Hub "+Hub.VERSION+", журнал очищен ===");Toast.makeText(this,"Журнал очищен",Toast.LENGTH_SHORT).show();
  }).setNegativeButton("Отмена",null).show());
  TextView t=text(page,"Чтобы переименовать устройство, нажмите на его название.\nBattery Hub "+Hub.VERSION,14,SOFT);gap(t,14);t.setPadding(dp(4),0,dp(4),0);
 }
 Map<Integer,String> widgets(){
  Map<Integer,String> m=new LinkedHashMap<>();
  Widget.placed(this).forEach((id,k)->m.put(id,(Widget.list(hub,id,k)?"Список":"Дуги")+", прозрачность "+(100-Widget.alpha(hub,id))+"%"));
  return m;
 }
 void toggle(LinearLayout l,String name,String key){
  Switch s=new Switch(this);s.setText(name);s.setTextSize(16);s.setTextColor(INK);s.setMinHeight(dp(52));
  s.setChecked(hub.p.getBoolean(key,!key.equals("showPhone")));
  s.setOnCheckedChangeListener((b,on)->{
   hub.p.edit().putBoolean(key,on).apply();
   if(key.equals("showPhone")){if(on)hub.phone();else getSystemService(NotificationManager.class).cancel(Hub.PHONE,2);}
   if(key.equals("auto"))hub.sync();else hub.changed();
  });
  l.addView(s,new LinearLayout.LayoutParams(-1,-2));
 }
}
