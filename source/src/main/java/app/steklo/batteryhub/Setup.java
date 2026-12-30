package app.steklo.batteryhub;
import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.os.Bundle;
import android.util.SizeF;
import android.view.*;
import android.widget.*;

/** Вид и прозрачность одного виджета. Изменения сразу видны на рабочем столе. */
public class Setup extends Activity {
 private Hub hub;
 private int id,kind,alpha;
 private boolean list;
 private SizeF size;
 private ImageView preview;
 private TextView percent;
 private Button arcs,rows;

 private int dp(float v){return Math.round(v*getResources().getDisplayMetrics().density);}
 private GradientDrawable round(int color,float radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 private TextView text(ViewGroup parent,String s,float size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);parent.addView(t);return t;}
 private Button button(String s,Runnable r){
  Button b=new Button(this,null,0,android.R.style.Widget_Material_Button_Borderless);
  b.setText(s);b.setAllCaps(false);b.setTextSize(16);b.setMinHeight(dp(48));b.setTypeface(Typeface.create("sans-serif-medium",0));b.setOnClickListener(v->r.run());return b;
 }
 private void tone(Button b,boolean on){
  b.setBackground(new RippleDrawable(ColorStateList.valueOf(0x33ffffff),round(on?0xff70dfae:0xff1d2026,16),null));
  b.setTextColor(on?0xff10231a:0xffe3e9ef);b.setSelected(on);
 }
 private static LinearLayout.LayoutParams below(int w,int h,int top){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(w,h);p.topMargin=top;return p;}

 public void onCreate(Bundle b){
  super.onCreate(b);
  id=getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,AppWidgetManager.INVALID_APPWIDGET_ID);
  Integer k=Widget.placed(this).get(id);
  if(k==null){setResult(RESULT_CANCELED);finish();return;}
  setResult(RESULT_OK,new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID,id));
  hub=Hub.get(this);kind=k;alpha=Widget.alpha(hub,id);list=Widget.list(hub,id,kind);
  size=Widget.sizes(AppWidgetManager.getInstance(this),id,kind).get(0);

  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
  FrameLayout wall=new FrameLayout(this);wall.setBackgroundResource(R.drawable.hills);
  preview=new ImageView(this);preview.setAdjustViewBounds(true);preview.setContentDescription("Так выглядит виджет");
  wall.addView(preview,new FrameLayout.LayoutParams(-2,-2,Gravity.CENTER));wall.setPadding(dp(16),dp(24),dp(16),dp(24));
  root.addView(wall,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout panel=new LinearLayout(this);panel.setOrientation(LinearLayout.VERTICAL);
  int side=Math.max(dp(16),(getResources().getDisplayMetrics().widthPixels-dp(600))/2);panel.setPadding(side,dp(16),side,dp(16));
  root.addView(panel,new LinearLayout.LayoutParams(-1,-2));
  text(panel,"Настройка виджета",22,0xfff3f6fb).setTypeface(Typeface.DEFAULT_BOLD);
  LinearLayout row=new LinearLayout(this);panel.addView(row,below(-1,-2,dp(14)));
  arcs=button("Дуги",()->{list=false;show(true);});rows=button("Список",()->{list=true;show(true);});
  row.addView(arcs,new LinearLayout.LayoutParams(0,-2,1));LinearLayout.LayoutParams second=new LinearLayout.LayoutParams(0,-2,1);second.leftMargin=dp(8);row.addView(rows,second);
  LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setBackground(round(0xff1d2026,20));box.setPadding(dp(16),dp(14),dp(16),dp(4));panel.addView(box,below(-1,-2,dp(14)));
  LinearLayout line=new LinearLayout(this);box.addView(line);
  text(line,"Прозрачность фона",16,0xfff3f6fb).setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));
  percent=text(line,"",16,0xfff3f6fb);percent.setTypeface(Typeface.DEFAULT_BOLD);
  SeekBar seek=new SeekBar(this);seek.setMax(100);seek.setProgress(100-alpha);seek.setContentDescription("Прозрачность фона");box.addView(seek,new LinearLayout.LayoutParams(-1,dp(48)));
  seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onProgressChanged(SeekBar s,int v,boolean user){alpha=100-v;show(false);if(user&&!s.isPressed())save();}
   public void onStartTrackingTouch(SeekBar s){}
   public void onStopTrackingTouch(SeekBar s){save();}
  });
  TextView hint=text(panel,"Размер меняется на рабочем столе: удерживайте виджет и потяните за край.",14,0xffafb8c5);hint.setLayoutParams(below(-1,-2,dp(12)));
  Button done=button("Готово",()->{Widget.forget(id);save();finish();});tone(done,true);panel.addView(done,below(-1,-2,dp(14)));
  setContentView(root);show(false);
 }
 private void show(boolean save){
  tone(arcs,!list);tone(rows,list);percent.setText((100-alpha)+"%");
  preview.setImageBitmap(Widget.draw(this,Widget.items(hub,list,size.getWidth(),size.getHeight()),list,size.getWidth(),size.getHeight(),getResources().getDisplayMetrics().density,alpha,hub.p.getInt("theme",0)!=0));
  if(save)save();
 }
 private void save(){hub.p.edit().putInt("walpha"+id,alpha).putBoolean("wlist"+id,list).apply();Widget.refresh(this);}
}
