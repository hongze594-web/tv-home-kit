package family.tv;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
public class BootReceiver extends BroadcastReceiver {
 @Override public void onReceive(Context context,Intent intent){
  String action=intent.getAction();
  if(!Intent.ACTION_BOOT_COMPLETED.equals(action))return;
  context.getSharedPreferences("family_local",Context.MODE_PRIVATE).edit().putLong("lastBootReceiverUptime",SystemClock.elapsedRealtime()).apply();
  try{MainActivity.enableGuard(context);}catch(SecurityException ignored){}
  Intent home=new Intent(context,MainActivity.class);
  home.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
  try{context.startActivity(home);}catch(RuntimeException ignored){}
 }
}
