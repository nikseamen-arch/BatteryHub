package app.steklo.batteryhub;
import android.bluetooth.*;
import android.os.*;
import java.io.*;
import java.lang.reflect.*;
import java.util.function.Consumer;

/** Служебный канал AirPods поверх обычного Bluetooth. Без root открывается начиная с Android 17. */
class Pipe {
 interface Link extends Closeable{void connect()throws IOException;InputStream in()throws IOException;OutputStream out()throws IOException;}
 interface Opener{Link open(BluetoothAdapter a,BluetoothDevice d)throws Exception;}
 /** Подменяется в тестах. */
 static Opener opener;
 static boolean supported(){return opener!=null||Build.VERSION.SDK_INT>=37;}

 private final Consumer<String> log;
 private final Consumer<byte[]> packet;
 private final Runnable closed;
 private volatile Link link;
 private volatile boolean done;
 /** Канал экрана управления остаётся открытым, разовый закрывается сам. */
 boolean keep;volatile boolean settled;
 private static boolean listed;
 private final java.util.concurrent.ExecutorService out=java.util.concurrent.Executors.newSingleThreadExecutor();
 /** Команда уходит только в тот канал, который был открыт в момент нажатия. */
 void send(byte[] b){Link l=link;if(l==null)return;try{out.execute(()->{try{if(l==link&&!done)write(l,b);}catch(Exception e){if(!done)log.accept("AAP write "+e.getClass().getSimpleName());}});}catch(java.util.concurrent.RejectedExecutionException ignored){}}
 /** Пишут два потока, сообщения не должны перемешаться. */
 private static void write(Link l,byte[] b)throws IOException{synchronized(l){OutputStream o=l.out();o.write(b);o.flush();}}
 Pipe(Consumer<String> log,Consumer<byte[]> packet,Runnable closed){this.log=log;this.packet=packet;this.closed=closed;}

 /** Заход: одно приветствие и терпеливое ожидание. Второе приветствие в том же канале наушники отвергают с кодом 85. */
 private static final int[] PATIENCE={4000,8000};
 private boolean answered,refused;
 void start(Hub hub,BluetoothDevice d){
  new Thread(()->{
   for(int i=0;i<PATIENCE.length&&!done;i++){
    if(i>0)rest(2500);
    if(done)break;
    if(session(hub,d,PATIENCE[i]))break;
   }
   close();if(!done)closed.run();
  },"aap").start();
 }
 /** true — повторять незачем. */
 private boolean session(Hub hub,BluetoothDevice d,int patience){
  synchronized(this){answered=refused=false;}
  try{
   Link l=opener!=null?opener.open(hub.adapter(),d):socket(hub,d);link=l;
   if(done){close();return true;}
   l.connect();log.accept("AAP connected");
   new Thread(()->talk(l,patience),"aap-out").start();
   InputStream in=l.in();byte[] b=new byte[4096];
   for(int n;!done&&(n=in.read(b))>=0;)if(n>0){byte[] x=java.util.Arrays.copyOf(b,n);heard(x);packet.accept(x);}
   if(!done)log.accept("AAP closed by headphones");
  }catch(Throwable e){
   // Текст ошибки не пишем: в нём может быть имя или адрес устройства
   if(!done)log.accept("AAP "+e.getClass().getSimpleName());
  }
  close();
  synchronized(this){boolean good=answered&&!refused;answered=true;notifyAll();return good;}
 }
 private synchronized void heard(byte[] x){
  int code=Aap.greeting(x);
  if(code>0)refused=true;
  if(!answered){answered=true;log.accept("AAP answered greeting="+(code<0?"?":Integer.toHexString(code)));notifyAll();}
 }
 private synchronized void rest(long ms){
  long real=System.nanoTime()+ms*1000000,left;
  while(!done&&(left=(real-System.nanoTime())/1000000)>0)try{wait(left);}catch(InterruptedException e){return;}
 }
 private synchronized boolean waitAnswer(long ms){
  long real=System.nanoTime()+ms*1000000,left;
  while(!done&&!answered&&(left=(real-System.nanoTime())/1000000)>0)try{wait(left);}catch(InterruptedException e){return false;}
  return answered&&!refused;
 }
 private void talk(Link l,int patience){
  try{
   write(l,Aap.HELLO);
   if(!waitAnswer(patience)){if(!done&&l==link){log.accept("AAP no welcome");l.close();}return;}
   write(l,Aap.ABILITIES);rest(300);
   for(int i=0;!done&&(i==0||!settled)&&l==link&&i<3;i++){write(l,Aap.LISTEN);log.accept("AAP asked");rest(2500);}
   // Дальше ждать нечего
   if(!done&&l==link&&!(keep&&settled))l.close();
  }catch(Exception e){if(!done)log.accept("AAP write "+e.getClass().getSimpleName());}
 }
 void stop(){done=true;out.shutdownNow();close();synchronized(this){notifyAll();}}
 private void close(){Link l=link;if(l!=null)try{l.close();}catch(IOException ignored){}}

