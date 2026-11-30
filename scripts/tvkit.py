#!/usr/bin/env python3
"""Explicit-device ADB workflow. doctor/plan are read-only; apply/restore are bounded."""
import argparse, datetime, hashlib, json, os, pathlib, re, subprocess, sys
ROOT=pathlib.Path(__file__).resolve().parents[1]
PACKAGES=('com.tianci.ad','com.coocaa.screensaver')
PROP='persist.sys.bootvideo.time'
class Refused(RuntimeError):pass
class ADB:
 def __init__(self,serial,exe='adb'):
  if not serial or serial.startswith('-') or not re.fullmatch(r'[A-Za-z0-9._:\[\]-]+',serial):raise Refused('Provide one explicit serial from adb devices; no network scanning.')
  self.serial=serial;self.exe=exe
 def shell(self,*args):
  # adb shell joins tokens on-device: accept only a tight safe token alphabet.
  if any(not re.fullmatch(r'[A-Za-z0-9_./:=+,-]+',str(x)) for x in args):raise Refused('Unsafe shell token')
  r=subprocess.run([self.exe,'-s',self.serial,'shell',*map(str,args)],capture_output=True,text=True,timeout=25)
  if r.returncode:raise Refused(r.stderr.strip() or r.stdout.strip() or 'ADB failed')
  if 'SecurityException' in r.stdout or r.stdout.startswith('Error:'):raise Refused(r.stdout.strip())
  return r.stdout.strip()
def identity(adb):return {'model':adb.shell('getprop','ro.product.model'),'fingerprint':adb.shell('getprop','ro.build.fingerprint'),'target_sha256':hashlib.sha256(adb.serial.encode()).hexdigest()}
def profile_for(device):
 for path in (ROOT/'profiles').glob('*.json'):
  p=json.loads(path.read_text())
  if all(device.get(k)==p[k] for k in ('model','fingerprint')):return p
 return None
def enabled(adb,pkg):
 text=adb.shell('dumpsys','package',pkg)
 m=re.search(r'User 0:.*?enabled=(\d+)',text)
 if not m:raise Refused('Cannot establish exact package state: '+pkg)
 return int(m.group(1))
def snapshot(adb):
 device=identity(adb);p=profile_for(device)
 d={'schema':1,'device':device,'matched_profile':p['id'] if p else None,'adb_secure':adb.shell('getprop','ro.adb.secure'),'sdk':adb.shell('getprop','ro.build.version.sdk'),'captured_at':datetime.datetime.now(datetime.timezone.utc).isoformat(),'settings':{'screensaver_enabled':adb.shell('settings','get','secure','screensaver_enabled'),'bootvideo_time':adb.shell('getprop',PROP)},'packages':{}}
 if p:
  installed=set(adb.shell('pm','list','packages').splitlines())
  d['packages']={pkg:enabled(adb,pkg) for pkg in PACKAGES if 'package:'+pkg in installed}
 return d
def plan(state):
 p=profile_for(state['device'])
 return {'schema':1,'device':state['device'],'matched_profile':p['id'] if p else None,'can_apply':bool(p and set(state['packages'])==set(PACKAGES)),'scope':'system boot advertisements and OEM screensaver only','changes':{'packages':{k:3 for k in PACKAGES},'screensaver_enabled':'0','bootvideo_time':'1'} if p else {},'before':state}
def private_write(path,data):
 path=pathlib.Path(path);path.parent.mkdir(parents=True,exist_ok=True)
 fd=os.open(path,os.O_WRONLY|os.O_CREAT|os.O_EXCL,0o600)
 with os.fdopen(fd,'w') as f:json.dump(data,f,ensure_ascii=False,indent=2);f.write('\n')
def apply_ads(adb,requested,journal):
 current=snapshot(adb);expected=plan(current)
 if not expected['can_apply']:raise Refused('Unknown or incomplete profile. Read-only diagnosis only.')
 # Review plans cannot smuggle arbitrary commands; rederive changes and reject drift.
 for key in ('device','matched_profile','can_apply','changes'):
  if requested.get(key)!=expected[key]:raise Refused('Plan mismatch; run plan again.')
 if requested.get('before',{}).get('packages')!=current['packages'] or requested.get('before',{}).get('settings')!=current['settings']:raise Refused('Device changed since plan; run plan again.')
 private_write(journal,{'schema':1,'before':current,'status':'started','operations':[]})
 record=json.loads(pathlib.Path(journal).read_text())
 try:
  for pkg in PACKAGES:adb.shell('pm','disable-user','--user','0',pkg);record['operations'].append(pkg)
  adb.shell('settings','put','secure','screensaver_enabled','0');record['operations'].append('screensaver_enabled')
  adb.shell('setprop',PROP,'1');record['operations'].append(PROP)
  after=snapshot(adb)
  if any(after['packages'].get(p)!=3 for p in PACKAGES) or after['settings']!={'screensaver_enabled':'0','bootvideo_time':'1'}:raise Refused('Readback mismatch; restore from journal.')
  record.update(status='applied_requires_visual_reboot_check',after=after)
 except Exception as e:
  record.update(status='partial_or_failed_restore_required',error=str(e));raise
 finally:pathlib.Path(journal).write_text(json.dumps(record,ensure_ascii=False,indent=2)+'\n')
 return record
