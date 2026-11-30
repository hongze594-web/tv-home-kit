#!/usr/bin/env python3
"""Build a reviewable release payload from signed APKs and public allowlisted sources."""
import hashlib,json,pathlib,shutil,subprocess,zipfile,os,re
r=pathlib.Path(__file__).resolve().parents[1];d=r/'dist';d.mkdir(exist_ok=True)
bt=pathlib.Path(os.environ.get('ANDROID_BUILD_TOOLS',str(pathlib.Path(os.environ.get('ANDROID_SDK_ROOT','sdk'))/'build-tools/35.0.0')))
artifacts=[]
certificates=set()
for variant,pkg in [('company','org.tvhomekit.company'),('family','org.tvhomekit.family'),('family-guard','org.tvhomekit.family.guard')]:
 src=r/'build'/variant/f'tv-home-kit-{variant}.apk'
 result=subprocess.run([str(bt/('apksigner.bat' if os.name=='nt' else 'apksigner')),'verify','--print-certs',str(src)],check=True,capture_output=True,text=True)
 match=re.search(r'certificate SHA-256 digest: ([0-9a-f]+)',result.stdout)
 if not match:raise SystemExit('Missing signing certificate digest.')
 certificates.add(match.group(1))
 manifest=(r/'build'/variant/'AndroidManifest.xml').read_text()
 if 'android:versionName="0.1.0-alpha.2"' not in manifest:raise SystemExit('Legacy alpha.2 bundle requires alpha.2 APKs. Use scripts/company_web.py for the separate company task kit.')
 if 'android:debuggable="true"' in manifest:raise SystemExit('Refuse to publish local debug build.')
 target=d/src.name;shutil.copy2(src,target)
 artifacts.append({'file':target.name,'package':pkg,'sha256':hashlib.sha256(target.read_bytes()).hexdigest()})
if len(certificates)!=1:raise SystemExit('Release APKs must use the same signing certificate.')
(d/'bundle.json').write_text(json.dumps({'version':'0.1.0-alpha.2','status':'prerelease-not-public-build-device-validated','signer_sha256':next(iter(certificates)),'artifacts':artifacts},indent=2)+'\n')
with zipfile.ZipFile(d/'tv-home-kit-tools.zip','w',zipfile.ZIP_DEFLATED) as z:
 z.write(r/'scripts/tvkit.py','scripts/tvkit.py')
 for folder in ['profiles','docs','config']:
  for p in (r/folder).rglob('*'):
   if p.is_file() and '__pycache__' not in p.parts:z.write(p,p.relative_to(r))
 for name in ['README.md','LICENSE','CHANGELOG.md']:z.write(r/name,name)
with zipfile.ZipFile(d/'tv-home-customizer-skill.zip','w',zipfile.ZIP_DEFLATED) as z:
 for p in (r/'skills/tv-home-customizer').rglob('*'):
  if p.is_file():z.write(p,p.relative_to(r/'skills'))
files=sorted(p for p in d.iterdir() if p.is_file() and p.name!='SHA256SUMS')
(d/'SHA256SUMS').write_text(''.join(hashlib.sha256(p.read_bytes()).hexdigest()+'  '+p.name+'\n' for p in files))
print('Release assets assembled in',d)
