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
 Pipe(Consumer<String> log,Consumer<byte[]> packet,Runnable closed){this.log=log;this.packet=packet;this.closed=closed;}

 void start(Hub hub,BluetoothDevice d){
  new Thread(()->{
   try{
    link=opener!=null?opener.open(hub.adapter(),d):socket(hub,d);
    if(done){close();return;}
    link.connect();log.accept("AAP connected");
    new Thread(this::talk,"aap-out").start();
    InputStream in=link.in();byte[] b=new byte[4096];
    for(int n;!done&&(n=in.read(b))>=0;)if(n>0){heard();packet.accept(java.util.Arrays.copyOf(b,n));}
    if(!done)log.accept("AAP closed by headphones");
   }catch(Throwable e){
    // Сообщение ошибки может содержать адрес устройства
    if(!done)log.accept("AAP "+e.getClass().getSimpleName()+" "+String.valueOf(e.getMessage()).replaceAll("(?i)([0-9a-fx*]{2}:){2,}[0-9a-fx*]{2}","…"));
   }
   close();if(!done)closed.run();
  },"aap").start();
 }
 private boolean answered;
 private synchronized void heard(){if(!answered){answered=true;log.accept("AAP answered");notifyAll();}}
 private synchronized boolean pause(boolean hello)throws InterruptedException{
  if(hello){if(!answered&&!done)wait(1000);}else if(!done)wait(2000);
  return answered;
 }
 /** Приветствие сразу после подключения может потеряться: повторяем до ответа, потом просим заряд. */
 private void talk(){
  try{
   OutputStream o=link.out();boolean ok=false;int tries=0;
   while(!done&&!ok&&tries<6){o.write(Aap.HELLO);o.flush();tries++;ok=pause(true);}
   log.accept("AAP hello x"+tries+" answered="+ok);
   for(int i=0;!done&&i<3;i++){if(i>0){o.write(Aap.ABILITIES);o.flush();}o.write(Aap.LISTEN);o.flush();pause(false);}
  }catch(Exception e){if(!done)log.accept("AAP write "+e.getClass().getSimpleName());}
 }
 void stop(){done=true;close();synchronized(this){notifyAll();}}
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
  log.accept(seen.toString());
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
