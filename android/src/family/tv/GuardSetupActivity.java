package family.tv;
import android.app.Activity;
import android.content.*;
import android.os.*;
import android.view.*;
import android.widget.TextView;
/** One-second bootstrap: this firmware refuses to start a never-launched background package. */
public class GuardSetupActivity extends Activity {
 public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);TextView text=new TextView(this);text.setGravity(Gravity.CENTER);text.setTextSize(28);text.setTextColor(FamilyTheme.INK);text.setBackground(FamilyTheme.background());text.setText("⌂  家庭电视");setContentView(text);
  AccessGate.attach(this);try{MainActivity.enableGuard(this);}catch(Exception ignored){}
  new Handler(Looper.getMainLooper()).postDelayed(()->{Intent i=new Intent().setComponent(new ComponentName(GuardianPrefs.homePackage(this),"family.tv.MainActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);startActivity(i);finish();},1000);
 }
}
