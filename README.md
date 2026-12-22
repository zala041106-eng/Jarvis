# JARVIS Offline Voice Assistant PWA

GitHub Pages par host kari shakay evi 100% offline-ready PWA (Progressive Web App).

## Files in this ZIP
- `index.html` — Arc Reactor HUD, Voice input (Web Speech API), Local Notes, Tasks, Timer, Calculator, ane Optional Local Python Backend URL support.
- `manifest.json` — Phone/PC par App tarike install karva mate.
- `sw.js` — Service Worker je app ne offline cache kare che.
- `icon.svg` — App icon.

## GitHub Pages par Upload Karvani Rit
1. GitHub par ek navi public repository banavo (e.g., `jarvis-pwa`).
2. Aa ZIP unzip karine **4 files (`index.html`, `manifest.json`, `sw.js`, `icon.svg`)** repository na root ma upload karo.
3. **Settings → Pages** ma jao.
4. Branch ma **`main`** select karine **Save** par click karo.
5. 1-2 minute ma tamne `https://<tamaro-username>.github.io/jarvis-pwa/` link malshe.
6. Mobile/PC Chrome ma e link kholo ane **Install App / Add to Home Screen** par click karo.

## Offline Commands
- `time` / `date`
- `note <tamaro note>` / `list notes`
- `task <tamaru kaam>` / `list tasks`
- `calc 25*4`
- `timer 5` (5 minutes timer)
- `clear chat`
- `help`
