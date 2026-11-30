package family.tv;
import android.content.Context;
import android.os.SystemClock;
/** Adult/app permissions are volatile; child navigation mode survives process death. */
final class AccessGate {
 private static Context context;private static volatile long adultUntil,heartbeat;private static volatile boolean child;
 static void attach(Context c){context=c.getApplicationContext();}
 private static boolean remote(){return context!=null&&!context.getPackageName().endsWith(".guard");}
 private static boolean request(String action,String key){try{return GuardianPrefs.call(context,"gate",action,null).getBoolean(key);}catch(RuntimeException e){return false;}}
 static void grant(){if(remote()){request("grant","adult");return;}if(!new SessionStore(context).exitChild())throw new IllegalStateException("Cannot persist child exit");adultUntil=SystemClock.elapsedRealtime()+4*60*60*1000L;child=false;}
 static boolean adult(){return remote()?request("state","adult"):adultUntil>SystemClock.elapsedRealtime();}
 static void lock(){if(remote()){request("lock","adult");return;}adultUntil=0;child=false;}
 static boolean childMode(){return remote()?request("state","childMode"):new SessionStore(context).childMode();}
 static boolean childOpen(){return remote()?request("state","child"):child;}
 static void setChildOpen(boolean b){if(remote()){request(b?"child_on":"child_off","child");return;}child=b&&childMode();}
 static void beat(){heartbeat=SystemClock.elapsedRealtime();}
 static void disconnect(){heartbeat=0;lock();}
 static boolean healthy(){return remote()?request("state","healthy"):heartbeat>0&&SystemClock.elapsedRealtime()-heartbeat<5000;}
}
