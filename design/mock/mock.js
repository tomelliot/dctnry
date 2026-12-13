// Fills the non-design chrome (status bar, keyboard placeholder) so the mock-ups stay readable.
for (const s of document.querySelectorAll('.status')) s.innerHTML = '<span>9:41</span><span><i></i><i></i><i></i></span>';
for (const k of document.querySelectorAll('.kbd')) {
  const row = (keys, cls = '') => `<div class="r ${cls}">${keys.map(x => x[0] === '!' ? `<b class="w">${x.slice(1)}</b>` : x === ' ' ? '<b class="sp"></b>' : `<b>${x}</b>`).join('')}</div>`;
  k.innerHTML = row((k.dataset.sug || 'Haus|haben|halt').split('|'), 'sug') + row([...'qwertzuiopü']) + row([...'asdfghjklöä']) +
    row(['!⇧', ...'yxcvbnm', '!⌫']) + row(['!?123', ',', ' ', '.', '!↵']);
}
