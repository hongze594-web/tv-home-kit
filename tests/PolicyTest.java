import family.tv.Policy;
import family.tv.IdlePolicy;
public class PolicyTest {
 static int count;
 static void check(boolean value,String message) {count++;if(!value)throw new AssertionError(message);}
 public static void main(String[] args) {
  check(Policy.remaining(1000,61000,70000,11000,20000,true)==50000,"normal countdown");
  check(Policy.remaining(1000,61000,70000,62000,71000,true)==0,"expiry");
  check(Policy.remaining(1000,61000,70000,999,20000,true)==0,"clock rollback fails closed");
  check(Policy.remaining(1000,61000,70000,2000,69000,true)==1000,"monotonic clock prevents extension");
  check(Policy.remaining(1000,61000,70000,31000,100,true)==30000,"minimum wall bound");
  check(Policy.remaining(1000,61000,70000,31000,100,false)==30000,"reboot retains wall deadline");
  check(Policy.quota(1800000,1900000)==0,"quota clamped");
  check(Policy.quota(1800000,1200000)==600000,"20 minute session leaves 10 minutes");
  check(Policy.charge(60000,45000)==15000,"charge used portion");
  check(Policy.charge(60000,-100)==60000,"charge never exceeds budget");
  check(Policy.validPattern("UDLRUD"),"valid directions");
  check(!Policy.validPattern("UUUUUU"),"reject single repeated key");
  check(!Policy.validPattern("UDLR"),"reject short code");
  check(!Policy.validPattern("123456"),"reject invalid alphabet");
  check(Policy.matches("salt","UDLRUD",Policy.hash("salt","UDLRUD")),"matching digest");
  check(!Policy.matches("salt","DDLRUD",Policy.hash("salt","UDLRUD")),"wrong code");
  check(!Policy.hash("one","UDLRUD").equals(Policy.hash("two","UDLRUD")),"unique salts");
  check(!Policy.allowedPackage("com.tianci.movieplatform","family.tv.home",false,false,false,false),"OEM desktop blocked before PIN");
  check(!Policy.allowedPackage("com.skyworth.setting","family.tv.home",false,true,true,false),"settings blocked during child video");
  check(!Policy.allowedPackage("com.ktcp.video","family.tv.home",false,true,true,false),"non-allowlisted video blocked");
  check(Policy.allowedPackage("com.cibn.tv","family.tv.home",false,true,true,false),"CIBN allowed during active session");
  check(!Policy.allowedPackage("com.cibn.tv","family.tv.home",false,true,false,false),"CIBN blocked after expiry");
  check(!Policy.allowedPackage("com.cibn.tv","family.tv.home",false,false,true,false),"wake revokes child app permission even with time left");
  check(!Policy.allowedPackage("com.skyworth.smartcast","family.tv.home",false,true,true,false),"unverified cast stays blocked");
  check(!Policy.allowedPackage("com.skyworth.smartcast","family.tv.home",false,true,true,true),"child mode blocks even previously verified casting");
  check(!Policy.allowedPackage("com.skyworth.smartcast","family.tv.home",false,true,false,true),"casting blocked after expiry");
  check(Policy.allowedPackage("com.skyworth.setting","family.tv.home",true,false,false,false),"authenticated adult may open settings");
  check(Policy.allowedPackage("family.tv.home","family.tv.home",false,false,false,false),"home always accessible");
  check(!Policy.allowedPackage(null,"family.tv.home",true,true,true,true),"unknown package fails closed");
  check(!IdlePolicy.shouldStandby(29999,0,true,false,false,false),"no early idle transition");
  check(IdlePolicy.shouldStandby(30000,0,true,false,false,false),"all idle menus reach standby at 30 seconds");
  check(!IdlePolicy.shouldStandby(50000,25000,true,false,false,false),"input restarts idle interval");
  check(!IdlePolicy.shouldStandby(60000,0,false,false,false,false),"screen off does not trigger idle navigation");
  check(!IdlePolicy.shouldStandby(60000,0,true,true,false,false),"standby does not reopen itself");
  check(!IdlePolicy.shouldStandby(3600000,0,true,false,true,false),"playback may last longer than idle timeout");
  check(!IdlePolicy.playbackProtected(true,false,true,3,true,false,false),"own menu remains an idle menu");
  check(IdlePolicy.playbackProtected(false,true,true,3,false,false,false),"muted media session is protected even in a single-activity player");
  check(!IdlePolicy.playbackProtected(false,true,false,0,true,false,false),"menu background preview audio does not suppress idle");
  check(IdlePolicy.playbackProtected(false,false,false,0,false,true,false),"silent player window without a media session is protected");
  check(!IdlePolicy.playbackProtected(false,false,true,2,false,true,false),"explicit paused state takes precedence over player window");
  check(IdlePolicy.playbackProtected(false,false,false,0,false,false,true),"connected silent casting is protected");
  check(!IdlePolicy.playbackProtected(false,false,false,0,false,false,false),"unconnected cast lobby is an idle menu");
  check(IdlePolicy.activeMediaState(6),"buffering does not interrupt playback");
  check(IdlePolicy.growthFrame(0)==0&&IdlePolicy.growthFrame(1800)==1,"growth stages progress");
  check(IdlePolicy.growthFrame(7199)==3&&IdlePolicy.growthNext(7199)==0,"last stage fades back to first");
  check(IdlePolicy.growthFrame(7200)==0&&IdlePolicy.growthFrame(14400)==0,"animation repeats beyond its first cycle");
  check(IdlePolicy.growthBlend(1100)==0&&IdlePolicy.growthBlend(1799)>.99f,"loop crossfade has continuous endpoints");
  for(boolean playing:new boolean[]{false,true})for(boolean ownMenu:new boolean[]{false,true}){
   check(!IdlePolicy.shouldStandby(24*60*60*1000L,0,true,ownMenu,playing,true),"adult never idles, including absent playback metadata and paused menus");
  }
  System.out.println("PASS "+count+" checks");
 }
}
