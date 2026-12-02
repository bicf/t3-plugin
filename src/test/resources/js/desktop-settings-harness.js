// Runs the script of T3DesktopSettings against a fake localStorage, and prints one "name=value" line per check.
// T3DesktopSettingsTest starts it with: node desktop-settings-harness.js <script.js>.
// The script gives the page the desktop value `false` ("Working section" off).
'use strict';
const fs = require('fs');
const vm = require('vm');
const [scriptFile] = process.argv.slice(2);
const source = fs.readFileSync(scriptFile, 'utf8');
const KEY = 't3code:client-settings:v1';
const MARK = 't3plugin:desktop-working-shelf';
const out = (name, value) => console.log(name + '=' + JSON.stringify(value));

class FakeStorage {
  constructor(items) { this.m = Object.assign({}, items); this.writes = 0; }
  getItem(k) { return k in this.m ? this.m[k] : null; }
  setItem(k, v) { this.m[k] = String(v); this.writes++; }
}

// Runs the script once on [items] (or on [storage]); returns the storage after the run.
function run(items, storage) {
  const s = storage || new FakeStorage(items);
  const ctx = { window: { localStorage: s }, JSON, String, Array };
  vm.createContext(ctx);
  vm.runInContext(source, ctx);
  return s;
}
const settings = (s) => JSON.parse(s.getItem(KEY));

// No marker: the page gets the desktop value; the other settings stay.
let s = run({ [KEY]: JSON.stringify({ sidebarWorkingShelfEnabled: true, chatWidth: 900 }) });
out('firstRun', [settings(s).sidebarWorkingShelfEnabled, settings(s).chatWidth, s.getItem(MARK)]);

// The marker has the desktop value: a change in the IDE stays.
s = run({ [KEY]: JSON.stringify({ sidebarWorkingShelfEnabled: true }), [MARK]: 'false' });
out('sameDesktopValue', [settings(s).sidebarWorkingShelfEnabled, s.writes]);

// The desktop value changed since the last write: the page gets the new value.
s = run({ [KEY]: JSON.stringify({ sidebarWorkingShelfEnabled: true }), [MARK]: 'true' });
out('changedDesktopValue', [settings(s).sidebarWorkingShelfEnabled, s.getItem(MARK)]);

// A second run writes nothing.
const before = s.writes;
run(null, s);
out('secondRun', s.writes - before);

// Missing, broken or non-object settings: an object with only the desktop value.
out('missing', run({}).getItem(KEY));
out('broken', run({ [KEY]: '{not json' }).getItem(KEY));
out('array', run({ [KEY]: '[1]' }).getItem(KEY));
out('nullValue', run({ [KEY]: 'null' }).getItem(KEY));

// A storage that throws: no error.
const ctx = { window: { get localStorage() { throw new Error('denied'); } }, JSON, String, Array };
vm.createContext(ctx);
let error = null;
try { vm.runInContext(source, ctx); } catch (e) { error = e.message; }
out('throwingStorage', error);
