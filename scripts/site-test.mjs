// Goes through the built demo in headless Chrome like a visitor: every step, the phone, the keyboard, without
// JavaScript. Light, dark and phone width, with axe-core on every screen. Pictures go to $SMOKE_OUT when set.
//     python3 site/build.py _site && node scripts/site-test.mjs _site
import fs from "node:fs";
import http from "node:http";
import path from "node:path";
import { createRequire } from "node:module";
import puppeteer from "puppeteer-core";

const dir = path.resolve(process.argv[2] || "_site");
const base = "/pipepipe-ttrss/";
const out = process.env.SMOKE_OUT;
const axe = fs.readFileSync(createRequire(import.meta.url).resolve("axe-core/axe.min.js"), "utf8");
const types = { ".html": "text/html", ".css": "text/css", ".js": "text/javascript", ".svg": "image/svg+xml",
	".png": "image/png", ".webp": "image/webp", ".txt": "text/plain", ".xml": "application/xml" };

const server = http.createServer((request, response) => {
	const url = request.url.split("?")[0];
	const asked = path.join(dir, url.slice(base.length) || "index.html");
	const found = url.startsWith(base) && asked.startsWith(dir) && fs.existsSync(asked);
	const file = found ? asked : path.join(dir, "404.html");
	response.writeHead(found ? 200 : 404, { "content-type": types[path.extname(file)] });
	response.end(fs.readFileSync(file));
});
await new Promise((done) => server.listen(0, "127.0.0.1", done));
const origin = `http://127.0.0.1:${server.address().port}`;

let failed = 0;
function check(what, ok, got) {
	console.log((ok ? "ok   " : "FAIL ") + what + (ok ? "" : `: got ${JSON.stringify(got)}`));
	if (!ok) failed++;
}

const chrome = [process.env.CHROME, "/usr/bin/google-chrome", "/usr/bin/chromium"].find((c) => c && fs.existsSync(c));
const browser = await puppeteer.launch({ executablePath: chrome, headless: true, args: ["--no-sandbox"] });
if (out) fs.mkdirSync(out, { recursive: true });

async function open(scheme, width) {
	const page = await browser.newPage();
	page.problems = [];
	page.on("pageerror", (error) => page.problems.push(error.message));
	page.on("requestfailed", (request) => page.problems.push(request.url()));
	page.on("response", (response) => { if (response.status() >= 400) page.problems.push(response.url()); });
	page.on("request", (request) => { if (!request.url().startsWith(origin)) page.problems.push(request.url()); });
	await page.setViewport({ width, height: 900, deviceScaleFactor: 2 });
	await page.emulateMediaFeatures([{ name: "prefers-color-scheme", value: scheme },
		{ name: "prefers-reduced-motion", value: "reduce" }]);
	page.shown = () => page.$$eval(".screens figure", (all) => all.filter((f) => f.offsetParent).map((f) => f.id).join());
	return page;
}

try {
	for (const [name, scheme, width] of [["light", "light", 1000], ["dark", "dark", 1000], ["phone", "light", 390]]) {
		const page = await open(scheme, width);
		await page.goto(origin + base);
		await page.evaluate(axe);
		const steps = await page.$$eval("[data-step]", (all) => all.map((step) => step.dataset.step));
		for (const step of steps) {
			await page.click(`[data-step=${step}]`);
			const loaded = await page.$eval(`#${step} img`, async (img) => { await img.decode(); return img.currentSrc; });
			check(`${name}: the step ${step} shows its screen`, await page.shown() === step && loaded.includes(`${step}-${scheme}`),
				[await page.shown(), loaded]);
			const { violations } = await page.evaluate(() => axe.run());
			check(`${name}: axe-core finds nothing on ${step}`, violations.length === 0,
				violations.map((v) => `${v.id}: ${v.nodes.slice(0, 3).map((n) => n.html.slice(0, 120)).join(" | ")}`));
		}
		await page.click("[data-step=subscriptions]");
		const wide = await page.evaluate(() => document.documentElement.scrollWidth - innerWidth);
		check(`${name}: nothing is wider than the screen`, wide <= 0, wide);
		if (out) await page.screenshot({ path: path.join(out, `${name}.png`), fullPage: true });
		check(`${name}: no script error, nothing missing, nothing asked from other sites`, page.problems.length === 0, page.problems);
		await page.close();
	}

	const page = await open("light", 1000);
	await page.goto(origin + base);
	for (const to of ["test", "subscriptions", "feed", "watched", "subscriptions", "channel", "subscriptions"]) {
		await page.click(`figure:not([hidden]) [data-to=${to}]`);
		check(`tapping the phone leads to ${to}`, await page.shown() === to, await page.shown());
	}
	await page.click("[data-step=settings]");
	await page.focus("figure:not([hidden]) [data-to]");
	await page.keyboard.press("Enter");
	await page.keyboard.press("Enter");
	check("so does the keyboard", await page.shown() === "subscriptions", await page.shown());
	const version = JSON.parse(fs.readFileSync(new URL("../packages/index.json", import.meta.url))).plugins[0].versionName;
	check("the version is the one PipePipe is offered", await page.$eval("#version", (e) => e.textContent) === version);

	const egg = () => page.$(".tv.on").then(Boolean);
	const number = await page.$("#version");
	for (let i = 0; i < 6; i++) await number.click();
	check("six taps on the version do nothing", !await egg());
	await new Promise((done) => setTimeout(done, 700));
	for (let i = 0; i < 7; i++) await number.click();
	check("seven switch the television on", await egg());
	check("it is left out for screen readers", await page.$eval(".tv", (e) => e.getAttribute("aria-hidden")) === "true");
	if (out) await page.screenshot({ path: path.join(out, "egg.png") });
	for (let i = 0; i < 7; i++) await page.click(".tv");
	check("zapping leaves nothing unread", (await page.$eval(".tv p", (e) => e.textContent)) === "Nothing left unseen.");
	await page.keyboard.press("Escape");
	check("Esc switches it off", await page.waitForFunction(() => !document.querySelector(".tv"), { timeout: 2000 })
		.then(() => true, () => false));
	check("and the demo is as before", await page.shown() === "subscriptions", await page.shown());

	const plain = await open("light", 1000);
	await plain.setJavaScriptEnabled(false);
	await plain.goto(origin + base);
	check("without JavaScript every screen shows", (await plain.$$("figure:not([hidden]) img")).length === 6);

	for (const file of ["robots.txt", "sitemap.xml", "llms.txt", ".well-known/security.txt", "social-preview.png", "apple-touch-icon.png"]) {
		const answer = await page.goto(origin + base + file);
		check(`${file} is there and filled in`, answer.status() === 200 && (file.endsWith(".png") || !(await answer.text()).includes("{{")));
	}
	await page.goto(origin + base + "missing");
	check("a wrong address gets a page with a way back", await page.$(`a[href="${base}"]`) !== null);
} finally {
	await browser.close();
	server.close();
}
console.log(failed ? `${failed} failed` : "all passed");
process.exit(failed ? 1 : 0);
