import importlib.util,json,pathlib,tempfile,unittest,hashlib
from unittest.mock import patch
from types import SimpleNamespace
ROOT=pathlib.Path(__file__).resolve().parents[1]
spec=importlib.util.spec_from_file_location('tvkit',ROOT/'scripts/tvkit.py');tv=importlib.util.module_from_spec(spec);spec.loader.exec_module(tv)
PROFILE=json.loads((ROOT/'profiles/skyworth-7t641-android13.json').read_text())
class FakeADB:
 def __init__(self,known=True):self.exe='adb';self.serial='test-device';self.states={p:0 for p in tv.PACKAGES};self.settings={'screensaver_enabled':'null','bootvideo_time':'17'};self.writes=[];self.known=known;self.fail=None
 def shell(self,*a):
  if a[:1]==('getprop',):return {'ro.product.model':PROFILE['model'] if self.known else 'unknown','ro.build.fingerprint':PROFILE['fingerprint'],'ro.adb.secure':'0','ro.build.version.sdk':'33',tv.PROP:self.settings['bootvideo_time']}[a[1]]
  if a[:3]==('settings','get','secure'):return self.settings[a[3]]
  if a==('pm','list','packages'):return '\n'.join('package:'+p for p in self.states)
  if a[:2]==('dumpsys','package'):return 'User 0: installed=true enabled='+str(self.states[a[2]])
  if a[:5]==('pm','list','packages','--user','0'):return '\n'.join('package:'+p for p in self.states if p==a[5])
  self.writes.append(a)
  if self.fail and len(self.writes)==self.fail:raise tv.Refused('injected device write failure')
  if a[0]=='pm':self.states[a[-1]]={v:k for k,v in tv.STATE_COMMAND.items()}[a[1]]
  elif a[0]=='settings':self.settings[a[3]]='null' if a[1]=='delete' else a[4]
  elif a[0]=='setprop':self.settings['bootvideo_time']=a[2]
  else:raise AssertionError(a)
  return ''
