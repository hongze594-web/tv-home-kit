package family.tv;

import android.accessibilityservice.AccessibilityService;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.content.*;
import android.hardware.display.DisplayManager;
import android.media.AudioManager;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.graphics.PixelFormat;
import android.widget.TextView;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.util.concurrent.TimeUnit;

/** Local foreground allowlist. Reads window package names only, never text or key sequences. */
public class IdleMonitorService extends AccessibilityService implements DisplayManager.DisplayListener {
 private final Handler h=new Handler(Looper.getMainLooper());
 private HandlerThread powerThread;
 private String nativeMode;
 private void monitorNativePower(){
  powerThread=new HandlerThread("FamilyPanelState");powerThread.start();final Handler background=new Handler(powerThread.getLooper());
  background.post(new Runnable(){public void run(){
   if(active!=IdleMonitorService.this)return;
   java.lang.Process process=null;
   try{
    process=new ProcessBuilder("/system/bin/getprop","third.get.aistandbymode").start();
    if(process.waitFor(600,TimeUnit.MILLISECONDS)){
     String mode=new BufferedReader(new InputStreamReader(process.getInputStream())).readLine();
     if(mode!=null&&(mode.equals("0")||mode.equals("1")||mode.equals("3"))){
      final String next=mode;h.post(()->{
       String prior=nativeMode;nativeMode=next;
       if(!next.equals(prior))ledger.p.edit().putString("nativePanelMode",next).apply();
       if(next.equals("1")&&!next.equals(prior))resetForScreen(false);
       else if(("1".equals(prior)&&!next.equals("1"))||(next.equals("3")&&prior!=null&&!next.equals(prior)))resetForScreen(true);
      });
     }
    }
   }catch(Exception ignored){}finally{if(process!=null)process.destroy();}
   if(active==IdleMonitorService.this)background.postDelayed(this,650);
  }});
 }
 private PlaybackTracker playback;
 private SessionStore ledger;
 private static IdleMonitorService active;
 static void userInput(){IdleMonitorService s=active;if(s!=null)s.h.post(()->s.lastInput=SystemClock.elapsedRealtime());}
 static void homeReady(){IdleMonitorService s=active;if(s!=null)s.h.post(()->{s.homeReadyReported=true;s.releaseShieldAtHome();});}
 private boolean homeReadyReported;
 // The focused root may be our protective overlay. Inspect application-window package only.
 private String applicationPackage(){
  if(shield!=null){
   String found="";int layer=Integer.MIN_VALUE;
   for(AccessibilityWindowInfo w:getWindows()){
    if(w.getType()==AccessibilityWindowInfo.TYPE_APPLICATION&&w.getLayer()>layer){
     AccessibilityNodeInfo root=w.getRoot();if(root!=null){CharSequence p=root.getPackageName();if(p!=null&&!p.toString().equals(getPackageName())){found=p.toString();layer=w.getLayer();}root.recycle();}
    }w.recycle();
   }
   if(!found.isEmpty())return found;
  }
  AccessibilityNodeInfo root=getRootInActiveWindow();if(root==null)return "";
  CharSequence p=root.getPackageName();String result=p==null?"":p.toString();root.recycle();return result.equals(getPackageName())?"":result;
 }
 private void releaseShieldAtHome(){
  if(homeReadyReported&&GuardianPrefs.homePackage(this).equals(applicationPackage())){foreground=GuardianPrefs.homePackage(this);returningChild=false;idlePending=false;hideShield();}
 }
 private TextView shield;
 private void hideShield(){if(shield!=null){try{((WindowManager)getSystemService(WINDOW_SERVICE)).removeView(shield);}catch(Exception ignored){}shield=null;}}
 private void showShield(){
  if(shield!=null)return;homeReadyReported=false;shield=new TextView(this);shield.setText("⌂  家庭电视\n\n请爸爸妈妈解锁");shield.setTextColor(FamilyTheme.INK);shield.setTextSize(28);shield.setGravity(Gravity.CENTER);shield.setBackground(FamilyTheme.background());shield.setFocusableInTouchMode(true);
  shield.setOnKeyListener((v,key,event)->true);
  WindowManager.LayoutParams lp=new WindowManager.LayoutParams(-1,-1,WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN|WindowManager.LayoutParams.FLAG_FULLSCREEN,PixelFormat.OPAQUE);
  lp.setTitle("家庭保护");try{((WindowManager)getSystemService(WINDOW_SERVICE)).addView(shield,lp);shield.requestFocus();}catch(RuntimeException e){shield=null;audit("shield_failed");}
 }
 private long lastInput,lastRedirect,lastHeartbeatRecord;
 private boolean returningChild;
 private String foreground="",windowClass="";
 private boolean interactive=true,displayOff=false,idlePending;
 private void audit(String action){ledger.p.edit().putString("lastGuardAction",action).putLong("lastGuardAt",System.currentTimeMillis()).apply();}
 private boolean allowed(String pkg){
  if(pkg.equals(getPackageName()))return true;
  return Policy.allowedPackage(pkg,GuardianPrefs.homePackage(this),AccessGate.adult(),AccessGate.childOpen(),ledger.left()>0,ledger.p.getBoolean("castVerified",false));
 }
 private boolean transientSystemWindow(){
  return foreground.equals("com.android.systemui")&&(windowClass.contains("Volume")||windowClass.contains("GlobalActions"));
 }
 private void pausePlayback(){
  AudioManager a=(AudioManager)getSystemService(AUDIO_SERVICE);
  for(int code:new int[]{KeyEvent.KEYCODE_MEDIA_PAUSE,KeyEvent.KEYCODE_MEDIA_STOP}){
   a.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_DOWN,code));a.dispatchMediaKeyEvent(new KeyEvent(KeyEvent.ACTION_UP,code));
  }
 }
 private void showHome(boolean controls,String reason){
  if(SystemClock.elapsedRealtime()-lastRedirect<600)return;
  lastRedirect=SystemClock.elapsedRealtime();
  Intent i=new Intent().setComponent(new ComponentName(GuardianPrefs.homePackage(this),"family.tv.MainActivity")).putExtra("show_controls",controls||(AccessGate.childMode()&&!reason.equals("idle")&&!reason.startsWith("screen_"))).putExtra("guard_reason",reason)
   .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
  try{startActivity(i);audit(reason);}catch(RuntimeException e){audit("redirect_failed:"+e.getClass().getSimpleName());}
 }
 private void resetForScreen(boolean waking){
  idlePending=false;AccessGate.lock();pausePlayback();lastInput=SystemClock.elapsedRealtime();
  ledger.p.edit().putLong("lastScreenReset",System.currentTimeMillis()).apply();
  lastRedirect=0;
  // Prepare home while the display is off, before the previous app can be exposed on wake.
  showHome(false,waking?"screen_on":"screen_off");
 }
 private final BroadcastReceiver screen=new BroadcastReceiver(){public void onReceive(Context c,Intent i){
  if(Intent.ACTION_SCREEN_OFF.equals(i.getAction())){interactive=false;resetForScreen(false);}
  else if(Intent.ACTION_SCREEN_ON.equals(i.getAction())){interactive=true;resetForScreen(true);}
  else if(Intent.ACTION_CLOSE_SYSTEM_DIALOGS.equals(i.getAction())){
   String reason=i.getStringExtra("reason");if(!AccessGate.adult()&&("homekey".equals(reason)||"recentapps".equals(reason))){AccessGate.lock();pausePlayback();lastRedirect=0;showHome(true,"system_home");}
  }
 }};
 private void enforce(){
  if(AccessGate.adult()){returningChild=false;hideShield();return;}
  boolean expired=ledger.sync();
  if(expired){
   idlePending=false;AccessGate.setChildOpen(false);pausePlayback();
   boolean alreadyCover=foreground.equals(GuardianPrefs.homePackage(this))&&ledger.p.getInt("uiPage",-1)==MainActivity.COVER;
   if(!alreadyCover){showShield();showHome(true,"time_expired");}
  }
  if(AccessGate.adult()){returningChild=false;hideShield();return;}
  // A new window event is not guaranteed after service reconnect: inspect only its package.
  String observed=applicationPackage();if(!observed.isEmpty())foreground=observed;
  releaseShieldAtHome();
  if(returningChild||(!foreground.isEmpty()&&!allowed(foreground)&&!transientSystemWindow())){
   pausePlayback();showShield();showHome(!idlePending,idlePending?"idle":"blocked:"+foreground);
  }
 }
 private final Runnable check=new Runnable(){public void run(){
  AccessGate.beat();
  if(SystemClock.elapsedRealtime()-lastHeartbeatRecord>2000){lastHeartbeatRecord=SystemClock.elapsedRealtime();ledger.p.edit().putLong("guardTick",lastHeartbeatRecord).putString("guardForeground",foreground).putBoolean("guardAdult",AccessGate.adult()).putBoolean("guardChild",AccessGate.childOpen()).apply();}
  boolean now=((PowerManager)getSystemService(POWER_SERVICE)).isInteractive();
  if(now!=interactive){interactive=now;resetForScreen(now);}
  enforce();
  // Adult playback and even idle adult menus never enter the child/menu idle policy.
  if(AccessGate.adult()){idlePending=false;lastInput=SystemClock.elapsedRealtime();h.postDelayed(this,500);return;}
  boolean ownPage=foreground.equals(GuardianPrefs.homePackage(IdleMonitorService.this));
  boolean cover=ownPage&&(ledger.p.getInt("uiPage",-1)==MainActivity.COVER||windowClass.equals(IdleActivity.class.getName())||windowClass.contains("FamilyDream"));
  boolean busy=playback!=null&&playback.busy(foreground,windowClass,ownPage);
  long elapsed=SystemClock.elapsedRealtime();
  if(busy)lastInput=elapsed; // A full 30 seconds begins when playback stops.
  if(IdlePolicy.shouldStandby(elapsed,lastInput,now&&!displayOff&&!"1".equals(nativeMode),cover||foreground.equals(getPackageName())||foreground.isEmpty(),busy,AccessGate.adult())){
   AccessGate.lock();pausePlayback();idlePending=true;showHome(false,"idle");lastInput=elapsed;
  }
  h.postDelayed(this,500);
 }};
 @Override protected void onServiceConnected(){
  active=this;AccessGate.attach(this);ledger=new SessionStore(this);AccessGate.setChildOpen(false);
  NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
  nm.createNotificationChannel(new NotificationChannel("family_guard","家庭观看保护",NotificationManager.IMPORTANCE_LOW));
  Notification note=new Notification.Builder(this,"family_guard").setSmallIcon(android.R.drawable.ic_lock_lock)
   .setContentTitle("家庭电视").setContentText("儿童观看保护正在运行").setOngoing(true).build();
  try{startForeground(51,note);}catch(RuntimeException e){audit("foreground_service_unavailable");}lastInput=SystemClock.elapsedRealtime();
  ledger.p.edit().remove("homeOverridePausedUntil").putLong("lastIdleServiceConnectUptime",SystemClock.elapsedRealtime()).apply();
  IntentFilter f=new IntentFilter();f.addAction(Intent.ACTION_SCREEN_ON);f.addAction(Intent.ACTION_SCREEN_OFF);f.addAction(Intent.ACTION_CLOSE_SYSTEM_DIALOGS);registerReceiver(screen,f);
  ((DisplayManager)getSystemService(DISPLAY_SERVICE)).registerDisplayListener(this,h);
  playback=new PlaybackTracker(this);playback.start();h.post(check);monitorNativePower();
 }
 @Override public void onAccessibilityEvent(AccessibilityEvent e){
  if(ledger==null)return;
  if(e.getEventType()==AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED){
   String pkg=String.valueOf(e.getPackageName());if(pkg.equals(getPackageName()))return;
   if(!pkg.equals(foreground)||!String.valueOf(e.getClassName()).equals(windowClass))lastInput=SystemClock.elapsedRealtime();String previous=foreground;foreground=pkg;
   if(AccessGate.childMode()&&!AccessGate.adult()&&previous.equals("com.cibn.tv")&&!pkg.equals("com.cibn.tv")&&!pkg.equals(GuardianPrefs.homePackage(this))&&!pkg.equals("com.android.systemui")){
    AccessGate.setChildOpen(false);returningChild=true;
   }
   windowClass=String.valueOf(e.getClassName());
   // This firmware can wake from direct panel-off by restoring its OEM Home without SCREEN_ON.
   boolean nativeHome=(foreground.equals("com.tianci.movieplatform")||foreground.equals("com.coocaa.aigc.home"))&&windowClass.endsWith("HomeActivity");
   if(nativeHome&&!AccessGate.adult()){AccessGate.setChildOpen(false);pausePlayback();showShield();showHome(false,idlePending?"idle":"native_home");}
   else enforce();
  }
  if(e.getEventType()==AccessibilityEvent.TYPE_VIEW_CLICKED||e.getEventType()==AccessibilityEvent.TYPE_TOUCH_INTERACTION_START)lastInput=SystemClock.elapsedRealtime();
 }
 @Override protected boolean onKeyEvent(KeyEvent e){
  if(ledger==null)return false;lastInput=SystemClock.elapsedRealtime();int k=e.getKeyCode();
  if(k==KeyEvent.KEYCODE_POWER||k==KeyEvent.KEYCODE_SLEEP){if(e.getAction()==KeyEvent.ACTION_DOWN)resetForScreen(false);return false;}
  if(k==KeyEvent.KEYCODE_WAKEUP){if(e.getAction()==KeyEvent.ACTION_UP)resetForScreen(true);return false;}
  if(k==KeyEvent.KEYCODE_HOME){if(AccessGate.adult())return false;if(e.getAction()==KeyEvent.ACTION_UP){idlePending=false;AccessGate.lock();pausePlayback();lastRedirect=0;showHome(true,"home_key");}return true;}
  if(!AccessGate.adult()&&(k==KeyEvent.KEYCODE_SETTINGS||k==KeyEvent.KEYCODE_MENU||k==KeyEvent.KEYCODE_APP_SWITCH||k==KeyEvent.KEYCODE_SEARCH||k==KeyEvent.KEYCODE_VOICE_ASSIST||k==KeyEvent.KEYCODE_ASSIST||k==KeyEvent.KEYCODE_TV_INPUT)){
   if(e.getAction()==KeyEvent.ACTION_UP)showHome(true,"restricted_key");return true;
  }
  if(!AccessGate.adult()&&(k==KeyEvent.KEYCODE_MEDIA_PLAY||k==KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE)&&(!AccessGate.childOpen()||ledger.left()==0))return true;
  return false;
 }
 @Override public void onDisplayChanged(int id){Display d=((DisplayManager)getSystemService(DISPLAY_SERVICE)).getDisplay(id);if(d!=null){boolean off=d.getState()==Display.STATE_OFF;if(off!=displayOff){displayOff=off;resetForScreen(!off);}}}
 @Override public void onDisplayAdded(int id){}
 @Override public void onDisplayRemoved(int id){}
 @Override public void onInterrupt(){}
 @Override public void onDestroy(){active=null;if(playback!=null)playback.stop();if(powerThread!=null)powerThread.quitSafely();hideShield();AccessGate.disconnect();h.removeCallbacksAndMessages(null);try{unregisterReceiver(screen);}catch(Exception ignored){}((DisplayManager)getSystemService(DISPLAY_SERVICE)).unregisterDisplayListener(this);super.onDestroy();}
}