 /** Публичного способа открыть этот канал в Android нет, поэтому скрытые конструкторы BluetoothSocket, новые первыми. */
 private Link socket(Hub hub,BluetoothDevice d)throws Exception{
  Link l=form(hub,d);
  if(l==null){unlock(hub);l=form(hub,d);}
  if(l==null)throw new IOException("no socket form");
  return l;
 }
 private Link form(Hub hub,BluetoothDevice d)throws Exception{
  Constructor<?>[] all=list();
  StringBuilder seen=new StringBuilder("AAP constructors="+all.length);
  for(Constructor<?> k:all){seen.append(" (");for(Class<?> t:k.getParameterTypes())seen.append(t.getSimpleName()).append(' ');seen.append(')');}
  if(!listed){listed=true;log.accept(seen.toString());}
  ParcelUuid uuid=ParcelUuid.fromString("74ec2172-0bad-4d01-8f77-997b2be0722a");int type=3,psm=Aap.PSM;
  Object[][] forms={{hub.adapter(),d,type,true,true,psm,uuid},{d,type,true,true,psm,uuid},{d,type,1,true,true,psm,uuid},{type,1,true,true,d,psm,uuid},{type,true,true,d,psm,uuid}};
  for(int i=0;i<forms.length;i++)for(Constructor<?> k:all)if(fits(k.getParameterTypes(),forms[i])){
   k.setAccessible(true);BluetoothSocket s;
   try{s=(BluetoothSocket)k.newInstance(forms[i]);}catch(InvocationTargetException e){log.accept("AAP form "+i+" "+e.getCause().getClass().getSimpleName());continue;}
   log.accept("AAP form="+i);
   return new Link(){
    public void connect()throws IOException{try{s.connect();}catch(SecurityException e){throw new IOException("no permission");}}
    public InputStream in()throws IOException{return s.getInputStream();}
    public OutputStream out()throws IOException{return s.getOutputStream();}
    public void close()throws IOException{s.close();}
   };
  }
  return null;
 }
 private static Constructor<?>[] list(){try{return BluetoothSocket.class.getDeclaredConstructors();}catch(RuntimeException|LinkageError e){return new Constructor<?>[0];}}
 static boolean fits(Class<?>[] p,Object[] a){
  if(p.length!=a.length)return false;
  for(int i=0;i<p.length;i++)if(p[i]==int.class?!(a[i] instanceof Integer):p[i]==boolean.class?!(a[i] instanceof Boolean):!p[i].isInstance(a[i]))return false;
  return true;
 }
 /** Снимает запрет только с BluetoothSocket и только в нашем процессе. Если приложение при этом упало, больше не пробуем. */
 private void unlock(Hub hub)throws IOException{
  if(hub.p.getBoolean("unlocking",false))throw new IOException("unlock crashed before");
  hub.p.edit().putBoolean("unlocking",true).commit();
  try{org.lsposed.hiddenapibypass.HiddenApiBypass.setHiddenApiExemptions("Landroid/bluetooth/BluetoothSocket;");log.accept("AAP unlock ok");}
  catch(Throwable e){log.accept("AAP unlock "+e.getClass().getSimpleName());}
  hub.p.edit().remove("unlocking").commit();
 }
}
