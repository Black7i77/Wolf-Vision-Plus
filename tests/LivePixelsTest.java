package com.wolfrivex.visionplus.live;
import java.nio.*;
public class LivePixelsTest {
 public static void main(String[] args){
  ByteBuffer raw=ByteBuffer.allocateDirect(7);
  raw.put(new byte[]{99,0,1,127,(byte)255,23,45});raw.flip();raw.position(1);
  int[] out=LivePixels.grayscale(raw,2,2);
  assert raw.position()==1&&out[0]==0xff000000&&out[1]==0xff010101&&out[2]==0xff7f7f7f&&out[3]==-1;
  Shield.apply(out,2,2,new float[0][],true);
  for(int value:out)assert value==Shield.COVER;
  for(int n:new int[]{0,1,5,7})try{LivePixels.grayscale(ByteBuffer.allocate(n),2,2);throw new AssertionError();}
   catch(IllegalArgumentException expected){}
  System.out.println("Live pixels: offset, luminance, strict cover and invalid frames passed");
 }
}
