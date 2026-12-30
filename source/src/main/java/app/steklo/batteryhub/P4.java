package app.steklo.batteryhub;
final class P4 {
 static byte[] read(int key){
  if(key!=4&&key!=13)throw new IllegalArgumentException();
  return new byte[]{0,(byte)221,1,0,1,0,2,0,(byte)key,0};
 }
 static final int LIGHT=0x0d00, EFFECT=0x0d40, BOOST=0x2006, STYLE=0x0e01, FILTERS=0x0e7e;
 /** Go 5 сообщает эквалайзер в 0E7E, а принимает в 0E7F (openjbl и JBLControl, MIT). На запись в 0E7E отвечает «успех», но ничего не меняет. */
 static final int SET_FILTERS=0x0e7f;
 /** Чтение поля, только из списка известных. */
 static byte[] get(int field){
  if(field!=LIGHT&&field!=EFFECT&&field!=BOOST&&field!=STYLE&&field!=FILTERS)throw new IllegalArgumentException();
  return new byte[]{0,(byte)221,1,0,1,0,2,0,(byte)field,(byte)(field>>8)};
 }
 /** Значения, которые колонка сама сообщала при работе приложения JBL. Другие не отправляем. */
 static boolean allowed(int field,int v){
  return field==LIGHT?v==0||v==0x80:field==EFFECT?v==0x88||v==0x89||v==0x8b||v==0x8c:field==BOOST&&(v==0||v==1);
 }
 static byte[] set(int field,int v){
  if(!allowed(field,v))throw new IllegalArgumentException();
  return new byte[]{0,(byte)221,2,0,1,0,5,0,(byte)field,(byte)(field>>8),1,0,(byte)v};
 }
 /** Готовые стили эквалайзера Go 5: Signature, Vocal, Energetic, Chill. */
 static final int[] STYLES={0x80,0x02,0x82,0x85};
 static final int FILTER_SIZE=141;
 static boolean filters(byte[] x){if(x==null||x.length!=FILTER_SIZE)return false;for(int s:STYLES)if((x[0]&255)==s)return true;return false;}
 /** Стиль отправляется ровно теми байтами, которые колонка сообщила при его выборе в приложении JBL. */
 static byte[] style(byte[] x){
  if(!filters(x))throw new IllegalArgumentException();
  byte[] a=new byte[12+x.length];int n=x.length+4;
  a[1]=(byte)221;a[2]=2;a[4]=1;a[6]=(byte)n;a[7]=(byte)(n>>8);a[8]=(byte)SET_FILTERS;a[9]=(byte)(SET_FILTERS>>8);a[10]=(byte)x.length;a[11]=(byte)(x.length>>8);
  System.arraycopy(x,0,a,12,x.length);return a;
 }
 /** Поля одиночного успешного ответа (cmd 1 или 3). Пусто, если ответ повреждён или с ошибкой. */
 static java.util.Map<Integer,byte[]> fields(byte[] a){
  java.util.Map<Integer,byte[]> m=new java.util.LinkedHashMap<>();
  if(a.length<14||!header(a)||word(a,2)!=1&&word(a,2)!=3||a[4]!=1||a[5]!=0||word(a,6)!=a.length-8||word(a,8)!=0)return m;
  for(int i=10;i<a.length;){
   if(i+4>a.length||i+4+word(a,i+2)>a.length){m.clear();return m;}
   int n=word(a,i+2);m.put(word(a,i),java.util.Arrays.copyOfRange(a,i+4,i+4+n));i+=4+n;
  }
  return m;
 }
 /** Статус ответа на запись: 0 принято, -1 это не такой ответ. */
 static int written(byte[] a){return a.length==10&&header(a)&&word(a,2)==2&&a[4]==1&&a[5]==0&&word(a,6)==2?word(a,8):-1;}
 static int word(byte[] a,int i){return (a[i]&255)+256*(a[i+1]&255);}
 static boolean header(byte[] a){return a.length>=2&&word(a,0)==0xdd00;}
 String detail;
 boolean go5;
 int level=-1;
 /** Старший бит поля 13. На Go 5 проверен 29.12.2026: с кабелем 1, без кабеля 0. */
 boolean charging;
 int accept(byte[] a){
  int v=parse(a);
  if(a.length>=10&&header(a)&&word(a,2)==1&&a[4]==1&&a[5]==0&&word(a,6)==a.length-8&&word(a,8)==0){
   if(a.length==16&&word(a,10)==4&&word(a,12)==2&&(word(a,14)==0x2168||word(a,14)==0x6821))go5=true;
   if(a.length==15&&word(a,10)==13&&word(a,12)==1&&v>=0){level=v;charging=a[14]<0;}
  }
  return go5?level:-1;
 }
 int parse(byte[] a){
  detail="bytes="+a.length;
  if(!header(a)||a.length<8){if(a.length>=2)detail+=" prefix="+Integer.toHexString(word(a,0));return -1;}
  int cmd=word(a,2),len=word(a,6);
  detail+=" P4 cmd="+cmd+" count="+(a[4]&255)+" index="+(a[5]&255)+" size="+len;
  if(a.length!=8+len||a[4]!=1||a[5]!=0||len<2)return -1;
  int start=8;
  if(word(a,8)==0){start=10;detail+=" status=0";}
  else if(len<=2){detail+=" status="+word(a,8);return -1;}
  int v=-1;
  while(start<a.length){
   if(start+4>a.length)return -1;
   int id=word(a,start),n=word(a,start+2);start+=4;
   detail+=" field="+id+" length="+n;
   if(start+n>a.length)return -1;
   if(id==4&&n==2)detail+=" go5="+(word(a,start)==0x2168||word(a,start)==0x6821);
   if(id==13&&n==1&&cmd==1){
    int x=a[start]&127;detail+=" flag="+(a[start]<0?1:0);
    if(x<=100){v=x;detail+=" candidate="+v;}
   }
   start+=n;
  }
  return v;
 }
}
