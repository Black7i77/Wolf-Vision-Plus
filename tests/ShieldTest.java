package com.wolfrivex.visionplus.live;
import java.util.Arrays;
public class ShieldTest {
 public static void main(String[] args){
  int[] a=new int[10000];
  Shield.apply(a,100,100,new float[0][],true);
  for(int x:a)assert x==Shield.COVER;
  Arrays.fill(a,0);Shield.apply(a,100,100,new float[0][],false);
  for(int x:a)assert x==0;
  Shield.apply(a,100,100,new float[][]{{0,0,.2f,.2f},{.8f,.8f,1,1}},true);
  assert a[0]==Shield.COVER&&a[9999]==Shield.COVER&&a[2323]==Shield.COVER&&a[5050]==0;
  byte[] nv={16,(byte)235,16,16,(byte)128,(byte)128};
  assert Shield.rgb(nv,0,2,2)==0xff000000;
  assert Shield.rgb(nv,1,2,2)==0xffffffff;
  System.out.println("Passed: zero detections, optional pass-through, two edge masks, margin, untouched centre, black/white conversion");
 }
}
