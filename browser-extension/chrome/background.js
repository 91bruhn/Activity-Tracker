// Activity-Tracker: meldet den aktiven Tab an die lokale App (http://127.0.0.1:5612).
// Diese Datei ist in chrome/ und firefox/ identisch; ein Test im Java-Projekt prüft das.

const ENDPOINT = "http://127.0.0.1:5612/api/v1/tab";
const HEARTBEAT_MINUTES = 0.5; // Minimum für chrome.alarms

function browserName() {
  const ua = navigator.userAgent;
  if (ua.includes("Firefox/")) return "firefox";
  if (ua.includes("Edg/")) return "msedge";
  return "chrome";
}

let lastSent = "";
let lastSentAt = 0;

async function reportActiveTab(force) {
  let tab;
  try {
    const win = await chrome.windows.getLastFocused({ populate: false });
    if (!win || !win.focused) return; // Browser ist nicht im Vordergrund
    [tab] = await chrome.tabs.query({ active: true, windowId: win.id });
  } catch (e) {
    return;
  }
  if (!tab || tab.incognito) return; // private Fenster werden nie gemeldet

  const url = tab.url || tab.pendingUrl || "";
  const title = tab.title || "";
  const key = url + "\n" + title;
  const now = Date.now();
  // Gleiches nur alle 20 s erneut senden, Änderungen sofort.
  if (!force && key === lastSent && now - lastSentAt < 20000) return;

  const body = new URLSearchParams({ browser: browserName(), url, title });
  try {
    await fetch(ENDPOINT, { method: "POST", body });
    lastSent = key;
    lastSentAt = now;
  } catch (e) {
    // App läuft nicht: still ignorieren, beim nächsten Ereignis neu versuchen.
  }
}

chrome.tabs.onActivated.addListener(() => reportActiveTab(false));
chrome.tabs.onUpdated.addListener((tabId, change, tab) => {
  if (tab.active && (change.url || change.title || change.status === "complete")) reportActiveTab(false);
});
chrome.windows.onFocusChanged.addListener(() => reportActiveTab(false));

chrome.alarms.create("heartbeat", { periodInMinutes: HEARTBEAT_MINUTES });
chrome.alarms.onAlarm.addListener((alarm) => {
  if (alarm.name === "heartbeat") reportActiveTab(true);
});

chrome.runtime.onStartup.addListener(() => reportActiveTab(true));
chrome.runtime.onInstalled.addListener(() => reportActiveTab(true));
