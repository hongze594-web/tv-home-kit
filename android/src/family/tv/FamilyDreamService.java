package family.tv;
import android.service.dreams.DreamService;
/** Offline, looping family screensaver. Normal remote input wakes the TV. */
public class FamilyDreamService extends DreamService {
 @Override public void onAttachedToWindow(){
  super.onAttachedToWindow();
  setInteractive(false);setFullscreen(true);setScreenBright(true);
  setContentView(ScreenArt.looping(this));
 }
}
