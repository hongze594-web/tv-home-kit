package family.tv;
import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;
/** Adult authorization lasts until explicit lock/power-off, scoped to one boot. */
final class AccessGate {
 private static Context context;private static volatile long heartbeat;private static volatile boolean child,revoked;
 static void attach(Context c){context=c.getApplicationContext();}
 private static boolean remote(){return context!=null&&!context.getPackageName().endsWith(".guard");}
 private static boolean request(String action,String key){try{return GuardianPrefs.call(context,"gate",action,null).getBoolean(key);}catch(RuntimeException e){return false;}}
 private static int boot(){return Settings.Global.getInt(context.getContentResolver(),Settings.Global.BOOT_COUNT,-1);}
 static void grant(){
  if(remote()){request("grant","adult");return;}
  int boot=boot();if(boot<0)throw new IllegalStateException("Cannot identify boot");
  if(!GuardianPrefs.open(context).edit().putBoolean("childMode",false).putBoolean("adultUnlocked",true).putInt("adultBoot",boot).commit())throw new IllegalStateException("Cannot persist adult authorization");
  revoked=false;child=false;
 }
 static boolean adult(){
  if(remote())return request("state","adult");if(revoked||context==null)return false;
  SharedPreferences p=GuardianPrefs.open(context);int boot=boot();
  return boot>=0&&p.getBoolean("adultUnlocked",false)&&p.getInt("adultBoot",-2)==boot&&!p.getBoolean("childMode",false);
 }
 static void lock(){if(remote()){request("lock","adult");return;}revoked=true;child=false;if(context!=null)GuardianPrefs.open(context).edit().putBoolean("adultUnlocked",false).commit();}
 static boolean childMode(){return remote()?request("state","childMode"):new SessionStore(context).childMode();}
 static boolean childOpen(){return remote()?request("state","child"):child;}
 static void setChildOpen(boolean b){if(remote()){request(b?"child_on":"child_off","child");return;}child=b&&childMode();}
 static void beat(){heartbeat=SystemClock.elapsedRealtime();}
 // Rebinding is not a user lock. Persisted adult authorization survives same-boot recovery.
 static void disconnect(){heartbeat=0;child=false;}
 static boolean healthy(){return remote()?request("state","healthy"):heartbeat>0&&SystemClock.elapsedRealtime()-heartbeat<5000;}
}
