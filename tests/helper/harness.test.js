// The harness itself: what it refuses, and that nothing stays behind.
const test = require('node:test'), assert = require('node:assert/strict'), fs = require('fs');
const { Phone, rewrite, functions, eachShell, which, shells, SCRIPT } = require('./harness.js');

const source = fs.readFileSync(SCRIPT, 'utf8');

// The other files only skip their tests for a missing shell. The reason stands here, once.
for (const shell of shells) {
  const missing = `${shell} is not installed: nothing in tests/helper ran under it`;
  test(`${shell} is there to run the script`, { skip: which(shell) ? false : missing }, () => {});
}

test('the script is accepted, with every system path moved', () => {
  const code = rewrite(source, '/T');
  assert.doesNotMatch(code.replace(/\/dev\/null/g, ''), /(?<![\w}*.)-])(?<!\/T)\/(home|run|sys|proc|var|usr|etc|dev|tmp|root)\//);
  assert.doesNotMatch(code, /@VERSION@|@FRONT@|^#!/m);
});

test('a system path that is not moved is refused', () => {
  for (const line of ['rm -rf /etc/callback', 'echo 1 > /dev/sda', 'cat "/root/x"', 'rm -r /tmp', 'X=/opt/y', 'echo x>/boot/z',
    '. /lib/lsb', 'echo 1 > //dev/sda', 'rm /somewhere/else', 'rm $A/../../x']) {
    assert.throws(() => rewrite(source + line + '\n', '/T'), /unsafe script/, line);
  }
});

test('a command that changes the system and has no stub is refused', () => {
  for (const line of ['reboot', 'x || mount a b', 'if true; then chmod 777 x; fi', 'y=$(tee z)', 'kill 1', 'kill -9 $p', 'sudo rm x',
    'user pkill x; pkill x', 'command -p rm x', 'PATH=x']) {
    assert.throws(() => rewrite(source + line + '\n', '/T'), /unsafe script/, line);
  }
});

test('a script without the lines that start something is refused', () => {
  assert.throws(() => functions('a() { :; }\n'), /not found/);
});

eachShell('harness', shell => {
  test('a command without a stub fails the run', async t => {
    await assert.rejects(new Phone(t, shell).call('some_unknown_tool x'), /without a stub/);
  });

  test('a file outside the temp folder is out of reach', async t => {
    for (const line of ['rm -f "$HOME/../x"', 'mkdir -p "/""nowhere/x"', 'mv "$A/x" relative']) {
      await assert.rejects(new Phone(t, shell).call(line), /outside the temp folder/);
    }
  });

  test('what a run leaves in the background is stopped', async t => {
    const p = new Phone(t, shell), { out } = await p.call('while :; do read -r x <&3; done 3<> /dev/null > /dev/null 2>&1 & echo $!');
    // Gone, or waiting to be collected by the system. A closed process has no command line.
    let line = 'x';
    for (let i = 0; i < 200 && line; i++) {
      try { line = fs.readFileSync(`/proc/${Number(out)}/cmdline`, 'latin1'); } catch { line = ''; }
      if (line) await new Promise(done => setTimeout(done, 10));
    }
    assert.equal(line, '');
  });
});
