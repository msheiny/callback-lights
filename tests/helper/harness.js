// Runs helper/callback-lights on a computer without touching it. The script is written for root on
// a phone, so only a copy ever runs: every system path in it points into a temp folder, and PATH
// holds nothing but stubs, guarded file commands and a few read-only tools. load() refuses a script
// it cannot make safe.
const fs = require('fs'), os = require('os'), path = require('path');
const { spawn } = require('child_process');
const { describe, test } = require('node:test');

const SCRIPT = path.join(__dirname, '../../helper/callback-lights');
const LIMIT = 10000; // ms for one run of the script

// Answered by the stub below, and written down.
const STUBS = ['gdbus', 'dbus-send', 'dbus-monitor', 'busctl', 'runuser', 'dconf', 'systemctl', 'rpm', 'pidof',
  'udevadm', 'stat', 'date', 'sleep', 'callback-lights-keys'];
// Real, but only inside the temp folder.
const GUARDED = ['rm', 'mv', 'mkdir', 'mkfifo'];
// Real: they only read.
const TOOLS = ['cat', 'grep', 'sed', 'awk', 'head', 'tail', 'tr', 'cut', 'sort', 'env'];
// Must be stubbed or guarded when the script names them. The closed PATH stops the rest.
const DANGEROUS = [...STUBS, ...GUARDED, 'sudo', 'su', 'doas', 'pkexec', 'chroot', 'nsenter', 'setpriv', 'setsid', 'nohup',
  'busybox', 'dd', 'tee', 'cp', 'ln', 'install', 'touch', 'truncate', 'shred', 'chmod', 'chown', 'chgrp', 'setfacl', 'rmdir', 'unlink',
  'mknod', 'mktemp', 'mount', 'umount', 'losetup', 'mkfs', 'reboot', 'shutdown', 'poweroff', 'halt', 'init', 'telinit', 'rtcwake',
  'pkill', 'killall', 'crontab', 'dbus-launch', 'gsettings', 'mcetool', 'connmanctl', 'nmcli', 'ip', 'ifconfig', 'iptables', 'nft', 'rfkill',
  'sysctl', 'modprobe', 'insmod', 'rmmod', 'hwclock', 'timedatectl', 'loginctl', 'journalctl', 'machinectl', 'pkcon', 'zypper', 'dnf',
  'curl', 'wget', 'ssh', 'scp', 'nc', 'appsupport-attach'];

const SYSTEM = 'home|run|sys|proc|var|usr|etc|dev|tmp|root|boot|opt|bin|sbin|lib|lib64|mnt|media|srv|data|vendor';
const MOVED = /(?<![\w}*.)-])\/(?=(?:home|run|sys|proc|var|usr)(?![\w-]))/g;
// D-Bus objects, dconf keys and a setting's name: they look like paths, but are not files.
const NAMES = ['/net/connman', '/com/nokia/mce/request', '/org/nemomobile/Route/Manager', '/system/osso/dsm',
  '/desktop/lipstick-jolla-home/aux_display_view', '/apps/lights-cover'];

