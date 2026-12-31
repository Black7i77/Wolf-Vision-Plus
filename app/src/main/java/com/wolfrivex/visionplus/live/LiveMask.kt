package com.wolfrivex.visionplus.live

import android.Manifest
import android.content.pm.PackageManager
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.SystemClock
import android.view.*
import android.widget.*
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.meta.wearable.dat.core.Wearables
import com.meta.wearable.dat.core.types.RegistrationState
import com.meta.wearable.dat.core.types.WearablesError
import com.meta.wearable.dat.core.types.Permission
import com.meta.wearable.dat.core.types.PermissionStatus
import com.meta.wearable.dat.core.session.DeviceSession
import com.meta.wearable.dat.core.session.DeviceSessionState
import com.meta.wearable.dat.core.selectors.AutoDeviceSelector
import com.meta.wearable.dat.camera.Camera
import com.meta.wearable.dat.camera.addCamera
import com.meta.wearable.dat.camera.types.StreamConfiguration
import com.meta.wearable.dat.camera.types.StreamState
import com.meta.wearable.dat.camera.types.VideoQuality
import kotlinx.coroutines.*

class LiveMask : ComponentActivity() {
 private val mint=0xff6ce3c9.toInt()
 private val bg=0xff09111b.toInt()
 private lateinit var preview:ImageView
 private lateinit var status:TextView
 private lateinit var action:TextView
 private lateinit var link:TextView
 private var ready=false
 private var visible=false
 private var session:DeviceSession?=null
 private var camera:Camera?=null
 private var job:Job?=null
 private var epoch=0
 private var last=0L
 private val scope=CoroutineScope(Dispatchers.Main.immediate+SupervisorJob()+CoroutineExceptionHandler { _,_ ->
  runOnUiThread { if(!isDestroyed)stopLive("Connection error. Check Meta AI and try again.") }
 })
 private val nearby=registerForActivityResult(ActivityResultContracts.RequestPermission()){ granted ->
  if(granted)setup() else cover("Allow Nearby devices in Android app settings to connect.")
 }
 private val permission=registerForActivityResult(Wearables.RequestPermissionContract()){ result ->
  cover(if(result.getOrDefault(PermissionStatus.Denied)==PermissionStatus.Granted)
   "Camera allowed. Tap Start preview." else "Glasses camera access was declined.")
  action.isEnabled=true
 }
 private fun dp(n:Int)=(n*resources.displayMetrics.density).toInt()
 private fun label(text:String,size:Int,color:Int)=TextView(this).apply{
  this.text=text;textSize=size.toFloat();setTextColor(color);gravity=Gravity.CENTER
  setPadding(dp(6),dp(5),dp(6),dp(5))
 }
 override fun onCreate(savedInstanceState:Bundle?){
  super.onCreate(savedInstanceState)
  window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
  val root=LinearLayout(this).apply{
   orientation=LinearLayout.VERTICAL;setBackgroundColor(bg)
   setPadding(dp(16),dp(12),dp(16),dp(16))
  }
  root.addView(label("‹  WOLF VISION+    /    LIVE MASK",16,mint).apply{setOnClickListener{finish()}},-1,dp(48))
  root.addView(label("Developer preview • Enable Developer Mode in Meta AI, then connect your glasses.",14,0xffc5d2de.toInt()))
  preview=ImageView(this).apply{setBackgroundColor(0xff14202d.toInt());scaleType=ImageView.ScaleType.FIT_CENTER}
  root.addView(preview,LinearLayout.LayoutParams(-1,0,1f))
  status=label("Connect to Meta AI to get started.",15,mint)
  status.minHeight=dp(62);root.addView(status)
  root.addView(label("Monochrome • No recording. Faces may be missed. No detection covers the entire view.",13,0xffc5d2de.toInt()))
  link=label("Connect Meta AI",16,mint)
  action=label("Start preview",17,bg)
  for(b in listOf(link,action)){
   b.isFocusable=true
   b.background=GradientDrawable().apply{cornerRadius=dp(14).toFloat();setColor(if(b===action)mint else 0xff18283a.toInt())}
   root.addView(b,LinearLayout.LayoutParams(-1,dp(52)).apply{topMargin=dp(7)})
  }
  link.setOnClickListener{
   if(!hasBluetooth())nearby.launch(Manifest.permission.BLUETOOTH_CONNECT)
   else if(!ready)setup()
   else if(registered())android.app.AlertDialog.Builder(this).setMessage("Disconnect Wolf Vision+ from Meta AI?")
    .setNegativeButton("Cancel",null).setPositiveButton("Disconnect"){_,_->scope.launch{Wearables.startUnregistration(this@LiveMask)}}.show()
   else scope.launch{Wearables.startRegistration(this@LiveMask)}
  }
  action.setOnClickListener{if(job!=null)stopLive("Preview stopped") else requestStream()}
  setContentView(root)
  refresh()
 }
 private fun hasBluetooth()=checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)==PackageManager.PERMISSION_GRANTED
 private fun registered()=ready&&Wearables.registrationState.value==RegistrationState.REGISTERED
 private fun refresh(){
  link.text=when{!hasBluetooth()->"Allow Nearby devices"; registered()->"Disconnect Meta AI";else->"Connect Meta AI"}
  link.isEnabled=job==null
  action.isEnabled=registered()||job!=null
  action.alpha=if(action.isEnabled)1f else .45f
  action.text=if(job!=null)"Stop preview" else "Start preview"
 }
 private fun cover(message:String){preview.setImageDrawable(null);status.text=message}
 private fun setup(){
  if(ready||!hasBluetooth()){refresh();return}
  scope.launch{
   val init=Wearables.initialize(applicationContext)
   val failure=init.errorOrNull()
   if(failure!=null&&failure!=WearablesError.ALREADY_INITIALIZED){cover(failure.description);return@launch}
   run {
    ready=true
    launch{Wearables.registrationState.collect{state->
     if(!registered())stopLive("Meta AI • "+state.toString().lowercase().replace('_',' '))
     else if(job==null)cover("Registered. Tap Start preview.")
     refresh()
    }}
    launch{Wearables.registrationErrorStream.collect{stopLive("Registration failed. Check Developer Mode in Meta AI.")}}
   }
  }
 }
 private fun requestStream(){
  if(!visible||!registered())return
  val token=++epoch
  action.isEnabled=false;cover("Checking glasses permission…")
  scope.launch{
   Wearables.checkPermissionStatus(Permission.CAMERA).fold(onSuccess={p->
    if(visible&&token==epoch){
     if(p==PermissionStatus.Granted)connect() else permission.launch(Permission.CAMERA)
    }
   },onFailure={e,_->if(token==epoch)stopLive(e.description)})
  }
 }
 private fun connect(){
  val token=++epoch
  val running=SupervisorJob(scope.coroutineContext[Job]);job=running
  val streamScope=CoroutineScope(scope.coroutineContext+running)
  refresh();cover("Connecting to glasses…")
  last=0
  streamScope.launch{
   val startTime=SystemClock.elapsedRealtime()
   while(isActive){
    delay(400)
    val now=SystemClock.elapsedRealtime()
    if(last!=0L&&now-last>1200)cover("Waiting for fresh frames…")
    if(now-(if(last==0L)startTime else last)>25000)stopLive("No frames. Wake the glasses, check Meta AI and retry.")
   }
  }
  Wearables.createSession(AutoDeviceSelector()).fold(onSuccess={s->
   session=s
   streamScope.launch{s.errors.collect{stopLive(it.description)}}
   streamScope.launch{s.state.collect{state->
    when(state){
     DeviceSessionState.STOPPED->stopLive("Glasses session stopped")
     DeviceSessionState.PAUSED->cover("Session paused")
     DeviceSessionState.STARTED->if(camera==null){
      s.addCamera(StreamConfiguration(videoQuality=VideoQuality.LOW,frameRate=7,compressVideo=false)).fold(onSuccess={cam->
       camera=cam
       val stream=cam.stream
       val filter=LiveFilter()
       streamScope.launch{stream.errorStream.collect{stopLive(it.description)}}
       streamScope.launch{stream.state.collect{
        when(it){
         StreamState.CLOSED->stopLive("Camera closed")
         StreamState.PAUSED->cover("Camera paused")
         StreamState.STREAMING->Unit
         else->cover("Camera • "+it.toString().lowercase())
        }
       }}
       streamScope.launch(Dispatchers.Default){
        stream.videoStream.collect video@{frame->
         if(frame.isCompressed||frame.isCodecConfig){
          withContext(Dispatchers.Main){if(token==epoch)stopLive("Unsupported camera encoding. Preview hidden.")}
          return@video
         }
         val result=filter.filter(frame.buffer,frame.width,frame.height)
         withContext(Dispatchers.Main){
          if(token==epoch&&visible&&stream.state.value==StreamState.STREAMING&&s.state.value==DeviceSessionState.STARTED){
           last=SystemClock.elapsedRealtime()
           preview.setImageBitmap(result.image)
           status.text=if(result.count==0)"LIVE  •  No face detected. Frame covered." else "LIVE  •  Faces masked: "+result.count
          }
         }
        }
       }
       stream.start().onFailure{e,_->stopLive(e.description)}
      },onFailure={e,_->stopLive(e.description)})
     }
     else->cover("Starting glasses session…")
    }
   }}
   if(token==epoch)s.start()
  },onFailure={e,_->stopLive(e.description)})
 }
 private fun stopLive(message:String){
  epoch++;job?.cancel();job=null
  val old=camera;camera=null;val s=session;session=null
  cover(message);refresh()
  runCatching{old?.stop()};runCatching{s?.stop()}
 }
 override fun onResume(){super.onResume();visible=true;setup();refresh()}
 override fun onPause(){visible=false;stopLive("Preview off");super.onPause()}
 override fun onDestroy(){scope.cancel();super.onDestroy()}
}
