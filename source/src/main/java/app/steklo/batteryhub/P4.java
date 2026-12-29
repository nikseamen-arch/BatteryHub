package app.steklo.batteryhub;
final class P4 {
 static byte[] read(int key){
  if(key!=4&&key!=13)throw new IllegalArgumentException();
  return new byte[]{0,(byte)221,1,0,1,0,2,0,(byte)key,0};
 }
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
