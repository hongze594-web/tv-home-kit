package family.tv;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;
import android.provider.Settings;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/** One persisted ledger used both by the launcher and the independent accessibility guard. */
final class SessionStore {
    static final Object LOCK=new Object();
    static final long DAY_LIMIT=30*60*1000L;
    final SharedPreferences p;
    final Context context;
    SessionStore(Context c){context=c;p=GuardianPrefs.open(c);}
    String day(){return new SimpleDateFormat("yyyyMMdd",Locale.US).format(new Date());}
    boolean remote(){return !context.getPackageName().endsWith(".guard");}
    android.os.Bundle ask(String action){return GuardianPrefs.call(context,"session",action,null);}
    long left(){
        if(remote())return ask("state").getLong("left");
        if(p.getLong("budget",0)<=0)return 0;
        int boot=Settings.Global.getInt(context.getContentResolver(),Settings.Global.BOOT_COUNT,-1);
        return Policy.remaining(p.getLong("startWall",0),p.getLong("endWall",0),p.getLong("endElapsed",0),System.currentTimeMillis(),SystemClock.elapsedRealtime(),boot>=0&&boot==p.getInt("sessionBoot",-2));
    }
    boolean sync(){
        if(remote())return ask("sync").getBoolean("expired");
        synchronized(LOCK){
        boolean expired=p.getLong("budget",0)>0&&left()==0;
        if(expired)settle(true);
        if(day().compareTo(p.getString("day",""))>0&&p.getLong("budget",0)==0)
            p.edit().putString("day",day()).putLong("used",0).putBoolean("childLocked",false).commit();
        return expired;
        }
    }
    long quota(){if(remote())return ask("state").getLong("quota");return Policy.quota(DAY_LIMIT,p.getLong("used",0)+Policy.charge(p.getLong("budget",0),left()));}
    boolean locked(){if(remote())return ask("state").getBoolean("locked");sync();return p.getBoolean("childLocked",false)||quota()==0;}
    boolean childMode(){if(remote())return ask("state").getBoolean("childMode");return p.getBoolean("childMode",p.getLong("budget",0)>0);}
    boolean exitChild(){return p.edit().putBoolean("childMode",false).commit();}
    boolean start(){
        if(remote())return ask("start").getBoolean("started");
        synchronized(LOCK){
        if(!p.edit().putBoolean("childMode",true).commit())return false;
        sync();if(left()>0)return true;if(locked())return false;
        long duration=Math.min(p.getInt("sessionMinutes",20)*60000L,quota());
        long wall=System.currentTimeMillis(),elapsed=SystemClock.elapsedRealtime();
        return p.edit().putLong("budget",duration).putLong("startWall",wall).putLong("endWall",wall+duration)
            .putLong("endElapsed",elapsed+duration).putInt("sessionBoot",Settings.Global.getInt(context.getContentResolver(),Settings.Global.BOOT_COUNT,-1)).commit();
        }
    }
    void settle(boolean lock){
        if(remote()){ask(lock?"settle_lock":"settle");return;}
        synchronized(LOCK){
        long used=p.getLong("used",0)+Policy.charge(p.getLong("budget",0),left());
        p.edit().putLong("used",used).putLong("budget",0).putBoolean("childLocked",lock).commit();
        }
    }
}