STATE_COMMAND={0:'default-state',1:'enable',2:'disable',3:'disable-user',4:'disable-until-used'}
def restore(adb,journal):
 saved=journal['before'];device=identity(adb)
 if device!=saved['device'] or not profile_for(device):raise Refused('Restore identity mismatch.')
 if set(saved['packages'])!=set(PACKAGES) or any(v not in STATE_COMMAND for v in saved['packages'].values()):raise Refused('Invalid saved package states.')
 value=saved['settings']['screensaver_enabled'];boot=saved['settings']['bootvideo_time']
 if value not in ('null','0','1') or not re.fullmatch(r'\d{1,4}',boot):raise Refused('Unsupported backup values; manual review required.')
 for pkg,state in saved['packages'].items():adb.shell('pm',STATE_COMMAND[state],'--user','0',pkg)
 if value=='null':adb.shell('settings','delete','secure','screensaver_enabled')
 else:adb.shell('settings','put','secure','screensaver_enabled',value)
 adb.shell('setprop',PROP,boot)
 result=snapshot(adb)
 if result['packages']!=saved['packages'] or result['settings']!=saved['settings']:raise Refused('Restore readback mismatch.')
 return result
APPS={'company':('org.tvhomekit.company',),'family':('org.tvhomekit.family','org.tvhomekit.family.guard')}
def package_present(adb,pkg):
 return 'package:'+pkg in adb.shell('pm','list','packages','--user','0',pkg).splitlines()
def install(adb,bundle,edition,journal):
 device=identity(adb)
 if edition=='family' and not profile_for(device):raise Refused('Family guardian is experimental and restricted to the known fingerprint.')
 if edition=='family' and package_present(adb,'family.tv.home'):raise Refused('Private prototype already installed: do not run two competing guardians. Use a reviewed migration.')
 manifest=json.loads((bundle/'bundle.json').read_text());artifacts=manifest.get('artifacts',[])
 required=APPS[edition];selected=[x for x in artifacts if x.get('package') in required]
 if len(selected)!=len(required) or {x['package'] for x in selected}!=set(required):raise Refused('Incomplete or duplicated APK bundle.')
 for item in selected:
  name=item['file']
  if pathlib.Path(name).name!=name or not name.endswith('.apk'):raise Refused('Unsafe bundle path.')
  if hashlib.sha256((bundle/name).read_bytes()).hexdigest()!=item['sha256']:raise Refused('APK checksum mismatch.')
 # v0.1 intentionally only handles first installs. Upgrades need reviewed rollback APKs.
 for pkg in required:
  if package_present(adb,pkg):raise Refused('Existing installation: stop and use documented upgrade/rollback procedure; no automatic overwrite.')
 private_write(journal,{'schema':1,'device':device,'edition':edition,'status':'started','installed':[]})
 record=json.loads(pathlib.Path(journal).read_text())
 try:
  for item in sorted(selected,key=lambda x:not x['package'].endswith('.guard')):
   r=subprocess.run([adb.exe,'-s',adb.serial,'install',str(bundle/item['file'])],capture_output=True,text=True,timeout=90)
   if r.returncode or 'Success' not in r.stdout:raise Refused('Install failed: '+r.stdout+r.stderr)
   record['installed'].append(item['package'])
  record['status']='installed_setup_and_device_acceptance_required'
 except Exception as e:record.update(status='partial_install_manual_recovery_required',error=str(e));raise
 finally:pathlib.Path(journal).write_text(json.dumps(record,ensure_ascii=False,indent=2)+'\n')
 return record

def main():
 p=argparse.ArgumentParser();p.add_argument('--serial',required=True);p.add_argument('--adb',default='adb');s=p.add_subparsers(dest='command',required=True)
 for name in ['doctor','plan']:
  q=s.add_parser(name);q.add_argument('--out',type=pathlib.Path,required=True)
 q=s.add_parser('apply-ads');q.add_argument('--plan',type=pathlib.Path,required=True);q.add_argument('--journal',type=pathlib.Path,required=True)
 q=s.add_parser('restore-ads');q.add_argument('--journal',type=pathlib.Path,required=True)
 q=s.add_parser('install');q.add_argument('--bundle',type=pathlib.Path,required=True);q.add_argument('--edition',choices=APPS,required=True);q.add_argument('--journal',type=pathlib.Path,required=True)
 a=p.parse_args();adb=ADB(a.serial,a.adb)
 if a.command in ('doctor','plan'):
  result=snapshot(adb);result=plan(result) if a.command=='plan' else result;private_write(a.out,result)
 elif a.command=='apply-ads':result=apply_ads(adb,json.loads(a.plan.read_text()),a.journal)
 elif a.command=='restore-ads':result=restore(adb,json.loads(a.journal.read_text()))
 else:result=install(adb,a.bundle,a.edition,a.journal)
 print(json.dumps(result,ensure_ascii=False,indent=2))
if __name__=='__main__':
 try:main()
 except (Refused,subprocess.TimeoutExpired,FileNotFoundError,KeyError,ValueError) as e:print('Stopped: '+str(e),file=sys.stderr);sys.exit(2)