/** The script with its system paths inside root. Throws when something in it could reach the real system. */
function rewrite(source, root) {
  const code = source.replace(/^#!.*\n/, '\n').replace('@VERSION@', '9.9.9')
    .replace('@FRONT@', '/usr/share/callback-lights/front-abc123').replace(MOVED, root + '/');
  const rest = code.split(root).join('$ROOT').replace(/(?<![\w/])\/dev\/null(?![\w/])/g, '');
  // A path starts anywhere but after a name, a variable or a wildcard. One part, such as a sed or awk
  // expression, is fine unless it is a system folder.
  for (const [p] of rest.matchAll(/(?<![\w}*.)/-])\/+[\w.@-]+(?:\/+[\w.@-]*)*/g)) {
    if (NAMES.some(n => p === n || p.startsWith(n + '/') || p.startsWith(n + '_'))) continue;
    if (/^\/+[^/]+$/.test(p) && !new RegExp(`^/+(${SYSTEM})$`).test(p)) continue;
    throw new Error('unsafe script: system path ' + p);
  }
  if (/\.\.\//.test(rest)) throw new Error('unsafe script: a path with ..');
  if (/(?<![\w-])(PATH=|command -p)/.test(rest)) throw new Error('unsafe script: it sets its own PATH');
  const bare = rest.replace(/^\s*#.*$/gm, '').replace(/\s#\s.*$/gm, '');
  if (/(?<![\w-])kill(?! -0\b)(?![\w-])/.test(bare)) throw new Error('unsafe script: kill');
  for (const word of DANGEROUS) {
    if (STUBS.includes(word) || GUARDED.includes(word)) continue;
    // Where a command can stand: at the start of a line, or after a separator, a bracket or a keyword.
    if (new RegExp(`(?:^|[;|&({!\`]|\\b(?:then|do|else|elif|if|while|until|exec|eval|command|env|--))[ \\t]*${word}(?=[\\s;|&)]|$)`, 'm').test(bare)) {
      throw new Error('unsafe script: no stub for ' + word);
    }
  }
  return code;
}

/** Only the functions and settings of the script: all before the lines that start something. */
function functions(code) {
  const at = code.search(/^(\[ "\$1" = parse \]|case "\$1" in)/m);
  if (at < 0) throw new Error('the lines that start something were not found');
  return code.slice(0, at);
}

const quote = s => `'${String(s).replace(/'/g, `'\\''`)}'`;
const shells = ['dash', 'bash'];
function which(name) {
  for (const d of ['/usr/bin', '/bin', '/usr/sbin', '/sbin', ...(process.env.PATH || '').split(':')]) {
    if (!path.isAbsolute(d)) continue;
    try { fs.accessSync(path.join(d, name), fs.constants.X_OK); return path.join(d, name); } catch { /* next */ }
  }
}

/** The same tests under each shell. In place of those for a shell that is not installed one test is skipped. */
function eachShell(name, tests) {
  for (const shell of shells) {
    if (which(shell)) describe(`${name} (${shell})`, () => tests(shell));
    else test(`${name} (${shell})`, { skip: true });
  }
}

// One stub for all names. It writes the call down, then looks for an answer in rules.sh.
// dconf keeps its keys as files, runuser only runs what follows "--".
const STUB = root => `#!/bin/sh
name=\${0##*/}; line="$AS_USER$name"
for a; do case "$a" in ''|*[!A-Za-z0-9_./:=@%+,-]*) line="$line '$a'" ;; *) line="$line $a" ;; esac; done
if [ "$name" = runuser ]; then printf '%s\\n' "$line" >> ${quote(root + '/runuser')}
else printf '%s\\n' "$line" >> ${quote(root + '/calls')}; fi
. ${quote(root + '/rules.sh')}
case "$name" in
  runuser)
    while [ $# -gt 0 ] && [ "$1" != -- ]; do shift; done
    shift; export AS_USER='user: '; exec "$@" ;;
  dconf)
    key() { printf '%s' ${quote(root)}/dconf/"$(printf '%s' "$1" | tr / _)"; }
    case "$1 $2" in
      'read -d') cat "$(key "$3").default" 2> /dev/null ;;
      read*) cat "$(key "$2")" 2> /dev/null ;;
      write*) printf '%s\\n' "$3" > "$(key "$2")" ;;
      reset*) rm -f "$(key "$2")" ;;
      load*) cat > "$(key "$2")" ;;
    esac
    exit 0 ;;
  systemctl) case " $* " in *' is-active '*) exit 3 ;; *' is-failed '*) exit 1 ;; esac ;;
  date) echo 1700000000 ;;
  stat) echo defaultuser ;;
