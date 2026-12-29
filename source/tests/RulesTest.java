package app.steklo.batteryhub;
class RulesTest {
 public static void main(String[] args){
  int[][] data={{21,20,20},{20,19,0},{11,10,10},{6,5,5},{24,4,5},{-1,5,0},{3,22,0},{30,21,0},{10,10,0},{9,0,5}};
  for(int[] a:data)if(Rules.cross(a[0],a[1])!=a[2])throw new AssertionError();
  if(Rules.color(20)==Rules.color(21)||Rules.color(-1)==Rules.color(0))throw new AssertionError();
  System.out.println("12 checks passed");
 }
}
