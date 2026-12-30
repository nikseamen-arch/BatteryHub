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

public class Main extends Screen {
 private static final String CONNECT="android.permission.BLUETOOTH_CONNECT", SCAN="android.permission.BLUETOOTH_SCAN", NOTIFY="android.permission.POST_NOTIFICATIONS";
 private static final String ALL="*";
 LinearLayout nav;
 ScrollView scroll;
 int tab,restore=-1;
 boolean expanded;
 String pending,drawn="";
 private final Runnable ui=this::render;
 private final Handler clock=new Handler(Looper.getMainLooper());
 private final Runnable tick=new Runnable(){public void run(){render();clock.postDelayed(this,30000);}};

 /** Одна кнопка на весь экран: опрашивает всё подключённое по очереди. */
 ImageView refresh(){
  ImageView v=icon(R.drawable.ic_refresh,MINT,48);int p=dp(12);v.setPadding(p,p,p,p);
  v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),null,round(-1,24)));
  v.setContentDescription("Обновить заряд всех устройств");tap(v,this::requestAll);return v;
 }
 void requestAll(){
  if(!hub.canScan()){pending=ALL;requestPermissions(new String[]{SCAN,CONNECT},3);return;}
  askAll();
 }
 /** Устройства, у которых заряд по запросу не читается, не трогаем: он приходит от Android. Незнакомое пробуем один раз. */
 private void askAll(){for(String id:hub.present())if(hub.pollable(id)||hub.value(id)<0&&hub.p.getInt("ble"+id,-1)<0)hub.ask(id);}

 // Жизненный цикл
 public void onCreate(Bundle b){
  super.onCreate(b);hub=Hub.get(this);
  if(b!=null){tab=Math.min(1,b.getInt("tab"));expanded=b.getBoolean("expanded");restore=b.getInt("scroll");pending=b.getString("pending");}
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
  if(code==2&&hub.allowed())try{hub.p.edit().putBoolean("monitor",true).apply();startForegroundService(new Intent(this,Monitor.class));}
  catch(IllegalStateException|SecurityException e){hub.log("FGS "+e.getClass().getSimpleName());Toast.makeText(this,"Не удалось включить мониторинг, попробуйте ещё раз",Toast.LENGTH_LONG).show();}
  hub.scan();
  if(code==3&&pending!=null){String id=pending;pending=null;if(!ALL.equals(id))hub.ask(id);else askAll();}
 }
 void request(String id){
  if(!hub.canScan()&&Probe.kind(hub,id)!=0&&Probe.kind(hub,id)!=3){pending=id;requestPermissions(new String[]{SCAN,CONNECT},3);}
  else hub.ask(id);
 }
 void export(){
  startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_TITLE,"BatteryHub-"+Hub.VERSION+".txt"),9);
 }
 protected void onActivityResult(int code,int result,Intent data){
  super.onActivityResult(code,result,data);
  if(code!=9||result!=RESULT_OK||data==null||data.getData()==null)return;
  try(java.io.OutputStream out=getContentResolver().openOutputStream(data.getData(),"wt")){
   String report="Battery Hub "+Hub.VERSION+" / Android "+Build.VERSION.SDK_INT+" / "+Build.MODEL+"\n"+hub.p.getString("report","Нет запросов");
   out.write(report.getBytes(java.nio.charset.StandardCharsets.UTF_8));
   Toast.makeText(this,"Отчёт сохранён",Toast.LENGTH_SHORT).show();
  }catch(Exception e){Toast.makeText(this,"Не удалось сохранить отчёт",Toast.LENGTH_LONG).show();}
 }

 // Экран
 /** Всё, что видно на вкладке. Одинаковый снимок не перерисовывается и не сбивает нажатия. */
 private String snapshot(){
  StringBuilder b=new StringBuilder().append(tab).append(expanded).append(hub.p.getInt("theme",0)).append(hub.allowed()).append(hub.canScan()).append(hub.enabled()).append(Monitor.self!=null).append(hub.p.getBoolean("monitor",false));
  if(tab==1)return b.append(hub.p.getBoolean("showPhone",false)).append(widgets()).toString();
  List<String> all=new ArrayList<>(hub.present());all.addAll(hub.devices.keySet());all.addAll(hub.past());all.add(Hub.PHONE);
  b.append(hub.visible(Hub.PHONE)).append(hub.p.getBoolean("remote",false)).append(hub.p.getBoolean("paired",true));
  for(String id:all)b.append('|').append(hub.name(id)).append(hub.level(id)).append(hub.color(id)).append(status(id)).append(hub.error(id)).append(asked(id)).append(busy(id)).append(hub.p.getString("parts"+id,""));
  return b.toString();
 }
 String asked(String id){Hub.Guess g=hub.guess(id);return g==null?"":g.level+"@"+g.at;}
 boolean busy(String id){return hub.active!=null&&hub.active.id.equals(id)||hub.polls.asked(id);}
 String status(String id){return hub.active!=null&&hub.active.id.equals(id)?"Читаю заряд…":hub.polls.asked(id)?"В очереди…":hub.note(id);}
 void render(){
  if(isFinishing())return;
  if(Monitor.self==null&&hub.p.getBoolean("monitor",false)&&hub.allowed()&&!hub.present().isEmpty()&&hub.ui==ui)Wake.start(hub,false);
  String now=snapshot();
  if(now.equals(drawn))return;
  drawn=now;
  int y=restore>=0?restore:scroll.getScrollY();restore=-1;
  page.removeAllViews();nav.removeAllViews();
  int side=Math.max(dp(16),(getResources().getDisplayMetrics().widthPixels-dp(tab==1&&wide()?920:600))/2);
  page.setPadding(side,dp(20),side,dp(16));
  int ground=amoled()?0xff000000:0xff101114;
  getWindow().getDecorView().setBackgroundColor(ground);getWindow().setStatusBarColor(ground);
  nav.setBackgroundColor(quietColor());getWindow().setNavigationBarColor(quietColor());
  tab(0,"Устройства",R.drawable.ic_battery);tab(1,"Настройки",R.drawable.ic_settings);
  LinearLayout top=group(true),words=flex(group(false));page.addView(top,new LinearLayout.LayoutParams(-1,-2));top.addView(words);top.setPadding(dp(4),0,0,0);
  text(words,tab==0?"Battery Hub":"Настройки",28,INK).setTypeface(Typeface.DEFAULT_BOLD);
  if(tab==0&&hub.enabled()){text(words,Show.connected(hub.links.count()),14,SOFT);if(!hub.present().isEmpty())top.addView(refresh());}
  if(tab==0)devices();else settings();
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
   if(!hub.canScan())message("Разрешите поиск рядом","Он нужен, чтобы читать заряд JBL Go 5 и AirPods Max.","Разрешить",()->requestPermissions(new String[]{SCAN,CONNECT},1));
   for(String id:hub.present())device(id);
  }
  phone();
  List<String> past=hub.past(),rest=new ArrayList<>(hub.devices.keySet());
  rest.removeAll(hub.present());rest.removeAll(past);
  if(hub.enabled()&&hub.present().isEmpty()&&past.isEmpty())message("Подключите наушники или колонку","Сопрягите устройство в настройках Android, и оно появится здесь.","Открыть настройки Bluetooth",()->startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)));
  // Неподключённые: сначала с прошлым замером, свежие выше
  List<String> others=new ArrayList<>(past);others.addAll(rest);
  if(others.isEmpty()||!hub.p.getBoolean("paired",true))return;
  boolean alone=hub.present().isEmpty(),open=expanded||alone;
  LinearLayout row=group(true);row.setMinimumHeight(dp(48));row.setPadding(dp(4),0,dp(8),0);page.addView(row,new LinearLayout.LayoutParams(-1,-2));gap(row,6);
  TextView t=flex(text(row,"Сопряжённые  ·  "+others.size(),15,SOFT));t.setTypeface(Typeface.create("sans-serif-medium",0));
  if(!alone){ImageView arrow=icon(R.drawable.ic_chevron,SOFT,24);if(open)arrow.setRotation(180);row.addView(arrow);tap(row,()->{expanded=!expanded;render();});}
  if(!open)return;
  LinearLayout box=card(quietColor());gap(box,0);box.setPadding(dp(14),dp(4),dp(14),dp(4));
  for(String id:others)other(box,id);
  TextView hint=text(page,"Удерживайте устройство, чтобы переименовать",13,Show.GRAY);gap(hint,10);hint.setPadding(dp(4),0,dp(4),0);
 }
 void phone(){if(hub.visible(Hub.PHONE))device(Hub.PHONE);}
 void message(String head,String body,String action,Runnable r){
  LinearLayout l=card();title(l,head,18);TextView t=text(l,body,15,BODY);gap(t,8);button(l,action,true,r);
 }
 TextView name(ViewGroup parent,String id,float size){
  TextView t=title(parent,hub.name(id),size);t.setMaxLines(2);t.setEllipsize(android.text.TextUtils.TruncateAt.END);return t;
 }
 /** Долгое нажатие переименовывает, обычное открывает управление, если оно есть. */
 private void press(View v,String id,boolean open){
  v.setBackground(new RippleDrawable(ColorStateList.valueOf(0x22ffffff),v.getBackground(),null));
  v.setOnLongClickListener(x->{rename(id);return true;});
  if(open)tap(v,()->startActivity(new Intent(this,Probe.kind(hub,id)>=2?Ears.class:Remote.class).putExtra("id",id)));
 }
 void device(String id){
  int v=hub.value(id),color=hub.color(id);
  Hub.Guess guess=hub.guess(id);String error=busy(id)||guess!=null?"":hub.error(id);
  boolean plain=guess==null&&error.isEmpty(),open=plain&&remote(id),bolt=plain&&hub.charging(id);
  LinearLayout box=card(),row=group(true);gap(box,8);box.setPadding(dp(14),dp(10),dp(14),dp(12));box.addView(row);press(box,id,open);
  row.addView(picture(id,54,false));
  TextView n=flex(name(row,id,17));((LinearLayout.LayoutParams)n.getLayoutParams()).setMargins(dp(12),0,dp(10),0);
  if(bolt)row.addView(icon(R.drawable.ic_bolt,color,24));
  text(row,hub.level(id),28,error.isEmpty()?color:Show.GRAY).setTypeface(Typeface.DEFAULT_BOLD);
  if(open){ImageView go=icon(R.drawable.ic_chevron,SOFT,22);go.setRotation(-90);go.setTag("open");row.addView(go);LinearLayout.LayoutParams p=(LinearLayout.LayoutParams)go.getLayoutParams();p.leftMargin=dp(4);p.rightMargin=-dp(4);}
  if(guess!=null){
   String level=Show.level(guess.level,Rules.rank(guess.source)==0);
   gap(text(box,Probe.kind(hub,id)==2?"Рядом нашлись одни AirPods Max, заряд "+level+". Это ваши наушники?":"Рядом нашлась одна такая колонка, заряд "+level+". Сверьте с приложением JBL: она ваша?",15,BODY),6);
   button(box,Probe.kind(hub,id)==2?"Да, мои":"Да, моя",true,()->hub.confirm(id,guess,true));button(box,"Нет",false,()->hub.confirm(id,guess,false));return;
  }
  if(!error.isEmpty()){
   LinearLayout line=group(true);box.addView(line,new LinearLayout.LayoutParams(-1,-2));gap(line,4);
   flex(text(line,error+(v<0?"":" Показан прошлый замер, "+Show.age(hub.age(id))+"."),14,BODY));
   TextView again=button(line,"Повторить",false,()->request(id));again.setTextSize(15);again.setPadding(dp(16),0,dp(16),0);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.leftMargin=dp(12);again.setLayoutParams(p);return;
  }
  if(hub.parts(id)!=null)gap(columns(box,id),6);
  else{View bar=bar(v,color);box.addView(bar,new LinearLayout.LayoutParams(-1,dp(6)));gap(bar,8);}
  gap(text(box,status(id),14,SOFT),7);
  // Экранный диктор читает карточку одной фразой
  box.setContentDescription(hub.name(id)+", "+(hub.parts(id)!=null?hub.split(id).replace("Л ","левый ").replace("П ","правый ").replace("Кейс","кейс"):hub.level(id))+". "+status(id)+(open?". Открыть управление":""));
 }
 boolean remote(String id){int k=Probe.kind(hub,id);return hub.p.getBoolean("remote",false)&&(k==1||k>=2&&Pipe.supported())&&hub.link(id)==Links.ON;}
 /** Строка неподключённого устройства. */
 void other(LinearLayout box,String id){
  int v=hub.value(id);LinearLayout l=group(true);l.setMinimumHeight(dp(56));box.addView(l,new LinearLayout.LayoutParams(-1,-2));press(l,id,false);
  l.addView(picture(id,40,true));
  LinearLayout words=flex(group(false));l.addView(words);((LinearLayout.LayoutParams)words.getLayoutParams()).setMargins(dp(12),dp(6),dp(12),dp(6));
  name(words,id,16).setTextColor(0xffd0d6de);text(words,busy(id)?status(id):v<0?"Заряд неизвестен":"Последний замер "+Show.age(hub.age(id)),14,Show.GRAY);
  title(l,hub.level(id),17).setTextColor(Show.GRAY);
 }
 void settings(){
  // На раскрытом экране две колонки
  LinearLayout left=page,right=page,root=page;
  if(wide()){LinearLayout two=group(true);two.setGravity(Gravity.TOP);page.addView(two,new LinearLayout.LayoutParams(-1,-2));left=flex(group(false));right=flex(group(false));two.addView(left);two.addView(right);((LinearLayout.LayoutParams)right.getLayoutParams()).leftMargin=dp(12);}
  page=left;
  boolean on=hub.p.getBoolean("monitor",false)||Monitor.self!=null,run=Monitor.self!=null;
  LinearLayout box=card();
  row(box,"Фоновый мониторинг",on?run?"Включён, следит за устройствами":"Включён, ждёт подключения":"Выключен",on?MINT:SOFT,on,()->{
   if(on){hub.p.edit().putBoolean("monitor",false).apply();stopService(new Intent(this,Monitor.class));hub.changed();}
   else requestPermissions(new String[]{CONNECT,SCAN,NOTIFY},2);
  });
  gap(text(box,"Заряд в шторке и предупреждения о низком. Без подключений уведомление скрывается.",13,SOFT),2);line(box);
  row(box,"Автообновление заряда","Примерно каждые 5 минут","auto");
  row(box,"Предупреждения о низком заряде","20, 10 и 5%","alerts");
  LinearLayout speaker=card();
  row(speaker,"Управление устройствами","JBL Go 5 и AirPods"+(Pipe.supported()?"":" (им нужен Android 17)")+". Меняется только по вашему нажатию.","remote");
  LinearLayout display=card();
  row(display,"Заряд телефона","Показывать среди устройств","showPhone");
  row(display,"Сопряжённые устройства","Показывать неподключённые","paired");
  next(display,"Тема",amoled()?"AMOLED":"Графит",()->{hub.p.edit().putInt("theme",amoled()?0:1).apply();hub.changed();});
  page=right;
  LinearLayout desk=card();title(desk,"Виджеты",17);
  Map<Integer,String> placed=widgets();
  placed.forEach((id,label)->next(desk,label.startsWith("Список")?"Список":"Дуги",label.substring(label.indexOf(' ')+1),()->startActivity(new Intent(this,Setup.class).putExtra(android.appwidget.AppWidgetManager.EXTRA_APPWIDGET_ID,id))));
  gap(text(desk,(placed.isEmpty()?"Рабочий стол: добавьте виджет, и здесь появятся его вид и прозрачность.":"Размер: удерживайте виджет на рабочем столе и потяните за край.")+"\n\nЭкран блокировки: удерживайте его и нажмите на место под часами.",13,SOFT),4);
  LinearLayout report=card();title(report,"Диагностика",17);
  gap(text(report,"В отчёте нет имён, адресов и серийных номеров.",13,SOFT),4);
  next(report,"Сохранить отчёт TXT","",this::export);
  next(report,"Очистить журнал","",()->new AlertDialog.Builder(this).setTitle("Очистить журнал?").setMessage("Замеры останутся.").setPositiveButton("Очистить",(d,w)->{
   hub.p.edit().remove("report").apply();hub.log("=== Battery Hub "+Hub.VERSION+", журнал очищен ===");Toast.makeText(this,"Журнал очищен",Toast.LENGTH_SHORT).show();
  }).setNegativeButton("Отмена",null).show());
  page=root;
  TextView t=text(page,"Battery Hub "+Hub.VERSION,13,Show.GRAY);gap(t,14);t.setPadding(dp(4),0,dp(4),0);
 }
 boolean wide(){return getResources().getConfiguration().screenWidthDp>=700;}
 void line(LinearLayout l){View v=new View(this);v.setBackgroundColor(0xff2c313a);l.addView(v,new LinearLayout.LayoutParams(-1,Math.max(1,dp(1))));gap(v,10);((LinearLayout.LayoutParams)v.getLayoutParams()).bottomMargin=dp(4);}
 private LinearLayout words(LinearLayout parent,String name,String note,int color){
  LinearLayout r=group(true);r.setMinimumHeight(dp(56));parent.addView(r,new LinearLayout.LayoutParams(-1,-2));
  LinearLayout w=flex(group(false));r.addView(w);((LinearLayout.LayoutParams)w.getLayoutParams()).setMargins(0,dp(6),dp(12),dp(6));title(w,name,16);
  if(!note.isEmpty())gap(text(w,note,13,color),1);return r;
 }
 /** Строка с переключателем: нажимается целиком. */
 void row(LinearLayout parent,String name,String note,int color,boolean on,Runnable r){
  LinearLayout l=words(parent,name,note,color);Switch s=new Switch(this);s.setChecked(on);s.setClickable(false);s.setContentDescription(name);l.addView(s);tap(l,r);
 }
 void row(LinearLayout parent,String name,String note,String key){
  boolean on=hub.p.getBoolean(key,!key.equals("showPhone")&&!key.equals("remote"));
  row(parent,name,note,SOFT,on,()->{
   hub.p.edit().putBoolean(key,!on).apply();
   if(key.equals("showPhone")){if(!on)hub.phone();else getSystemService(NotificationManager.class).cancel(Hub.PHONE,2);}
   if(key.equals("auto"))hub.sync();
   drawn="";hub.changed();render();
  });
 }
 /** Строка со стрелкой. */
 void next(LinearLayout parent,String name,String value,Runnable r){
  LinearLayout l=words(parent,name,"",SOFT);if(!value.isEmpty())text(l,value,15,SOFT);
  ImageView go=icon(R.drawable.ic_chevron,SOFT,22);go.setRotation(-90);l.addView(go);((LinearLayout.LayoutParams)go.getLayoutParams()).leftMargin=dp(4);tap(l,r);
 }
 Map<Integer,String> widgets(){
  Map<Integer,String> m=new LinkedHashMap<>();
  Widget.placed(this).forEach((id,k)->m.put(id,(Widget.list(hub,id,k)?"Список":"Дуги")+", прозрачность "+(100-Widget.alpha(hub,id))+"%"));
  return m;
 }
}
