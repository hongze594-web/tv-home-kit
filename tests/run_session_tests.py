#!/usr/bin/env python3
"""Run production SessionStore/AccessGate with a tiny host Android storage/clock adapter.
This verifies persisted policy transitions, not Android windows or TV firmware behavior.
"""
import pathlib, subprocess, tempfile
root=pathlib.Path(__file__).resolve().parents[1]
import os
java=pathlib.Path(os.environ['JAVA_HOME'])/'bin'
files={
'android/content/Context.java':'''package android.content; public class Context {public Context getApplicationContext(){return this;} public String getPackageName(){return "org.tvhomekit.family.guard";} public Object getContentResolver(){return null;}}''',
'android/content/SharedPreferences.java':'''package android.content; public interface SharedPreferences {long getLong(String k,long d);int getInt(String k,int d);String getString(String k,String d);boolean getBoolean(String k,boolean d);Editor edit();interface Editor {Editor putLong(String k,long v);Editor putInt(String k,int v);Editor putString(String k,String v);Editor putBoolean(String k,boolean v);boolean commit();}}''',
'android/os/SystemClock.java':'''package android.os; public class SystemClock {public static long now=100000;public static long elapsedRealtime(){return now;}}''',
'android/os/Bundle.java':'''package android.os; public class Bundle {public long getLong(String k){throw new AssertionError("unexpected IPC");}public boolean getBoolean(String k){throw new AssertionError("unexpected IPC");}}''',
'android/provider/Settings.java':'''package android.provider; public class Settings {public static class Global {public static final String BOOT_COUNT="boot";public static int boot=10;public static int getInt(Object resolver,String key,int fallback){return boot;}}}''',
'family/tv/GuardianPrefs.java':'''package family.tv; import android.content.*;import android.os.Bundle;import java.util.*;
final class GuardianPrefs {
 static final Memory p=new Memory();static SharedPreferences open(Context c){return p;}
 static Bundle call(Context c,String m,String a,Bundle b){throw new AssertionError("unexpected IPC");}
 static class Memory implements SharedPreferences {
  final Map<String,Object> data=new HashMap<>();boolean fail;
  public long getLong(String k,long d){return data.containsKey(k)?(Long)data.get(k):d;}
  public int getInt(String k,int d){return data.containsKey(k)?(Integer)data.get(k):d;}
  public String getString(String k,String d){return data.containsKey(k)?(String)data.get(k):d;}
  public boolean getBoolean(String k,boolean d){return data.containsKey(k)?(Boolean)data.get(k):d;}
  public Editor edit(){return new Editor(){final Map<String,Object> pending=new HashMap<>();public Editor putLong(String k,long v){pending.put(k,v);return this;}public Editor putInt(String k,int v){pending.put(k,v);return this;}public Editor putString(String k,String v){pending.put(k,v);return this;}public Editor putBoolean(String k,boolean v){pending.put(k,v);return this;}public boolean commit(){if(fail)return false;data.putAll(pending);return true;}};}
 }
}''',
'family/tv/SessionFlowTest.java':'''package family.tv;
import android.content.Context;import android.os.SystemClock;import android.provider.Settings;
public class SessionFlowTest {
 static int count;static void check(boolean ok,String label){count++;if(!ok)throw new AssertionError(label);}
 public static void main(String[] args){
  Context c=new Context();AccessGate.attach(c);SessionStore s=new SessionStore(c);GuardianPrefs.Memory p=GuardianPrefs.p;
  check(!s.childMode(),"fresh installation starts at three-role home");
  p.edit().putString("pinHash","unchanged-parent-hash").putString("pinSalt","unchanged-salt").commit();
  check(s.start()&&s.childMode(),"entry persists child mode and starts session");
  long deadline=p.getLong("endWall",0), elapsedDeadline=p.getLong("endElapsed",0);
  check(s.left()>1199000&&s.left()<=1200000,"first entry receives 20 minutes");
  AccessGate.setChildOpen(true);check(AccessGate.childOpen(),"CIBN permission granted only inside child mode");
  AccessGate.lock();check(s.childMode()&&!AccessGate.childOpen()&&!AccessGate.adult(),"Back/Home/idle revoke app permission without leaving child mode");
  SystemClock.now+=60000;long remaining=s.left();
  check(s.start()&&s.left()<=remaining,"reopening does not reset countdown");
  check(deadline==p.getLong("endWall",0)&&elapsedDeadline==p.getLong("endElapsed",0),"both original deadlines unchanged");
  AccessGate.disconnect();s=new SessionStore(c);
  check(s.childMode()&&!AccessGate.healthy()&&!AccessGate.childOpen(),"guard restart retains child mode and fails closed");
  check(s.left()<=remaining,"launcher recreation retains remaining time");
  Settings.Global.boot++;SystemClock.now=100;
  check(s.childMode()&&s.left()<=1200000,"TV reboot retains mode and wall deadline");
  p.edit().putLong("endWall",System.currentTimeMillis()-1).commit();
  check(s.sync()&&s.locked()&&s.left()==0,"deadline expiration locks the ledger");
  check(s.childMode()&&!s.start(),"expiry and retry cannot escape child mode or grant a new session");
  check(p.getLong("used",0)==1200000,"full expired session counted once");s.sync();
  check(p.getLong("used",0)==1200000,"repeated expiry checks do not charge twice");
  AccessGate.lock();check(s.childMode(),"cancelled or wrong PIN leaves child mode intact");
  AccessGate.grant();check(AccessGate.adult()&&!s.childMode(),"verified adult transition exits child mode");
  check(s.locked()&&s.quota()==600000,"adult entry does not reset child allowance");
  SystemClock.now+=24*60*60*1000L;check(AccessGate.adult(),"adult remains authorized beyond old four-hour deadline");
  AccessGate.disconnect();check(AccessGate.adult(),"same-boot service disconnect does not revoke verified adult");
  AccessGate.attach(c);check(AccessGate.adult(),"adult authorization survives same-boot reattachment");
  Settings.Global.boot++;check(!AccessGate.adult(),"full reboot does not retain adult authorization");
  AccessGate.grant();AccessGate.lock();check(!AccessGate.adult(),"explicit power or lock revokes adult immediately");

  AccessGate.lock();check(!s.childMode()&&!AccessGate.adult(),"adult locks back to three-role home");
  s.settle(false);check(s.start()&&s.left()<=600000,"parent allows only remaining daily quota");
  check(s.childMode(),"next child session enters mode again");
  p.edit().putLong("endWall",System.currentTimeMillis()-1).commit();s.sync();
  check(s.locked()&&s.quota()==0&&!s.start(),"daily exhaustion rejects further sessions");
  p.edit().putString("day","20000101").commit();s.sync();
  check(s.childMode()&&!s.locked()&&s.quota()==SessionStore.DAY_LIMIT,"new day replenishes allowance but does not expose adult home");
  p.data.remove("childMode");p.edit().putLong("budget",500).commit();
  check(s.childMode(),"upgrade infers active legacy session as child mode");
  p.fail=true;check(!s.start(),"storage failure refuses new entry");
  boolean rejected=false;try{AccessGate.grant();}catch(IllegalStateException expected){rejected=true;}
  check(rejected&&!AccessGate.adult(),"storage failure cannot silently exit child mode");p.fail=false;
  check("unchanged-parent-hash".equals(p.getString("pinHash",""))&&"unchanged-salt".equals(p.getString("pinSalt","")),"all transitions preserve parent credentials");
  System.out.println("PASS "+count+" persisted-session checks (host adapter; not TV acceptance)");
 }
}'''
}
with tempfile.TemporaryDirectory(prefix='family-session-tests-') as tmp:
 tmp=pathlib.Path(tmp); sources=[]
 for name,content in files.items():
  path=tmp/name;path.parent.mkdir(parents=True,exist_ok=True);path.write_text(content);sources.append(str(path))
 sources += [str(root/'android/src/family/tv'/name) for name in ('Policy.java','SessionStore.java','AccessGate.java')]
 subprocess.run([str(java/'javac'),'-encoding','UTF-8','-d',str(tmp/'classes'),*sources],check=True)
 subprocess.run([str(java/'java'),'-cp',str(tmp/'classes'),'family.tv.SessionFlowTest'],check=True)
