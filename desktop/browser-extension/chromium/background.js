/**
 * Sends links to Open Download Manager.
 *
 * The app listens on loopback only and requires a per-install token, so the
 * extension stores that token once and attaches it to every request. Nothing is
 * sent anywhere else: there is no remote server in this path.
 */

const DEFAULT_PORT = 38621;

async function getConfig() {
  const stored = await chrome.storage.local.get(["port", "token"]);
  return {
    port: stored.port || DEFAULT_PORT,
    token: stored.token || "",
  };
}

async function isAppReachable(port) {
  try {
    const response = await fetch(`http://127.0.0.1:${port}/ping`, {
      method: "GET",
      cache: "no-store",
      // A closed port is not refused at once everywhere: Firefox on Windows takes seconds.
      signal: AbortSignal.timeout(800),
    });
    return response.ok;
  } catch (error) {
    return false;
  }
}

/**
 * Queues one link.
 *
 * Returns a short status string rather than throwing, because every caller is a
 * click handler that has nothing useful to do with an exception.
 */
/**
 * Asks the app for its pairing code, so nothing has to be copied across by hand.
 * The app hands it only to a browser extension, never to a web page.
 */
async function pairWithApp(port) {
  try {
    const response = await fetch(`http://127.0.0.1:${port}/pair`, {
      method: "POST",
      headers: { "X-DLM-Pair": "1" },
      signal: AbortSignal.timeout(2000),
    });
    if (!response.ok) return "";
    const data = await response.json();
    if (!data.token) return "";
    await (typeof browser !== "undefined" ? browser : chrome).storage.local.set({ token: data.token });
    return data.token;
  } catch (error) {
    return "";
  }
}

// ---- starting the app when it is closed ---------------------------------------------
//
// An extension cannot run a program. Opening the app's own "odm:" address asks Windows
// to start it (the browser asks the user the first time). Downloads arriving together
// share one attempt, and after a failed one it is not tried again for a while, so a PC
// without the app does not get a new tab for every download.
const WAKE_ADDRESS = "odm://open";
const WAKE_TIMEOUT_MS = 15000;
const WAKE_COOLDOWN_MS = 5 * 60 * 1000;
let waking = null;
let wakeFailedAt = 0;

function wakeApp(port) {
  if (waking) return waking;
  if (Date.now() - wakeFailedAt < WAKE_COOLDOWN_MS) return Promise.resolve(false);
  waking = (async () => {
    const tabs = (typeof browser !== "undefined" ? browser : chrome).tabs;
    let tab;
    try {
      tab = await tabs.create({ url: WAKE_ADDRESS, active: true });
    } catch (error) {
      return false;
    }
    const deadline = Date.now() + WAKE_TIMEOUT_MS;
    let up = false;
    while (!up && Date.now() < deadline) {
      await new Promise((done) => setTimeout(done, 700));
      // Any extension call keeps the background worker alive through the wait.
      (typeof browser !== "undefined" ? browser : chrome).runtime.getPlatformInfo?.();
      up = await isAppReachable(port);
    }
    try { await tabs.remove(tab.id); } catch (error) {}
    // A moment more for the window, so the Add Download dialog has somewhere to open.
    if (up) await new Promise((done) => setTimeout(done, 1500));
    return up;
  })().then((up) => {
    if (!up) wakeFailedAt = Date.now();
    waking = null;
    return up;
  });
  return waking;
}

async function appTakesForms(port) {
  try {
    const response = await fetch(`http://127.0.0.1:${port}/ping`, { cache: "no-store", signal: AbortSignal.timeout(800) });
    return (await response.json()).post === true;
  } catch (error) {
    return false;
  }
}

/** The popup's list and its pause/resume. Null when the app is closed or too old. */
async function appRequest(path, body) {
  const config = await getConfig();
  const call = (token) => fetch(`http://127.0.0.1:${config.port}${path}`, {
    method: body ? "POST" : "GET",
    headers: { "Content-Type": "application/json", "X-DLM-Token": token },
    body: body ? JSON.stringify(body) : undefined,
    signal: AbortSignal.timeout(2000),
  });
  try {
    let response = await call(config.token || (await pairWithApp(config.port)));
    if (response.status === 403) response = await call(await pairWithApp(config.port));
    return response.ok ? await response.json() : null;
  } catch (error) {
    return null;
  }
}

