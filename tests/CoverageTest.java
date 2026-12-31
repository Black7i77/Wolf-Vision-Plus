package com.wolfrivex.visionplus.live;
class CoverageTest{
 public static void main(String[] args){
  Coverage c=new Coverage();
  float[] zone={.1f,.1f,.2f,.2f},a={.6f,.6f,.8f,.8f},b={.4f,.4f,.5f,.5f};
  float[][] none={};
  assert c.update(new float[][]{a,b},0,true,zone).length==3;
  float[][] areas=c.update(new float[][]{b},150,true,zone);
  int[] pixels=new int[10000];Shield.apply(pixels,100,100,areas,true);
  assert pixels[7070]==Shield.COVER&&pixels[1515]==Shield.COVER&&pixels[4545]==Shield.COVER;
  assert c.update(none,200,true,zone).length==0;
  assert c.update(none,225,false,null).length==3;
  assert c.update(none,600,false,zone).length==1;
  assert c.update(none,650,false,null).length==0;
  System.out.println("Passed: manual zone, two faces, dropout, strict override, expiry, clear");
 }
}
