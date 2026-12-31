package com.wolfrivex.visionplus.live;
import java.util.*;
final class Coverage {
  private static final class Region{
    final float[] area;
    final long time;
    Region(float[] a,long t){area=a.clone();time=t;}
  }
  private final ArrayList<Region> recent=new ArrayList<>();
  float[][] update(float[][] current,long now,boolean strict,float[] manual){
    for(int i=recent.size()-1;i>=0;i--){Region r=recent.get(i);if(now<r.time||now-r.time>420)recent.remove(i);}
    for(float[] area:current)recent.add(new Region(area,now));
    if(strict&&current.length==0)return new float[0][];
    ArrayList<float[]> result=new ArrayList<>();
    for(Region r:recent)result.add(r.area);
    if(manual!=null)result.add(manual.clone());
    return result.toArray(new float[result.size()][]);
  }
}
