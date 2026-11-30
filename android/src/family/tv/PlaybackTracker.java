package family.tv;
import android.content.*;
import android.media.AudioManager;
import android.media.session.*;
import android.net.NetworkInfo;
import android.net.wifi.p2p.WifiP2pManager;
import android.os.*;
import android.provider.Settings;
import android.service.notification.NotificationListenerService;
import java.util.*;

/** Local playback-state observation; no titles, accounts, SSIDs, passwords or notification bodies. */
final class PlaybackTracker {
 private final Context context;
 private final ComponentName listener;
 private boolean p2pConnected;
 private long lastRead=-2000;
 private final Map<String,Integer> states=new HashMap<>();
 private boolean registered;
 private final BroadcastReceiver receiver=new BroadcastReceiver(){public void onReceive(Context c,Intent i){
  if(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION.equals(i.getAction())){
   NetworkInfo network=i.getParcelableExtra(WifiP2pManager.EXTRA_NETWORK_INFO);if(network!=null)p2pConnected=network.isConnected();
  }
 }};
 PlaybackTracker(Context c){context=c;listener=new ComponentName(c,PlaybackAccessService.class);}
 void start(){
  try{if(context.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS")==android.content.pm.PackageManager.PERMISSION_GRANTED){
   String current=Settings.Secure.getString(context.getContentResolver(),"enabled_notification_listeners");
   Set<String> entries=new LinkedHashSet<>();if(current!=null&&!current.isEmpty())entries.addAll(Arrays.asList(current.split(":")));
   if(entries.add(listener.flattenToString()))Settings.Secure.putString(context.getContentResolver(),"enabled_notification_listeners",android.text.TextUtils.join(":",entries));
   NotificationListenerService.requestRebind(listener);
  }
  }catch(RuntimeException ignored){}
  try{context.registerReceiver(receiver,new IntentFilter(WifiP2pManager.WIFI_P2P_CONNECTION_CHANGED_ACTION));registered=true;}catch(RuntimeException ignored){}
 }
 boolean busy(String foreground,String windowClass,boolean ownPage){
  long now=SystemClock.elapsedRealtime();
  if(now-lastRead>=1000){
   lastRead=now;states.clear();
   try{
    MediaSessionManager manager=(MediaSessionManager)context.getSystemService(Context.MEDIA_SESSION_SERVICE);
    for(MediaController controller:manager.getActiveSessions(listener)){
     PlaybackState state=controller.getPlaybackState();if(state==null)continue;
     String pkg=controller.getPackageName();int value=state.getState();
     // A package may expose several sessions; any active session wins.
     if(!states.containsKey(pkg)||IdlePolicy.activeMediaState(value))states.put(pkg,value);
    }
   }catch(RuntimeException ignored){}
  }
  String cls=windowClass==null?"":windowClass.toLowerCase(Locale.ROOT);
  boolean menu=cls.endsWith("homeactivity")||cls.endsWith("homesingletaskactivity")||cls.contains("setting")||cls.contains("applist");
  boolean player=cls.contains("player")||cls.contains("playback")||cls.contains("mirror")||cls.contains("videoplay");
  boolean cast=foreground.equals("com.skyworth.smartcast")&&p2pConnected;
  AudioManager audio=(AudioManager)context.getSystemService(Context.AUDIO_SERVICE);
  return IdlePolicy.playbackProtected(ownPage,menu,states.containsKey(foreground),states.getOrDefault(foreground,0),audio.isMusicActive(),player,cast);
 }
 void stop(){if(registered)try{context.unregisterReceiver(receiver);}catch(IllegalArgumentException ignored){}registered=false;}
}
