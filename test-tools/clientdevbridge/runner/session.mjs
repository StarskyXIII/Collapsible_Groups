import fs from 'node:fs/promises';
import path from 'node:path';
import {fileURLToPath} from 'node:url';
import {createHash} from 'node:crypto';
import {spawn} from 'node:child_process';
import assert from 'node:assert/strict';
import {Bridge} from './bridge.mjs';
import {definitions} from './profiles.mjs';
import {assertFreePort,occupied} from './ports.mjs';
export {occupied};
export const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), '..');
export const sleep = ms => new Promise(resolve => setTimeout(resolve, ms));
export const hash = bytes => createHash('sha256').update(bytes).digest('hex');
export const readJson = async file => JSON.parse(await fs.readFile(file, 'utf8'));
export function profilePath(id) { assert(Object.hasOwn(definitions,id),'Unknown profile '+id); return path.join(root,'profiles',id+'.json'); }
export async function owned(manifest) {
  const marker=await readJson(path.join(manifest.gameDir,'..','.cgbridge-owned.json'));
  assert.equal(marker.session,manifest.session,'Unowned test instance');
  assert.equal(marker.profile,manifest.profile,'Unowned test profile');
}
const bridgeVersion = '1.0.0-unified.1';
const capabilities = ['input.native','input.modifiers','input.chord','capture.afterFrame','guard.window','identity','extensions'];
export function verifyHello(hello,manifest) {
  assert.equal(hello.protocol,1);
  assert.equal(hello.clientDevBridgeVersion,bridgeVersion,'ClientDevBridge version');
  assert.equal(hello.session,manifest.session,'Handshake session mismatch');
  assert(Array.isArray(hello.capabilities),'Missing Bridge capabilities');
  for (const capability of capabilities) {
    assert(hello.capabilities.includes(capability),'Missing Bridge capability: '+capability);
  }
}
export function verifyRuntime(identity,manifest) {
  assert.equal(identity.mods.cgbridgeprobe?.version,manifest.mods.cgbridgeprobe.version);
  assert(Number.isSafeInteger(identity.pid)&&identity.pid>0,'Invalid client PID');
  const loader=manifest.loader;
  const loaderId={fabric:'fabricloader',forge:'forge'}[loader];
  assert(loaderId,'Unsupported test loader: '+loader);
  assert.equal(identity.loader,loader);assert.equal(identity.mcVersion,'1.20.1');
  assert.equal(identity.mods.minecraft.version,'1.20.1');
  assert.equal(identity.mods[loaderId].version,manifest.loaderVersion);
}
export async function connect(id) {
  const manifest=await readJson(profilePath(id)), bridge=await Bridge.connect(manifest.port);
  try {
    await owned(manifest);
    const hello=await bridge.hello;
    verifyHello(hello,manifest);
    const identity=await bridge.call('bridge.identity',{hashes:true});
    assert.equal(identity.pid,hello.pid,'Handshake PID mismatch');
    assert.equal(identity.gameDir,hello.gameDir,'Handshake gameDir mismatch');
    assert.equal(identity.session,manifest.session,'Session mismatch');
    verifyRuntime(identity,manifest);
    assert.equal((await fs.realpath(identity.gameDir)).toLowerCase(),(await fs.realpath(manifest.gameDir)).toLowerCase(),'gameDir mismatch');
    const jarFiles=(await fs.readdir(path.join(manifest.gameDir,'mods'))).filter(x=>x.endsWith('.jar')).sort();
    assert.deepEqual(jarFiles,[...new Set(Object.values(manifest.mods).map(x=>x.file))].sort(),'Unexpected mod set');
    for(const [modId,mod] of Object.entries(manifest.mods)) {
      const actual=identity.mods[modId];assert(actual,'Missing '+modId);assert.equal(actual.version,mod.version,modId);
      const expected=await fs.realpath(path.join(manifest.gameDir,'mods',mod.file));
      assert.equal((await fs.realpath(actual.path)).toLowerCase(),expected.toLowerCase(),modId+' source');
      assert.equal(actual.sha256,mod.sha256,modId+' runtime SHA');
    }
    assert.equal(Boolean(identity.mods.emi),Boolean(manifest.mods.emi));assert.equal(Boolean(identity.mods.jei),Boolean(manifest.mods.jei));
    return {bridge,manifest,identity};
  } catch(error) {bridge.close();throw error;}
}
export async function launch(id) {
  const manifest=await readJson(profilePath(id)),local=await readJson(path.join(root,'local.json'));
  await owned(manifest);
  await assertFreePort(manifest.port);
  if(process.platform==='win32')assert.equal(path.basename(local.prism).toLowerCase(),'prism-agent-launch.exe','Configure the Prism agent launch helper');
  const child=spawn(local.prism,['--dir',local.prismData,'--launch',manifest.instance],{windowsHide:true,detached:false,stdio:'ignore'});
  let launcherError;
  child.once('exit',(code,signal)=>{if(code!==0)launcherError=Error('Configured launcher failed: '+(signal??code));});
  await new Promise((resolve,reject)=>{child.once('spawn',resolve);child.once('error',reject);});child.unref();
  const deadline=Date.now()+150000;
  while(Date.now()<deadline) {
    if(launcherError)throw launcherError;
    if(await occupied(manifest.port)) return connect(id);
    await sleep(1200);
  }
  throw Error('Bridge port not ready; see '+path.join(manifest.gameDir,'logs','latest.log'));
}
