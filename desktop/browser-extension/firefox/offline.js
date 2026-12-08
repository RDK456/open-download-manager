const api = typeof browser !== "undefined" ? browser : chrome;
const id = Number(location.hash.slice(1));

document.getElementById("browser").addEventListener("click", async () => {
  await api.runtime.sendMessage({ type: "keep-in-browser", id });
  window.close();
});

// Hands the download over as soon as the app answers, however it was started.
async function retry() {
  const result = await api.runtime.sendMessage({ type: "retry-download", id }).catch(() => null);
  if (result && result.ok) window.close();
  else setTimeout(retry, 1500);
}
setTimeout(retry, 1500);
