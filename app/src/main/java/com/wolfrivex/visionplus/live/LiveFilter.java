package com.wolfrivex.visionplus.live;
import android.graphics.*;
import android.os.SystemClock;
import java.nio.ByteBuffer;

final class LiveFilter {
 private android.media.FaceDetector detector; private int width,height;
 private final Coverage history=new Coverage();
 static final class Result {
  final Bitmap image;
  final int count;
  Result(Bitmap masked,int count){image=masked;this.count=count;}
 }
 Result filter(ByteBuffer data,int w,int h){
  int[] pixels=LivePixels.grayscale(data,w,h);
  Bitmap input=Bitmap.createBitmap(pixels,w,h,Bitmap.Config.RGB_565);
  float[][] boxes;
  try{if(detector==null||width!=w||height!=h){detector=new android.media.FaceDetector(w,h,8);width=w;height=h;}boxes=MainActivity.regions(MainActivity.detect(input,w,h,detector));}
  finally{input.recycle();}
  float[][] areas=history.update(boxes,SystemClock.elapsedRealtime(),true,null);
  Shield.apply(pixels,w,h,areas,true);
  if(boxes.length==0)return new Result(null,0);
  return new Result(Bitmap.createBitmap(pixels,w,h,Bitmap.Config.RGB_565),boxes.length);
 }
}
