// One screen at a time, moved by the steps or by tapping the phone. Without this script every screen shows, in order.
const screens = [...document.querySelectorAll(".screens figure")];
const steps = [...document.querySelectorAll("[data-step]")];
const caption = document.getElementById("caption");

function show(id, focus) {
	for (const figure of screens) figure.hidden = figure.id !== id;
	for (const step of steps) {
		if (step.dataset.step === id) step.setAttribute("aria-current", "step");
		else step.removeAttribute("aria-current");
	}
	const figure = document.getElementById(id);
	caption.textContent = figure.querySelector("figcaption").textContent;
	if (focus) figure.querySelector("[data-to]").focus({ preventScroll: true });
}

document.body.classList.add("live");
document.querySelector(".tour").hidden = false;
caption.hidden = false;
for (const step of steps) step.addEventListener("click", () => show(step.dataset.step));
for (const spot of document.querySelectorAll("[data-to]")) {
	spot.hidden = false;
	spot.addEventListener("click", (event) => show(spot.dataset.to, event.detail === 0));
}
show(screens[0].id);

const copy = document.getElementById("copy");
copy.hidden = !navigator.clipboard;
copy.addEventListener("click", async () => {
	await navigator.clipboard.writeText(document.getElementById("address").textContent);
	copy.textContent = "Copied";
	setTimeout(() => { copy.textContent = "Copy"; }, 2000);
});
