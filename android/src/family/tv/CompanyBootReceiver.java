package family.tv;
import android.content.*;
public class CompanyBootReceiver extends BroadcastReceiver {public void onReceive(Context c,Intent i){if(Intent.ACTION_BOOT_COMPLETED.equals(i.getAction()))try{c.startActivity(new Intent(c,CompanyActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}catch(RuntimeException ignored){}}}
