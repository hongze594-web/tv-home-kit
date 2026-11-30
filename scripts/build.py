#!/usr/bin/env python3
"""Portable SDK build, no downloads. Default builds are unsigned; release keys stay external."""
import argparse, json, os, pathlib, shutil, subprocess, sys, zipfile
ROOT=pathlib.Path(__file__).resolve().parents[1]
def tool(home,name):
 p=home/(name+('.exe' if os.name=='nt' else ''))
 if not p.exists() and os.name=='nt':p=home/(name+'.bat')
 if not p.exists():raise SystemExit('Missing tool: '+str(p))
 return str(p)
def build(args):
 java=pathlib.Path(os.environ['JAVA_HOME'])/'bin'
 sdk=pathlib.Path(os.environ.get('ANDROID_SDK_ROOT',os.environ.get('ANDROID_HOME','sdk')))
 jar=pathlib.Path(os.environ.get('ANDROID_JAR',str(sdk/'platforms/android-33/android.jar')))
 bt=pathlib.Path(os.environ.get('ANDROID_BUILD_TOOLS',str(sdk/'build-tools/35.0.0')))
 if not jar.exists():raise SystemExit('Install SDK platform android-33 or set ANDROID_JAR.')
 edition=args.edition;guard=args.guard;pkg='org.tvhomekit.'+edition+('.guard' if guard else '')
 if guard and edition!='family':raise SystemExit('Only family edition uses guardian.')
 variant=edition+('-guard' if guard else '')
 b=ROOT/'build'/variant
 if b.exists():shutil.rmtree(b)
 for d in ['classes','generated','dex','assets']:(b/d).mkdir(parents=True,exist_ok=True)
 cfg=json.loads((args.config or ROOT/'config'/f'{edition}.json').read_text())
 if not isinstance(cfg.get('title'),str) or not 1<=len(cfg['title'])<=40:raise SystemExit('title must contain 1–40 characters')
 (b/'assets/profile.json').write_text(json.dumps(cfg,ensure_ascii=False))
 if args.logo:
  if args.logo.stat().st_size>10*1024*1024:raise SystemExit('Logo must be under 10MB.')
  # Android decodes the local image; it is never uploaded.
  shutil.copy2(args.logo,b/'assets/cover.dat')
 debug=args.debug_key;app_attrs=f'android:theme="@style/FamilyTheme" android:label="TV Home Kit {variant}" android:allowBackup="false" android:debuggable="{str(debug).lower()}" android:icon="@drawable/icon" android:banner="@drawable/banner"'
 permissions=['android.permission.RECEIVE_BOOT_COMPLETED']
 if edition=='family':permissions+=['android.permission.FOREGROUND_SERVICE','android.permission.WRITE_SECURE_SETTINGS']
 if guard:permissions+=['android.permission.ACCESS_WIFI_STATE','android.permission.ACCESS_NETWORK_STATE']
 if edition=='family' and not guard:permissions+=['org.tvhomekit.family.guard.ACCESS']
 activity='family.tv.CompanyActivity' if edition=='company' else 'family.tv.MainActivity'
 if guard:activity='family.tv.GuardSetupActivity'
 components=f'''<activity android:name="{activity}" android:exported="true" android:screenOrientation="landscape" android:launchMode="singleTask" android:configChanges="keyboard|keyboardHidden|navigation|orientation|screenSize"><intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LEANBACK_LAUNCHER"/><category android:name="android.intent.category.LAUNCHER"/></intent-filter>'''
 if not guard:components+='<intent-filter><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.HOME"/><category android:name="android.intent.category.DEFAULT"/></intent-filter>'
 components+='</activity>'
 if guard:
  components+=f'''<provider android:name="family.tv.PolicyProvider" android:authorities="{pkg}.policy" android:exported="true" android:permission="{pkg}.ACCESS"/>
<service android:name="family.tv.IdleMonitorService" android:exported="true" android:label="TV Home Kit 守护" android:permission="android.permission.BIND_ACCESSIBILITY_SERVICE"><intent-filter><action android:name="android.accessibilityservice.AccessibilityService"/></intent-filter><meta-data android:name="android.accessibilityservice" android:resource="@xml/idle_accessibility"/></service>
<service android:name="family.tv.PlaybackAccessService" android:exported="true" android:label="TV Home Kit 播放状态" android:permission="android.permission.BIND_NOTIFICATION_LISTENER_SERVICE"><intent-filter><action android:name="android.service.notification.NotificationListenerService"/></intent-filter></service>
<receiver android:name="family.tv.GuardBootReceiver" android:exported="true" android:permission="{pkg}.ACCESS"><intent-filter><action android:name="android.intent.action.BOOT_COMPLETED"/><action android:name="family.tv.ENABLE_GUARD"/></intent-filter></receiver>'''
 else:
  receiver='family.tv.CompanyBootReceiver' if edition=='company' else 'family.tv.BootReceiver'
  components+=f'<receiver android:name="{receiver}" android:exported="true"><intent-filter><action android:name="android.intent.action.BOOT_COMPLETED"/></intent-filter></receiver>'
  if edition=='family':components+='<activity android:name="family.tv.IdleActivity" android:exported="false" android:screenOrientation="landscape"/>'
 version_code,version_name=(3,'0.2.0-company.1') if edition=='company' else (2,'0.1.0-alpha.2')
 if edition=='company':
  components+='<provider android:name="family.tv.CompanyPlanProvider" android:authorities="org.tvhomekit.company.plan" android:exported="true" android:permission="android.permission.DUMP"/>'
 manifest=f'''<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="{pkg}" android:versionCode="{version_code}" android:versionName="{version_name}"><uses-sdk android:minSdkVersion="26" android:targetSdkVersion="33"/><uses-feature android:name="android.software.leanback" android:required="false"/><uses-feature android:name="android.hardware.touchscreen" android:required="false"/>'''
 if guard:manifest+=f'<permission android:name="{pkg}.ACCESS" android:protectionLevel="signature"/>'
 manifest+=''.join(f'<uses-permission android:name="{x}"/>' for x in permissions)
 manifest+='<queries><intent><action android:name="android.intent.action.MAIN"/><category android:name="android.intent.category.LEANBACK_LAUNCHER"/></intent>'
 for q in ['org.tvhomekit.family','org.tvhomekit.family.guard','com.cibn.tv','com.skyworth.smartcast','com.tianci.movieplatform']:
  manifest+=f'<package android:name="{q}"/>'
 manifest+=f'</queries><application {app_attrs}>{components}</application></manifest>'
 (b/'AndroidManifest.xml').write_text(manifest)
 env=dict(os.environ);env['PATH']=str(java)+os.pathsep+env['PATH']
 def run(*cmd):subprocess.run([str(v) for v in cmd],env=env,check=True)
 run(tool(bt,'aapt2'),'compile','--dir',ROOT/'android/res','-o',b/'resources.zip')
 run(tool(bt,'aapt2'),'link','-o',b/'base.apk','-I',jar,'--manifest',b/'AndroidManifest.xml','--java',b/'generated','-A',b/'assets','-R',b/'resources.zip','--auto-add-overlay')
 sources=list((ROOT/'android/src').rglob('*.java'))+list((b/'generated').rglob('*.java'))
 run(tool(java,'javac'),'-encoding','UTF-8','--release','8','-classpath',jar,'-d',b/'classes',*sources)
 run(tool(bt,'d8'),'--lib',jar,'--min-api','26','--output',b/'dex',*list((b/'classes').rglob('*.class')))
 with zipfile.ZipFile(b/'base.apk','a',zipfile.ZIP_DEFLATED) as z:
  for p in (b/'dex').glob('*.dex'):z.write(p,p.name)
 out=b/f'tv-home-kit-{variant}.apk';run(tool(bt,'zipalign'),'-f','4',b/'base.apk',out)
 if debug:
  key=ROOT/'.local/debug.keystore';key.parent.mkdir(exist_ok=True)
  if not key.exists():run(tool(java,'keytool'),'-genkeypair','-keystore',key,'-storepass','android','-keypass','android','-alias','local-dev','-keyalg','RSA','-keysize','2048','-validity','3650','-dname','CN=TV Home Kit Local Development')
  run(tool(bt,'apksigner'),'sign','--ks',key,'--ks-key-alias','local-dev','--ks-pass','pass:android','--key-pass','pass:android',out)
 elif args.sign:
  key=pathlib.Path(os.environ['TVHK_KEYSTORE']).resolve()
  if key.is_relative_to(ROOT):raise SystemExit('Release key must be outside repository.')
  run(tool(bt,'apksigner'),'sign','--ks',key,'--ks-key-alias',os.environ.get('TVHK_KEY_ALIAS','tv-home-kit'),'--ks-pass','env:TVHK_STORE_PASSWORD','--key-pass','env:TVHK_KEY_PASSWORD',out)
 if debug or args.sign:run(tool(bt,'apksigner'),'verify','--verbose',out)
 print(out, '(local debug)' if debug else '(signed release)' if args.sign else '(unsigned; not installable)')
if __name__=='__main__':
 p=argparse.ArgumentParser();p.add_argument('--edition',choices=['company','family'],required=True);p.add_argument('--guard',action='store_true');p.add_argument('--config',type=pathlib.Path);p.add_argument('--logo',type=pathlib.Path);g=p.add_mutually_exclusive_group();g.add_argument('--debug-key',action='store_true');g.add_argument('--sign',action='store_true');build(p.parse_args())
