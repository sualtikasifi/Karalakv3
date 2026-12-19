// An in-memory Firestore with the parts of the Admin SDK the scheduled jobs use: documents, collection and collection-group
// queries (where, orderBy, limit, startAfter, select, count), batches and transactions. Reads are counted in `stats`.
import assert from "node:assert/strict";

export function fakeDb(seed = {}) {
  const store = new Map(Object.entries(seed));
  const stats = { reads: 0, deleted: [] };
  const val = (v) => (v && typeof v.toMillis === "function" ? v.seconds * 1e6 + v.nanoseconds / 1e3 : v);
  const cmp = (x, y) => (val(x) < val(y) ? -1 : val(x) > val(y) ? 1 : 0);
  const remove = (path) => { store.delete(path); stats.deleted.push(path); };
  const ref = (path) => {
    const seg = path.split("/");
    const parentDoc = seg.length > 2 ? ref(seg.slice(0, -2).join("/")) : null;
    return {
      path, id: seg[seg.length - 1], parent: { id: seg[seg.length - 2], parent: parentDoc },
      get: async () => { stats.reads++; return snap(path); },
      set: async (d, o) => write(path, d, o),
      update: async (d) => { assert.ok(store.has(path), `update of a missing document ${path}`); write(path, d, { merge: true }); },
      delete: async () => remove(path),
    };
  };
  const snap = (path, fields) => {
    const data = store.get(path);
    const shown = data && fields ? Object.fromEntries(fields.filter((f) => f in data).map((f) => [f, data[f]])) : data;
    return { id: path.split("/").pop(), exists: data !== undefined, ref: ref(path), path, get: (f) => shown?.[f], data: () => (shown ? { ...shown } : undefined) };
  };
  const query = (match, q = { where: [], order: null, dir: "asc", limit: Infinity, after: null, fields: null }) => {
    const hitsOf = () => {
      let hits = [...store.keys()].filter(match).filter((p) => q.where.every(([f, op, v]) => {
        const x = store.get(p)[f];
        if (x === undefined) return false;
        const c = cmp(x, v);
        return op === "==" ? c === 0 : op === ">" ? c > 0 : op === ">=" ? c >= 0 : op === "<" ? c < 0 : op === "<=" ? c <= 0 : false;
      }));
      const key = (p) => (q.order ? store.get(p)[q.order] : null);
      hits.sort((x, y) => (q.order ? cmp(key(x), key(y)) * (q.dir === "desc" ? -1 : 1) : 0) || (x < y ? -1 : x > y ? 1 : 0));
      if (q.after) {
        const at = hits.indexOf(q.after.path);
        hits = at >= 0 ? hits.slice(at + 1) : hits;
      }
      return hits.slice(0, q.limit);
    };
    return {
      where(f, op, v) { return query(match, { ...q, where: [...q.where, [f, op, v]] }); },
      orderBy(f, dir = "asc") { return query(match, { ...q, order: f, dir }); },
      limit(n) { return query(match, { ...q, limit: n }); },
      startAfter(doc) { return query(match, { ...q, after: doc }); },
      select(...fields) { assert.ok(!fields.includes("itemsJson"), "the drawings stay on the server"); return query(match, { ...q, fields }); },
      // an aggregation costs one read per thousand documents it counts
      count() {
        return { get: async () => { const n = hitsOf().length; stats.reads += Math.max(1, Math.ceil(n / 1000)); return { data: () => ({ count: n }) }; } };
      },
      async get() {
        const hits = hitsOf();
        stats.reads += hits.length;
        const docs = hits.map((p) => snap(p, q.fields));
        return { empty: docs.length === 0, size: docs.length, docs };
      },
    };
  };
  const write = (path, data, opts) => store.set(path, opts?.merge ? { ...(store.get(path) ?? {}), ...data } : { ...data });
  return {
    stats, store,
    doc: (path) => ref(path),
    collection: (name) => query((p) => p.split("/").length === name.split("/").length + 1 && p.startsWith(name + "/")),
    collectionGroup: (name) => query((p) => { const s = p.split("/"); return s.length >= 2 && s[s.length - 2] === name; }),
    async getAll(...refs) { const r = refs.filter((x) => x && x.path); stats.reads += r.length; return r.map((x) => snap(x.path)); },
    async runTransaction(fn) { return fn({ get: async (r) => snap(r.path), set: (r, d, o) => write(r.path, d, o) }); },
    batch() {
      const ops = [];
      return {
        set(r, d, o) { ops.push(() => write(r.path, d, o)); },
        update(r, d) { ops.push(() => write(r.path, d, { merge: true })); },
        delete(r) { ops.push(() => remove(r.path)); },
        async commit() { assert.ok(ops.length <= 500, "a batch holds at most 500 writes"); ops.forEach((op) => op()); },
      };
    },
  };
}
