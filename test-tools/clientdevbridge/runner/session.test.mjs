import {test} from 'node:test';
import assert from 'node:assert/strict';
import {EventEmitter} from 'node:events';
import net from 'node:net';
import {occupied,verifyRuntime} from './session.mjs';
const manifest={loaderVersion:'26.1.2.99',mods:{cgbridgeprobe:{version:'0.1.0'},clientdevbridge:{version:'1.0.0-unified.1'}}};
const runtime=()=>({pid:123,loader:'neoforge',mcVersion:'26.1.2',mods:{...manifest.mods,minecraft:{version:'26.1.2'},neoforge:{version:'26.1.2.99'}}});
test('accepts matching runtime metadata',()=>verifyRuntime(runtime(),manifest));
test('Fabric verifies its actual loader entry',()=>{
 const m={...manifest,loader:'fabric',loaderVersion:'0.19.5'};
 const r={...runtime(),loader:'fabric',mods:{...manifest.mods,minecraft:{version:'26.1.2'},fabricloader:{version:'0.19.5'}}};
 verifyRuntime(r,m);r.mods.fabricloader.version='0.16.9';assert.throws(()=>verifyRuntime(r,m));
});
test('rejects actual Minecraft mismatch even when the probe target is correct',()=>{
 const wrong=runtime();wrong.mods.minecraft.version='1.21.2';
 assert.throws(()=>verifyRuntime(wrong,manifest));
});
test('rejects invalid PID, mismatched Bridge, probe or loader',()=>{
 for(const mutate of [r=>r.pid=0,r=>r.mods.clientdevbridge={version:'1.0.0'},r=>r.mods.cgbridgeprobe={version:'0.2.0'},r=>r.mods.neoforge.version='21.1.238']) {
  const wrong=runtime();mutate(wrong);assert.throws(()=>verifyRuntime(wrong,manifest));
 }
});

test('a port is free only when the loopback connection is refused',async t=>{
 class ProbeSocket extends EventEmitter {
  setTimeout() {}
  destroy() {this.destroyed=true;}
 }
 const probe=(event,error)=>{
  const socket=new ProbeSocket();
  net.connect.mock.mockImplementation(()=>{
   queueMicrotask(()=>socket.emit(event,error));
   return socket;
  });
  return {result:occupied(25931),socket};
 };
 t.mock.method(net,'connect');
 const connect=probe('connect');
 assert.equal(await connect.result,true);
 assert.equal(connect.socket.destroyed,true);
 assert.equal(await probe('error',{code:'ECONNREFUSED'}).result,false);
 await assert.rejects(probe('error',Object.assign(Error('Denied'),{code:'EACCES'})).result,{code:'EACCES'});
 const timeout=probe('timeout');
 await assert.rejects(timeout.result,/timed out/);
 assert.equal(timeout.socket.destroyed,true);
});
