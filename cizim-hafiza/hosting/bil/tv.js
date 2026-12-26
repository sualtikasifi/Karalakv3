// Somebody coming from a KaralakTV video (/b/ID?ref=tv…) knows the show's detective, not the dog: he takes the dog's place on top of the
// card. A file of its own, so it does not wait for bil.js to load Firebase (the page's Content-Security-Policy allows no inline script).
if (/[?&]ref=tv/i.test(location.search)) {
  const hero = document.querySelector(".hero"), dog = hero.src;
  hero.onerror = () => { hero.onerror = null; hero.style.width = ""; hero.src = dog; };
  hero.style.width = "88px"; // his head is taller than the dog's picture: the answer box stays on an iPhone's first screen
  hero.src = "/tv/head.svg";
}
