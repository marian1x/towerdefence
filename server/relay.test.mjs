import { once } from 'node:events';
import { connect, createServer } from 'node:net';
import { createInterface } from 'node:readline';
import { test } from 'node:test';
import assert from 'node:assert/strict';
import { createRelay } from './relay.mjs';

const hostKey = 'example-host-key-for-testing-only';
const lobbyKey = 'example-lobby-key-for-testing-only';
const room = 'a'.repeat(32);
const otherRoom = 'b'.repeat(32);

async function startRelay(t, adminKey = null) {
    const server = createRelay(hostKey, lobbyKey, null, 47823, adminKey);
    const clients = new Set();
    t.after(() => {
        for (const client of clients) client.destroy();
        return new Promise(resolve => server.close(resolve));
    });
    server.listen(0, '127.0.0.1');
    await once(server, 'listening');

    return async () => {
        const socket = connect(server.address().port, '127.0.0.1');
        socket.setTimeout(2000, () => socket.destroy(new Error('Relay test timed out')));
        clients.add(socket);
        socket.once('close', () => clients.delete(socket));
        const lines = createInterface({ input: socket })[Symbol.asyncIterator]();
        await once(socket, 'connect');
        return {
            socket,
            send: line => socket.write(line + '\n'),
            read: async () => (await lines.next()).value,
        };
    };
}

test('requires the host key and pairs only players with the correct invite', async t => {
    const client = await startRelay(t);
    const invalid = await client();
    invalid.send(`AOS1 HOST ${room} ${'x'.repeat(hostKey.length)}`);
    assert.equal(await invalid.read(), 'ERROR host-key');

    const host = await client();
    host.send(`AOS1 HOST ${room} ${hostKey}`);
    assert.equal(await host.read(), 'READY');

    const stranger = await client();
    stranger.send(`AOS1 JOIN ${otherRoom}`);
    assert.equal(await stranger.read(), 'ERROR room-unavailable');

    const guest = await client();
    guest.send(`AOS1 JOIN ${room}`);
    assert.equal(await guest.read(), 'PAIRED');
    assert.equal(await host.read(), 'PAIRED');

    const third = await client();
    third.send(`AOS1 JOIN ${room}`);
    assert.equal(await third.read(), 'ERROR room-unavailable');
    guest.send('{"t":"hello","name":"Guest"}');
    assert.equal(await host.read(), '{"t":"hello","name":"Guest"}');
    host.send('{"t":"start"}');
    assert.equal(await guest.read(), '{"t":"start"}');
});

test('delivers the final frame before closing and allows the host to reopen the invite', async t => {
    const client = await startRelay(t);
    const host = await client();
    host.send(`AOS1 HOST ${room} ${hostKey}`);
    assert.equal(await host.read(), 'READY');
    const guest = await client();
    guest.send(`AOS1 JOIN ${room}`);
    assert.equal(await guest.read(), 'PAIRED');
    assert.equal(await host.read(), 'PAIRED');

    guest.socket.end('{"t":"bye"}\n');
    assert.equal(await host.read(), '{"t":"bye"}');
    assert.equal(await host.read(), undefined);

    const resumedHost = await client();
    resumedHost.send(`AOS1 HOST ${room} ${hostKey}`);
    assert.equal(await resumedHost.read(), 'READY');
    const resumedGuest = await client();
    resumedGuest.send(`AOS1 JOIN ${room}`);
    assert.equal(await resumedGuest.read(), 'PAIRED');
    assert.equal(await resumedHost.read(), 'PAIRED');
});

