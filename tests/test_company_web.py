import base64
import hashlib
import json
from pathlib import Path
import subprocess
import sys
import tempfile
import unittest
import zipfile

ROOT = Path(__file__).resolve().parents[1]


class CompanyWebTests(unittest.TestCase):
    def test_published_task_matches_sources_and_offline_copy(self):
        js = (ROOT / 'docs/company-bundle.js').read_text(encoding='utf-8')
        encoded = json.loads(js.split('const companyFiles = ', 1)[1].rstrip().removesuffix(';'))
        files = {name:base64.b64decode(s) for name,s in encoded.items()}
        for src,dest in [('SKILL.md','.codebuddy/skills/tv-home-customizer/SKILL.md'),
                         ('setup.py','setup.py'),('先从这里开始.txt','先从这里开始.txt')]:
            self.assertEqual(files[dest], (ROOT/'company-kit'/src).read_bytes())
        self.assertEqual(hashlib.sha256(files['company.apk']).hexdigest(), json.loads(files['kit.json'])['apk_sha256'])
        with zipfile.ZipFile(ROOT/'tv-home-customizer-web.zip') as z:
            for name in ['index.html','company-download.js','company-bundle.js']:
                self.assertEqual(z.read(name),(ROOT/'docs'/name).read_bytes())
        with tempfile.TemporaryDirectory() as d:
            path=Path(d)
            for name,value in files.items():
                target=path/name
                target.parent.mkdir(parents=True,exist_ok=True)
                target.write_bytes(value)
            request=dict(edition='company',schema=1,version='0.2.0-company.1',title='Demo',entries=['hdmi'],logo=None)
            (path/'request.json').write_text(json.dumps(request))
            def invoke(*args):
                return subprocess.run([sys.executable,'setup.py',*args],cwd=path,capture_output=True,text=True)
            self.assertEqual(json.loads(invoke('info').stdout)['功能'],['HDMI'])
            self.assertNotEqual(invoke('prepare','--adb',str(path/'missing')).returncode,0)
            (path/'company.apk').write_bytes(b'invalid')
            self.assertNotEqual(invoke('info').returncode,0)