async function sendToApp(url, options = {}) {
  if (!url) {
    return { ok: false, reason: "no link" };
  }
  const config = await getConfig();
  const port = config.port;
  // Closed app: start it first, then carry on as usual.
  if (!(await isAppReachable(port)) && !(await wakeApp(port))) return { ok: false, reason: "app not running" };
  // An older app would fetch a form's address with a GET and save the wrong thing.
  if (options.postData && !(await appTakesForms(port))) return { ok: false, reason: "app too old for forms" };
  let token = config.token || (await pairWithApp(port));
  if (!token) {
    return { ok: false, reason: "app not running" };
  }
  const body = JSON.stringify({
    url: url,
    referer: options.referer || "",
    fileName: options.fileName || "",
    cookies: options.cookies || "",
    userAgent: navigator.userAgent, // some sites tie the cookies to it
    review: Boolean(options.review),
    // A quality picked on the page's video button: the app queues it without asking.
    audioOnly: Boolean(options.audioOnly),
    height: options.height || undefined,
    postData: options.postData || undefined,
  });
  const post = (code) =>
    fetch(`http://127.0.0.1:${port}/queue`, {
      method: "POST",
      headers: { "Content-Type": "application/json", "X-DLM-Token": code },
      body: body,
    });
  try {
    let response = await post(token);
    if (response.status === 403) {
      // The app's code changed (reinstalled, or reset): pair again once and retry.
      const fresh = await pairWithApp(port);
      if (fresh) response = await post(fresh);
    }
    if (response.status === 403) {
      return { ok: false, reason: "pairing refused" };
    }
    if (!response.ok) {
      return { ok: false, reason: `app said ${response.status}` };
    }
    return { ok: true };
  } catch (error) {
    return { ok: false, reason: "app not running" };
  }
}

// The page asks for the current tab's links, and for any link to be queued.
chrome.runtime.onMessage.addListener((message, sender, sendResponse) => {
  if (message.type === "downloads") {
    appRequest("/downloads").then(sendResponse);
    return true;
  }
  if (message.type === "control") {
    appRequest("/control", { id: message.id, action: message.action }).then(sendResponse);
    return true;
  }
  if (message.type === "queue-link") {
    // Signed-in downloads need the site's cookies, which only this side can read.
    (/^https?:/i.test(message.url || "") ? cookieHeaderFor(message.url, { tabId: sender.tab?.id, cookieStoreId: sender.tab?.cookieStoreId, incognito: sender.tab?.incognito }) : Promise.resolve("")).then((cookies) => sendToApp(message.url, {
      referer: message.referer,
      fileName: message.fileName,
      cookies,
      review: message.review,
      audioOnly: message.audioOnly,
      height: message.height,
    })).then(
      sendResponse
    );
    return true; // keep the channel open for the async reply
  }
  if (message.type === "status") {
    getConfig().then(async (config) => {
      const reachable = await isAppReachable(config.port);
      const token = config.token || (reachable ? await pairWithApp(config.port) : "");
      sendResponse({ port: config.port, paired: Boolean(token), reachable });
    });
    return true;
  }
  if (message.type === "save-config") {
    chrome.storage.local.set({ port: message.port, token: message.token }, () => {
      sendResponse({ saved: true });
    });
    return true;
  }
  return false;
});

// Allow the page to ask us to queue a link it discovered.
chrome.runtime.onMessageExternal?.addListener?.(() => false);

// ---- every download the browser starts --------------------------------------------
//
// Link clicks are caught by content.js, but most downloads are not a plain link to a
// file: a button, a redirect, a script, a "download.php?id=" address. The downloads API
// sees all of them. Each is offered to the app first, and the browser's own copy is
// cancelled only once the app has accepted it - so with the app closed, unpaired or
// refusing, the browser downloads it as usual and nothing is lost.
const downloadsApi = typeof browser !== "undefined" ? browser : chrome;