class Workflow(unittest.TestCase):
 def test_doctor_read_only_unknown(self):
  a=FakeADB(False);p=tv.plan(tv.snapshot(a));self.assertFalse(p['can_apply']);self.assertEqual(a.writes,[])
 def test_success_and_exact_restore(self):
  a=FakeADB();a.states[tv.PACKAGES[0]]=3;before=tv.snapshot(a)
  with tempfile.TemporaryDirectory() as t:
   p=pathlib.Path(t)/'journal';tv.apply_ads(a,tv.plan(before),p)
   self.assertEqual(a.settings['bootvideo_time'],'1');self.assertEqual(set(a.states.values()),{3})
   result=tv.restore(a,json.loads(p.read_text()));self.assertEqual(result['packages'],before['packages']);self.assertEqual(result['settings'],before['settings']);self.assertIn(('settings','delete','secure','screensaver_enabled'),a.writes)
 def test_unknown_write_refused(self):
  a=FakeADB(False)
  with self.assertRaises(tv.Refused):tv.apply_ads(a,tv.plan(tv.snapshot(a)),'unused')
  self.assertEqual(a.writes,[])
 def test_drift_refused_before_write(self):
  a=FakeADB();p=tv.plan(tv.snapshot(a));a.settings['bootvideo_time']='10'
  with self.assertRaises(tv.Refused):tv.apply_ads(a,p,'unused')
  self.assertEqual(a.writes,[])
 def test_plan_command_injection_refused(self):
  a=FakeADB();p=tv.plan(tv.snapshot(a));p['changes']['packages']['com.android.settings']=3
  with self.assertRaises(tv.Refused):tv.apply_ads(a,p,'unused')
  self.assertEqual(a.writes,[])
 def test_backup_failure_before_write(self):
  a=FakeADB()
  with tempfile.TemporaryDirectory() as t:
   p=pathlib.Path(t)/'existing';p.write_text('do not overwrite')
   with self.assertRaises(FileExistsError):tv.apply_ads(a,tv.plan(tv.snapshot(a)),p)
   self.assertEqual(a.writes,[]);self.assertEqual(p.read_text(),'do not overwrite')
 def test_partial_failure_has_recoverable_journal(self):
  a=FakeADB();before=tv.snapshot(a);a.fail=2
  with tempfile.TemporaryDirectory() as t:
   p=pathlib.Path(t)/'journal'
   with self.assertRaises(tv.Refused):tv.apply_ads(a,tv.plan(before),p)
   j=json.loads(p.read_text());self.assertEqual(j['status'],'partial_or_failed_restore_required');a.fail=None
   self.assertEqual(tv.restore(a,j)['packages'],before['packages'])
 def test_wrong_target_restore_refused(self):
  a=FakeADB();b=tv.snapshot(a);a.serial='other-same-model'
  with self.assertRaises(tv.Refused):tv.restore(a,{'before':b})
  self.assertEqual(a.writes,[])
 def test_bad_backup_rejected_without_write(self):
  a=FakeADB();b=tv.snapshot(a);b['settings']['bootvideo_time']='1;rm'
  with self.assertRaises(tv.Refused):tv.restore(a,{'before':b})
  self.assertEqual(a.writes,[])
 def test_missing_package_refuses(self):
  a=FakeADB();del a.states[tv.PACKAGES[1]]
  with self.assertRaises(tv.Refused):tv.apply_ads(a,tv.plan(tv.snapshot(a)),'unused')
  self.assertEqual(a.writes,[])
 def test_serial_shell_injection(self):
  for serial in ['-s','tv; reboot','$(echo x)']:
   with self.assertRaises(tv.Refused):tv.ADB(serial)
 def test_apk_tamper_prevents_install(self):
  a=FakeADB()
  with tempfile.TemporaryDirectory() as t:
   p=pathlib.Path(t);(p/'x.apk').write_bytes(b'bad');(p/'bundle.json').write_text(json.dumps({'artifacts':[{'package':'org.tvhomekit.company','file':'x.apk','sha256':'wrong'}]}))
   with self.assertRaises(tv.Refused):tv.install(a,p,'company',p/'journal')
   self.assertFalse((p/'journal').exists());self.assertEqual(a.writes,[])
class InstallRegression(unittest.TestCase):
 def bundle(self,p):
  (p/'company.apk').write_bytes(b'fixture');(p/'bundle.json').write_text(json.dumps({'artifacts':[{'package':'org.tvhomekit.company','file':'company.apk','sha256':hashlib.sha256(b'fixture').hexdigest()}]}))
 def test_clean_install_through_real_adb_adapter(self):
  calls=[]
  def fake_run(args,**kwargs):
   calls.append(args)
   if args[3]=='install':return SimpleNamespace(returncode=0,stdout='Success',stderr='')
   command=args[4:]
   if command==['getprop','ro.product.model']:out='GenericTV'
   elif command==['getprop','ro.build.fingerprint']:out='generic/build'
   elif command[:3]==['pm','list','packages']:out=''
   elif command[:2]==['pm','path']:return SimpleNamespace(returncode=1,stdout='',stderr='')
   else:raise AssertionError(command)
   return SimpleNamespace(returncode=0,stdout=out,stderr='')
  with tempfile.TemporaryDirectory() as t,patch.object(tv.subprocess,'run',side_effect=fake_run):
   p=pathlib.Path(t);self.bundle(p);result=tv.install(tv.ADB('test-device'),p,'company',p/'journal')
   self.assertEqual(result['installed'],['org.tvhomekit.company']);self.assertEqual(sum(c[3]=='install' for c in calls),1)
 def test_existing_install_untouched(self):
  a=FakeADB();a.states['org.tvhomekit.company']=0
  with tempfile.TemporaryDirectory() as t:
   p=pathlib.Path(t);self.bundle(p)
   with self.assertRaises(tv.Refused):tv.install(a,p,'company',p/'journal')
   self.assertFalse((p/'journal').exists());self.assertEqual(a.writes,[])
if __name__=='__main__':unittest.main()
