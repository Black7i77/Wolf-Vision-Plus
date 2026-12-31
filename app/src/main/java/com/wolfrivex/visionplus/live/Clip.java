package com.wolfrivex.visionplus.live;
import android.media.*;
import java.io.*;
import java.nio.ByteBuffer;
import android.os.SystemClock;

// Worker-thread only. The encoder is fed only after the in-memory redaction pass.
final class Clip {
  MediaCodec encoder;
  MediaMuxer mux;
  int track=-1,frames,width,height,samples;
  long last=-1;
  final File path;
  final boolean strict;
  Clip(File path,boolean strict){this.path=path;this.strict=strict;}
  void begin(int w,int h)throws Exception{
    width=w;height=h;
    MediaFormat fmt=MediaFormat.createVideoFormat("video/avc",w,h);
    fmt.setInteger(MediaFormat.KEY_COLOR_FORMAT,MediaCodecInfo.CodecCapabilities.COLOR_FormatYUV420Flexible);
    fmt.setInteger(MediaFormat.KEY_FRAME_RATE,10);
    fmt.setInteger(MediaFormat.KEY_BIT_RATE,1100000);
    fmt.setInteger(MediaFormat.KEY_I_FRAME_INTERVAL,1);
    encoder=MediaCodec.createEncoderByType("video/avc");
    encoder.configure(fmt,null,null,MediaCodec.CONFIGURE_FLAG_ENCODE);
    encoder.start();
    mux=new MediaMuxer(path.getAbsolutePath(),MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4);
  }
  int slot()throws Exception{
    long end=SystemClock.elapsedRealtime()+2500;
    while(SystemClock.elapsedRealtime()<end){
      drain(false);
      int id=encoder.dequeueInputBuffer(10000);
      if(id>=0)return id;
    }
    throw new IOException("Encoder timed out");
  }
  void add(int[] rgb,int w,int h,float[][] faces,long us)throws Exception{
    Shield.apply(rgb,w,h,faces,strict);
    if(encoder==null)begin(w,h);
    if(w!=width||h!=height)throw new IOException("Size changed");
    int id=slot();
    Image image=encoder.getInputImage(id);
    if(image==null)throw new IOException("No YUV input");
    Image.Plane[] planes=image.getPlanes();
    for(int plane=0;plane<3;plane++){
      Image.Plane p=planes[plane];
      ByteBuffer buf=p.getBuffer();
      int base=buf.position(),step=plane==0?1:2,stride=p.getRowStride(),pixel=p.getPixelStride();
      for(int y=0;y<h;y+=step){
        int offset=base+y/step*stride;
        for(int x=0;x<w;x+=step){
          int col=rgb[y*w+x],r=(col>>>16)&255,g=(col>>>8)&255,b=col&255;
          int value=plane==0?16+((66*r+129*g+25*b+128)>>8):plane==1?128+((-38*r-74*g+112*b+128)>>8):128+((112*r-94*g-18*b+128)>>8);
          buf.put(offset,(byte)value);offset+=pixel;
        }
      }
    }
    last=Math.max(last+1,us);
    encoder.queueInputBuffer(id,0,w*h*3/2,last,0);frames++;
    drain(false);
  }
  void drain(boolean eos)throws Exception{
    MediaCodec.BufferInfo info=new MediaCodec.BufferInfo();
    long end=SystemClock.elapsedRealtime()+3500;
    while(SystemClock.elapsedRealtime()<end){
      int id=encoder.dequeueOutputBuffer(info,eos?10000:0);
      if(id==MediaCodec.INFO_TRY_AGAIN_LATER){if(!eos)return;continue;}
      if(id==MediaCodec.INFO_OUTPUT_FORMAT_CHANGED){track=mux.addTrack(encoder.getOutputFormat());mux.start();continue;}
      if(id<0)continue;
      if(info.size>0&&(info.flags&MediaCodec.BUFFER_FLAG_CODEC_CONFIG)==0){
        ByteBuffer out=encoder.getOutputBuffer(id);out.position(info.offset);out.limit(info.offset+info.size);
        mux.writeSampleData(track,out,info);samples++;
      }
      encoder.releaseOutputBuffer(id,false);
      if((info.flags&MediaCodec.BUFFER_FLAG_END_OF_STREAM)!=0)return;
    }
    throw new IOException("Encoder drain timed out");
  }
  void finish()throws Exception{
    if(frames<2)throw new IOException("Clip too short");
    encoder.queueInputBuffer(slot(),0,0,last+100000,MediaCodec.BUFFER_FLAG_END_OF_STREAM);
    drain(true);
    if(samples<2)throw new IOException("Missing video");
    mux.stop();
  }
  void close(){
    if(encoder!=null)try{encoder.release();}catch(Exception ignored){}
    if(mux!=null)try{mux.release();}catch(Exception ignored){}
  }
}
