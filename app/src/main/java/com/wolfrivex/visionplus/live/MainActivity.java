package com.wolfrivex.visionplus.live;

import android.Manifest;
import android.content.Intent;
import android.net.Uri;
import java.io.*;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.hardware.Camera;
import android.media.FaceDetector;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicBoolean;

@SuppressWarnings("deprecation")
public class MainActivity extends Activity implements SurfaceHolder.Callback {
  private final int BG=Color.rgb(11,18,27), PANEL=Color.rgb(20,32,45), INK=Color.rgb(234,241,247), MUTED=Color.rgb(155,175,190), GREEN=Color.rgb(104,218,193), RED=Color.rgb(255,85,97);
  private Camera camera;
  private boolean front, mask, grid;
  private TextView speed,clear;
  private volatile float[] zone;
  private Coverage history=new Coverage();
  private long statsTime;
  private int samples;
  private void resetZone(){
    zone=null;clear.setVisibility(View.GONE);overlay.extra=new float[0][];
    overlay.anchor=null;overlay.drag=null;overlay.invalidate();
  }
  private void setRecordingLook(boolean enabled){
    record.setText(enabled?"Stop":"Record");
    record.setBackground(bg(enabled?RED:GREEN,12,0));record.setTextColor(BG);
    clear.setEnabled(!enabled);
    if(enabled)setStatus("REC  0 / 30 s",RED);
  }
  private int interval;
  private TextView flip, privacy, options;
  private final String[] rates={"Fast · 100 ms","Balanced · 200 ms","Power saving · 500 ms"};
  private TextView control(String label, LinearLayout parent){
    TextView v=text(label,14,INK,true);v.setGravity(Gravity.CENTER);
    v.setBackground(bg(PANEL,12,Color.rgb(46,65,80)));
    LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),1);
    if(parent.getChildCount()>0)lp.leftMargin=dp(6);
    parent.addView(v,lp);return v;
  }
  private void refresh(){
    flip.setText(front?"Use rear":"Use front");
    privacy.setText(mask?"Mask on":"Mask off");
    privacy.setTextColor(mask?GREEN:INK);
    privacy.setBackground(bg(PANEL,12,mask?GREEN:Color.rgb(46,65,80)));
    note.setText(strict?"Silent • No face? Full frame covered in clips.":"Silent • Missed faces may remain visible.");
    getPreferences(0).edit().putBoolean("mask",mask).putBoolean("grid",grid).putInt("rate",interval).apply();
    overlay.invalidate();
  }
  private void settings(){
    LinearLayout panel=column();pad(panel,22,14);
    CheckBox lines=new CheckBox(this);lines.setText("Composition grid");lines.setChecked(grid);
    lines.setOnCheckedChangeListener((button,checked)->{grid=checked;refresh();});panel.addView(lines);
    CheckBox safety=new CheckBox(this);safety.setText("Cover entire frame if no face is detected");safety.setChecked(strict);
    safety.setOnCheckedChangeListener((v,b)->{strict=b;getPreferences(0).edit().putBoolean("strict",b).apply();});panel.addView(safety);
    spacer(panel,12);panel.addView(text("Preview interval",16,INK,true));
    RadioGroup group=new RadioGroup(this);
    for(int i=0;i<rates.length;i++){
      RadioButton choice=new RadioButton(this);choice.setId(100+i);choice.setText(rates[i]);
      group.addView(choice,new RadioGroup.LayoutParams(-1,dp(48)));
    }
    group.check(100+interval);
    group.setOnCheckedChangeListener((g,id)->{if(id>=100&&id<=102){interval=id-100;refresh();}});
    panel.addView(group);panel.addView(text("Drag on the preview to cover a fixed area in phone recordings. This does not apply to imports. Faster checks use more battery.",13,MUTED,false));
    new android.app.AlertDialog.Builder(this).setTitle("View settings").setView(panel).setPositiveButton("Done",null).show();
  }
  private SurfaceView surface;
  private FrameLayout preview, stage;
  private Overlay overlay;
  private TextView status, count, latency, toggle, note, resolution;
  private boolean active=true, resumed=false, surfaceReady=false;
  private volatile int generation=0;
  private int rawW, rawH, rotation;
  private final AtomicBoolean busy=new AtomicBoolean(false);
  private final ExecutorService worker=Executors.newSingleThreadExecutor();
  private long lastFrame;
  private int dp(float n){return (int)(getResources().getDisplayMetrics().density*n+0.5f);}
  private GradientDrawable bg(int color,int radius,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));if(stroke!=0)d.setStroke(dp(1),stroke);return d;}
  private TextView text(String s,int size,int color,boolean bold){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setFontFeatureSettings("tnum");if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;}
  private LinearLayout column(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}
  private LinearLayout row(){LinearLayout l=new LinearLayout(this);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
  private void spacer(LinearLayout p,int h){p.addView(new View(this),new LinearLayout.LayoutParams(1,dp(h)));}
  private void pad(View v,int h,int y){v.setPadding(dp(h),dp(y),dp(h),dp(y));}
  @Override public void onCreate(Bundle state){
    super.onCreate(state);getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
    LinearLayout root=column();root.setBackgroundColor(BG);root.setPadding(dp(16),dp(12),dp(16),dp(12));
    LinearLayout top=row();
    ImageView icon=new ImageView(this);icon.setImageResource(R.drawable.wolf);top.addView(icon,new LinearLayout.LayoutParams(dp(43),dp(43)));
    LinearLayout brand=column();brand.setPadding(dp(10),0,0,0);brand.addView(text("WOLF VISION+",19,INK,true));brand.addView(text("WOLFRIVEX LABS   /   0.9.0",10,MUTED,true));top.addView(brand,new LinearLayout.LayoutParams(0,-2,1));
    TextView local=text("Glasses",15,GREEN,true);local.setGravity(Gravity.CENTER);local.setOnClickListener(v->{if(recording==null&&!processing&&draft==null)startActivity(new Intent(this,LiveMask.class));else showMessage("Finish the clip first.");});pad(local,10,7);local.setBackground(bg(PANEL,8,0));top.addView(local,dp(84),dp(48));root.addView(top);spacer(root,8);
    LinearLayout label=row();label.addView(text("CAMERA",12,MUTED,true),new LinearLayout.LayoutParams(0,-2,1));status=text("STARTING",12,GREEN,true);label.addView(status);root.addView(label);spacer(root,8);
    stage=new FrameLayout(this);stage.setBackground(bg(Color.BLACK,12,0));stage.setClipToOutline(true);root.addView(stage,new LinearLayout.LayoutParams(-1,0,1));
    preview=new FrameLayout(this);stage.addView(preview,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
    surface=new SurfaceView(this);preview.addView(surface,new FrameLayout.LayoutParams(-1,-1));surface.getHolder().addCallback(this);
    overlay=new Overlay();preview.addView(overlay,new FrameLayout.LayoutParams(-1,-1));
    clear=text("Clear zone",13,INK,true);pad(clear,14,10);clear.setBackground(bg(BG,12,GREEN));clear.setVisibility(View.GONE);
    clear.setOnClickListener(v->resetZone());
    FrameLayout.LayoutParams clearLayout=new FrameLayout.LayoutParams(-2,dp(46),Gravity.TOP|Gravity.END);clearLayout.setMargins(0,dp(8),dp(8),0);stage.addView(clear,clearLayout);
    stage.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->fitPreview());
    spacer(root,12);
    LinearLayout metrics=row();metrics.addView(metric("FACES",count=text("—",21,INK,true)),new LinearLayout.LayoutParams(0,-2,1));
    View gap=new View(this);metrics.addView(gap,new LinearLayout.LayoutParams(dp(8),1));
    metrics.addView(metric("ANALYSIS",latency=text("—",20,INK,true)),new LinearLayout.LayoutParams(0,-2,1));metrics.addView(new View(this),new LinearLayout.LayoutParams(dp(6),1));
    metrics.addView(metric("CHECKS / S",speed=text("—",21,INK,true)),new LinearLayout.LayoutParams(0,-2,1));root.addView(metrics);spacer(root,10);
    resolution=text("Rear camera  •  Visible face detection",12,MUTED,false);root.addView(resolution);spacer(root,8);
    LinearLayout actions=row();
    flip=control("Use front",actions);privacy=control("Mask off",actions);options=control("Settings",actions);
    root.addView(actions);spacer(root,8);
    flip.setOnClickListener(v->{
      if(!getPackageManager().hasSystemFeature(PackageManager.FEATURE_CAMERA_FRONT)&&!front){
        Toast.makeText(this,"Front camera unavailable",Toast.LENGTH_SHORT).show();return;
      }
      stopCamera();resetZone();front=!front;refresh();resolution.setText(front?"Front camera":"Rear camera");startCamera();
    });
    privacy.setOnClickListener(v->{mask=!mask;refresh();});
    options.setOnClickListener(v->settings());
    LinearLayout bar=row();root.addView(bar);
    record=control("Record",bar);setRecordingLook(false);
    load=control("Import clip",bar);
    record.setOnClickListener(v->{if(recording!=null)endClip(false);else beginClip();});
    load.setOnClickListener(v->{
      if(processing){cancel=true;load.setEnabled(false);return;}
      new android.app.AlertDialog.Builder(this).setTitle("Import video")
        .setMessage("Choose a video from your phone or transferred glasses footage. Only the first 30 seconds are processed. The original stays unchanged. Fixed camera zones do not apply to imports. Check for missed faces before sharing.")
        .setPositiveButton("Choose clip",(d,i)->{
          try{startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("video/*").addCategory(Intent.CATEGORY_OPENABLE),51);}
          catch(Exception e){showMessage("File picker unavailable.");}
        }).setNegativeButton("Cancel",null).show();
    });
    strict=getPreferences(0).getBoolean("strict",true);
    toggle=text("Pause",14,INK,true);toggle.setGravity(Gravity.CENTER);toggle.setBackground(bg(PANEL,12,0));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,dp(48),1);lp.leftMargin=dp(6);bar.addView(toggle,lp);toggle.setOnClickListener(v->{
      active=!active;
      if(active){surface.setVisibility(View.VISIBLE);toggle.setText("Pause");toggle.setTextColor(INK);toggle.setBackground(bg(PANEL,12,0));startCamera();}
      else{stopCamera();surface.setVisibility(View.INVISIBLE);setStatus("PAUSED",MUTED);toggle.setText("Resume");toggle.setTextColor(INK);toggle.setBackground(bg(PANEL,12,GREEN));}
    });
    spacer(root,8);note=text("On-device processing. No recording or identity recognition.",12,MUTED,false);root.addView(note);
    mask=getPreferences(0).getBoolean("mask",true);
    grid=getPreferences(0).getBoolean("grid",false);
    interval=getPreferences(0).getInt("rate",1);
    refresh();
    setContentView(root);
    if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{Manifest.permission.CAMERA},101);
  }
  private LinearLayout metric(String label,TextView value){LinearLayout m=column();pad(m,9,7);m.setBackground(bg(PANEL,12,Color.rgb(33,50,64)));m.addView(text(label,10,MUTED,true));m.addView(value);return m;}
  private void setStatus(String s,int color){status.setText(s);status.setTextColor(color);}
  private void fitPreview(){
    if(rawW<=0||rawH<=0||stage.getWidth()==0||stage.getHeight()==0)return;
    boolean swap=rotation==90||rotation==270;
    float ratio=swap?(float)rawH/rawW:(float)rawW/rawH;
    int w=stage.getWidth(),h=stage.getHeight();if(w/(float)h>ratio)w=Math.max(1,Math.round(h*ratio));else h=Math.max(1,Math.round(w/ratio));
    FrameLayout.LayoutParams lp=(FrameLayout.LayoutParams)preview.getLayoutParams();
    if(lp.width!=w||lp.height!=h){lp.width=w;lp.height=h;preview.setLayoutParams(lp);}
  }
  @Override protected void onResume(){super.onResume();resumed=true;if(reviewReady)review();else startCamera();}
  @Override protected void onPause(){resumed=false;endClip(false);stopCamera();super.onPause();}
  @Override protected void onDestroy(){cancel=true;if(draft!=null&&!processing)draft.delete();worker.shutdown();super.onDestroy();}
  @Override public void surfaceCreated(SurfaceHolder h){surfaceReady=true;startCamera();}
  @Override public void surfaceChanged(SurfaceHolder h,int format,int w,int height){startCamera();}
  @Override public void surfaceDestroyed(SurfaceHolder h){surfaceReady=false;endClip(false);stopCamera();}
  @Override public void onRequestPermissionsResult(int code,String[] p,int[] results){super.onRequestPermissionsResult(code,p,results);if(code==101){if(results.length>0&&results[0]==PackageManager.PERMISSION_GRANTED)startCamera();else{setStatus("PERMISSION NEEDED",RED);note.setText("Allow camera access in Android settings, then reopen Wolf Vision.");}}}
  private void startCamera(){
    if(processing||draft!=null||!active||!resumed||!surfaceReady||camera!=null||isFinishing())return;
    if(checkSelfPermission(Manifest.permission.CAMERA)!=PackageManager.PERMISSION_GRANTED){setStatus("PERMISSION NEEDED",RED);return;}
    try{
      int id=-1;Camera.CameraInfo info=new Camera.CameraInfo();
      for(int i=0;i<Camera.getNumberOfCameras();i++){Camera.getCameraInfo(i,info);if(info.facing==(front?Camera.CameraInfo.CAMERA_FACING_FRONT:Camera.CameraInfo.CAMERA_FACING_BACK)){id=i;break;}}
      if(id<0)throw new IllegalStateException("Camera unavailable");
      Camera.getCameraInfo(id,info);rotation=info.orientation;
      camera=Camera.open(id);Camera.Parameters p=camera.getParameters();
      Camera.Size chosen=null;double best=Double.MAX_VALUE;
      for(Camera.Size s:p.getSupportedPreviewSizes()){double score=Math.abs(s.width-640)+Math.abs(s.height-480)+1000*Math.abs((double)s.width/s.height-4.0/3);if(score<best){chosen=s;best=score;}}
      if(chosen!=null)p.setPreviewSize(chosen.width,chosen.height);
      p.setPreviewFormat(ImageFormat.NV21);
      List<String> modes=p.getSupportedFocusModes();
      if(modes!=null&&modes.contains(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO))p.setFocusMode(Camera.Parameters.FOCUS_MODE_CONTINUOUS_VIDEO);
      camera.setParameters(p);Camera.Size size=camera.getParameters().getPreviewSize();rawW=size.width;rawH=size.height;fitPreview();
      camera.setDisplayOrientation(front?(360-rotation)%360:rotation);camera.setPreviewDisplay(surface.getHolder());
      history=new Coverage();statsTime=SystemClock.elapsedRealtime();samples=0;lastFrame=0;generation++;
      camera.setPreviewCallback(this::onFrame);camera.startPreview();
      setStatus("CAMERA LIVE",GREEN);resolution.setText(rawW+" × "+rawH+(front?"  •  Front":"  •  Rear")+"  •  Drag to cover an area");refresh();
    }catch(Exception e){stopCamera();setStatus("CAMERA UNAVAILABLE",RED);note.setText("Close other camera apps and tap Pause, then Resume to retry.");}
  }
  private void stopCamera(){
    generation++;
    Camera c=camera;camera=null;
    if(c!=null){try{c.setPreviewCallback(null);c.stopPreview();}catch(Exception ignored){}try{c.release();}catch(Exception ignored){}}
    if(overlay!=null){speed.setText("—");overlay.extra=new float[0][];overlay.tiles=Collections.emptyList();overlay.boxes=Collections.emptyList();overlay.invalidate();}
    if(count!=null){count.setText("—");latency.setText("—");}
  }
  private FaceDetector engine;
  private int engineW,engineH;
  private FaceDetector detector(int w,int h){
    if(engine==null||w!=engineW||h!=engineH){
      engine=new FaceDetector(w,h,8);engineW=w;engineH=h;
    }
    return engine;
  }
  private TextView record,load;
  private boolean strict=true,processing,reviewReady;
  private volatile boolean cancel;
  private Clip recording;
  private File draft;
  private long started;
  private final Runnable limit=()->endClip(false);
  private void lock(boolean locked){
    for(View v:new View[]{toggle,flip,privacy,options,record,load}){
      v.setEnabled(!locked);v.setAlpha(locked?.45f:1f);
    }
  }
  private void showMessage(String msg){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();}
  private File temp()throws IOException{return File.createTempFile("wolf_",".mp4",getCacheDir());}
  private void beginClip(){
    if(camera==null){showMessage("Resume the camera or import a clip.");return;}
    try{recording=new Clip(temp(),strict);}catch(IOException e){showMessage("Check free space.");return;}
    started=SystemClock.elapsedRealtime();mask=true;refresh();lock(true);
    record.setEnabled(true);record.setAlpha(1);setRecordingLook(true);
    note.setText("Silent recording • 30 s limit • Review before saving");
    record.postDelayed(limit,30000);
  }
  private void endClip(boolean failed){
    Clip clip=recording;if(clip==null)return;
    recording=null;setRecordingLook(false);record.removeCallbacks(limit);processing=true;lock(true);
    stopCamera();note.setText("Preparing review…");
    worker.execute(()->complete(clip,failed));
  }
  private void complete(Clip clip,boolean failed){
    boolean ok=false;
    try{if(!failed){clip.finish();ok=true;}}catch(Exception ignored){}finally{clip.close();}
    final boolean success=ok&&!cancel;
    if(!success)clip.path.delete();
    runOnUiThread(()->{
      if(isDestroyed()||isFinishing()){clip.path.delete();return;}
      processing=false;lock(false);setRecordingLook(false);load.setText("Import clip");refresh();
      if(success){draft=clip.path;reviewReady=true;review();}
      else{showMessage(cancel?"Import cancelled.":"No export. Try a longer clip or a different video format.");startCamera();}
      cancel=false;
    });
  }
  private void discard(){
    if(draft!=null)draft.delete();draft=null;reviewReady=false;refresh();startCamera();
  }
  private void review(){
    if(!resumed||!reviewReady||draft==null)return;
    reviewReady=false;stopCamera();setStatus("REVIEW",GREEN);
    LinearLayout panel=column();pad(panel,16,6);
    VideoView video=new VideoView(this);
    FrameLayout box=new FrameLayout(this);
    box.addView(video,new FrameLayout.LayoutParams(-1,-1,Gravity.CENTER));
    panel.addView(box,new LinearLayout.LayoutParams(-1,(int)(getResources().getDisplayMetrics().heightPixels*.30)));
    MediaController controls=new MediaController(this);video.setMediaController(controls);
    LinearLayout playback=row();
    TextView replay=control("Restart",playback),slow=control("½ speed",playback);
    panel.addView(playback);replay.setEnabled(false);slow.setEnabled(false);
    CheckBox check=new CheckBox(this);check.setText("I checked for missed faces and private details.");panel.addView(check);
    ScrollView reviewScroll=new ScrollView(this);reviewScroll.addView(panel);
    android.app.AlertDialog d=new android.app.AlertDialog.Builder(this).setTitle("Review silent clip")
      .setView(reviewScroll).setCancelable(false).setNegativeButton("Discard",(dialog,i)->{video.stopPlayback();discard();})
      .setPositiveButton("Save copy",(dialog,i)->{
        video.stopPlayback();
        Intent save=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("video/mp4");
        save.putExtra(Intent.EXTRA_TITLE,"Wolf-"+System.currentTimeMillis()+".mp4");
        try{startActivityForResult(save,52);}catch(Exception ex){showMessage("No file picker available.");reviewReady=true;review();}
      }).create();
    d.show();d.getButton(-1).setEnabled(false);check.setEnabled(false);
    check.setOnCheckedChangeListener((v,b)->{d.getButton(-1).setEnabled(b);});
    video.setOnPreparedListener(player->{player.setLooping(true);video.start();check.setEnabled(true);
      replay.setEnabled(true);slow.setEnabled(true);
      replay.setOnClickListener(v->{video.seekTo(0);video.start();});
      slow.setOnClickListener(v->{try{
        boolean half=player.getPlaybackParams().getSpeed()>.75f;
        player.setPlaybackParams(player.getPlaybackParams().setSpeed(half?.5f:1f));
        slow.setText(half?"1× speed":"½ speed");video.start();
      }catch(Exception e){slow.setEnabled(false);showMessage("Slow playback unavailable.");}});});
    video.setOnErrorListener((player,what,extra)->{check.setChecked(false);check.setEnabled(false);showMessage("Can't play this clip. Discard and retry.");return true;});
    video.setVideoPath(draft.getAbsolutePath());
  }
  @Override protected void onActivityResult(int code,int result,Intent data){
    super.onActivityResult(code,result,data);
    Uri uri=result==RESULT_OK&&data!=null?data.getData():null;
    if(code==51&&uri!=null)importVideo(uri);
    if(code!=52||draft==null)return;
    if(uri==null){reviewReady=true;review();return;}
    File source=draft;processing=true;lock(true);note.setText("Saving silent copy…");
    worker.execute(()->{
      try(InputStream in=new FileInputStream(source);OutputStream out=getContentResolver().openOutputStream(uri,"wt")){
        if(out==null)throw new IOException();
        byte[] buf=new byte[65536];int n;while((n=in.read(buf))!=-1)out.write(buf,0,n);
      }catch(Exception e){runOnUiThread(()->{processing=false;lock(false);showMessage("Save failed. Choose another folder.");reviewReady=true;review();});return;}
      runOnUiThread(()->{processing=false;lock(false);discard();showMessage("Silent copy saved.");});
    });
  }
  static float[][] regions(List<RectF> boxes){
    float[][] a=new float[boxes.size()][4];int i=0;
    for(RectF b:boxes)a[i++]=new float[]{b.left,b.top,b.right,b.bottom};
    return a;
  }
  private void importVideo(Uri uri){
    final Clip clip;
    try{clip=new Clip(temp(),strict);}catch(Exception e){showMessage("Check free space.");return;}
    processing=true;stopCamera();lock(true);cancel=false;
    load.setEnabled(true);load.setAlpha(1);load.setText("Cancel");
    note.setText("Processing up to the first 30 seconds…");setStatus("IMPORTING",GREEN);
    worker.execute(()->{
      android.media.MediaMetadataRetriever m=new android.media.MediaMetadataRetriever();boolean failed=true;
      try{
        m.setDataSource(this,uri);
        Coverage imported=new Coverage();long duration=Math.min(30000,Long.parseLong(m.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)));
        for(long t=0;t<duration&&!cancel;t+=125){
          Bitmap src=android.os.Build.VERSION.SDK_INT>=27?m.getScaledFrameAtTime(t*1000,3,640,640):m.getFrameAtTime(t*1000,3);
          if(src==null)throw new IOException();
          int sw=src.getWidth(),sh=src.getHeight();float scale=480f/Math.max(sw,sh);
          int w=Math.max(16,Math.round(sw*scale/16)*16),h=Math.max(16,Math.round(sh*scale/16)*16);
          Bitmap b=Bitmap.createBitmap(w,h,Bitmap.Config.RGB_565);
          new Canvas(b).drawBitmap(src,null,new Rect(0,0,w,h),new Paint(Paint.FILTER_BITMAP_FLAG));src.recycle();
          int[] rgb=new int[w*h];b.getPixels(rgb,0,w,0,0,w,h);
          List<RectF> boxes=detect(b,w,h);b.recycle();
          clip.add(rgb,w,h,imported.update(regions(boxes),t,clip.strict,null),t*1000);
          final long progress=(t+125)*100/duration;
          runOnUiThread(()->note.setText("Masking video • "+Math.min(100,progress)+"%"));
        }
        failed=cancel;
      }catch(Exception|OutOfMemoryError ignored){}finally{try{m.release();}catch(Exception ignored){}complete(clip,failed);}
    });
  }

  private List<RectF> detect(Bitmap b,int dw,int dh){return detect(b,dw,dh,detector(dw,dh));}
  static List<RectF> detect(Bitmap b,int dw,int dh,FaceDetector detector){
        FaceDetector.Face[] f=new FaceDetector.Face[8];int n;
        n=detector.findFaces(b,f);
        List<RectF> boxes=new ArrayList<>();
        for(int i=0;i<n;i++){FaceDetector.Face face=f[i];if(face==null||face.confidence()<FaceDetector.Face.CONFIDENCE_THRESHOLD)continue;
          PointF mid=new PointF();face.getMidPoint(mid);float d=face.eyesDistance();if(d<=0)continue;
          boxes.add(new RectF(Math.max(0,(mid.x-d*1.25f)/dw),Math.max(0,(mid.y-d*1.15f)/dh),Math.min(1,(mid.x+d*1.25f)/dw),Math.min(1,(mid.y+d*2.05f)/dh)));
        }
    return boxes;
  }
  private void onFrame(byte[] data,Camera c){
    long now=SystemClock.elapsedRealtime();
    if(c!=camera||data==null||now-lastFrame<(recording!=null?100:interval==0?100:interval==1?200:500)||!busy.compareAndSet(false,true))return;
    lastFrame=now;
    final boolean mirror=front;final int w=rawW,h=rawH,r=rotation,g=generation;
    if(data.length<w*h){busy.set(false);return;}
    final Coverage trail=history;final float[] custom=zone;final Clip clip=recording;final long stamp=(now-started)*1000;
    byte[] y=Arrays.copyOf(data,clip==null?w*h:data.length);
    try{worker.execute(()->{
      try{
        long start=SystemClock.elapsedRealtime();
        boolean swap=r==90||r==270;int ow=swap?h:w,oh=swap?w:h;
        int dw=Math.max(2,((int)(Math.min(1f,480f/Math.max(ow,oh))*ow)/2)*2);
        int dh=Math.max(2,Math.round((float)dw*oh/ow));if(clip!=null){dw=Math.max(16,dw/16*16);dh=Math.max(16,dh/16*16);}
        int[] pixels=new int[dw*dh];int[] color=clip==null?null:new int[dw*dh];
        for(int yy=0;yy<dh;yy++)for(int xx=0;xx<dw;xx++){
          int x=xx*ow/dw,z=yy*oh/dh,rx=x,ry=z;
          if(r==90){rx=z;ry=h-1-x;}else if(r==180){rx=w-1-x;ry=h-1-z;}else if(r==270){rx=w-1-z;ry=x;}
          if(clip!=null)color[yy*dw+(mirror?dw-1-xx:xx)]=Shield.rgb(y,ry*w+rx,w,h);
          int n=y[ry*w+rx]&255;pixels[yy*dw+xx]=0xff000000|(n<<16)|(n<<8)|n;
        }
        Bitmap b=Bitmap.createBitmap(dw,dh,Bitmap.Config.RGB_565);b.setPixels(pixels,0,dw,0,0,dw,dh);
        List<RectF> boxes=detect(b,dw,dh);b.recycle();
        List<int[]> tiles=new ArrayList<>();
        for(RectF box:boxes){
          int[] tile=new int[48];
          for(int j=0;j<8;j++)for(int k=0;k<6;k++){
            int tx=(int)(dw*(box.left+box.width()*((mirror?5-k:k)+0.5f)/6));
            int ty=(int)(dh*(box.top+box.height()*(j+0.5f)/8));
            tile[j*6+k]=pixels[Math.max(0,Math.min(dh-1,ty))*dw+Math.max(0,Math.min(dw-1,tx))];
          }
          tiles.add(tile);
          if(mirror){float left=box.left;box.left=1-box.right;box.right=1-left;}
        }
        float[][] protectedAreas=trail.update(regions(boxes),now,clip!=null&&clip.strict,custom);
        if(clip!=null)clip.add(color,dw,dh,protectedAreas,stamp);
        long ms=SystemClock.elapsedRealtime()-start;
        runOnUiThread(()->{if(g!=generation||camera==null)return;overlay.extra=protectedAreas;
          long clock=SystemClock.elapsedRealtime();samples++;
          if(clock-statsTime>=1000){speed.setText(String.format(Locale.US,"%.1f",samples*1000.0/(clock-statsTime)));samples=0;statsTime=clock;}
          overlay.tiles=tiles;overlay.boxes=boxes;overlay.invalidate();count.setText(String.valueOf(boxes.size()));latency.setText(ms+" ms");if(recording!=null)setStatus("REC  "+((SystemClock.elapsedRealtime()-started)/1000)+" / 30 s",RED);else setStatus("DETECTION ACTIVE",GREEN);});
      }catch(Exception e){runOnUiThread(()->{if(clip!=null&&recording==clip){endClip(true);return;}if(g==generation&&camera!=null){overlay.tiles=Collections.emptyList();overlay.boxes=Collections.emptyList();overlay.invalidate();count.setText("—");latency.setText("—");setStatus("ANALYSIS ERROR",RED);}});}
      finally{busy.set(false);}
    });}catch(RejectedExecutionException e){busy.set(false);}
  }
  private class Overlay extends View{
    final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    List<int[]> tiles=Collections.emptyList();
    List<RectF> boxes=Collections.emptyList();
    float[][] extra=new float[0][];
    PointF anchor;RectF drag;
    Overlay(){super(MainActivity.this);}
    @Override public boolean onTouchEvent(MotionEvent e){
      if(recording!=null||processing||camera==null||draft!=null)return false;
      float x=Math.max(0,Math.min(1,e.getX()/getWidth())),y=Math.max(0,Math.min(1,e.getY()/getHeight()));
      if(e.getActionMasked()==MotionEvent.ACTION_DOWN){anchor=new PointF(x,y);return true;}
      if(anchor==null)return false;
      drag=new RectF(anchor.x,anchor.y,x,y);drag.sort();
      if(e.getActionMasked()==MotionEvent.ACTION_UP||e.getActionMasked()==MotionEvent.ACTION_CANCEL){
        if(e.getActionMasked()==MotionEvent.ACTION_UP&&drag.width()>.045f&&drag.height()>.045f){
          zone=new float[]{drag.left,drag.top,drag.right,drag.bottom};clear.setVisibility(View.VISIBLE);
        }
        drag=null;anchor=null;
      }
      invalidate();return true;
    }
    @Override protected void onDraw(Canvas c){super.onDraw(c);float W=getWidth(),H=getHeight();
      if(recording!=null&&strict&&boxes.isEmpty()){
        c.drawColor(PANEL);p.setColor(INK);p.setTextSize(dp(14));p.setStyle(Paint.Style.FILL);p.setTextAlign(Paint.Align.CENTER);
        c.drawText("No face • frame covered",W/2,H/2,p);p.setTextAlign(Paint.Align.LEFT);return;
      }
      if(grid){
        p.setStyle(Paint.Style.STROKE);p.setColor(0x65FFFFFF);p.setStrokeWidth(dp(1));
        for(int i=1;i<=2;i++){c.drawLine(W*i/3,0,W*i/3,H,p);c.drawLine(0,H*i/3,W,H*i/3,p);}
      }
      p.setColor(PANEL);p.setStyle(Paint.Style.FILL);
      if(recording!=null||mask){
        for(float[] a:extra){
          RectF area=new RectF(a[0]*W,a[1]*H,a[2]*W,a[3]*H);
          area.inset(-area.width()*.24f,-area.height()*.24f);c.drawRect(area,p);
        }
      }
      float[] z=zone;
      if(z!=null){
        RectF area=new RectF(z[0]*W,z[1]*H,z[2]*W,z[3]*H);
        area.inset(-area.width()*.24f,-area.height()*.24f);c.drawRect(area,p);
        if(area.width()>.8f*W&&area.height()>.8f*H){
          p.setTextSize(dp(13));p.setColor(GREEN);c.drawText("Manual cover active",dp(14),dp(92),p);
        }
        p.setColor(GREEN);p.setStrokeWidth(dp(2));p.setStyle(Paint.Style.STROKE);c.drawRect(area,p);
      }
      if(drag!=null){p.setStyle(Paint.Style.FILL);p.setColor(0x9968dac1);c.drawRect(drag.left*W,drag.top*H,drag.right*W,drag.bottom*H,p);}
      int idx=0;
      for(RectF b:boxes){RectF q=new RectF(b.left*W,b.top*H,b.right*W,b.bottom*H);
        if(recording!=null){
          p.setColor(PANEL);p.setStyle(Paint.Style.FILL);RectF area=new RectF(q);area.inset(-q.width()*.24f,-q.height()*.24f);c.drawRect(area,p);
        }else if(mask){
          int[] tile=tiles.get(idx);p.setStyle(Paint.Style.FILL);
          float x=q.width()/6,y=q.height()/8;
          for(int j=0;j<8;j++)for(int k=0;k<6;k++){
            p.setColor(tile[j*6+k]);c.drawRect(q.left+k*x,q.top+j*y,q.left+(k+1)*x+1,q.top+(j+1)*y+1,p);
          }
        }
        idx++;
        p.setColor(RED);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(dp(2));c.drawRect(q,p);
        p.setStyle(Paint.Style.FILL);p.setTextSize(dp(10));p.setTypeface(Typeface.DEFAULT_BOLD);String s=mask?"MASKED":"FACE DETECTED";float tw=p.measureText(s)+dp(12);float top=Math.max(0,q.top-dp(20)),left=Math.max(0,Math.min(q.left,W-tw));c.drawRect(left,top,left+tw,top+dp(20),p);p.setColor(Color.WHITE);c.drawText(s,left+dp(6),top+dp(14),p);
      }
    }
  }
}
