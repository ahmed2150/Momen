(function () {
  var log = document.querySelector('section[aria-label="سجل المحادثة"]');
  if (log) log.innerHTML = '';
  window.momenSay = function (text, mine) {
    if (!log) return;
    var row = document.createElement('div');
    row.className = 'flex ' + (mine ? 'justify-start' : 'justify-end');
    var box = document.createElement('div');
    box.className = 'max-w-[85%] rounded-lg border px-gutter-lg py-gutter-md font-body text-body-md text-on-surface ' +
      (mine ? 'bg-surface-container-highest border-outline-variant' : 'bg-surface-container border-primary');
    box.textContent = text;
    row.appendChild(box); log.appendChild(row); row.scrollIntoView();
  };
  var input = document.querySelector('input');
  function send(t) { if (t.trim()) Momen.command(t.trim()); }
  if (input) input.addEventListener('keydown', function (e) { if (e.key === 'Enter') { send(input.value); input.value = ''; } });
  document.addEventListener('click', function (e) {
    var el = e.target.closest('button, a[aria-current="page"]');
    if (!el) return;
    e.preventDefault(); e.stopImmediatePropagation();
    if (el.matches('a')) { if (log) Momen.listen(); }
    else if (el.getAttribute('aria-label') === 'إرسال الأمر') { send(input.value); input.value = ''; }
    else if (el.matches('.perm-switch')) Momen.settings(el.getAttribute('aria-describedby') === 'perm-1');
    else if (el.dataset.componentId === 'chip-action') send(el.textContent);
    else alert('الميزة دي لسه متفعلتش');
  }, true);
  var s = JSON.parse(Momen.stats());
  var map = { '4.2 / 8.0': s.ram, '64.3 / 128': s.disk, '64 / 128': s.disk, '82%': s.battery };
  var walk = document.createTreeWalker(document.body, NodeFilter.SHOW_TEXT), n;
  while ((n = walk.nextNode())) for (var k in map) n.nodeValue = n.nodeValue.split(k).join(map[k]);
})();
