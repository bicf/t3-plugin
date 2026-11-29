// Runs the script of T3DraftWorktree against a fake localStorage, a fake location and fake window events, and prints
// one "name=value" line per check. T3DraftWorktreeScriptTest starts it with: node draft-worktree-harness.js <script.js>.
// The script is for the draft `d%3A1` (id `d:1`), the worktree `/wt/feature` and the branch `feature`.
'use strict';
const fs = require('fs');
const vm = require('vm');
const [scriptFile] = process.argv.slice(2);
const source = fs.readFileSync(scriptFile, 'utf8');
const KEY = 't3code:composer-drafts:v1';
const out = (name, value) => console.log(name + '=' + JSON.stringify(value));

class FakeStorage {
  constructor() { this.m = {}; }
  getItem(k) { return k in this.m ? this.m[k] : null; }
  setItem(k, v) { this.m[k] = String(v); }
}

const draft = (fields) => Object.assign({ threadId: 't-1', projectId: 'p1', branch: 'main', worktreePath: null,
  envMode: 'local', promotedTo: null }, fields);
const saved = (key, fields) => JSON.stringify({ state: { draftThreadsByThreadKey: { [key]: draft(fields) } }, version: 9 });

// Runs the script once on [stored]; returns the page state after the run.
function run(stored) {
  const storage = new FakeStorage();
  if (stored !== null) storage.setItem(KEY, stored);
  const page = { reloads: 0, unload: [] };
  const ctx = {
    localStorage: storage, JSON, decodeURIComponent,
    location: { reload: () => { page.reloads++; } },
    addEventListener: (type, f) => { if (type === 'beforeunload') page.unload.push(f); },
  };
  vm.createContext(ctx);
  vm.runInContext(source, ctx);
  page.storage = storage;
  page.draft = (key) => JSON.parse(storage.getItem(KEY)).state.draftThreadsByThreadKey[key];
  return page;
}

// A draft without a worktree gets the worktree, and the page reloads once.
let page = run(saved('d:1', {}));
let d = page.draft('d:1');
out('writtenDraft', [d.worktreePath, d.branch, d.envMode]);
out('writtenOther', [d.projectId, d.threadId]);
out('writtenReloads', page.reloads);

// T3 writes its old draft at beforeunload: the script writes the worktree again after it.
page.storage.setItem(KEY, saved('d:1', {}));
page.unload.forEach((f) => f());
d = page.draft('d:1');
out('afterUnload', [d.worktreePath, d.branch, d.envMode]);

// The draft key can end with `:<id>` (environment prefix).
page = run(saved('env-1:d:1', {}));
out('prefixedKey', [page.draft('env-1:d:1').worktreePath, page.reloads]);

// The draft matches by threadId too.
page = run(saved('other-key', { threadId: 'd:1' }));
out('byThreadId', [page.draft('other-key').worktreePath, page.reloads]);

// A draft with another worktree, a draft that became a thread, or a draft with this worktree: no change, no reload.
page = run(saved('d:1', { worktreePath: '/wt/other', envMode: 'worktree', branch: 'other' }));
out('otherWorktree', [page.draft('d:1').worktreePath, page.reloads]);
page = run(saved('d:1', { promotedTo: { environmentId: 'e', threadId: 't' } }));
out('promoted', [page.draft('d:1').worktreePath, page.reloads]);
page = run(saved('d:1', { worktreePath: '/wt/feature', envMode: 'worktree', branch: 'feature' }));
out('alreadySet', [page.draft('d:1').worktreePath, page.reloads]);

// No saved drafts, another draft, or a broken value: no change, no reload, no error.
page = run(null);
out('noDrafts', [page.storage.getItem(KEY), page.reloads]);
page = run(saved('d:2', {}));
out('otherDraft', [page.draft('d:2').worktreePath, page.reloads]);
page = run('{not json');
out('broken', [page.storage.getItem(KEY), page.reloads]);
