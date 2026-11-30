package family.tv;
import android.content.*;
public class GuardBootReceiver extends BroadcastReceiver {
 public void onReceive(Context c,Intent i){if((Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())||"family.tv.ENABLE_GUARD".equals(i.getAction()))){AccessGate.attach(c);try{MainActivity.enableGuard(c);}catch(Exception ignored){}}}
}