// A private window or a container has its own cookies; the normal ones would fetch a
// sign-in page instead of the file.
async function cookieHeaderFor(url, from = {}) {
  try {
    let storeId = from.cookieStoreId;
    if (!storeId && (from.tabId >= 0 || from.incognito)) {
      const stores = await downloadsApi.cookies.getAllCookieStores();
      const store = stores.find((s) => s.tabIds.includes(from.tabId)) || (from.incognito && stores.find((s) => s.id !== "0"));
      storeId = store ? store.id : undefined;
    }
    const cookies = await downloadsApi.cookies.getAll(storeId ? { url, storeId } : { url });
    return cookies.map((c) => `${c.name}=${c.value}`).join("; ");
  } catch (error) {
    return "";
  }
}

/** True when the address belongs to a site the user switched the integration off for. */
function siteIsExcluded(address, sites) {
  let host = "";
  try {
    host = new URL(address).hostname.replace(/^www./, "");
  } catch (error) {
    return false;
  }
  return (sites || []).some((site) => host === site || host.endsWith("." + site));
}

// ---- decide at the response, before the browser's download exists --------------------
//
// The response headers say "this is a file" (Content-Disposition: attachment, or a binary type)
// before the browser turns the response into a download item. The hand-off to the app starts
// here, so by the time downloads.onCreated fires the app already has the link. Firefox can
// block the response outright, so its download never starts at all; Chromium (MV3) cannot,
// and cancels the item the moment the app has answered.
const handledResponses = new Map(); // response url -> Promise of the app's answer

function headerOf(details, name) {
  const found = (details.responseHeaders || []).find((h) => h.name.toLowerCase() === name);
  return found ? found.value || "" : "";
}

const FILE_TYPE = /^application\/(octet-stream|zip|x-zip|x-7z|x-rar|vnd\.rar|gzip|x-gzip|x-tar|x-bzip2?|x-xz|vnd\.android\.package-archive|x-msdownload|x-msi|x-iso9660-image|x-bittorrent|x-apple-diskimage|x-debian-package|x-rpm|java-archive)/i;

// A file that answers a form (POST) has to be asked for the same way. The fields are kept for
// a moment, by address. null means "leave it to the browser": not a plain form, too big, or
// carrying a password or card, which are not for a queue file.
const postedUrls = new Map();
const formBodies = new Map(); // requestId -> urlencoded fields
const SECRET_FIELD = /pass|pwd|card|cvv|cvc|otp|secret/i;

downloadsApi.webRequest.onBeforeRequest.addListener(
  (details) => {
    const form = details.method === "POST" && details.requestBody && details.requestBody.formData;
    if (!form || Object.keys(form).some((name) => SECRET_FIELD.test(name))) return;
    const fields = new URLSearchParams();
    for (const [name, values] of Object.entries(form)) for (const value of values) fields.append(name, value);
    const text = fields.toString();
    if (text && text.length <= 65536) formBodies.set(details.requestId, text);
    setTimeout(() => formBodies.delete(details.requestId), 60000);
  },
  { urls: ["http://*/*", "https://*/*"], types: ["main_frame", "sub_frame"] },
  ["requestBody"]
);
// A multipart or JSON body cannot be rebuilt from its fields.
downloadsApi.webRequest.onSendHeaders.addListener(
  (details) => {
    if (details.method !== "POST") return;
    const type = (details.requestHeaders || []).find((h) => h.name.toLowerCase() === "content-type");
    if (!type || !/^application\/x-www-form-urlencoded/i.test(type.value || "")) formBodies.delete(details.requestId);
  },
  { urls: ["http://*/*", "https://*/*"], types: ["main_frame", "sub_frame"] },
  ["requestHeaders"]
);
// The server's own name for each file, by address; the final address is often only an id.
const serverNames = new Map();

