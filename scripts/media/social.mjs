// Renders docs/social-preview.png (1280 x 640) and the site's touch icon from the pictures in docs/screens.
//     npm ci && node scripts/media/social.mjs        (CHROME=/path/to/chrome to choose the browser)
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath, pathToFileURL } from "node:url";
import puppeteer from "puppeteer-core";

const root = path.resolve(path.dirname(fileURLToPath(import.meta.url)), "../..");
const chrome = [process.env.CHROME, "/usr/bin/google-chrome", "/usr/bin/chromium"].find((c) => c && fs.existsSync(c));
const browser = await puppeteer.launch({ executablePath: chrome, headless: true, args: ["--no-sandbox", "--allow-file-access-from-files"] });
try {
  const page = await browser.newPage();
  await page.setViewport({ width: 1280, height: 640 });
  await page.goto(pathToFileURL(path.join(root, "scripts/media/social.html")).href, { waitUntil: "load" });
  await page.screenshot({ path: path.join(root, "docs/social-preview.png") });
  await page.setViewport({ width: 180, height: 180 });
  const logo = fs.readFileSync(path.join(root, "assets/logo.svg"), "utf8");
  await page.setContent(`<body style="margin:0;background:#6b0f3c">${logo}`);
  await page.screenshot({ path: path.join(root, "site/apple-touch-icon.png") });
} finally {
  await browser.close();
}
