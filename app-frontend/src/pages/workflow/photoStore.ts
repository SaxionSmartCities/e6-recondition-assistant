const database = 'restricted-workflow-photos';
const store = 'photos';

function openDatabase(): Promise<IDBDatabase> {
  return new Promise((resolve, reject) => {
    const request = indexedDB.open(database, 1);
    request.onupgradeneeded = () => request.result.createObjectStore(store);
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error);
    request.onblocked = () => reject(new Error('Photo storage is blocked.'));
  });
}

async function transaction<T>(mode: IDBTransactionMode, operation: (store: IDBObjectStore) => IDBRequest<T>): Promise<T> {
  const db = await openDatabase();
  try {
    return await new Promise((resolve, reject) => {
      const tx = db.transaction(store, mode);
      const request = operation(tx.objectStore(store));
      tx.oncomplete = () => resolve(request.result);
      tx.onabort = () => reject(tx.error ?? new Error('Photo storage transaction failed.'));
      tx.onerror = () => reject(tx.error ?? new Error('Photo storage transaction failed.'));
    });
  } finally { db.close(); }
}

export async function putPhoto(id: string, file: File): Promise<void> {
  const data = await new Promise<ArrayBuffer>((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(reader.result as ArrayBuffer);
    reader.onerror = () => reject(reader.error);
    reader.readAsArrayBuffer(file);
  });
  await transaction('readwrite', (photos) => photos.add(data, id));
}

export async function getPhoto(id: string): Promise<ArrayBuffer> {
  const data = await transaction('readonly', (photos) => photos.get(id));
  if (Object.prototype.toString.call(data) !== '[object ArrayBuffer]') throw new Error('Saved photo bytes are unavailable.');
  return data as ArrayBuffer;
}

export async function deletePhoto(id: string): Promise<void> {
  await transaction('readwrite', (photos) => photos.delete(id));
}