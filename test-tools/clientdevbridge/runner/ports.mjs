import net from 'node:net';
export async function occupied(port) {
 return new Promise((resolve,reject)=>{
  const socket=net.connect({host:'127.0.0.1',port});socket.setTimeout(500);
  socket.once('connect',()=>{socket.destroy();resolve(true);});
  socket.once('error',error=>{socket.destroy();if(error.code==='ECONNREFUSED')resolve(false);else reject(error);});
  socket.once('timeout',()=>{socket.destroy();reject(Error('Unable to determine whether test port '+port+' is occupied'));});
 });
}

export async function assertFreePort(port) {
 if(!Number.isInteger(port)||port<1||port>65535)throw Error('Invalid test port: '+port);
 await new Promise((resolve,reject)=>{
  const server=net.createServer();
  server.once('error',error=>reject(new Error('Cannot bind test port '+port,{cause:error})));
  server.listen({host:'127.0.0.1',port,exclusive:true},()=>server.close(error=>error?reject(error):resolve()));
 });
 if(await occupied(port))throw Error('Test port '+port+' is occupied');
}
