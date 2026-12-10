# SmartPrint Office Print Management

A local React prototype for managing office print requests, printer availability, users, and print activity. Application data is stored in this browser's LocalStorage; no database or cloud service is used. Uploaded PDFs are selected locally for the demo and are not sent to a printer.

## Run locally

From the repository folder in PowerShell:

```powershell
cd web
npm install
npm run dev
```

Open the printed local URL, normally `http://127.0.0.1:5173`, in Microsoft Edge. To start the local Vite server and open Edge automatically on Windows, run `web\run-edge.bat` from File Explorer or PowerShell.

## Open directly in Edge

Run `npm run build` once, then double-click `index.html` in this folder. It opens the self-contained `dist/index.html` build and does not require a development server. Rebuild after source changes to refresh the direct-open version.

## Verify a production build

```powershell
cd web
npm run build
```

Use Settings > Reset Demo Data to restore the sample workspace in this browser.

## Deploy with Vercel

Import the GitHub repository into Vercel and set **Root Directory** to `web`. The existing `vercel.json` uses `npm run build` and publishes `dist`. This frontend stores application data in browser LocalStorage and has no MySQL or backend requirement.
