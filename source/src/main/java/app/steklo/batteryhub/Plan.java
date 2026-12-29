package app.steklo.batteryhub;

/** Раскладка виджета по его размеру в dp и числу устройств. Без зависимостей от Android. */
final class Plan {
 final boolean list,names,times;
 final int count,columns,rows;
 /** Диаметр дуги или высота строки и промежуток, dp. */
 final float size,gap;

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
