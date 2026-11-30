package family.tv;

/** Idle navigation is independent of the child's non-resettable viewing deadline. */
public final class IdlePolicy {
 public static final long TIMEOUT_MS=30000;
 private IdlePolicy(){}
 public static boolean shouldStandby(long now,long lastInput,boolean displayOn,boolean cover,boolean playback,boolean adult){
  return !adult&&displayOn&&!cover&&!playback&&now>=lastInput&&now-lastInput>=TIMEOUT_MS;
 }
 public static boolean activeMediaState(int state){
  // Android PlaybackState: playing, fast-forwarding, rewinding, buffering, connecting.
  return state==3||state==4||state==5||state==6||state==8;
 }
 public static boolean playbackProtected(boolean ownMenu,boolean knownMenu,boolean sessionKnown,int state,boolean audioActive,boolean playerWindow,boolean castConnected){
  if(ownMenu)return false;
  if(castConnected)return true;
  if(sessionKnown)return activeMediaState(state);
  return !knownMenu&&(audioActive||playerWindow);
 }
 public static int growthFrame(long elapsed){return (int)(Math.max(0,elapsed)%7200/1800);}
 public static int growthNext(long elapsed){return (growthFrame(elapsed)+1)%4;}
 public static float growthBlend(long elapsed){return Math.max(0,Math.min(1,(Math.max(0,elapsed)%1800-1100)/700f));}
}