test('friends share leaderboards; strangers and bad scores are refused', async t => {
    const client = await startRelay(t);
    const stranger = await client();
    stranger.send(`AOS1 SCORES ${hostKey}`);
    assert.equal(await stranger.read(), 'ERROR lobby-key');

    const submit = async (name, score) => {
        const c = await client();
        c.send(`AOS1 SCORES ${lobbyKey}`);
        assert.equal(await c.read(), 'READY');
        c.send(JSON.stringify({ t: 'submit', board: 'daily-20000', name, score, stars: 2, wave: 9 }));
        return JSON.parse(await c.read());
    };
    assert.deepEqual(await submit('Alice', 900), { t: 'ok', best: 900, rank: 1 });
    assert.deepEqual(await submit('Bob', 1200), { t: 'ok', best: 1200, rank: 1 });
    assert.deepEqual(await submit('Alice', 500), { t: 'ok', best: 900, rank: 2 });
    assert.equal((await submit('Eve', -5)).t, 'error');

    const reader = await client();
    reader.send(`AOS1 SCORES ${lobbyKey}`);
    assert.equal(await reader.read(), 'READY');
    reader.send(JSON.stringify({ t: 'top', board: 'daily-20000' }));
    const top = JSON.parse(await reader.read());
    assert.deepEqual(top.entries.map(e => [e.name, e.score]), [['Bob', 1200], ['Alice', 900]]);
});

test('only the keeper with the admin key can list and remove scores', async t => {
    const adminKey = 'example-admin-key-for-testing-only';
    const client = await startRelay(t, adminKey);
    for (const key of [lobbyKey, hostKey, 'x'.repeat(adminKey.length)]) {
        const stranger = await client();
        stranger.send(`AOS1 ADMIN ${key}`);
        assert.equal(await stranger.read(), 'ERROR admin-key');
    }
    const ask = async (hello, message) => {
        const c = await client();
        c.send(hello);
        assert.equal(await c.read(), 'READY');
        c.send(JSON.stringify(message));
        return JSON.parse(await c.read());
    };
    const player = `AOS1 SCORES ${lobbyKey}`;
    const keeper = `AOS1 ADMIN ${adminKey}`;
    for (const [name, score] of [['Alice', 900], ['Cheater', 9000]]) {
        await ask(player, { t: 'submit', board: 'daily-20000', name, score, stars: 2, wave: 9 });
    }
    assert.equal((await ask(player, { t: 'remove', board: 'daily-20000', name: 'Alice' })).t, 'error');
    const names = async () => (await ask(keeper, { t: 'boards' })).boards.map(b => [b.board, b.entries.map(e => e.name)]);
    assert.deepEqual(await names(), [['daily-20000', ['Cheater', 'Alice']]]);
    assert.deepEqual(await ask(keeper, { t: 'remove', board: 'daily-20000', name: 'Cheater' }), { t: 'ok' });
    assert.equal((await ask(keeper, { t: 'remove', board: '__proto__', name: 'Cheater' })).t, 'error');
    assert.deepEqual(await names(), [['daily-20000', ['Alice']]]);
});

test('without an admin key nobody is the keeper', async t => {
    const client = await startRelay(t);
    const c = await client();
    c.send('AOS1 ADMIN null');
    assert.equal(await c.read(), 'ERROR admin-key');
});

