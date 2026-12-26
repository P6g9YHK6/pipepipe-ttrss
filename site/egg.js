// Seven quick taps on the version: the television of the logo fills the screen. A tap zaps to the next channel and
// one unread video is gone, until nothing is left unseen. Esc, Back or a few seconds alone switch it off.
{
	const COLOURS = ["#8a1450", "#ff6f00", "#ffa800", "#1a73e8", "#2b8a3e", "#e53935", "#5e35b1"];
	const SHOWS = ["The Cooking Pan", "8 Hours of Rain", "Restoring a Rusty Spoon", "Cat Meets Printer", "Train Window, Uncut", "How It's Unmade", "Tiny Tiny News"];
	const still = matchMedia("(prefers-reduced-motion: reduce)").matches;
	const version = document.getElementById("version");
	let taps = 0, last = 0;

	version.addEventListener("click", () => {
		const now = Date.now();
		taps = now - last < 500 ? taps + 1 : 1;
		last = now;
		if (taps === 7) { taps = 0; television(); }
	});

	function television() {
		const set = document.createElement("div");
		set.className = "tv";
		set.setAttribute("aria-hidden", "true");
		set.innerHTML = '<div class="tv-set"><i class="tv-left"></i><i class="tv-right"></i><canvas width="64" height="40"></canvas><p></p></div>';
		const canvas = set.querySelector("canvas"), draw = canvas.getContext("2d"), text = set.querySelector("p");
		let left = SHOWS.length, idle, noise;

		const snow = () => {
			for (let y = 0; y < 40; y++) for (let x = 0; x < 64; x++) {
				const grey = Math.random() * 200 | 0;
				draw.fillStyle = `rgb(${grey},${grey},${grey})`;
				draw.fillRect(x, y, 1, 1);
			}
		};
		const picture = () => {
			clearInterval(noise);
			draw.fillStyle = left ? COLOURS[left - 1] : "#6b0f3c";
			draw.fillRect(0, 0, 64, 40);
			// the feed symbol, fuller with every video seen
			draw.strokeStyle = draw.fillStyle = "#fff";
			draw.lineWidth = 4;
			draw.fillRect(20, 27, 5, 5);
			for (let wave = 1; wave <= 2; wave++) {
				if (left > 4 - 2 * wave + 2) continue;
				draw.beginPath();
				draw.arc(20, 32, 6 + wave * 7, -Math.PI / 2, 0);
				draw.stroke();
			}
			text.textContent = left ? `${SHOWS[left - 1]} · ${left} unread` : "Nothing left unseen.";
		};
		const zap = () => {
			clearTimeout(idle);
			idle = setTimeout(off, 6000);
			if (still) { picture(); return; }
			clearInterval(noise);
			text.textContent = "";
			snow();
			noise = setInterval(snow, 60);
			setTimeout(picture, 350);
		};
		const off = () => {
			clearTimeout(idle);
			clearInterval(noise);
			removeEventListener("keydown", key);
			removeEventListener("popstate", off);
			if (history.state === "tv") history.back();
			set.classList.remove("on");
			setTimeout(() => set.remove(), still ? 0 : 300);
		};
		const key = (event) => { if (event.key === "Escape") off(); };

		history.pushState("tv", "");
		addEventListener("keydown", key);
		addEventListener("popstate", off);
		set.addEventListener("click", () => { if (left) { left--; zap(); } else off(); });
		document.body.append(set);
		set.getBoundingClientRect(); // so that it fades in
		set.classList.add("on");
		zap();
	}
}
