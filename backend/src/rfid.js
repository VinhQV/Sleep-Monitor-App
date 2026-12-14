import {randomUUID} from 'node:crypto';
import {assert} from './domain.js';
import {memberDiary} from './room-access.js';

// One physical reader controls one opt-in journal. Keep the last confirmed
// presence across outages, separately from the heartbeat freshness.
export function cardReader(store, deviceId) {
  const {db} = store;
  function load() {
    const state = store.get('rc522') || {owner:null, present:null, seen:0, sessionId:null};
    if (state.owner && state.owner !== 'local' &&
        !db.prepare('SELECT 1 FROM room_members WHERE id=?').get(state.owner)) {
      state.owner = state.sessionId = null;
    }
    return state;
  }
  const journal = owner => owner === 'local' ? store : memberDiary(db,deviceId,owner);
  function update(change) {
    db.exec('BEGIN IMMEDIATE');
    try {
      const state = load();
      const changed = change(state);
      store.set('rc522',state);
      db.exec('COMMIT');
      return changed;
    } catch (error) {
      db.exec('ROLLBACK');
      throw error;
    }
  }
  function fresh(state, now) {
    return state.seen > 0 && now >= state.seen && now - state.seen < 15000;
  }
  function start(state, now) {
    const diary = journal(state.owner);
    if (diary.active()) return false;
    const id = 'rfid-' + randomUUID();
    diary.saveSession({id,start:now,end:null,quality:0,notes:'',interrupted:false,version:0});
    state.sessionId = id;
    return true;
  }
  return {
    configure(owner, enabled, now=Date.now()) {
      assert(typeof enabled === 'boolean','Cần chọn bật hoặc tắt RC522');
      return update(state => {
        assert(!state.owner || state.owner === owner,'Đầu đọc đang được tài khoản khác sử dụng',409);
        if (Boolean(state.owner) === enabled) return false;
        state.owner = enabled ? owner : null;
        state.sessionId = null;
        return enabled && state.present && fresh(state,now) ? start(state,now) : false;
      });
    },
    observe(present, now=Date.now()) {
      if (present == null && !store.get('rc522')?.seen) return false;
      return update(state => {
        state.seen = present == null ? 0 : now;
        if (present == null || state.present === present) return false;
        state.present = present;
        if (!state.owner) return false;
        if (present) return start(state,now);
        const diary = journal(state.owner);
        const row = diary.active();
        const managed = state.sessionId;
        state.sessionId = null;
        if (!row || row.id !== managed) return false;
        // Match the 48-hour limit used by manual entries and server validation.
        const end = Math.min(row.start + 48*3600000, Math.max(now,row.start+1));
        diary.saveSession({...row,end});
        return true;
      });
    },
    status(owner, now=Date.now()) {
      const state = load();
      const enabled = state.owner === owner;
      const busy = !!state.owner && !enabled;
      const active = enabled && state.sessionId ? journal(owner).active() : null;
      return {
        enabled, busy,
        present:!busy && fresh(state,now) ? state.present : null,
        sessionId:active && active.id === state.sessionId ? active.id : null
      };
    }
  };
}
