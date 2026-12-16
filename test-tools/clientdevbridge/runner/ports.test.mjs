import assert from 'node:assert/strict';
import {EventEmitter} from 'node:events';
import net from 'node:net';
import {test} from 'node:test';
import {assertFreePort} from './ports.mjs';

for (const [event, error, expected] of [
  ['timeout', undefined, /Unable to determine whether test port/],
  ['error', Object.assign(new Error('Connection denied'), {code: 'EACCES'}), {code: 'EACCES'}],
  ['connect', undefined, /Test port .* is occupied/],
]) {
  test(`rejects a bindable port when the connection probe reports ${error?.code ?? event}`, async t => {
    const server = net.createServer();
    await new Promise((resolve, reject) => {
      server.once('error', reject);
      server.listen(0, '127.0.0.1', resolve);
    });
    const {port} = server.address();
    await new Promise((resolve, reject) => server.close(cause => cause ? reject(cause) : resolve()));

    const socket = new EventEmitter();
    socket.setTimeout = t.mock.fn();
    socket.destroy = t.mock.fn();
    t.mock.method(net, 'connect', () => {
      queueMicrotask(() => socket.emit(event, error));
      return socket;
    });

    await assert.rejects(assertFreePort(port), expected);
    assert.equal(socket.destroy.mock.callCount(), 1);
  });
}
