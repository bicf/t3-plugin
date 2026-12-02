// Runs the script of T3DesktopSettings against a fake localStorage, and prints one "name=value" line per check.
// T3DesktopSettingsTest starts it with: node desktop-settings-harness.js <script.js>.
// The script gives the page the desktop values of DESKTOP below.
'use strict';
const fs = require('fs');
const vm = require('vm');
const [scriptFile] = process.argv.slice(2);
const source = fs.readFileSync(scriptFile, 'utf8');
const KEY = 't3code:client-settings:v1';
const MARK = 't3plugin:desktop-settings';
const LEGACY = 't3plugin:desktop-working-shelf';
const DESKTOP = {
  sidebarWorkingShelfEnabled: false,
  sidebarThreadSortOrder: 'updated_at',
  sidebarProjectGroupingOverrides: { 'env:/a': 'separate' },
};
const out = (name, value) => console.log(name + '=' + JSON.stringify(value));
const marker = (values) => JSON.stringify(Object.fromEntries(Object.entries(values).map(([k, v]) => [k, JSON.stringify(v)])));

class FakeStorage {
  constructor(items) { this.m = Object.assign({}, items); this.writes = 0; }
  getItem(k) { return k in this.m ? this.m[k] : null; }
  setItem(k, v) { this.m[k] = String(v); this.writes++; }
  removeItem(k) { delete this.m[k]; this.writes++; }
}

// Runs the script once on [items] (or on [storage]); returns the storage after the run.
function run(items, storage) {
  const s = storage || new FakeStorage(items);
  const ctx = { window: { localStorage: s } };
  vm.createContext(ctx);
  vm.runInContext(source, ctx);
  return s;
}
const settings = (s) => JSON.parse(s.getItem(KEY));
const sidebar = (o) => [o.sidebarWorkingShelfEnabled, o.sidebarThreadSortOrder, o.sidebarProjectGroupingOverrides];

// No marker: the page gets the desktop values; the other settings stay.
let s = run({ [KEY]: JSON.stringify({ sidebarWorkingShelfEnabled: true, sidebarThreadSortOrder: 'created_at', chatWidth: 900 }) });
out('firstRun', [...sidebar(settings(s)), settings(s).chatWidth, s.getItem(MARK) === marker(DESKTOP)]);

// The marker has the desktop values: the changes in the IDE stay.
s = run({ [KEY]: JSON.stringify({ sidebarWorkingShelfEnabled: true, sidebarThreadSortOrder: 'created_at' }), [MARK]: marker(DESKTOP) });
out('sameDesktopValues', [settings(s).sidebarWorkingShelfEnabled, settings(s).sidebarThreadSortOrder, s.writes]);

// One desktop value changed since the last write: only that key gets the new value.
s = run({
  [KEY]: JSON.stringify({ sidebarWorkingShelfEnabled: true, sidebarThreadSortOrder: 'created_at' }),
  [MARK]: marker({ ...DESKTOP, sidebarThreadSortOrder: 'created_at' }),
});
out('changedDesktopValue', [settings(s).sidebarWorkingShelfEnabled, settings(s).sidebarThreadSortOrder, s.getItem(MARK) === marker(DESKTOP)]);

// A second run writes nothing.
const before = s.writes;
run(null, s);
out('secondRun', s.writes - before);

// The marker of plugin 0.3.6: the "Working section" change in the IDE stays, the other keys get the desktop values.
s = run({ [KEY]: JSON.stringify({ sidebarWorkingShelfEnabled: true }), [LEGACY]: 'false' });
out('legacyMarker', [...sidebar(settings(s)), s.getItem(LEGACY), s.getItem(MARK) === marker(DESKTOP)]);

// Missing, broken or non-object settings: an object with only the desktop values.
out('missing', run({}).getItem(KEY));
out('broken', run({ [KEY]: '{not json' }).getItem(KEY));
out('array', run({ [KEY]: '[1]' }).getItem(KEY));
out('nullValue', run({ [KEY]: 'null' }).getItem(KEY));
out('brokenMarker', run({ [MARK]: '[1]' }).getItem(KEY));

// A storage that throws: no error.
const ctx = { window: { get localStorage() { throw new Error('denied'); } } };
vm.createContext(ctx);
let error = null;
try { vm.runInContext(source, ctx); } catch (e) { error = e.message; }
out('throwingStorage', error);
