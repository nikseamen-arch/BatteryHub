package app.steklo.batteryhub;
class Rules {
 static int cross(int old,int v){
  for(int t:new int[]{5,10,20})if(old>t&&v<=t)return t;
  return 0;
 }
 static int color(int v){return v<0?0xff98a2ad:v<=20?0xffff7979:0xff70dfae;}
}
