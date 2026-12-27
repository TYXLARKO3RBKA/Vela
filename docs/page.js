'use strict';
const host = location.hostname;
const org = host.match(/^([a-z0-9-]+)\.github\.io$/i);
if (org) {
  for (const link of document.querySelectorAll('[data-release]')) {
    link.href = 'https://github.com/' + org[1] + '/Vela/releases/latest/download/' + link.dataset.release;
  }
}
const sky = document.querySelector('#sky');
const buttons = document.querySelectorAll('[data-sky]');
for (const button of buttons) {
  button.addEventListener('click', () => {
    for (const b of buttons) b.setAttribute('aria-pressed', String(b === button));
    sky.src = 'sky' + button.dataset.sky + '.png';
    sky.alt = button.dataset.description;
  });
}
