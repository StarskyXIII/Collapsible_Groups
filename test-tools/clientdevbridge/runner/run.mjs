import fs from 'node:fs/promises';
import path from 'node:path';
import assert from 'node:assert/strict';
import {root,readJson,profilePath,connect,launch,occupied,owned} from './session.mjs';
import {quit} from './lifecycle.mjs';
import {Driver} from './driver.mjs';
import {core,persistence} from './cases.mjs';
import {backupConfig} from './configs.mjs';
import {prepareBeta} from './beta-cases.mjs';
const args=process.argv.slice(2),attach=args.includes('--attach'),profiles=args.filter(x=>!x.startsWith('--'));
assert(args.filter(x=>x.startsWith('--')).every(x=>['--attach','--negative-control','--jei-smoke'].includes(x)),'Unknown option');
assert(profiles.length&&new Set(profiles).size===profiles.length);
for(const id of profiles)profilePath(id);
const lockPath=path.join(root,'suite.lock'),lock=await fs.open(lockPath,'wx');
const folder=path.join(root,'evidence','suite-'+new Date().toISOString().replaceAll(/[:.]/g,'-'));
await fs.mkdir(folder,{recursive:true});
const suite={status:'running',started:new Date().toISOString(),profiles:[]};
let exitCode=0;
try {
 for(const id of profiles) {
  const manifest=await readJson(profilePath(id));
  await owned(manifest);
  if(!attach)assert.equal(await occupied(manifest.port),false,'Client already running; no fixture files were changed');
  const out=path.join(folder,id);await fs.mkdir(out);
  const report={profile:id,status:'running',negativeControl:args.includes('--negative-control'),smoke:args.includes('--jei-smoke'),cases:[],manifest};suite.profiles.push(report);
  const configs=await backupConfig(manifest.gameDir,out);
  let s,d,closed=false,starting=false;
  try {
   await prepareBeta(manifest);
   starting=true;s=attach?await connect(id):await launch(id);starting=false;report.identity=s.identity;
   if(report.smoke)report.initialMetrics=await s.bridge.call('window.resize',{width:1280,height:800,guiScale:2});
   d=new Driver(s,out,report);const group=await core(d);
   report.firstQuit=await quit(s);closed=true;s.bridge.close();
   await fs.copyFile(path.join(manifest.gameDir,'logs/latest.log'),path.join(out,'first-run.log'));
   if(!report.smoke) {
    starting=true;s=await launch(id);starting=false;closed=false;report.restartIdentity=s.identity;
    d=new Driver(s,out,report);
    await persistence(d,group);
   }
   report.status='passed';
  } catch(error) {
   report.status='failed';report.phase=d?.phase;report.error=String(error);report.stack=error.stack;exitCode=1;
   try {await d?.capture('failure');}catch(captureError){report.captureError=String(captureError);}
  } finally {
   if(s&&!closed)try {report.quit=await quit(s);closed=true;}catch(error){report.cleanupError=String(error);report.status='failed';exitCode=1;}
   s?.bridge.close();
   if(!starting&&closed&&!await occupied(manifest.port))try {report.restoration=await configs.restore();}catch(error){report.restoreError=String(error);report.status='failed';exitCode=1;}
   else {report.restoration={status:'blocked',reason:'Client exit has not been verified; original files remain in config-before'};report.status='failed';exitCode=1;}
   await fs.copyFile(path.join(manifest.gameDir,'logs/latest.log'),path.join(out,'latest.log')).catch(()=>{});
   await fs.writeFile(path.join(out,'result.json'),JSON.stringify(report,null,2));
  }
  if(report.status!=='passed')break;
 }
 suite.status=exitCode?'failed':'passed';
} catch(error) {
 suite.status='failed';suite.error=String(error);exitCode=1;
} finally {
 suite.finished=new Date().toISOString();await fs.writeFile(path.join(folder,'result.json'),JSON.stringify(suite,null,2));
 await lock.close();await fs.unlink(lockPath);process.exitCode=exitCode;
}
console.log(JSON.stringify({status:suite.status,folder,profiles:suite.profiles.map(r=>({profile:r.profile,status:r.status,cases:r.cases.length,phase:r.phase,error:r.error}))}));
