/**
 * What this browser remembers: the signed-in user's private key (non-extractable) and the public
 * keys already seen for other people, so a changed key can be pointed out.
 */
const DB_NAME = "paycore-secure";
const IDENTITY = "identity";
const PINS = "pins";

export interface StoredIdentity {
  privateKey: CryptoKey;
  publicKey: string;
}

function database(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open(DB_NAME, 1);
    request.onupgradeneeded = () => {
      request.result.createObjectStore(IDENTITY);
      request.result.createObjectStore(PINS);
    };
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
  });
}

async function run<T>(store: string, mode: IDBTransactionMode, action: (s: IDBObjectStore) => IDBRequest<T>) {
  const db = await database();
  try {
    return await new Promise<T>((resolve, reject) => {
      const transaction = db.transaction(store, mode);
      const request = action(transaction.objectStore(store));
      transaction.oncomplete = () => resolve(request.result);
      transaction.onerror = () => reject(transaction.error);
      transaction.onabort = () => reject(transaction.error);
    });
  } finally {
    db.close();
  }
}

export const loadIdentity = (username: string) =>
  run<StoredIdentity | undefined>(IDENTITY, "readonly", (s) => s.get(username));

export const saveIdentity = (username: string, identity: StoredIdentity) =>
  run(IDENTITY, "readwrite", (s) => s.put(identity, username));

export const forgetIdentity = (username: string) =>
  run(IDENTITY, "readwrite", (s) => s.delete(username));

export const loadPin = (owner: string, userId: number) =>
  run<string | undefined>(PINS, "readonly", (s) => s.get(`${owner}:${userId}`));

export const savePin = (owner: string, userId: number, publicKey: string) =>
  run(PINS, "readwrite", (s) => s.put(publicKey, `${owner}:${userId}`));
