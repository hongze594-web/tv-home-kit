package family.tv;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.pm.ResolveInfo;
import java.util.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
/** Company starter: local brand screen and explicit shortcuts, no device lockdown. */
public class CompanyActivity extends Activity {
 private final Handler h=new Handler(Looper.getMainLooper());private boolean cover; private CompanyPlan plan;
 private final Runnable idle=()->showCover();
 public void onCreate(Bundle b){super.onCreate(b);getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);showCover();}
 protected void onResume(){super.onResume();if(!cover)resetIdle();}
 protected void onPause(){h.removeCallbacks(idle);super.onPause();}
 protected void onDestroy(){h.removeCallbacksAndMessages(null);super.onDestroy();}
 public void onUserInteraction(){super.onUserInteraction();if(!cover)resetIdle();}
 void resetIdle(){h.removeCallbacks(idle);h.postDelayed(idle,30000);}
 protected void onNewIntent(Intent intent){super.onNewIntent(intent);setIntent(intent);showCover();}
 void showCover(){
  cover=true;h.removeCallbacks(idle);plan=CompanyPlan.active(this);
  if(plan==null){setContentView(ScreenArt.looping(this));return;}
  LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setGravity(Gravity.CENTER);root.setPadding(32,20,32,20);
  root.setBackground(FamilyTheme.background());setContentView(root);
  if(plan.logo!=null){
   ImageView image=new ImageView(this);image.setContentDescription("公司 Logo");image.setImageBitmap(plan.logo);
   image.setScaleType(ImageView.ScaleType.FIT_CENTER);
   int height=getResources().getDisplayMetrics().heightPixels;
   root.addView(image,new LinearLayout.LayoutParams(-1,height/3));
  }
  TextView title=new TextView(this);title.setText(plan.title);title.setTextColor(FamilyTheme.INK);title.setTextSize(38);root.addView(title);
  Button next=new Button(this);next.setText("打开会议入口");next.setOnClickListener(v->menu());root.addView(next);next.requestFocus();
 }
 void menu(){cover=false;LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setGravity(Gravity.CENTER);root.setPadding(80,40,80,40);root.setBackground(FamilyTheme.background());setContentView(root);
  TextView title=new TextView(this);title.setText(plan==null?Branding.title(this):plan.title);title.setTextColor(FamilyTheme.INK);title.setTextSize(32);root.addView(title);
  if(plan!=null){
   for(String key:plan.entries){
    if(key.equals("cast"))add(root,"投屏",()->configuredApp("casting_package"));
    if(key.equals("hdmi"))add(root,"HDMI",()->open(new Intent("android.settings.TV_INPUT_SETTINGS")));
    if(key.equals("meeting"))add(root,"会议应用",()->configuredApp("meeting_package"));
   }
   add(root,"回到封面",()->showCover());
   root.getChildAt(1).requestFocus();resetIdle();return;
  }
  add(root,"信号源 / HDMI",()->open(new Intent("android.settings.TV_INPUT_SETTINGS")));
  add(root,"投屏",()->launch(Branding.app(this,"casting_package")));
  add(root,"会议应用",()->launch(Branding.app(this,"meeting_package")));
  add(root,"更换 Logo 或封面",()->{try{Branding.pick(this);}catch(Exception e){toast("本机没有文件选择器，请使用源码配置封面方案");}});
  add(root,"配置投屏和会议应用",()->new AlertDialog.Builder(this).setItems(new String[]{"投屏应用","会议应用"},(d,w)->chooseApp(w==0?"casting_package":"meeting_package")).show());
  add(root,"系统设置",()->open(new Intent(Settings.ACTION_SETTINGS)));resetIdle();
 }
 void add(LinearLayout root,String text,Runnable run){Button b=new Button(this);b.setText(text);b.setTextSize(22);root.addView(b,new LinearLayout.LayoutParams(700,75));b.setOnClickListener(v->run.run());}
 void configuredApp(String key){
  String pkg=Branding.app(this,key);
  if(pkg.isEmpty()||getPackageManager().getLeanbackLaunchIntentForPackage(pkg)==null){chooseApp(key);return;}
  launch(pkg);
 }
 void chooseApp(String key){List<ResolveInfo> apps=getPackageManager().queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LEANBACK_LAUNCHER),0);List<ResolveInfo> list=new ArrayList<>();for(ResolveInfo r:apps)if(!r.activityInfo.packageName.equals(getPackageName()))list.add(r);String[] labels=new String[list.size()];for(int i=0;i<labels.length;i++)labels[i]=list.get(i).loadLabel(getPackageManager()).toString();if(labels.length==0){toast("没有找到可选电视应用");return;}new AlertDialog.Builder(this).setTitle("选择本机应用").setItems(labels,(d,w)->{getSharedPreferences("branding",0).edit().putString(key,list.get(w).activityInfo.packageName).apply();toast("入口已保存");if(plan!=null)launch(list.get(w).activityInfo.packageName);}).show();}
 void toast(String text){Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
 void open(Intent i){try{startActivity(i);}catch(Exception e){toast("本机不支持此标准入口，请使用电视遥控器或系统设置");}}
 void launch(String pkg){if(pkg.isEmpty()){toast("尚未配置此入口，请按手册选择本机应用包名并构建");return;}Intent i=getPackageManager().getLeanbackLaunchIntentForPackage(pkg);if(i==null)i=getPackageManager().getLaunchIntentForPackage(pkg);if(i==null){toast("本机未安装配置的应用");return;}open(i);}
 protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(request==Branding.PICK&&result==RESULT_OK&&data!=null&&data.getData()!=null)try{Branding.save(this,data.getData());showCover();}catch(Exception e){toast(e.getMessage());}}
 private void selectShortcutBinding() {
  List<String> keys=new ArrayList<>(), labels=new ArrayList<>();
  if(plan.entries.contains("cast")){
   keys.add("casting_package");labels.add("投屏应用");
  }
  if(plan.entries.contains("meeting")){
   keys.add("meeting_package");labels.add("会议应用");
  }
  if(!keys.isEmpty()){
   new AlertDialog.Builder(this).setItems(labels.toArray(new String[0]),
       (dialog,which)->chooseApp(keys.get(which))).show();
  }
 }
 public boolean onKeyDown(int key,KeyEvent event){
  if(key==KeyEvent.KEYCODE_MENU && plan!=null){
   if(event.getRepeatCount()==0)selectShortcutBinding();
   return true;
  }
  if(cover && (key==KeyEvent.KEYCODE_DPAD_CENTER || key==KeyEvent.KEYCODE_ENTER)){
   if(event.getRepeatCount()==0)menu();
   return true;
  }
  return super.onKeyDown(key,event);
 }
 public void onBackPressed(){if(cover)menu();else showCover();}
}
