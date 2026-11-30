#!/usr/bin/env python3
import os,pathlib,subprocess,sys,tempfile
r=pathlib.Path(__file__).resolve().parents[1];java=pathlib.Path(os.environ['JAVA_HOME'])/'bin'
def run(*args):subprocess.run([str(a) for a in args],cwd=r,check=True)
run(sys.executable,'-m','unittest','discover','-s','tests','-p','test_*.py')
run(sys.executable,r/'tests/run_session_tests.py')
with tempfile.TemporaryDirectory() as t:
 run(java/'javac','-encoding','UTF-8','-d',t,r/'android/src/family/tv/Policy.java',r/'android/src/family/tv/IdlePolicy.java',r/'tests/PolicyTest.java')
 run(java/'java','-cp',t,'PolicyTest')
print('Workflow and policy checks passed. TV acceptance is separate.')
