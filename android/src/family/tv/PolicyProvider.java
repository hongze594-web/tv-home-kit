package family.tv;
import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import java.util.*;

public class PolicyProvider extends ContentProvider {
 private android.content.SharedPreferences prefs;
 @Override public boolean onCreate(){AccessGate.attach(getContext());prefs=getContext().getSharedPreferences("family_local",0);return true;}
 private Bundle snapshot(){Bundle b=new Bundle();for(Map.Entry<String,?> e:prefs.getAll().entrySet()){String k=e.getKey();Object v=e.getValue();if(v instanceof String)b.putString(k,(String)v);else if(v instanceof Long)b.putLong(k,(Long)v);else if(v instanceof Integer)b.putInt(k,(Integer)v);else if(v instanceof Boolean)b.putBoolean(k,(Boolean)v);else if(v instanceof Float)b.putFloat(k,(Float)v);}return b;}
 @Override public synchronized Bundle call(String method,String arg,Bundle data){
  if(Binder.getCallingUid()!=android.os.Process.myUid())getContext().enforceCallingPermission(getContext().getPackageName()+".ACCESS","Only the signed family launcher may control the guardian");
  if("gate".equals(method)){
   if(!"state".equals(arg)&&!"user_input".equals(arg))prefs.edit().putString("lastGateAction",arg).putLong("lastGateAt",System.currentTimeMillis()).apply();
   if("user_input".equals(arg))IdleMonitorService.userInput();else if("home_ready".equals(arg))IdleMonitorService.homeReady();else if("lock".equals(arg))AccessGate.lock();else if("grant".equals(arg))AccessGate.grant();else if("child_on".equals(arg))AccessGate.setChildOpen(true);else if("child_off".equals(arg))AccessGate.setChildOpen(false);
   Bundle b=new Bundle();b.putBoolean("adult",AccessGate.adult());b.putBoolean("child",AccessGate.childOpen());b.putBoolean("childMode",AccessGate.childMode());b.putBoolean("healthy",AccessGate.healthy());return b;
  }
  if("session".equals(method)){
   synchronized(SessionStore.LOCK){SessionStore ledger=new SessionStore(getContext());Bundle b=new Bundle();
    boolean expired=ledger.sync();b.putBoolean("expired",expired);
    if("start".equals(arg))b.putBoolean("started",ledger.start());
    else if("settle".equals(arg)||"settle_lock".equals(arg))ledger.settle("settle_lock".equals(arg));
    b.putBoolean("childMode",ledger.childMode());b.putLong("left",ledger.left());b.putLong("quota",ledger.quota());b.putBoolean("locked",ledger.locked());return b;
   }
  }
  if("edit".equals(method)&&data!=null){SharedPreferences.Editor e=prefs.edit();if(data.getBoolean("clear"))e.clear();ArrayList<String> remove=data.getStringArrayList("remove");if(remove!=null)for(String k:remove)e.remove(k);
   Bundle values=data.getBundle("values");if(values!=null)for(String k:values.keySet()){Object v=values.get(k);if(v instanceof String)e.putString(k,(String)v);else if(v instanceof Long)e.putLong(k,(Long)v);else if(v instanceof Integer)e.putInt(k,(Integer)v);else if(v instanceof Boolean)e.putBoolean(k,(Boolean)v);else if(v instanceof Float)e.putFloat(k,(Float)v);}e.commit();
  }
  return snapshot();
 }
 public Cursor query(Uri u,String[] p,String s,String[] a,String o){throw new UnsupportedOperationException();}
 public String getType(Uri u){return null;}
 public Uri insert(Uri u,ContentValues v){throw new UnsupportedOperationException();}
 public int delete(Uri u,String s,String[] a){throw new UnsupportedOperationException();}
 public int update(Uri u,ContentValues v,String s,String[] a){throw new UnsupportedOperationException();}
}
