package family.tv;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.*;

public class MainActivity extends Activity {
 static final int HOME=0,CHILD=1,SESSION=2,PIN=3,ADULT=4,DEMO=5,PHOTOS=6,COVER=7,APPS=8,CAST=9;
 static volatile boolean visible;
 static volatile int currentPage=HOME;
 static final int INK=FamilyTheme.INK,CREAM=INK,MINT=FamilyTheme.ACCENT,MUTED=FamilyTheme.MUTED,BG=FamilyTheme.BACKGROUND;
 final Handler handler=new Handler(Looper.getMainLooper());
 final ArrayList<View> controls=new ArrayList<>();
 SharedPreferences prefs;SessionStore ledger;
 LinearLayout body;FrameLayout frame;
 TextView clock,counter,status,pinDots,pinHelp;
 float scale=1;int screen=HOME;
 boolean adultGranted,resumed,elderMode,coverAuto,childPageLocked;
 String entered="",firstPattern="";
 final Runnable tick=new Runnable(){public void run(){if(!resumed)return;try{updateTime();}catch(RuntimeException unavailable){ledger=null;adultGranted=false;recreate();return;}handler.postDelayed(this,500);}};
 final Runnable welcome=new Runnable(){public void run(){if(resumed&&screen==COVER)home();}};
 @Override public void onCreate(Bundle saved){super.onCreate(saved);
  getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN,WindowManager.LayoutParams.FLAG_FULLSCREEN);
  getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
  AccessGate.attach(this);
  try{prefs=GuardianPrefs.open(this);ledger=new SessionStore(this);}catch(RuntimeException unavailable){
   ensureGuard();TextView notice=new TextView(this);notice.setText(guardRetry<3?"⌂  家庭电视\n\n欢迎回家。":"家庭电视\n\n儿童保护尚未就绪，请爸爸妈妈检查。\n按确定重试。");notice.setGravity(Gravity.CENTER);notice.setTextSize(26);notice.setTextColor(INK);notice.setBackground(FamilyTheme.background());setContentView(notice);if(guardRetry++<3)handler.postDelayed(()->{if(!isFinishing())recreate();},2000);return;
  }
  guardRetry=0;android.util.DisplayMetrics dm=getResources().getDisplayMetrics();scale=Math.min(dm.widthPixels/1280f,dm.heightPixels/720f);
  prefs.edit().remove("homeOverridePausedUntil").putLong("lastHomeCreateUptime",SystemClock.elapsedRealtime()).apply();
  ensureGuard();route(getIntent());
 }
 static long lastGuardRequest;static int guardRetry;
 static void enableGuard(Context context){
  // Granted once through the owner's ADB provisioning. Preserve other enabled services.
  if(context.checkSelfPermission("android.permission.WRITE_SECURE_SETTINGS")!=PackageManager.PERMISSION_GRANTED)return;
  if(AccessGate.healthy()||SystemClock.elapsedRealtime()-lastGuardRequest<5000)return;
  lastGuardRequest=SystemClock.elapsedRealtime();
  if(!context.getPackageName().endsWith(".guard"))context.sendBroadcast(new Intent("family.tv.ENABLE_GUARD").setComponent(new ComponentName(GuardianPrefs.guardPackage(context),"family.tv.GuardBootReceiver")).addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES));
  if(!context.getPackageName().endsWith(".guard"))try{context.startActivity(new Intent().setComponent(new ComponentName(GuardianPrefs.guardPackage(context),"family.tv.GuardSetupActivity")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));}catch(RuntimeException ignored){}
  String own=GuardianPrefs.guardPackage(context)+"/family.tv.IdleMonitorService";
  String services=Settings.Secure.getString(context.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
  Set<String> list=new LinkedHashSet<>();if(services!=null&&!services.isEmpty())list.addAll(Arrays.asList(services.split(":")));
  // A vendor process kill can leave a stale bound-service record. Force a clean rebind.
  list.remove(own);Settings.Secure.putString(context.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,android.text.TextUtils.join(":",list));
  new Handler(Looper.getMainLooper()).postDelayed(()->{
   String current=Settings.Secure.getString(context.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
   Set<String> fresh=new LinkedHashSet<>();if(current!=null&&!current.isEmpty())fresh.addAll(Arrays.asList(current.split(":")));
   fresh.add(own);Settings.Secure.putString(context.getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,android.text.TextUtils.join(":",fresh));
   Settings.Secure.putInt(context.getContentResolver(),Settings.Secure.ACCESSIBILITY_ENABLED,1);
  },350);
 }
 void ensureGuard(){try{enableGuard(this);}catch(SecurityException ignored){}}
 void route(Intent i){
  adultGranted=AccessGate.adult();
  if(adultGranted){elderMode=prefs.getBoolean("adultElderMode",false);if(!"idle".equals(i.getStringExtra("guard_reason"))||!resumed)adult();return;}
  if(i.getBooleanExtra("show_controls",false))home();else cover();
 }
 @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);if(ledger==null){recreate();return;}ensureGuard();route(i);}
 @Override protected void onResume(){super.onResume();resumed=true;visible=true;if(ledger==null)return;ensureGuard();try{ledger.sync();}catch(RuntimeException unavailable){ledger=null;recreate();return;}
  adultGranted=AccessGate.adult();
  if(adultGranted){elderMode=prefs.getBoolean("adultElderMode",false);if(screen==HOME||screen==CHILD||screen==PIN)adult();}
  else if(screen==ADULT||screen==APPS||screen==PHOTOS||screen==CAST)home();
  if(AccessGate.childMode()&&screen!=COVER&&screen!=PIN)childHub();
  ready();if(screen==PIN)pin();handler.removeCallbacks(tick);handler.post(tick);
  if(screen==COVER&&coverAuto){handler.removeCallbacks(welcome);handler.postDelayed(welcome,8000);}
 }
 @Override protected void onPause(){super.onPause();visible=false;resumed=false;adultGranted=false;entered="";firstPattern="";handler.removeCallbacks(tick);handler.removeCallbacks(welcome);}
 @Override protected void onDestroy(){handler.removeCallbacksAndMessages(null);super.onDestroy();}
 int px(float n){return Math.round(n*scale);}
 String time(long millis){long seconds=(Math.max(0,millis)+999)/1000;return String.format(Locale.US,"%02d:%02d",seconds/60,seconds%60);}
 void updateTime(){
  ledger.sync();if(screen==CHILD&&childPageLocked!=ledger.locked()){childHub();return;}if(clock!=null)clock.setText(new SimpleDateFormat("HH:mm",Locale.CHINA).format(new Date()));
  if(counter!=null)counter.setText(ledger.left()>0?"本次剩余 "+time(ledger.left()):ledger.locked()?"今天先休息一下，继续观看请大人解锁。":"每次 "+prefs.getInt("sessionMinutes",20)+" 分钟 · 今天还可看 "+time(ledger.quota()));
  if(status!=null)status.setText(AccessGate.healthy()?"方向键选择 · 确定进入":"儿童保护正在连接，暂不能开始观看");
  if(screen==PIN&&pinHelp!=null&&cooldown()>0)pinHelp.setText("请等待 "+((cooldown()+999)/1000)+" 秒后重试");
  else if(screen==PIN&&entered.isEmpty()&&prefs.getInt("failures",0)>=5){prefs.edit().putInt("failures",0).apply();pinHelp.setText("依次按下你设置的 6 个方向键");}
 }
 LinearLayout row(){LinearLayout r=new LinearLayout(this);r.setOrientation(LinearLayout.HORIZONTAL);r.setClipChildren(false);r.setClipToPadding(false);r.setGravity(Gravity.CENTER_VERTICAL);return r;}
 LinearLayout column(){LinearLayout c=new LinearLayout(this);c.setOrientation(LinearLayout.VERTICAL);c.setClipChildren(false);c.setClipToPadding(false);return c;}
 TextView text(String s,float size,int color){TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX,px(size));t.setIncludeFontPadding(false);return t;}
 void gap(LinearLayout parent,int h){parent.addView(new View(this),new LinearLayout.LayoutParams(1,px(h)));}
 void flex(){body.addView(new View(this),new LinearLayout.LayoutParams(1,0,1));}
 GradientDrawable shape(int color,int stroke){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(px(22));if(stroke!=0)d.setStroke(px(2),stroke);return d;}
 void focusStyle(View v){v.setFocusable(true);v.setClickable(true);v.setId(View.generateViewId());v.setBackground(shape(FamilyTheme.CARD,0));
  v.setOnFocusChangeListener((view,f)->{view.setBackground(shape(f?FamilyTheme.FOCUSED:FamilyTheme.CARD,f?MINT:0));view.animate().scaleX(f?1.025f:1).scaleY(f?1.025f:1).setDuration(150).start();view.setElevation(f?px(5):0);});controls.add(v);
 }
 TextView button(String label,Runnable action){TextView b=text(label,21,INK);b.setGravity(Gravity.CENTER);b.setPadding(px(24),px(17),px(24),px(17));focusStyle(b);b.setOnClickListener(v->action.run());return b;}
 void weighted(LinearLayout r,View v,int h,boolean last){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,px(h),1);lp.rightMargin=last?0:px(22);r.addView(v,lp);}
 void title(String small,String heading,String desc){body.addView(text(small,16,MINT));gap(body,16);TextView h=text(heading,42,INK);h.setTypeface(Typeface.create("sans-serif",Typeface.BOLD));body.addView(h);gap(body,15);body.addView(text(desc,19,MUTED));}
 @Override public void onUserInteraction(){super.onUserInteraction();if(ledger!=null)try{GuardianPrefs.call(this,"gate","user_input",null);}catch(RuntimeException ignored){}}
 void ready(){getWindow().getDecorView().post(()->{if(resumed)try{GuardianPrefs.call(this,"gate","home_ready",null);}catch(RuntimeException ignored){}});}
 void page(int which,String section){handler.removeCallbacks(welcome);screen=which;currentPage=which;prefs.edit().putInt("uiPage",which).apply();controls.clear();counter=null;status=null;pinHelp=null;pinDots=null;
  frame=new FrameLayout(this);frame.setBackground(FamilyTheme.background());body=column();body.setPadding(px(80),px(42),px(80),px(32));frame.addView(body,new FrameLayout.LayoutParams(-1,-1));setContentView(frame);ready();
  LinearLayout header=row();TextView brand=text("⌂  家庭电视",22,INK);brand.setTypeface(Typeface.DEFAULT_BOLD);header.addView(brand);
  header.addView(text("    "+section,16,MUTED),new LinearLayout.LayoutParams(0,-2,1));clock=text("",21,MUTED);header.addView(clock);body.addView(header);gap(body,48);
  getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
 }
 void footer(String hint){gap(body,22);body.addView(text(hint,16,MUTED));updateTime();}
 void focusFirst(){if(!controls.isEmpty())controls.get(0).requestFocus();}
 void cover(){
  adultGranted=AccessGate.adult();screen=COVER;currentPage=COVER;prefs.edit().putInt("uiPage",COVER).apply();clock=null;counter=null;status=null;pinDots=null;pinHelp=null;controls.clear();
  getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);coverAuto=!"idle".equals(getIntent().getStringExtra("guard_reason"));setContentView(coverAuto?ScreenArt.animated(this):ScreenArt.looping(this));handler.removeCallbacks(welcome);if(coverAuto)handler.postDelayed(welcome,8000);ready();
 }
 void lockHome(){AccessGate.lock();adultGranted=false;home();}
 void home(){
  if(AccessGate.adult()){adultGranted=true;adult();return;}
  AccessGate.lock();adultGranted=false;ledger.sync();if(AccessGate.childMode()){childHub();return;}page(HOME,"");
  LinearLayout hero=row();LinearLayout words=column();
  TextView h=text(Branding.title(this),49,INK);h.setTypeface(Typeface.DEFAULT_BOLD);words.addView(h);gap(words,18);words.addView(text("小小的好奇，大大的世界。",22,MUTED));gap(words,25);
  counter=text("",18,MUTED);words.addView(counter);hero.addView(words,new LinearLayout.LayoutParams(0,px(202),1));
  View portrait=ScreenArt.portrait(this);hero.addView(portrait,new LinearLayout.LayoutParams(px(186),px(248)));body.addView(hero);gap(body,22);
  body.addView(appCard("▶","儿童入口","只看酷喵 · 进入即开始计时",()->watch()),new LinearLayout.LayoutParams(-1,px(120)));flex();
  LinearLayout parents=row();weighted(parents,button("爸爸妈妈空间  ·  密码解锁",()->requestAdult(false)),70,false);weighted(parents,button("长辈空间  ·  密码解锁",()->requestAdult(true)),70,true);body.addView(parents);
  gap(body,22);status=text("",16,MUTED);body.addView(status);focusFirst();updateTime();
 }
 View appCard(String icon,String name,String detail,Runnable action){LinearLayout card=row();card.setPadding(px(30),px(23),px(30),px(23));focusStyle(card);card.setOnClickListener(v->action.run());
  TextView mark=text(icon,30,MINT);mark.setGravity(Gravity.CENTER);mark.setBackground(shape(FamilyTheme.ICON,0));card.addView(mark,new LinearLayout.LayoutParams(px(64),px(64)));
  LinearLayout labels=column();TextView n=text(name,28,INK);n.setTypeface(Typeface.DEFAULT_BOLD);labels.addView(n);gap(labels,10);labels.addView(text(detail,17,MUTED));LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.leftMargin=px(24);card.addView(labels,lp);return card;
 }
 void childHub(){
  AccessGate.lock();adultGranted=false;ledger.sync();childPageLocked=ledger.locked();page(CHILD,"儿童空间");
  title("家庭电视",childPageLocked?"今天先休息一下。":"儿童观影时间",childPageLocked?"本次观看已结束，继续观看需要爸爸妈妈解锁。":"这里有酷喵，也有属于你的观看时间。");gap(body,32);
  counter=text("",26,INK);body.addView(counter);gap(body,30);
  if(!childPageLocked)body.addView(appCard("▶","CIBN 酷喵","继续观看 · 沿用本次剩余时间",()->watch()),new LinearLayout.LayoutParams(-1,px(140)));
  flex();body.addView(button("家长解锁并离开儿童空间",()->requestAdult(false)));
  footer("退出酷喵回到这里 · 返回、待机和开关电视都不会重置计时");focusFirst();
 }
 void watch(){
  if(!AccessGate.healthy()){ensureGuard();Toast.makeText(this,"儿童保护尚未就绪，请稍候或请家长检查。",Toast.LENGTH_LONG).show();return;}
  if(!prefs.contains("pinHash")){requestAdult(false);return;}
  // Commit mode + original deadline before entering any external Activity.
  boolean started=ledger.start();childHub();if(!started)return;
  Intent target=getPackageManager().getLeanbackLaunchIntentForPackage("com.cibn.tv");if(target==null)target=getPackageManager().getLaunchIntentForPackage("com.cibn.tv");
  if(target==null){Toast.makeText(this,"酷喵暂时无法打开，请大人检查。",Toast.LENGTH_LONG).show();return;}
  AccessGate.setChildOpen(true);
  try{startActivity(target);}catch(Exception e){AccessGate.setChildOpen(false);Toast.makeText(this,"未能打开，请大人检查应用。",Toast.LENGTH_LONG).show();}
 }
 void casting(){
  page(CAST,"投屏");title("一起看大屏","手机里的精彩，一起看。","打开电视的接收页面，再按页面提示连接手机。");gap(body,32);
  body.addView(text("1    打开电视投屏接收页",26,INK));gap(body,20);
  body.addView(text("2    在手机上选择投屏功能",26,INK));gap(body,20);
  body.addView(text("3    选择接收页显示的电视设备",26,INK));gap(body,22);
  body.addView(text("不同手机的投屏方式不同，请以接收页面支持的方式为准。",18,MUTED));flex();
  body.addView(button("打开投屏接收页",()->{
   if(adultGranted&&AccessGate.adult()){
    try{startActivity(new Intent().setComponent(new ComponentName("com.skyworth.smartcast","com.skyworth.smartcast.SmartCastActivity")));}
    catch(Exception e){Toast.makeText(this,"暂时无法打开投屏接收页",Toast.LENGTH_LONG).show();}
   }else requestAdult(false);
  }));gap(body,16);body.addView(button("返回家长空间",()->adult()));
  footer("成人模式不限时 · 不自动返回待机");focusFirst();
 }
 void unlockAdult(){
  ledger.settle(ledger.locked());AccessGate.grant();adultGranted=AccessGate.adult();prefs.edit().putBoolean("adultElderMode",elderMode).commit();adult();
 }
 boolean requireAdult(){adultGranted=AccessGate.adult();if(adultGranted)return true;requestAdult(elderMode);return false;}
    long cooldown(){return Math.max(0,prefs.getLong("cooldown",0)-System.currentTimeMillis());}
    void requestAdult(boolean elder){elderMode=elder;entered="";firstPattern="";pin();}
    void pin(){
        page(PIN,"家长解锁");boolean setup=!prefs.contains("pinHash");
        title("仅限家长",setup?"设置你家的方向键密码。":"输入方向键密码。",setup?"用上下左右组成 6 次按键，至少包含两个不同方向；随后再输入一次确认。":"只有知道密码的大人，才能进入这个空间。");gap(body,46);
        pinDots=text("○   ○   ○   ○   ○   ○",44,MINT);body.addView(pinDots);gap(body,28);
        pinHelp=text(setup?"请直接按 6 次方向键，屏幕不会显示方向。":"依次按下你设置的 6 个方向键",22,CREAM);body.addView(pinHelp);flex();
        body.addView(text("密码只保存在这台电视上。首次设置请由大人操作。",18,MUTED));footer("返回键删除最后一位 · 空白时再按返回，取消解锁");
    }
    void inputPin(char c){
        if(cooldown()>0){updateTime();return;}
        entered+=c;StringBuilder dots=new StringBuilder();for(int i=0;i<6;i++)dots.append(i<entered.length()?"●   ":"○   ");pinDots.setText(dots.toString());
        if(entered.length()<6)return;
        String candidate=entered;entered="";
        if(!prefs.contains("pinHash")){
            if(!Policy.validPattern(candidate)){pinHelp.setText("请至少使用两个不同方向，再输入 6 次。");pinDots.setText("○   ○   ○   ○   ○   ○");return;}
            if(firstPattern.isEmpty()){firstPattern=candidate;pinHelp.setText("请再输入一次相同的 6 次方向键。");pinDots.setText("○   ○   ○   ○   ○   ○");return;}
            if(!firstPattern.equals(candidate)){firstPattern="";pinHelp.setText("两次不一致，请重新设置。");pinDots.setText("○   ○   ○   ○   ○   ○");return;}
            byte[] saltBytes=new byte[24];new SecureRandom().nextBytes(saltBytes);String salt=android.util.Base64.encodeToString(saltBytes,android.util.Base64.NO_WRAP);
            prefs.edit().putString("pinSalt",salt).putString("pinHash",Policy.hash(salt,candidate)).putInt("failures",0).commit();firstPattern="";unlockAdult();return;
        }
        if(Policy.matches(prefs.getString("pinSalt",""),candidate,prefs.getString("pinHash",""))){prefs.edit().putInt("failures",0).putLong("cooldown",0).apply();unlockAdult();}
        else {int failures=prefs.getInt("failures",0)+1;SharedPreferences.Editor e=prefs.edit().putInt("failures",failures);if(failures>=5)e.putLong("cooldown",System.currentTimeMillis()+30000);e.commit();pinDots.setText("○   ○   ○   ○   ○   ○");pinHelp.setText(failures>=5?"连续输错，请等待 30 秒后重试。":"密码不匹配，请再试一次。");}
    }

 void adult(){
  if(!requireAdult())return;page(ADULT,elderMode?"长辈空间":"爸爸妈妈");
  title("家长空间",elderMode?"想看的，都在这里。":"今晚，一起看什么？","成人模式不限时，不自动待机；主动锁定或关屏后才重新上锁。");gap(body,32);
  LinearLayout apps=row();weighted(apps,button("CIBN 酷喵",()->launchAdult("com.cibn.tv")),75,false);weighted(apps,button("全部应用",()->allApps()),75,false);weighted(apps,button("原电视桌面",()->exitToOriginal()),75,true);body.addView(apps);gap(body,22);
  LinearLayout actions=row();weighted(actions,button("允许孩子继续",()->{if(!requireAdult())return;ledger.settle(false);Toast.makeText(this,ledger.quota()>0?"已允许使用今天的剩余时间":"今天已用完，可由家长重置额度",Toast.LENGTH_LONG).show();}),70,false);
  weighted(actions,button("每次 "+prefs.getInt("sessionMinutes",20)+" 分钟",()->{if(!requireAdult())return;prefs.edit().putInt("sessionMinutes",prefs.getInt("sessionMinutes",20)==20?30:20).commit();adult();}),70,false);
  weighted(actions,button("重置今日额度",()->resetQuota()),70,true);body.addView(actions);gap(body,22);
  LinearLayout extras=row();weighted(extras,button("更换家庭封面",()->{if(requireAdult())try{Branding.pick(this);}catch(Exception e){Toast.makeText(this,"本机没有文件选择器",Toast.LENGTH_LONG).show();}}),65,false);weighted(extras,button("投屏",()->{if(requireAdult())casting();}),65,true);body.addView(extras);flex();
  body.addView(button("锁定并回到首页",()->lockHome()));footer("儿童每日 30 分钟；每次结束后，继续观看需家长授权。");focusFirst();
 }
 void resetQuota(){if(!requireAdult())return;new AlertDialog.Builder(this).setTitle("重新给予今天 30 分钟？").setMessage("这会结束当前计时，并重置今天的儿童额度。").setNegativeButton("取消",null).setPositiveButton("重置",(d,w)->{if(!requireAdult())return;prefs.edit().putString("day",ledger.day()).putLong("used",0).putLong("budget",0).putBoolean("childLocked",false).commit();Toast.makeText(this,"已恢复今天的额度",Toast.LENGTH_SHORT).show();}).show();}
 void exitToOriginal(){if(!requireAdult())return;try{startActivity(new Intent().setComponent(new ComponentName("com.tianci.movieplatform","com.coocaa.aigc.home.home.rootpage.HomeActivity")));}catch(Exception e){Toast.makeText(this,"原桌面暂时无法打开",Toast.LENGTH_LONG).show();}}
 void launchAdult(String pkg){if(!requireAdult())return;try{Intent i=getPackageManager().getLeanbackLaunchIntentForPackage(pkg);if(i==null)i=getPackageManager().getLaunchIntentForPackage(pkg);if(i!=null)startActivity(i);else Toast.makeText(this,"未找到启动入口",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,"暂时无法打开",Toast.LENGTH_SHORT).show();}}
 void allApps(){if(!requireAdult())return;page(APPS,"全部应用");title("家长空间","电视上的应用","只有解锁后，才会显示这些入口。");gap(body,25);
  Intent query=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER);
  List<ResolveInfo> found=getPackageManager().queryIntentActivities(query,0);Map<String,String> apps=new TreeMap<>();for(ResolveInfo r:found){String pkg=r.activityInfo.packageName;if(!pkg.equals(getPackageName())&&!pkg.equals(GuardianPrefs.guardPackage(this)))apps.put(r.loadLabel(getPackageManager()).toString(),pkg);}
  ScrollView scroll=new ScrollView(this);LinearLayout list=column();scroll.addView(list);body.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
  LinearLayout line=null;int n=0;for(Map.Entry<String,String> entry:apps.entrySet()){if(n%3==0){line=row();list.addView(line);gap(list,16);}final String pkg=entry.getValue();weighted(line,button(entry.getKey(),()->launchAdult(pkg)),72,n%3==2);n++;}
  gap(body,20);body.addView(button("返回家长空间",()->adult()));footer("成人模式保持解锁；主动锁定或关屏后重新上锁。");focusFirst();
 }
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==Branding.PICK&&result==RESULT_OK&&data!=null&&data.getData()!=null){if(!AccessGate.adult())return;try{Branding.save(this,data.getData());cover();}catch(Exception e){Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();}}}
 @Override public boolean onKeyDown(int key,KeyEvent event){
  if(ledger==null){if(key==KeyEvent.KEYCODE_DPAD_CENTER&&event.getRepeatCount()==0)recreate();return true;}
  if(screen==COVER&&(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER)){if(event.getRepeatCount()==0)home();return true;}
  if(screen==PIN&&event.getRepeatCount()==0){char c=key==KeyEvent.KEYCODE_DPAD_UP?'U':key==KeyEvent.KEYCODE_DPAD_DOWN?'D':key==KeyEvent.KEYCODE_DPAD_LEFT?'L':key==KeyEvent.KEYCODE_DPAD_RIGHT?'R':0;if(c!=0){inputPin(c);return true;}}
  if(screen==PIN&&(key>=KeyEvent.KEYCODE_DPAD_UP&&key<=KeyEvent.KEYCODE_DPAD_CENTER))return true;
  return super.onKeyDown(key,event);
 }
 @Override public void onBackPressed(){
  if(ledger==null)return;
  if(screen==PIN&&!entered.isEmpty()){entered=entered.substring(0,entered.length()-1);StringBuilder dots=new StringBuilder();for(int i=0;i<6;i++)dots.append(i<entered.length()?"●   ":"○   ");pinDots.setText(dots.toString());return;}
  if(AccessGate.adult()){adultGranted=true;adult();return;}
  home();
 }
}
