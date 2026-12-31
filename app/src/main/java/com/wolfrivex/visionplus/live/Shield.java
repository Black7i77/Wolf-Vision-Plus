package com.wolfrivex.visionplus.live;
import java.util.Arrays;
final class Shield {
  static final int COVER=0xff14202d;
  static void apply(int[] pixels,int w,int h,float[][] areas,boolean strict){
    if(areas.length==0 && strict){Arrays.fill(pixels,COVER);return;}
    for(float[] a:areas){
      float dx=(a[2]-a[0])*.24f,dy=(a[3]-a[1])*.24f;
      int l=Math.max(0,(int)((a[0]-dx)*w)), r=Math.min(w,(int)Math.ceil((a[2]+dx)*w));
      int t=Math.max(0,(int)((a[1]-dy)*h)), b=Math.min(h,(int)Math.ceil((a[3]+dy)*h));
      for(int y=t;y<b;y++)Arrays.fill(pixels,y*w+l,y*w+r,COVER);
    }
  }
  static int clamp(int v){return Math.max(0,Math.min(255,v));}
  static int rgb(byte[] data,int index,int w,int h){
    int uv=w*h+index/w/2*w+(index%w&~1);
    int v=(data[uv]&255)-128,u=(data[uv+1]&255)-128,y=298*((data[index]&255)-16);
    return 0xff000000 | clamp((y+409*v+128)>>8)<<16 | clamp((y-100*u-208*v+128)>>8)<<8 | clamp((y+516*u+128)>>8);
  }
}
