// The former page comes back when the home screen keeps restarting, or ours does not come up.
const test = require('node:test'), assert = require('node:assert/strict'), fs = require('fs');
const { Phone, eachShell } = require('./harness.js');

const VIEW = '/desktop/lipstick-jolla-home/aux_display_view', ALIVE = '/apps/lights-cover/alive', PAGE = '"/usr/share/callback-lights/front-abc123/Main.qml"';
const as = s => 'user: ' + s, RESET = as('dconf reset ' + ALIVE), READ = as('dconf read ' + ALIVE);
const FAILED = [as('dconf read ' + VIEW), as('dconf read /apps/lights-cover/before'), as('dconf reset ' + VIEW), 'systemctl stop callback-lights-keys callback-lights-cable'];
const begin = s => as('systemctl --user --no-block start ' + s), FIND = 'pidof lipstick', DOWN = as('systemctl --user -q is-failed lipstick');
const owner = n => `stat -c %U /proc/${n}`;
const STATE = '; echo "$?|$shown|$home|$asks|$start1|$start2|$start3"';

eachShell('guard', shell => {
  function phone(t, pids = '42') {
    const p = new Phone(t, shell); p.told('helper', '9.9.9'); p.save('front', 'id=5\nview=on\n'); p.dconf(VIEW, PAGE);
    for (const n of pids.split(' ').filter(Boolean)) fs.mkdirSync(p.root + '/proc/' + n);
    p.answer('pidof', { out: pids + '\n' }); return p;
  }
  const none = 'shown=yes home= asks= start1= start2= start3= rang=; ';

  test('nothing to guard while our page is not shown', async t => { assert.deepEqual((await phone(t).call('shown=; guard')).calls, []); });
  test('the home screen is found, and the page asked whether it lives', async t => {
    const r = await phone(t).call(none + 'guard' + STATE);
    assert.deepEqual([r.calls, r.out], [[FIND, owner(42), RESET, READ], '0|yes|42|1|1000||\n']);
  });
  test("a guest's home screen does not count", async t => {
    const p = phone(t, '42 43'); p.answer(`stat -c %U ${p.root}/proc/43`, { out: 'guest\n' });
    const r = await p.call(none + 'guard' + STATE);
    assert.deepEqual([r.calls.slice(0, 3), r.out], [[FIND, owner(42), owner(43)], '0|yes|42|1|1000||\n']);
  });
  test('the page lives: no more questions', async t => {
    const p = phone(t); p.dconf(ALIVE, "'yes'"); const r = await p.call(none + 'home=42 asks=3; guard; guard' + STATE);
    assert.deepEqual(r.calls, [READ]); assert.match(r.out, /\|yes\|42\|\|/);
  });
  test('a short turn, after a change in the app, does not count', async t => {
    assert.match((await phone(t).call(none + 'home=42 asks=3 rang=yes; guard' + STATE)).out, /\|42\|3\|/);
  });
  test('the page does not come up: the former one after the 31st question', async t => {
    const p = phone(t), r = await p.call(none + 'home=42 asks=29; guard; echo "$asks $shown"; guard' + STATE);
    assert.deepEqual([r.calls, r.out, r.moved], [[READ, READ, ...FAILED], '30 yes\n0||||||\n', ['front=failed 5']]);
    assert.equal(p.setting(VIEW), null);
  });
  test('the third start within three minutes: the former page, and Android again', async t => {
    const r = await phone(t).call(none + 'home=41 start1=900 start2=821; guard' + STATE);
    assert.deepEqual([r.calls, r.moved, r.out], [[FIND, owner(42), ...FAILED, begin('appsupport')], ['front=failed 5'], '0||||||\n']);
  });
  test('the third start after three minutes is fine', async t => {
    const r = await phone(t).call(none + 'home=41 start1=900 start2=820; guard' + STATE);
    assert.deepEqual([r.moved, r.out], [[], '0|yes|42|1|1000|900|820\n']);
  });
  test('no home screen for a moment: waits', async t => {
    const p = phone(t, ''), r = await p.call(none + 'home=41 start1=900; guard' + STATE);
    assert.deepEqual([r.calls, r.moved, r.out], [[FIND, DOWN], [], '1|yes|||900||\n']);
  });
  test('the phone gave up on its home screen: the former page, and it starts again', async t => {
    const p = phone(t, ''); p.answer('systemctl --user -q is-failed', {}); const r = await p.call(none + 'guard' + STATE);
    assert.deepEqual([r.calls, r.moved], [[FIND, DOWN, ...FAILED, as('systemctl --user reset-failed lipstick'), begin('lipstick appsupport')], ['front=failed 5']]);
  });
  test('the former page cannot be put back: tried again, nothing is told', async t => {
    const p = phone(t); p.answer('dconf reset ' + VIEW, { code: 1 }); const r = await p.call(none + 'home=42 asks=30; guard' + STATE);
    assert.deepEqual([r.moved, r.out], [[], '1|yes|42|31|||\n']);
  });
});
