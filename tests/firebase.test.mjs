import assert from 'node:assert/strict';
import { createHash, randomUUID } from 'node:crypto';
import { test } from 'node:test';

const authHost = 'http://127.0.0.1:9099';
const firestoreHost = 'http://127.0.0.1:8080';
const base = 'projects/demo-stockmate/databases/(default)/documents';
const password = 'demo-only-password!';
const credentials = () => ({ email: `stock-${randomUUID()}@example.test`, password, returnSecureToken: true });

function post(url, body, token) {
  return fetch(url, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json', ...(token && { Authorization: `Bearer ${token}` }) },
    body: JSON.stringify(body)
  });
}

function auth(method, body) {
  return post(`${authHost}/identitytoolkit.googleapis.com/v1/accounts:${method}?key=demo-stockmate`, body);
}

async function account(input = credentials()) {
  const response = await auth('signUp', input);
  assert.equal(response.status, 200, await response.clone().text());
  return response.json();
}

function value(data) {
  if (data === null) return { nullValue: null };
  if (Array.isArray(data)) return { arrayValue: { values: data.map(value) } };
  if (typeof data === 'number') return { integerValue: String(data) };
  if (typeof data === 'string') return { stringValue: data };
  return { mapValue: { fields: fields(data) } };
}

function fields(data) {
  return Object.fromEntries(Object.entries(data).map(([key, item]) => [key, value(item)]));
}

function doc(uid, path) {
  return `${base}/users/${uid}/${path}`;
}

function read(uid, path, token) {
  return fetch(`${firestoreHost}/v1/${doc(uid, path)}`, {
    headers: token ? { Authorization: `Bearer ${token}` } : {}
  });
}

function write(uid, path, data) {
  return { update: { name: doc(uid, path), fields: fields(data) } };
}

function commit(token, ...writes) {
  return post(`${firestoreHost}/v1/${base}:commit`, { writes }, token);
}

const product = {
  id: 1, name: 'Śruba', quantity: 5, createdAt: 1, description: null,
  code: 'ABC-123', category: 'Części', unit: 'Pieces', priceCents: 250, minimum: 0, modifiedAt: 1
};

function movement(type, beforeQuantity, afterQuantity, id) {
  return {
    id, productId: 1, productName: product.name, unit: product.unit, type,
    quantity: Math.abs(afterQuantity - beforeQuantity), beforeQuantity, afterQuantity, occurredAt: 2, note: null
  };
}

function change(uid, { sequence, kind, data, row = null, id = randomUUID() }) {
  return [
    write(uid, 'warehouse/state', { sequence, lastEvent: id }),
    write(uid, `events/${id}`, {
      sequence, kind, productId: 1, productKey: 'p1', product: data, movement: row,
      products: [], productKeys: [], operations: []
    }),
    write(uid, 'products/p1', { event: id, data })
  ];
}

async function expectStatus(promise, status) {
  const response = await promise;
  assert.equal(response.status, status, await response.clone().text());
  return response;
}

test('email account creation, incorrect password and session token', async () => {
  const input = credentials();
  const user = await account(input);
  const signedIn = await expectStatus(auth('signInWithPassword', input), 200);
  assert.equal((await signedIn.json()).localId, user.localId);
  await expectStatus(auth('signInWithPassword', { ...input, password: 'invalid-password' }), 400);
  const reset = await expectStatus(auth('sendOobCode', { email: input.email, requestType: 'PASSWORD_RESET' }), 200);
  assert.equal((await reset.json()).email, input.email);
  const session = await expectStatus(auth('lookup', { idToken: user.idToken }), 200);
  assert.equal((await session.json()).users[0].localId, user.localId);
});

test('owner access, append-only movement, and consistency across two clients', async () => {
  const input = credentials();
  const user = await account(input);
  const another = await account();
  const second = await (await expectStatus(auth('signInWithPassword', input), 200)).json();
  const uid = user.localId;
  const event = randomUUID();
  const codeHash = createHash('sha256').update(product.code).digest('hex');
  const initial = change(uid, { sequence: 1, kind: 'Create', data: product, row: movement('PZ', 0, 5, 1), id: event });

  await expectStatus(commit(another.idToken, ...initial), 403);
  await expectStatus(commit(user.idToken, ...initial, write(uid, `codes/${codeHash}`, {
    productKey: 'p1', code: product.code, event
  })), 200);
  await expectStatus(read(uid, 'products/p1', another.idToken), 403);
  await expectStatus(read(uid, 'products/p1'), 403);
  await expectStatus(read(uid, `codes/${codeHash}`, user.idToken), 200);
  await expectStatus(commit(user.idToken, initial[1]), 403);
  await expectStatus(commit(user.idToken, write(uid, 'products/p1', { event, data: { ...product, quantity: 9 } })), 403);
  await expectStatus(commit(second.idToken, ...change(uid, {
    sequence: 2, kind: 'Move', data: { ...product, quantity: 1, modifiedAt: 2 }, row: movement('WZ', 5, 1, 2)
  })), 200);
  await expectStatus(commit(user.idToken, ...change(uid, {
    sequence: 3, kind: 'Move', data: { ...product, quantity: 1, modifiedAt: 2 }, row: movement('WZ', 5, 1, 3)
  })), 403);
  await expectStatus(commit(user.idToken, ...change(uid, {
    sequence: 3, kind: 'Move', data: { ...product, quantity: -3, modifiedAt: 2 }, row: movement('WZ', 1, -3, 3)
  })), 403);

  const updated = await expectStatus(read(uid, 'products/p1', user.idToken), 200);
  assert.equal((await updated.json()).fields.data.mapValue.fields.quantity.integerValue, '1');
  await expectStatus(read(uid, `events/${event}`, second.idToken), 200);
  const archiveId = randomUUID();
  await expectStatus(commit(user.idToken,
    ...change(uid, { sequence: 3, kind: 'Archive', data: null, id: archiveId }),
    { delete: doc(uid, `codes/${codeHash}`) }
  ), 200);
  await expectStatus(read(uid, `events/${event}`, second.idToken), 200);
  await expectStatus(read(uid, `codes/${codeHash}`, user.idToken), 404);
  await expectStatus(read(uid, 'admin/settings', user.idToken), 403);
});

test('import can atomically initialize an empty account only once', async () => {
  const { localId: uid, idToken } = await account();
  const catalog = Array.from({ length: 100 }, (_, i) => ({ ...product, id: i + 1, code: `TEST-${i + 1}` }));
  function importWrites(sequence) {
    const id = randomUUID();
    return [
      write(uid, 'warehouse/state', { sequence, lastEvent: id }),
      write(uid, `events/${id}`, {
        sequence, kind: 'Import', productId: 0, productKey: '', product: null, movement: null,
        products: catalog, productKeys: catalog.map(item => `p${item.id}`), operations: [movement('PZ', 0, 5, 1)]
      }),
      ...catalog.flatMap(item => {
        const productKey = `p${item.id}`;
        const hash = createHash('sha256').update(item.code).digest('hex');
        return [
          write(uid, `products/${productKey}`, { event: id, data: item }),
          write(uid, `codes/${hash}`, { productKey, code: item.code, event: id })
        ];
      })
    ];
  }
  await expectStatus(commit(idToken, ...importWrites(1)), 200);
  await expectStatus(commit(idToken, ...importWrites(2)), 403);
});
