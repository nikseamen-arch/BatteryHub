package app.steklo.batteryhub;

/** Раскладка виджета по его размеру в dp и числу устройств. Без зависимостей от Android. */
final class Plan {
 final boolean list,names,times;
 final int count,columns,rows;
 /** Диаметр дуги или высота строки и промежуток, dp. */
 final float size,gap;

 /** Сколько мест помещается в виджет. */
 static int slots(boolean list,float w,float h){return new Plan(list,w,h,4).count;}
 /**
  * Сколько мест отдать каждому подключённому устройству. can — на сколько частей оно делится: 1, 2 (уши) или 3 (уши и кейс).
  * Сначала каждому по месту, лишние достаются ушам, потом кейсам.
  */
 static int[] share(int slots,int[] can){
  int[] got=new int[can.length];int free=slots-can.length;
  java.util.Arrays.fill(got,1);
  for(int step=2;step<=3;step++)for(int i=0;i<can.length&&free>0;i++)if(can[i]>=step&&got[i]==step-1){got[i]=step;free--;}
  return got;
 }

 /**
  * Что показать на экране блокировки: не больше двух мест, каждое {номер устройства, часть}; часть 0 — устройство целиком, 1 — кейс.
  * known — известен ли заряд, cases — есть ли кейс с известным зарядом. Второе устройство важнее кейса.
  */
 static int[][] lock(boolean[] known,boolean[] cases){
  java.util.List<int[]> l=new java.util.ArrayList<>();
  for(int i=0;i<known.length&&l.size()<2;i++)if(known[i])l.add(new int[]{i,0});
  if(l.size()==1&&cases[l.get(0)[0]])l.add(new int[]{l.get(0)[0],1});
  return l.toArray(new int[0][]);
 }
 /** Одно место: сначала наушники, иначе первое устройство с известным зарядом. -1, если показать нечего. */
 static int single(boolean[] known,boolean[] ears){
  int first=-1;
  for(int i=0;i<known.length;i++)if(known[i]){if(ears[i])return i;if(first<0)first=i;}
  return first;
 }

 Plan(boolean list,float w,float h,int available){
  this.list=list;
  int n=Math.max(1,available);
  if(list){
   int fit=(int)Math.floor((h-14+6)/36);
   count=Math.min(n,Math.max(1,Math.min(4,fit)));columns=1;rows=count;
   gap=h<130?6:h<250?8:10;
   size=Math.max(14,Math.min(60,(h-(h<130?16:20)-gap*(rows-1))/rows));
   names=w>=220;times=w>=290;
  }else{
   boolean tall=h>=135,wide=w>=270;
   if(!tall){columns=Math.max(1,Math.min(4,(int)(w/72)));rows=1;}
   else if(wide&&h<250){columns=4;rows=1;}
   else{columns=2;rows=2;}
   count=Math.min(n,columns*rows);
   int c=Math.min(columns,count),r=(count+c-1)/c;
   names=tall&&(wide||count==1);times=names;
   float words=names?39:0;gap=r>1?(h>=250?16:10):0;
   size=Math.max(24,Math.min(tall?(h>=250?104:88):78,Math.min((w-20)/c-8,(h-18-gap*(r-1))/r-words)));
   planned=c;lines=r;return;
  }
  planned=1;lines=rows;
 }
 /** Столбцы и строки, занятые на самом деле. */
 final int planned,lines;
}