// The same reading of the header as the apps: filename* beats filename, a quoted name keeps
// its ";", percent-encoding is decoded and UTF-8 read as Latin-1 is put back.
function dispositionName(details) {
  const header = headerOf(details, "content-disposition");
  const params = /;\s*([^=;\s]+)\s*=\s*(?:"((?:[^"\\]|\\.)*)"|([^;]*))/g;
  const found = {};
  for (const [, key, quoted, raw] of header.matchAll(params)) {
    found[key.toLowerCase()] = (quoted === undefined ? raw : quoted.replace(/\\(.)/g, "$1")).trim();
  }
  const decode = (text) => { try { return decodeURIComponent(text); } catch (error) { return ""; } };
  const extended = /^[^']*'[^']*'(.+)$/.exec(found["filename*"] || "");
  if (extended && decode(extended[1])) return decode(extended[1]);
  let name = found.filename || "";
  name = decode(name) || name;
  if (/[\u0080-\u00ff]/.test(name) && !/[^\u0000-\u00ff]/.test(name)) {
    try {
      name = new TextDecoder("utf-8", { fatal: true }).decode(Uint8Array.from(name, (c) => c.charCodeAt(0)));
    } catch (error) {}
  }
  return name.startsWith("=?") ? "" : name;
}

function isFileResponse(details) {
  const name = dispositionName(details);
  if (name) {
    serverNames.set(details.url, name);
    setTimeout(() => serverNames.delete(details.url), 10 * 60 * 1000);
  }
  if (details.method === "POST") {
    postedUrls.set(details.url, formBodies.get(details.requestId) || null);
    setTimeout(() => postedUrls.delete(details.url), 5 * 60 * 1000);
  }
  if (details.method !== "GET" || details.statusCode < 200 || details.statusCode > 299) return false;
  if (details.type !== "main_frame" && details.type !== "sub_frame") return false;
  if (/attachment/i.test(headerOf(details, "content-disposition"))) return true;
  return FILE_TYPE.test(headerOf(details, "content-type"));
}

// Alt held on the click: the user wants this one in the browser (content.js says so).
let bypassUntil = 0;
downloadsApi.runtime.onMessage.addListener((message) => {
  if (message.type === "bypass") bypassUntil = Date.now() + 8000;
});

// A tab opened only to start a download is left blank once the app has the file.
const freshTabs = new Set();
downloadsApi.tabs.onCreated.addListener((tab) => { if (tab.openerTabId !== undefined) freshTabs.add(tab.id); });
downloadsApi.tabs.onUpdated.addListener((tabId, change) => {
  if (change.url && change.url !== "about:blank") freshTabs.delete(tabId);
});
downloadsApi.tabs.onRemoved.addListener((tabId) => freshTabs.delete(tabId));

async function offerResponse(details) {
  if (Date.now() < bypassUntil) return { ok: false, reason: "excluded" };
  const { autoCapture, excludedSites } = await downloadsApi.storage.local.get(["autoCapture", "excludedSites"]);
  // Chromium names only the origin of the page; the tab still shows the page itself.
  let page = details.originUrl || details.documentUrl || "";
  if (!page && details.initiator && details.initiator !== "null") {
    const tab = await downloadsApi.tabs.get(details.tabId).catch(() => null);
    page = tab?.url?.startsWith(details.initiator + "/") ? tab.url : details.initiator + "/";
  }
  if (autoCapture === false || siteIsExcluded(page, excludedSites) || siteIsExcluded(details.url, excludedSites)) {
    return { ok: false, reason: "excluded" };
  }
  return sendToApp(details.url, {
    referer: page,
    fileName: dispositionName(details),
    cookies: await cookieHeaderFor(details.url, details),
    review: true,
  });
}

function offerOnce(details) {
  const answer = offerResponse(details);
  handledResponses.set(details.url, answer);
  setTimeout(() => { if (handledResponses.get(details.url) === answer) handledResponses.delete(details.url); }, 30000);
  return answer;
}

// Asked of the manifest, not the namespace: Chromium has `browser` too now, and refuses a
// blocking listener outright, which left no listener at all.
const canBlock = Boolean(downloadsApi.runtime.getManifest().permissions?.includes("webRequestBlocking"));
downloadsApi.webRequest.onHeadersReceived.addListener(
  (details) => {
    if (!isFileResponse(details)) return undefined;
    const answer = offerOnce(details);
    // Blocking: cancel the response once the app has taken it; otherwise let it through.
    if (!canBlock) return undefined;
    // With the app closed the response is not held: the download starts, is paused and asked about.
    return getConfig()
      .then((config) => isAppReachable(config.port))
      .then((up) => (up ? answer.then((r) => {
        if (!r.ok) return {};
        if (details.type === "main_frame" && freshTabs.delete(details.tabId)) downloadsApi.tabs.remove(details.tabId).catch(() => {});
        return { cancel: true };
      }) : {}));
  },
  { urls: ["http://*/*", "https://*/*"] },
  canBlock ? ["responseHeaders", "blocking"] : ["responseHeaders"]
);

// The browser's download bubble is hidden while a download is being handed over, so the
// copy that is about to be cancelled never flashes up. (Chromium only; needs "downloads.ui".)
// Shown again when nothing is in flight, and on every worker start in case it was cut short.
let handing = 0;
function browserDownloadUi(enabled) {
  try { Promise.resolve(downloadsApi.downloads.setUiOptions?.({ enabled })).catch(() => {}); } catch (error) {}
}
browserDownloadUi(true);
async function whileHidingBrowserUi(work) {
  handing++;
  browserDownloadUi(false);
  try {
    return await work();
  } finally {
    setTimeout(() => { if (--handing === 0) browserDownloadUi(true); }, 1500);
  }
}

downloadsApi.downloads.onCreated.addListener(async (item) => {
  const url = item.finalUrl || item.url || "";
  // blob:, data: and file: exist only inside this browser; the app cannot fetch them.
  if (item.byExtensionId || !/^https?:/i.test(url)) return;
  // An old entry being replayed or restored, not a download starting now.
  if (Date.now() - Date.parse(item.startTime) > 10000) return;
  // Hold the browser's copy at once, as AB Download Manager does: otherwise a small file
  // finishes while the app is still answering and gets saved twice, or not handed over.
  // Everything below that decides "not ours" must let it go again.
  // Not in Firefox, where pausing throws the transfer away; it has already taken the file at
  // the response anyway.
  const hold = canBlock ? Promise.resolve() : downloadsApi.downloads.pause(item.id).catch(() => {});
  return whileHidingBrowserUi(() => handOver(item, url, hold));
});

async function handOver(item, url, hold) {
  const release = async () => {
    await hold;
    if (!canBlock) await letGo(item.id);
  };
  const { autoCapture, excludedSites } = await downloadsApi.storage.local.get(["autoCapture", "excludedSites"]);
  if (autoCapture === false || siteIsExcluded(item.referrer, excludedSites) || siteIsExcluded(url, excludedSites)) {
    return release();
  }
  const postData = postedUrls.has(url) ? postedUrls.get(url) : "";
  if (Date.now() < bypassUntil || postData === null) return release();
  // Already offered at the response (above): wait for that answer instead of asking twice.
  const earlier = handledResponses.get(url) || handledResponses.get(item.url);
  handledResponses.delete(url);
  handledResponses.delete(item.url);
  const result = earlier
    ? await earlier
    : await sendToApp(url, {
        referer: item.referrer || "",
        fileName: browserName(item),
        cookies: await cookieHeaderFor(url, { incognito: item.incognito, cookieStoreId: item.cookieStoreId }),
        review: true, // shown in the Add Download window; the browser's copy is cancelled once it is up
        postData,
      });
  // App closed: the download stays paused and the user is asked, instead of the browser taking it.
  if (!result.ok && result.reason === "app not running") return askToOpenApp(item.id, postData);
  if (!result.ok) return release(); // refused: the browser carries on as usual
  await hold;
  await dropBrowserCopy(item.id);
}

// The server's name for the file, else the browser's.
function browserName(item) {
  const name = serverNames.get(item.finalUrl || item.url) || (item.filename || "").split(/[\\/]/).pop();
  // "something.bin" is the browser saying it does not know; the app asks the server instead.
  return /\.(bin|part|crdownload)$/i.test(name) ? "" : name;
}

// ---- the app is closed and would not start ---------------------------------------------

const asking = new Map(); // popup window id -> download id

/** The browser takes the download after all. */
async function letGo(id) {
  try {
    const [item] = await downloadsApi.downloads.search({ id });
    if (!item || item.state === "complete") return;
    if (!canBlock || (item.paused && item.canResume)) return await downloadsApi.downloads.resume(id);
    if (item.state === "in_progress") return;
    // Firefox could not keep it: start it again as the extension, which is not captured.
    const body = await heldForm(id);
    const filename = browserName(item);
    await downloadsApi.downloads.download(body
      ? { url: item.url, method: "POST", body, headers: [{ name: "Content-Type", value: "application/x-www-form-urlencoded" }], ...(filename && { filename }) }
      : { url: item.url, ...(filename && { filename }) });
    await downloadsApi.downloads.erase({ id });
  } catch (error) {}
}

const heldForm = async (id) => (await downloadsApi.storage.session.get("form" + id))["form" + id] || "";

async function askToOpenApp(id, postData) {
  if (postData) await downloadsApi.storage.session.set({ ["form" + id]: postData });
  // Stops the browser's copy while the question is open.
  try { await downloadsApi.downloads.pause(id); } catch (error) {}
  const win = await downloadsApi.windows.create({ url: `offline.html#${id}`, type: "popup", width: 420, height: 240 });
  asking.set(win.id, id);
}

// Closed without an answer: the download carries on in the browser rather than sit paused.
downloadsApi.windows.onRemoved.addListener((windowId) => {
  const id = asking.get(windowId);
  asking.delete(windowId);
  if (id !== undefined) letGo(id);
});

async function retryHandOver(id) {
  const [item] = await downloadsApi.downloads.search({ id });
  if (!item) return { ok: true };
  const url = item.finalUrl || item.url;
  const config = await getConfig();
  if (!(await isAppReachable(config.port))) return { ok: false };
  const result = await sendToApp(url, {
    referer: item.referrer || "",
    fileName: browserName(item),
    cookies: await cookieHeaderFor(url, { incognito: item.incognito, cookieStoreId: item.cookieStoreId }),
    review: true,
    postData: await heldForm(id),
  });
  if (result.ok) {
    forget(id);
    await dropBrowserCopy(id);
  }
  return result;
}

function forget(id) {
  for (const [windowId, held] of asking) if (held === id) asking.delete(windowId);
}

downloadsApi.runtime.onMessage.addListener((message, sender, sendResponse) => {
  if (message.type === "retry-download") {
    retryHandOver(message.id).then(sendResponse);
    return true;
  }
  if (message.type === "keep-in-browser") {
    forget(message.id);
    letGo(message.id).then(() => sendResponse({ ok: true }));
    return true;
  }
  return false;
});

// Removes the browser's own copy so only the app's remains: cancelled, any file it already
// finished deleted, and the entry erased - each step on its own, so one failing (a small
// file that completed before the cancel) cannot leave a "Canceled" row or a duplicate file.
const handedOver = new Set();
async function dropBrowserCopy(id) {
  handedOver.add(id);
  try { await downloadsApi.downloads.cancel(id); } catch (error) {}
  try {
    const [found] = await downloadsApi.downloads.search({ id });
    if (found && found.state === "complete" && found.exists) await downloadsApi.downloads.removeFile(id);
  } catch (error) {}
  try { await downloadsApi.downloads.erase({ id }); } catch (error) {}
}
// The cancel can land after the first erase; once the item settles, erase it again.
downloadsApi.downloads.onChanged.addListener((delta) => {
  if (handedOver.has(delta.id) && delta.state && delta.state.current !== "in_progress") {
    handedOver.delete(delta.id);
    downloadsApi.downloads.erase({ id: delta.id }).catch(() => {});
  }
});

// ---- right-click "Download with ODM" ------------------------------------------------
//
// On a link, an image, a video or audio element, or selected text containing a link.
// Sent whatever the "catch every download" switch says: choosing it is the user asking.
const menuApi = typeof browser !== "undefined" ? browser : chrome;
const menus = menuApi.menus || menuApi.contextMenus;

menuApi.runtime.onInstalled.addListener(async () => {
  await menus.removeAll();
  menus.create({
    id: "dlm-download",
    title: "Download with ODM",
    contexts: ["link", "image", "video", "audio"],
  });
  menus.create({
    id: "dlm-download-selection",
    title: "Download selected links with ODM",
    contexts: ["selection"],
  });
});

function firstLinkIn(text) {
  const match = (text || "").match(/(magnet:\?\S+|https?:\/\/\S+)/i);
  return match ? match[1] : "";
}

menus.onClicked.addListener(async (info, tab) => {
  let urls = [];
  if (info.menuItemId === "dlm-download-selection") {
    // Every link in the selection, read from the page; the selected text alone has none.
    try {
      urls = (await menuApi.tabs.sendMessage(tab.id, { type: "selected-links" }, { frameId: info.frameId || 0 })) || [];
    } catch (error) {}
    if (!urls.length) urls = [firstLinkIn(info.selectionText)].filter(Boolean);
  } else {
    urls = [info.linkUrl || info.srcUrl || ""].filter(Boolean);
  }
  if (!urls.length) return;
  // Several arrive at the app one after another and gather in its link grabber.
  let result = { ok: true };
  for (const url of urls) {
    const sent = await sendToApp(url, {
      referer: info.pageUrl || "",
      review: true, // chosen from the menu: show the Add Download window
      cookies: /^https?:/i.test(url) ? await cookieHeaderFor(url, { tabId: tab?.id, cookieStoreId: tab?.cookieStoreId, incognito: tab?.incognito }) : "",
    });
    if (!sent.ok) { result = sent; break; }
  }
  const text = result.ok
    ? urls.length > 1 ? `Sent ${urls.length} links to ODM` : "Sent to ODM"
    : "ODM: " + (result.reason || "not connected");
  if (tab && tab.id !== undefined) {
    menuApi.tabs.sendMessage(tab.id, { type: "dlm-toast", text }).catch(() => {});
  }
});

// Pairs as soon as the extension is installed or the browser starts, if the app is up.
async function pairIfNeeded() {
  const config = await getConfig();
  if (!config.token) await pairWithApp(config.port);
}
(typeof browser !== "undefined" ? browser : chrome).runtime.onInstalled.addListener(pairIfNeeded);
(typeof browser !== "undefined" ? browser : chrome).runtime.onStartup.addListener(pairIfNeeded);

// ---- media on the page, AB Download Manager-style ----------------------------------
//
// Watches the page's own responses for video, audio and streaming playlists (HLS .m3u8,
// DASH .mpd) and lists them per tab, with a count on the toolbar icon. The popup offers
// each one to the app. It reads only response headers the browser already received - no
// extra requests, nothing sent anywhere until the user picks an item. YouTube's internal
// segments are skipped: the button on the player handles YouTube properly.
const mediaApi = typeof browser !== "undefined" ? browser : chrome;
const tabMedia = new Map(); // tabId -> [{ url, kind, size }]
// The worker is stopped after ~30s idle and its memory goes with it, so the list is mirrored
// into session storage (cleared when the browser closes) and reloaded on wake-up.
const mediaStore = mediaApi.storage.session;
const mediaReady = (mediaStore ? mediaStore.get("media") : Promise.resolve({}))
  .then((stored) => {
    for (const [id, list] of Object.entries((stored && stored.media) || {})) {
      if (!tabMedia.has(Number(id))) tabMedia.set(Number(id), list);
    }
  })
  .catch(() => {});
function saveMedia() {
  try {
    const done = mediaStore && mediaStore.set({ media: Object.fromEntries(tabMedia) });
    if (done && done.catch) done.catch(() => {});
  } catch (error) {}
}
const MEDIA_TYPE = /^(video|audio)\/|mpegurl|dash\+xml/i;
const MEDIA_PATH = /\.(m3u8|mpd|mp4|m4v|webm|mkv|mov|mp3|m4a|aac|flac|ogg|oga|opus|wav)$/i;
const STREAM = /mpegurl|dash\+xml|\.m3u8$|\.mpd$/i;

function responseHeader(details, name) {
  const found = (details.responseHeaders || []).find((h) => h.name.toLowerCase() === name);
  return found ? found.value || "" : "";
}

function updateBadge(tabId) {
  const count = (tabMedia.get(tabId) || []).length;
  mediaApi.action.setBadgeText({ tabId, text: count ? String(count) : "" }).catch?.(() => {});
  mediaApi.action.setBadgeBackgroundColor({ tabId, color: "#C6F135" }).catch?.(() => {});
}

mediaApi.webRequest.onResponseStarted.addListener(
  async (details) => {
    await mediaReady;
    if (details.tabId < 0 || !/^https?:/i.test(details.url)) return;
    let url;
    try {
      url = new URL(details.url);
    } catch (error) {
      return;
    }
    if (url.hostname.endsWith("googlevideo.com")) return;
    const type = responseHeader(details, "content-type");
    if (!MEDIA_TYPE.test(type) && !MEDIA_PATH.test(url.pathname)) return;
    const stream = STREAM.test(type) || STREAM.test(url.pathname);
    // A byte range names the whole file's size after the slash; prefer that.
    const range = responseHeader(details, "content-range").split("/")[1];
    const size = Number(range) || Number(responseHeader(details, "content-length")) || 0;
    // Tiny files are previews, beeps and ad blips rather than the thing being watched.
    if (!stream && size > 0 && size < 512 * 1024) return;
    const list = tabMedia.get(details.tabId) || [];
    if (list.some((m) => m.url === details.url)) return;
    // A single quality of a playlist already listed through its master is not a new video.
    if (list.some((m) => (m.children || []).includes(details.url))) return;
    const kind = stream ? "Stream" : /^audio\//i.test(type) || /\.(mp3|m4a|aac|flac|ogg|oga|opus|wav)$/i.test(url.pathname) ? "Audio" : "Video";
    const item = { url: details.url, kind, size, page: details.documentUrl || details.initiator || "" };
    list.push(item);
    tabMedia.set(details.tabId, list.slice(-50));
    saveMedia();
    updateBadge(details.tabId);
    if (kind === "Stream" && /mpegurl|\.m3u8$/i.test(type + " " + url.pathname)) readQualities(details.tabId, item);
  },
  { urls: ["<all_urls>"], types: ["media", "xmlhttprequest", "other"] },
  ["responseHeaders"]
);

/**
 * Reads an HLS master playlist for its qualities, best first, and drops the single-quality
 * playlists it names from the list: one row per video, downloaded at the best quality.
 */
async function readQualities(tabId, item) {
  let text = "";
  try {
    const response = await fetch(item.url, { credentials: "include", cache: "force-cache" });
    if (!response.ok) return;
    text = (await response.text()).slice(0, 512 * 1024);
  } catch (error) {
    return;
  }
  if (!text.startsWith("#EXTM3U") || !text.includes("#EXT-X-STREAM-INF")) return;
  const lines = text.split(/\r?\n/).map((l) => l.trim());
  const variants = [];
  lines.forEach((line, i) => {
    if (!line.startsWith("#EXT-X-STREAM-INF:")) return;
    const next = lines.slice(i + 1).find((l) => l && !l.startsWith("#"));
    if (!next) return;
    const height = Number((/RESOLUTION=\d+x(\d+)/.exec(line) || [])[1]) || 0;
    const bandwidth = Number((/(?:^|[:,])BANDWIDTH=(\d+)/.exec(line) || [])[1]) || 0;
    let url = next;
    try { url = new URL(next, item.url).href; } catch (error) {}
    variants.push({ url, height, bandwidth });
  });
  variants.sort((a, b) => b.height - a.height || b.bandwidth - a.bandwidth);
  item.variants = variants.map(({ height, bandwidth }) => ({ height, bandwidth }));
  item.children = variants.map((v) => v.url);
  item.height = variants.length ? variants[0].height : 0;
  const list = (tabMedia.get(tabId) || []).filter((m) => m === item || !item.children.includes(m.url));
  tabMedia.set(tabId, list);
  saveMedia();
  updateBadge(tabId);
}

mediaApi.tabs.onUpdated.addListener((tabId, change) => {
  // A new page in the tab: what the last one played no longer applies.
  if (change.status === "loading" && change.url) {
    mediaReady.then(() => {
      tabMedia.delete(tabId);
      saveMedia();
      updateBadge(tabId);
    });
  }
});
mediaApi.tabs.onRemoved.addListener((tabId) => mediaReady.then(() => { tabMedia.delete(tabId); saveMedia(); }));

mediaApi.runtime.onMessage.addListener((message, sender, sendResponse) => {
  if (message && message.type === "page-media") {
    mediaReady.then(() => sendResponse(tabMedia.get(message.tabId) || []));
    return true;
  }
  return false;
});
