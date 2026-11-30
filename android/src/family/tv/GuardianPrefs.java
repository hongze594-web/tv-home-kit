package family.tv;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import java.util.*;

/** Signature-protected IPC; the ledger lives in the guardian, not the killable launcher. */
final class GuardianPrefs implements SharedPreferences {
 final Context c;Bundle cache;long fetched;
 static String guardPackage(Context c){String p=c.getPackageName();return p.endsWith(".guard")?p:p+".guard";}
 static String homePackage(Context c){String p=c.getPackageName();return p.endsWith(".guard")?p.substring(0,p.length()-".guard".length()):p;}
 static Uri uri(Context c){return Uri.parse("content://"+guardPackage(c)+".policy");}
 static SharedPreferences open(Context c){return c.getPackageName().endsWith(".guard")?c.getSharedPreferences("family_local",Context.MODE_PRIVATE):new GuardianPrefs(c);}
 static Bundle call(Context c,String method,String arg,Bundle extras){Bundle b=c.getContentResolver().call(uri(c),method,arg,extras);if(b==null)throw new IllegalStateException("Guardian unavailable");return b;}
 GuardianPrefs(Context c){this.c=c;refresh();}
 private void refresh(){cache=call(c,"snapshot",null,null);fetched=android.os.SystemClock.elapsedRealtime();}
 private Bundle data(){if(android.os.SystemClock.elapsedRealtime()-fetched>250)refresh();return cache;}
 @Override public Map<String,?> getAll(){Bundle b=data();Map<String,Object> m=new HashMap<>();for(String k:b.keySet())m.put(k,b.get(k));return m;}
 @Override public String getString(String k,String d){return data().getString(k,d);}
 @Override public Set<String> getStringSet(String k,Set<String> d){ArrayList<String> a=data().getStringArrayList(k);return a==null?d:new HashSet<>(a);}
 @Override public int getInt(String k,int d){return data().getInt(k,d);}
 @Override public long getLong(String k,long d){return data().getLong(k,d);}
 @Override public float getFloat(String k,float d){return data().getFloat(k,d);}
 @Override public boolean getBoolean(String k,boolean d){return data().getBoolean(k,d);}
 @Override public boolean contains(String k){return data().containsKey(k);}
 @Override public Editor edit(){return new Changes();}
 @Override public void registerOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){}
 @Override public void unregisterOnSharedPreferenceChangeListener(OnSharedPreferenceChangeListener l){}
 final class Changes implements Editor {
  Bundle changes=new Bundle();ArrayList<String> removes=new ArrayList<>();boolean clear;
  public Editor putString(String k,String v){if(v==null)return remove(k);changes.putString(k,v);return this;}
  public Editor putStringSet(String k,Set<String> v){changes.putStringArrayList(k,new ArrayList<>(v));return this;}
  public Editor putInt(String k,int v){changes.putInt(k,v);return this;}
  public Editor putLong(String k,long v){changes.putLong(k,v);return this;}
  public Editor putFloat(String k,float v){changes.putFloat(k,v);return this;}
  public Editor putBoolean(String k,boolean v){changes.putBoolean(k,v);return this;}
  public Editor remove(String k){removes.add(k);return this;}
  public Editor clear(){clear=true;return this;}
  public boolean commit(){Bundle args=new Bundle();args.putBundle("values",changes);args.putStringArrayList("remove",removes);args.putBoolean("clear",clear);cache=call(c,"edit",null,args);fetched=android.os.SystemClock.elapsedRealtime();return true;}
  public void apply(){commit();}
 }
}
