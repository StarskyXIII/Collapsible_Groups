import net from 'node:net';
import {assertFreePort} from './ports.mjs';
import {test} from 'node:test';
import assert from 'node:assert/strict';
import {verifyHello,verifyRuntime} from './session.mjs';
const manifest={loader:'forge',loaderVersion:'47.4.23',mods:{cgbridgeprobe:{version:'0.1.0'}}};
const runtime=()=>({pid:123,loader:'forge',mcVersion:'1.20.1',mods:{cgbridgeprobe:{version:'0.1.0'},minecraft:{version:'1.20.1'},forge:{version:'47.4.23'}}});
test('accepts matching runtime metadata',()=>verifyRuntime(runtime(),manifest));
test('Fabric verifies its actual loader entry',()=>{
 const m={...manifest,loader:'fabric',loaderVersion:'0.19.5'};
 const r={...runtime(),loader:'fabric',mods:{cgbridgeprobe:{version:'0.1.0'},minecraft:{version:'1.20.1'},fabricloader:{version:'0.19.5'}}};
 verifyRuntime(r,m);r.mods.fabricloader.version='0.16.9';assert.throws(()=>verifyRuntime(r,m));
});
test('rejects actual Minecraft mismatch even when the probe target is correct',()=>{
 const wrong=runtime();wrong.mods.minecraft.version='1.20.2';
 assert.throws(()=>verifyRuntime(wrong,manifest));
});
test('rejects invalid PID and mismatched probe or loader',()=>{
 for(const mutate of [r=>r.pid=0,r=>r.mods.cgbridgeprobe.version='0.2.0',r=>r.mods.forge.version='47.4.10']) {
  const wrong=runtime();mutate(wrong);assert.throws(()=>verifyRuntime(wrong,manifest));
 }
});

test('requires the pinned Bridge, owned session and unified capabilities',()=>{
 const manifest={session:'fixture'};
 const hello={protocol:1,clientDevBridgeVersion:'1.0.0-unified.1',session:'fixture',
  capabilities:['input.native','input.modifiers','input.chord','capture.afterFrame','guard.window','identity','extensions']};
 verifyHello(hello,manifest);
 for(const mutation of [{protocol:2},{session:'another-client'},{clientDevBridgeVersion:'1.0.0'},{capabilities:hello.capabilities.slice(1)}]) {
  assert.throws(()=>verifyHello({...hello,...mutation},manifest));
 }
});

test('requires a bindable loopback port before launch',async()=>{
 const server=net.createServer();
 await new Promise((resolve,reject)=>{
  server.once('error',reject);
  server.listen(0,'127.0.0.1',resolve);
 });
 const {port}=server.address();
 try {
  await assert.rejects(assertFreePort(port),error=>error.cause?.code==='EADDRINUSE');
  await assert.rejects(assertFreePort(0),/Invalid test port/);
 } finally {
  await new Promise(resolve=>server.close(resolve));
 }
 await assertFreePort(port);
});