esac
exit 0
`;

// Refuses anything outside root. A file moved into place is an event for the app: written down in order.
const GUARD = (root, name, real) => `#!/bin/sh
for a; do case "$a" in
  *..*) bad=1 ;;
  ${quote(root)}/*|-*|600) ;;
  *) bad=1 ;;
esac; done
if [ "$bad" ]; then echo "${name} $*" >> ${quote(root + '/refused')}; echo "refused: ${name} $*" >&2; exit 97; fi
${name === 'mv' ? `[ -d "$1" ] || { printf '%s=' "\${2##*/}"; cat "$1"; } >> ${quote(root + '/moved')}` : ''}
exec ${quote(real)} "$@"
`;

/** A phone in a temp folder, with the app installed and the battery at 80 %, on the charger. */
class Phone {
  constructor(t, shell, { source = fs.readFileSync(SCRIPT, 'utf8') } = {}) {
    this.root = fs.realpathSync(fs.mkdtempSync(path.join(os.tmpdir(), 'callback-lights-')));
    t.after(() => fs.rmSync(this.root, { recursive: true, force: true }));
    if (!/^[\w/.-]+$/.test(this.root)) throw new Error('the temp folder needs a plain name: ' + this.root);
    this.shell = which(shell); this.rules = [];
    this.files = '/home/.appsupport/instance/defaultuser/data/data/app.callback.lights/files';
    this.code = rewrite(source, this.root);
    for (const d of ['bin', 'dconf', 'run', 'proc', 'usr/libexec', 'var/lib', this.files + '/events']) fs.mkdirSync(path.join(this.root, d), { recursive: true });
    const bin = name => path.join(this.root, 'bin', name);
    fs.writeFileSync(path.join(this.root, 'stub'), STUB(this.root), { mode: 0o755 });
    for (const s of STUBS) fs.symlinkSync(path.join(this.root, 'stub'), bin(s));
    fs.symlinkSync(path.join(this.root, 'stub'), path.join(this.root, 'usr/libexec/callback-lights-keys'));
    for (const c of [...GUARDED, ...TOOLS]) if (!which(c)) throw new Error('this computer has no ' + c);
    for (const g of GUARDED) fs.writeFileSync(bin(g), GUARD(this.root, g, which(g)), { mode: 0o755 });
    for (const c of TOOLS) fs.symlinkSync(which(c), bin(c));
    fs.writeFileSync(path.join(this.root, 'script'), this.code);
    fs.writeFileSync(path.join(this.root, 'functions'), functions(this.code));
    this.write('/proc/uptime', '1000.25 900.00\n');
    this.write('/proc/timer_list', 'Timer List Version: v0.9\nnow at 5000000000 nsecs\n');
    this.battery('Charging', 80);
    this.write('/sys/power/suspend_stats/success', '7\n');
  }

  write(file, text) { const f = path.join(this.root, file); fs.mkdirSync(path.dirname(f), { recursive: true }); fs.writeFileSync(f, text); }
  /** The text of a file on the phone, or null. */
  read(file) { try { return fs.readFileSync(path.join(this.root, file), 'utf8'); } catch (e) { if (e.code === 'ENOENT') return null; throw e; } }
  remove(file) { fs.rmSync(path.join(this.root, file), { recursive: true, force: true }); }
  /** Something the app saved. */
  save(name, text) { this.write(this.files + '/' + name, text); }
  /** Something the helper told the app earlier. */
  told(name, text) { this.save('events/' + name, text + '\n'); }
  battery(status, capacity) {
    this.write('/sys/class/power_supply/battery/status', status + '\n');
    this.write('/sys/class/power_supply/battery/capacity', capacity + '\n');
  }
  wakeups(counts) {
    this.remove('/sys/class/wakeup');
    counts.forEach(([name, n], i) => { this.write(`/sys/class/wakeup/wakeup${i}/name`, name + '\n'); this.write(`/sys/class/wakeup/wakeup${i}/wakeup_count`, n + '\n'); });
  }
  dconf(key, value) { this.write('/dconf/' + key.replace(/\//g, '_'), value + '\n'); }
  setting(key) { const v = this.read('/dconf/' + key.replace(/\//g, '_')); return v === null ? null : v.replace(/\n$/, ''); }

  /** What a stub does for calls that start with these words. The first match counts. */
  answer(words, { out = '', code = 0, sh = '' } = {}) { this.rules.push({ words, out, code, sh }); }

  /** Runs the whole script with these arguments, as the services and the rpm do. */
  script(args = [], input = '') { return this.start([path.join(this.root, 'script'), ...args], input); }
  /** Runs shell lines with the script's functions at hand. */
  call(lines, input = '') { return this.start(['-c', `. ${quote(this.root + '/functions')}\n${lines}`], input); }

  start(args, input) {
    fs.writeFileSync(path.join(this.root, 'rules.sh'), 'case "$name $*" in\n' + this.rules.map((r, i) => {
      fs.writeFileSync(path.join(this.root, 'answer' + i), r.out);
      return `${quote(r.words)}*) ${r.sh}\ncat ${quote(this.root + '/answer' + i)}; exit ${r.code} ;;\n`;
    }).join('') + 'esac\n');
    for (const f of ['calls', 'moved', 'runuser', 'refused']) this.remove(f);
    return new Promise((resolve, reject) => {
      // Called "sh", as on the phone. A group of its own, so that nothing it started stays behind.
      const child = spawn(this.shell, args, { argv0: 'sh', cwd: this.root, detached: true, env: { PATH: this.root + '/bin', HOME: this.root, LC_ALL: 'C' } });
      const end = () => { try { process.kill(-child.pid, 'SIGKILL'); } catch (e) { if (e.code !== 'ESRCH') throw e; } };
      let out = '', err = '', late = false;
      const timer = setTimeout(() => { late = true; end(); }, LIMIT);
      child.stdout.on('data', d => out += d); child.stderr.on('data', d => err += d);
      child.stdin.on('error', () => {}); child.stdin.end(input);
      child.on('error', e => { clearTimeout(timer); reject(e); });
      child.on('exit', end);
      child.on('close', code => {
        clearTimeout(timer);
        const refused = this.read('refused');
        if (late) reject(new Error('timed out: ' + args.join(' ') + '\n' + err));
        else if (refused) reject(new Error('reached outside the temp folder: ' + refused));
        else if (/not found/.test(err)) reject(new Error('a command without a stub: ' + err));
        else resolve({ code, out: this.short(out), err: this.short(err), calls: this.log('calls'), moved: this.log('moved'), runuser: this.log('runuser') });
      });
    });
  }
  short(text) { return text.split(this.root).join(''); }
  log(name) { return this.short(this.read(name) || '').split('\n').slice(0, -1); }
}

module.exports = { Phone, rewrite, functions, eachShell, which, shells, SCRIPT, STUBS };
