package app.steklo.batteryhub;
import android.app.*;
import android.content.*;
import android.graphics.drawable.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;
public class Main extends Activity {
 Hub hub; LinearLayout page,nav;ScrollView scroll;int tab;
 int mint=0xff70dfae,gray=0xffafb8c5,white=0xfff3f6fb;
 int dp(int v){return Math.round(v*getResources().getDisplayMetrics().density);}
 LinearLayout group(boolean row){LinearLayout l=new LinearLayout(this);l.setOrientation(row?0:1);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
 void bg(View v,int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));v.setBackground(d);}
 TextView label(LinearLayout parent,String s,int size,int color){
  TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(0,dp(5),0,dp(5));parent.addView(t);return t;
 }
 void flex(View v){v.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));}
 TextView button(LinearLayout l,String s,Runnable r){
  TextView t=label(l,s,14,mint);t.setMinHeight(dp(48));t.setGravity(17);t.setOnClickListener(v->r.run());t.setPadding(dp(9),0,dp(9),0);return t;
 }
 LinearLayout card(){
  LinearLayout l=group(false);int p=dp(17);l.setPadding(p,p,p,p);bg(l,hub.p.getInt("theme",0)==0?0xff202329:0xff101112,24);
  LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(12);page.addView(l,lp);return l;
 }
 public void onCreate(Bundle b){
  super.onCreate(b);hub=Hub.get(this);tab=b==null?0:b.getInt("tab");
  LinearLayout root=group(false);root.setGravity(Gravity.TOP);scroll=new ScrollView(this);page=group(false);
  int pad=dp(18);page.setPadding(pad,pad,pad,pad);scroll.addView(page);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));nav=group(true);root.addView(nav);setContentView(root);
 }
 protected void onSaveInstanceState(Bundle b){b.putInt("tab",tab);super.onSaveInstanceState(b);}
 public void onStart(){super.onStart();hub.ui=this::render;hub.listen();hub.scan();}
 public void onStop(){hub.ui=null;hub.stop();super.onStop();}
 public void onRequestPermissionsResult(int code,String[] names,int[] results){
  super.onRequestPermissionsResult(code,names,results);
  if(code==3&&pending!=null){hub.read(hub.devices.get(pending));pending=null;}
  if(code==2&&hub.allowed())startForegroundService(new Intent(this,Monitor.class));hub.scan();
 }
 String pending;
 void request(String id){
  if(hub.active!=null)return;
  if(!hub.canScan()&&Probe.kind(hub,id)!=0){
   pending=id;requestPermissions(new String[]{"android.permission.BLUETOOTH_SCAN","android.permission.BLUETOOTH_CONNECT"},3);
  }else hub.read(hub.devices.get(id));
 }
 void export(){
  startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("text/plain").putExtra(Intent.EXTRA_TITLE,"BatteryHub-1.1.2.txt"),9);
 }
 protected void onActivityResult(int code,int result,Intent data){
  super.onActivityResult(code,result,data);
  if(code!=9||result!=RESULT_OK||data==null||data.getData()==null)return;
  try(java.io.OutputStream out=getContentResolver().openOutputStream(data.getData())){
   String report="Battery Hub 1.1.2 / Android "+Build.VERSION.SDK_INT+" / "+Build.MODEL+"\n"+hub.p.getString("report","Нет запросов");
   out.write(report.getBytes(java.nio.charset.StandardCharsets.UTF_8));
   Toast.makeText(this,"Отчёт сохранён",Toast.LENGTH_SHORT).show();
  }catch(Exception e){Toast.makeText(this,"Не удалось сохранить отчёт",Toast.LENGTH_LONG).show();}
 }
 void rename(String id){
  EditText e=new EditText(this);e.setText(hub.name(id));e.setSingleLine();
  new AlertDialog.Builder(this).setTitle("Название устройства").setView(e).setPositiveButton("Сохранить",(d,w)->{
   String s=e.getText().toString().trim();hub.p.edit().putString("alias"+id,s.isEmpty()?null:s).apply();hub.changed();
  }).setNegativeButton("Отмена",null).show();
 }
 void device(String id){
  int v=hub.value(id),color=Rules.color(v);boolean phone=id.equals(Hub.PHONE);
  LinearLayout box=card(),row=group(true);box.addView(row);
  TextView title=label(row,hub.name(id),19,white);flex(title);title.setOnClickListener(x->rename(id));
  label(row,v<0?"—":v+"%",32,color);
  label(box,(phone?"Телефон":hub.live.contains(id)?"Подключено":"Сопряжено")+"   ·   "+(v<0?"Нет данных":"Замер "+hub.time(id)),13,gray);
  
  ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
  bar.setProgressTintList(android.content.res.ColorStateList.valueOf(color));bar.setProgress(Math.max(0,v));box.addView(bar,-1,dp(18));
  if(!phone&&hub.devices.containsKey(id))button(box,hub.active==null?(Probe.kind(hub,id)==1?"Проверить JBL Go 5":Probe.kind(hub,id)==2?"Проверить AirPods Max":"Запросить заряд BLE"):"Идёт чтение…",()->request(id));
 }
 boolean expanded;
 void render(){
  if(isFinishing())return;
  page.removeAllViews();nav.removeAllViews();
  getWindow().getDecorView().setBackgroundColor(hub.p.getInt("theme",0)==0?0xff101114:0xff000000);
  String[] tabs={"Устройства","История","Настройки"};
  for(int i=0;i<3;i++){int j=i;TextView t=button(nav,tabs[i],()->{tab=j;scroll.scrollTo(0,0);render();});flex(t);t.setTextColor(tab==i?mint:gray);t.setTextSize(13);}
  LinearLayout head=group(true);page.addView(head);flex(label(head,tab==0?"Battery Hub":tabs[tab],28,white));
  if(tab==0){
   button(head,"Обновить",()->{hub.attempted.clear();hub.scan();});
   if(!hub.allowed())button(card(),"Разрешить доступ к устройствам рядом",()->requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT","android.permission.BLUETOOTH_SCAN"},1));
   else if(!hub.enabled())button(card(),"Открыть настройки Bluetooth",()->startActivity(new Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)));
   else label(page,"Подключено по Bluetooth · "+(hub.live.size()-1),14,gray);
   if(!hub.status.isEmpty()&&(hub.active!=null||!hub.status.endsWith("%")))label(page,hub.status,14,mint);
   if(hub.allowed()&&!hub.canScan())button(page,"Разрешить BLE-поиск JBL и AirPods",()->requestPermissions(new String[]{"android.permission.BLUETOOTH_SCAN","android.permission.BLUETOOTH_CONNECT"},1));
   for(String id:hub.live)if(!id.equals(Hub.PHONE))device(id);
   if(hub.visible(Hub.PHONE))device(Hub.PHONE);
   if(hub.live.size()==1&&hub.enabled())label(card(),"Подключите Bluetooth-устройство",16,white);

   if(hub.p.getBoolean("paired",true)){
    ArrayList<String> rest=new ArrayList<>(hub.devices.keySet());rest.removeAll(hub.live);
    if(!rest.isEmpty())button(page,(expanded?"▾  ":"▸  ")+"Сопряжённые · "+rest.size(),()->{expanded=!expanded;render();});
    if(expanded)for(String id:rest)device(id);
   }
  }else if(tab==1){
   for(String key:new TreeSet<>(hub.p.getAll().keySet()))if(key.startsWith("log")){
    String id=key.substring(3);if(!hub.visible(id))continue;LinearLayout box=card();label(box,hub.name(id),20,white);
    for(String entry:hub.p.getString(key,"").split(";")){
     String[] fields=entry.split(",");if(fields.length!=2)continue;
     LinearLayout line=group(true);box.addView(line);
     flex(label(line,android.text.format.DateFormat.format("dd MMM  HH:mm",Long.parseLong(fields[0])).toString(),14,gray));
     label(line,fields[1]+"%",16,Rules.color(Integer.parseInt(fields[1])));
    }
   }
   if(page.getChildCount()==1)label(card(),"Пока нет измерений",16,gray);
  }else{
   LinearLayout display=card();label(display,"Отображение",19,white);
   toggle(display,"Показывать заряд телефона","showPhone");
   toggle(display,"Сопряжённые устройства","paired");
   LinearLayout box=card();label(box,"Фоновое наблюдение",19,white);
   label(box,"Обновляет виджеты по событиям Android. После перезагрузки включите снова.",14,gray);
   button(box,Monitor.self==null?"Включить мониторинг":"Остановить",()->{
    if(Monitor.self!=null)stopService(new Intent(this,Monitor.class));
    else requestPermissions(new String[]{"android.permission.BLUETOOTH_CONNECT","android.permission.BLUETOOTH_SCAN","android.permission.POST_NOTIFICATIONS"},2);
   });
   toggle(box,"Автозапрос · JBL каждые 5 мин","auto");
   toggle(box,"Предупреждения 20 / 10 / 5 %","alerts");
   button(box,"Сохранить диагностику TXT",this::export);
   LinearLayout style=card();label(style,"Оформление",19,white);
   button(style,hub.p.getInt("theme",0)==0?"Тема · Графит   →   AMOLED":"Тема · AMOLED   →   Графит",()->{hub.p.edit().putInt("theme",1-hub.p.getInt("theme",0)).apply();hub.changed();});
   label(style,"Непрозрачность виджетов",15,gray);SeekBar seek=new SeekBar(this);seek.setProgress(hub.p.getInt("alpha",90));style.addView(seek,-1,dp(48));
   seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
    public void onProgressChanged(SeekBar s,int v,boolean user){}
    public void onStartTrackingTouch(SeekBar s){}
    public void onStopTrackingTouch(SeekBar s){hub.p.edit().putInt("alpha",s.getProgress()).apply();Widget.refresh(Main.this);}
   });
   label(page,"Нажмите на имя устройства для переименования. В виджетах показаны последние замеры. Нажмите на виджет, чтобы проверить время.",14,gray);
   label(page,"Battery Hub  ·  1.1.2",13,gray);
  }
 }
 void toggle(LinearLayout l,String title,String key){
  Switch s=new Switch(this);s.setText(title);s.setMinHeight(dp(52));s.setChecked(hub.p.getBoolean(key,!key.equals("showPhone")));s.setOnCheckedChangeListener((b,v)->{hub.p.edit().putBoolean(key,v).apply();if(key.equals("showPhone")){
   if(v)hub.phone();else getSystemService(NotificationManager.class).cancel(Hub.PHONE,2);
   hub.changed();
  }});l.addView(s);
 }
}
