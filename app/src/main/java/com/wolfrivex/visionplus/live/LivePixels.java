package com.wolfrivex.visionplus.live;
import java.nio.ByteBuffer;
final class LivePixels {
 static int[] grayscale(ByteBuffer buffer,int w,int h){
  if(w<2||h<2||w>1280||h>1280||w%2!=0||h%2!=0||buffer.remaining()!=w*h*3/2)
   throw new IllegalArgumentException("Unexpected decoded video layout");
  ByteBuffer data=buffer.duplicate();
  int[] pixels=new int[w*h];
  for(int i=0;i<pixels.length;i++)pixels[i]=0xff000000|(data.get()&255)*65793;
  return pixels;
 }
}
