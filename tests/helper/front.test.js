// The front screen: what the app chose goes into the user's own settings (dconf).
const test = require('node:test'), assert = require('node:assert/strict');
const { Phone, eachShell } = require('./harness.js');

const VIEW = '/desktop/lipstick-jolla-home/aux_display_view', OURS = '/apps/lights-cover', PAGE = '"/usr/share/callback-lights/front-abc123/Main.qml"';
const as = s => 'user: dconf ' + s;
const START = 'systemctl start callback-lights-keys callback-lights-cable', STOP = 'systemctl stop callback-lights-keys callback-lights-cable';
const RPM = ["rpm -q --qf '%{VERSION}' lipstick-jolla-home-qt5", "rpm -q --qf '%{VERSION}' feature-commodore-shimmer"];
const chosen = 'id=5\nview=on\nsignal=on\napps=a.b;c.d\nnames=on\nmessage=off\nquiet=22-7\nplace=Bern|46.9|7.4\nplaces=Bern|46.9|7.4;Oslo|59.9|10.7|F\n';

eachShell('front', shell => {
  function phone(t, front = chosen, { home = '1.28.54', shimmer = '1.1.37' } = {}) {
    const p = new Phone(t, shell); p.told('helper', '9.9.9'); p.save('front', front);
    p.answer(RPM[0].replace(/'/g, ''), { out: home }); p.answer(RPM[1].replace(/'/g, ''), { out: shimmer });
    return p;
  }
  const shown = p => ({ view: p.setting(VIEW) && p.setting(VIEW).replace(p.root, ''), before: p.setting(OURS + '/before') });
  const failing = (p, words) => p.answer('dconf ' + words, { code: 1 });

  test('on: the settings, the small programs and then the page', async t => {
    const p = phone(t), r = await p.call('front; echo "$? $shown $asks"');
    assert.deepEqual(r.calls, [...RPM, as(`load ${OURS}/`), START, as('read ' + VIEW), as(`reset ${OURS}/before`),
      as(`reset ${OURS}/alive`), as(`write ${VIEW} '${PAGE}'`)]);
    assert.equal(p.setting(OURS + '/'), '[/]\nsignal="on"\napps="a.b;c.d"\nnames="on"\nmessage="off"\nquiet="22-7"\nplace="Bern|46.9|7.4"\nplaces="Bern|46.9|7.4;Oslo|59.9|10.7|F"');
    assert.deepEqual(shown(p), { view: PAGE, before: null });
    assert.deepEqual([r.moved, r.out], [['front=on 5'], '0 yes 0\n']);
  });
  test("the user's settings are reached as that user", async t => {
    const r = await new Phone(t, shell).call('conf read /a');
    assert.deepEqual(r.runuser, ['runuser -u defaultuser -- env HOME=/home/defaultuser XDG_RUNTIME_DIR=/run/user/100000 DBUS_SESSION_BUS_ADDRESS=unix:path=/run/user/100000/dbus/user_bus_socket dconf read /a']);
  });
  test("on: the owner's own page is kept", async t => {
    const p = phone(t); p.dconf(VIEW, "'/home/me/Mine.qml'"); await p.call('front');
    assert.deepEqual(shown(p), { view: PAGE, before: "'/home/me/Mine.qml'" });
  });
  test("on: the phone's usual page is not kept", async t => {
    const p = phone(t); p.dconf(VIEW, "'x.qml'"); p.dconf(VIEW + '.default', "'x.qml'"); p.dconf(OURS + '/before', "'old'"); await p.call('front');
    assert.deepEqual(shown(p), { view: PAGE, before: null });
  });
  test('on: a page of an older version is replaced, and what was kept stays', async t => {
    const p = phone(t); p.dconf(VIEW, "'/usr/share/callback-lights/front-old/Main.qml'"); p.dconf(OURS + '/before', "'mine'"); await p.call('front');
    assert.deepEqual(shown(p), { view: PAGE, before: "'mine'" });
  });
  test('on again: the page is not asked again whether it lives', async t => {
    const p = phone(t); p.dconf(OURS + '/alive', "'yes'");
    assert.equal((await p.call('shown=yes asks=; front; echo "[$asks]"')).out, '[]\n');
    assert.equal(p.setting(OURS + '/alive'), "'yes'");
  });
  for (const words of [`load ${OURS}/`, `reset ${OURS}/before`, `reset ${OURS}/alive`, `write ${VIEW}`]) {
    test(`on: tried again later when this fails: ${words}`, async t => {
      const p = phone(t); failing(p, words); const r = await p.call('shown=; front; echo "$? [$shown]"');
      assert.deepEqual([r.moved, r.out], [[], '1 []\n']);
    });
  }
  test('on: tried again later when the page there cannot be kept', async t => {
    const p = phone(t); p.dconf(VIEW, "'mine'"); failing(p, `write ${OURS}/before`);
    assert.deepEqual((await p.call('front; echo $?')).out, '1\n'); assert.equal(shown(p).view, "'mine'");
  });

  test("off: the phone's own page", async t => {
    const p = phone(t, 'id=6\nview=off\n'); p.dconf(VIEW, PAGE); const r = await p.call('shown=yes; front; echo "$? [$shown]"');
    assert.deepEqual(r.calls, [as('read ' + VIEW), as(`read ${OURS}/before`), as('reset ' + VIEW), STOP]);
    assert.deepEqual([r.moved, r.out, shown(p).view], [['front=off 6'], '0 []\n', null]);
  });
  test("off: the owner's own page", async t => {
    const p = phone(t, 'id=6\nview=off\n'); p.dconf(VIEW, PAGE); p.dconf(OURS + '/before', "'mine'"); await p.call('front');
    assert.equal(shown(p).view, "'mine'");
  });
  test('off: a page that is not ours stays', async t => {
    const p = phone(t, 'id=6\nview=off\n'); p.dconf(VIEW, "'mine'"); const r = await p.call('front');
    assert.deepEqual([r.calls, r.moved], [[as('read ' + VIEW), STOP], ['front=off 6']]);
  });
  test('nothing chosen yet is off', async t => {
    const p = phone(t); p.remove(p.files + '/front'); assert.deepEqual((await p.call('front')).moved, ['front=off ']);
  });
  test('off: tried again later when it fails', async t => {
    const p = phone(t, 'id=6\nview=off\n'); p.dconf(VIEW, PAGE); failing(p, 'reset ' + VIEW);
    const r = await p.call('front; echo $?'); assert.deepEqual([r.moved, r.out], [[], '1\n']);
  });

  test('a choice that failed stays off', async t => {
    const p = phone(t); p.told('front', 'failed 5'); const r = await p.call('front; echo "$? [$shown]"');
    assert.deepEqual([r.calls, r.moved, r.out], [[...RPM, as('read ' + VIEW), STOP], [], '0 []\n']);
  });
  test('a new choice after one that failed is tried', async t => {
    const p = phone(t); p.told('front', 'failed 4'); assert.deepEqual((await p.call('front')).moved, ['front=on 5']);
  });
  for (const versions of [{ home: '1.28.53' }, { home: '1.9.99' }, { shimmer: '1.1.36' }]) {
    test(`the phone needs an update first: ${JSON.stringify(versions)}`, async t => {
      const p = phone(t, chosen, versions); p.dconf(VIEW, PAGE); const r = await p.call('front; echo "$? [$shown]"');
      assert.deepEqual([r.moved, r.out, shown(p).view, r.calls.at(-1)], [['front=old 5'], '0 []\n', null, STOP]);
    });
  }
  test('versions: looked up once, and one not known is tried', async t => {
    const p = phone(t, chosen, { home: '1.28.100', shimmer: '1.2' });
    const r = await p.call('old; echo $?; old; echo $?'); assert.deepEqual([r.out, r.calls], ['1\n1\n', RPM]);
    const q = new Phone(t, shell); q.answer('rpm', { out: 'package is not installed', code: 1 });
    assert.equal((await q.call('old; echo $?')).out, '1\n');
  });

  test('choice: one line, without quotes, backslashes and control characters', async t => {
    const p = phone(t, 'place=a"b\\c\td\nplace=second\nplaces=x=y\nnames=' + 'n'.repeat(5000) + '\n');
    assert.equal((await p.call('choice place; echo; choice places; echo; choice id; echo; choice names')).out, 'abcd\nx=y\n\n' + 'n'.repeat(4000));
  });
  test('show: only digits, and only while the page is there', async t => {
    const p = phone(t); p.save('show', '17 x"9\n');
    assert.deepEqual((await p.call('shown=; show')).calls, []);
    assert.deepEqual((await p.call('shown=yes; show')).calls, [as(`write ${OURS}/show '"179"'`)]);
  });
});