test('forwards friends to the game server and refuses strangers', async t => {
    // A stand-in for the Kotlin game server: echoes lines back with a prefix.
    const sockets = [];
    const game = createServer(s => {
        sockets.push(s);
        s.on('data', d => s.write('echo:' + d.toString()));
    });
    game.listen(0, '127.0.0.1');
    await once(game, 'listening');
    const server = createRelay(hostKey, lobbyKey, null, game.address().port);
    server.listen(0, '127.0.0.1');
    await once(server, 'listening');
    t.after(async () => {
        sockets.forEach(s => s.destroy());
        await new Promise(resolve => server.close(resolve));
        await new Promise(resolve => game.close(resolve));
    });
    const open = async () => {
        const socket = connect(server.address().port, '127.0.0.1');
        sockets.push(socket);
        const lines = createInterface({ input: socket })[Symbol.asyncIterator]();
        await once(socket, 'connect');
        return { send: l => socket.write(l + '\n'), read: async () => (await lines.next()).value, end: () => socket.destroy() };
    };
    const stranger = await open();
    stranger.send(`AOS1 GAME ${hostKey}`);
    assert.equal(await stranger.read(), 'ERROR lobby-key');
    const friend = await open();
    friend.send(`AOS1 GAME ${lobbyKey}`);
    assert.equal(await friend.read(), 'READY');
    friend.send('{"t":"ping"}');
    assert.equal(await friend.read(), 'echo:{"t":"ping"}');
    // The online worlds are open to everybody with the app, but strangers can't take every place.
    const guests = [];
    for (let i = 0; i < 150; i++) {
        const guest = await open();
        guest.send('AOS1 PLAY');
        assert.equal(await guest.read(), 'READY');
        guests.push(guest);
    }
    guests[0].send('hello');
    assert.equal(await guests[0].read(), 'echo:hello');
    const late = await open();
    late.send('AOS1 PLAY');
    assert.equal(await late.read(), 'ERROR game-full');
    const second = await open();
    second.send(`AOS1 GAME ${lobbyKey}`);
    assert.equal(await second.read(), 'READY');
    guests[1].end();
    await new Promise(resolve => setTimeout(resolve, 100));
    const next = await open();
    next.send('AOS1 PLAY');
    assert.equal(await next.read(), 'READY');
    const odd = await open();
    odd.send('AOS1 PLAY something');
    assert.match(await odd.read(), /^ERROR/);
});

async function readMessage(client, type) {
    for (;;) {
        const line = await client.read();
        assert.ok(line, `Connection ended before receiving ${type}`);
        const message = JSON.parse(line);
        if (message.t === type) return message;
    }
}

test('only friends can see the roster and accepting an invite grants access to just one room', async t => {
    const client = await startRelay(t);
    const name = value => Buffer.from(value).toString('base64url');
    const stranger = await client();
    stranger.send(`AOS1 LOBBY ${hostKey} ${name('Stranger')}`);
    assert.equal(await stranger.read(), 'ERROR lobby-key');

    const alice = await client();
    alice.send(`AOS1 LOBBY ${lobbyKey} ${name('Alice')}`);
    assert.equal(await alice.read(), 'READY');
    assert.deepEqual((await readMessage(alice, 'roster')).players, []);

    const bob = await client();
    bob.send(`AOS1 LOBBY ${lobbyKey} ${name('Bob')}`);
    assert.equal(await bob.read(), 'READY');
    const [bobEntry] = (await readMessage(alice, 'roster')).players;
    assert.deepEqual({ name: bobEntry.name, available: bobEntry.available }, { name: 'Bob', available: true });

    alice.send(`INVITE ${bobEntry.id} COOP`);
    const firstInvite = await readMessage(bob, 'invite');
    assert.equal(firstInvite.name, 'Alice');
    assert.equal(firstInvite.mode, 'COOP');
    bob.send(`DECLINE ${firstInvite.id}`);
    assert.match((await readMessage(alice, 'info')).text, /declined/);

    alice.send(`INVITE ${bobEntry.id} VERSUS`);
    const secondInvite = await readMessage(bob, 'invite');
    assert.equal(secondInvite.mode, 'VERSUS');
    bob.send(`ACCEPT ${secondInvite.id}`);
    const match = await readMessage(alice, 'match');
    alice.socket.end();

    const wrongRoom = await client();
    wrongRoom.send(`AOS1 HOST ${otherRoom} ${match.key}`);
    assert.equal(await wrongRoom.read(), 'ERROR host-key');

    const host = await client();
    host.send(`AOS1 HOST ${match.room} ${match.key}`);
    assert.equal(await host.read(), 'READY');
    const guestMatch = await readMessage(bob, 'match');
    assert.equal(guestMatch.room, match.room);
    assert.equal(guestMatch.key, undefined);
    bob.socket.end();

    const guest = await client();
    guest.send(`AOS1 JOIN ${guestMatch.room}`);
    assert.equal(await guest.read(), 'PAIRED');
    assert.equal(await host.read(), 'PAIRED');
});
