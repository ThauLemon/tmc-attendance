// employee-qr-web (ADR-08): QR gắn thiết bị, sinh offline mỗi 15 giây.
//
// Đăng ký (một lần, cần mạng): tạo cặp khóa ECDSA P-256 với khóa riêng non-extractable, lưu trong IndexedDB,
// gửi khóa công khai (SPKI) lên identity-service. Sau đó điện thoại tự ký token:
//   v1.<deviceId>.<issuedAtEpochSeconds>.<nonce>.<chữ ký base64url>
// Chữ ký WebCrypto là dạng r||s 64 byte (P1363), kiosk verify bằng SHA256withECDSAinP1363Format.
// Định dạng phải khớp contracts/QrToken.java.
'use strict';

const REFRESH_SECONDS = 15;
const DB_NAME = 'tmc-qr';
const STORE = 'device';
const RECORD_KEY = 'current';

const $ = (id) => document.getElementById(id);

// ---------- IndexedDB: giữ CryptoKeyPair (khóa riêng không xuất ra ngoài được) ----------
function openDb() {
  return new Promise((resolve, reject) => {
    const req = indexedDB.open(DB_NAME, 1);
    req.onupgradeneeded = () => req.result.createObjectStore(STORE);
    req.onsuccess = () => resolve(req.result);
    req.onerror = () => reject(req.error);
  });
}

async function dbGet() {
  const db = await openDb();
  return new Promise((resolve, reject) => {
    const req = db.transaction(STORE).objectStore(STORE).get(RECORD_KEY);
    req.onsuccess = () => resolve(req.result || null);
    req.onerror = () => reject(req.error);
  });
}

async function dbPut(value) {
  const db = await openDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE, 'readwrite');
    tx.objectStore(STORE).put(value, RECORD_KEY);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
}

async function dbDelete() {
  const db = await openDb();
  return new Promise((resolve, reject) => {
    const tx = db.transaction(STORE, 'readwrite');
    tx.objectStore(STORE).delete(RECORD_KEY);
    tx.oncomplete = () => resolve();
    tx.onerror = () => reject(tx.error);
  });
}

// ---------- Mã hóa ----------
function base64(bytes) {
  let s = '';
  new Uint8Array(bytes).forEach((b) => { s += String.fromCharCode(b); });
  return btoa(s);
}

function base64Url(bytes) {
  return base64(bytes).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '');
}

function randomNonce() {
  return base64Url(crypto.getRandomValues(new Uint8Array(12)));
}

async function signToken(record) {
  const issuedAt = Math.floor(Date.now() / 1000);
  const payload = ['v1', record.deviceId, String(issuedAt), randomNonce()].join('.');
  const signature = await crypto.subtle.sign(
    { name: 'ECDSA', hash: 'SHA-256' },
    record.keyPair.privateKey,
    new TextEncoder().encode(payload)); // ký đúng chuỗi byte sẽ gửi đi
  return { token: payload + '.' + base64Url(signature), issuedAt };
}

// ---------- Đăng ký ----------
async function login(username, password) {
  const res = await fetch('api/auth/login', {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ username, password })
  });
  if (!res.ok) throw new Error('Sai mã nhân viên hoặc PIN');
  return res.json();
}

async function registerDevice(event) {
  event.preventDefault();
  const button = $('register-btn');
  const status = $('login-status');
  button.disabled = true;
  status.className = 'status';
  status.textContent = 'Đang đăng ký...';
  try {
    const session = await login($('username').value.trim(), $('password').value);
    const keyPair = await crypto.subtle.generateKey(
      { name: 'ECDSA', namedCurve: 'P-256' }, false, ['sign', 'verify']);
    const spki = await crypto.subtle.exportKey('spki', keyPair.publicKey);
    const res = await fetch('api/devices', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Authorization: 'Bearer ' + session.token },
      body: JSON.stringify({ publicKeySpkiBase64: base64(spki), deviceName: $('device-name').value || navigator.platform })
    });
    if (!res.ok) throw new Error('Không đăng ký được thiết bị (HTTP ' + res.status + ')');
    const device = await res.json();
    await dbPut({ deviceId: device.deviceId, employeeId: device.employeeId, keyPair, registeredAt: device.registeredAt });
    $('password').value = '';
    status.className = 'status ok';
    status.textContent = 'Đã đăng ký. Kiosk nhận khóa của máy này sau lần đồng bộ kế tiếp (khoảng 30 giây).';
    await showQr();
  } catch (e) {
    status.className = 'status err';
    status.textContent = e.message;
  } finally {
    button.disabled = false;
  }
}

// ---------- Hiển thị QR ----------
let refreshTimer = null;
let tickTimer = null;

function renderQr(token) {
  const box = $('qr');
  if (typeof qrcode !== 'function') {
    box.textContent = 'Chưa tải được thư viện vẽ QR. Dùng token dạng chữ bên dưới.';
    return;
  }
  const qr = qrcode(0, 'L'); // mức sửa lỗi L: QR thưa, webcam dễ đọc
  qr.addData(token);
  qr.make();
  box.innerHTML = qr.createSvgTag(6, 2);
}

async function refreshQr(record) {
  const { token, issuedAt } = await signToken(record);
  renderQr(token);
  $('token-text').value = token;
  $('qr-meta').textContent = 'Nhân viên ' + record.employeeId + ' · thiết bị ' + record.deviceId.slice(0, 8)
    + ' · tạo lúc ' + new Date(issuedAt * 1000).toLocaleTimeString('vi-VN');
  let remaining = REFRESH_SECONDS;
  const bar = $('countdown');
  bar.style.width = '100%';
  clearInterval(tickTimer);
  tickTimer = setInterval(() => {
    remaining -= 1;
    bar.style.width = Math.max(0, remaining / REFRESH_SECONDS * 100) + '%';
  }, 1000);
}

function updateNetworkStatus() {
  $('net-status').textContent = navigator.onLine
    ? 'Đang có mạng.'
    : 'Đang offline: QR vẫn được sinh trên máy và vẫn qua cổng được.';
}

async function showQr() {
  const record = await dbGet();
  if (!record) {
    $('qr-view').classList.add('hidden');
    $('login-view').classList.remove('hidden');
    return;
  }
  $('login-view').classList.add('hidden');
  $('qr-view').classList.remove('hidden');
  updateNetworkStatus();
  await refreshQr(record);
  clearInterval(refreshTimer);
  refreshTimer = setInterval(() => refreshQr(record), REFRESH_SECONDS * 1000);
}

async function resetDevice() {
  if (!confirm('Gỡ thiết bị khỏi trình duyệt này? Bạn sẽ phải đăng ký lại.')) return;
  clearInterval(refreshTimer);
  clearInterval(tickTimer);
  await dbDelete();
  await showQr();
}

// ---------- Khởi động ----------
async function start() {
  if (!window.isSecureContext || !window.crypto || !crypto.subtle || !window.indexedDB) {
    $('env-warning').classList.remove('hidden');
    return;
  }
  if ('serviceWorker' in navigator) {
    navigator.serviceWorker.register('sw.js').catch(() => { /* không có service worker thì chỉ mất chế độ offline */ });
  }
  window.addEventListener('online', updateNetworkStatus);
  window.addEventListener('offline', updateNetworkStatus);
  $('login-form').addEventListener('submit', registerDevice);
  $('reset-btn').addEventListener('click', resetDevice);
  await showQr();
}

start();
