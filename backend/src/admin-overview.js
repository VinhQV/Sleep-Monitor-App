const dayMs = 86400000;

// Show the health of the shared equipment without exposing readings, RFID
// presence, alarm times, journal entries or account secrets.
export function adminOverview(db, store, room, now = Date.now()) {
  const members = db.prepare(
    'SELECT m.id, m.name, m.created, m.locked, m.lastLogin, count(t.hash) AS sessions ' +
    'FROM room_members m LEFT JOIN member_tokens t ON t.member=m.id AND t.expires>? ' +
    'GROUP BY m.id ORDER BY m.created DESC, m.id'
  ).all(now).map(row => ({...row, locked: Boolean(row.locked)}));

  const offset = store.settings().timezoneOffset * 60000;
  const firstDay = Math.floor((now + offset) / dayMs) * dayMs - offset - 6 * dayMs;
  const counts = db.prepare(
    "SELECT CAST((at-?)/86400000 AS INTEGER) AS bucket, COUNT(*) AS total FROM room_activity " +
    "WHERE kind='login' AND at BETWEEN ? AND ? GROUP BY bucket"
  ).all(firstDay, firstDay, now);
  const week = Array.from({length: 7}, (_, index) => ({
    date: new Date(firstDay + offset + index * dayMs).toISOString().slice(0, 10),
    total: counts.find(x => x.bucket === index)?.total ?? 0
  }));
  const events = db.prepare('SELECT at, kind, name FROM room_activity ORDER BY seq DESC LIMIT 100').all();
  const status = store.get('status');
  const latest = db.prepare(
    "SELECT timestamp, temperature IS NOT NULL AND humidity IS NOT NULL AS climate, " +
    "lightAdc IS NOT NULL OR light IS NOT NULL AS light FROM telemetry " +
    "WHERE deviceId=? AND source='device' ORDER BY timestamp DESC LIMIT 1"
  ).get(room.deviceId);
  const recent = time => room.online && time > 0 && time <= now && now - time < 15000;
  const receipt = store.get('wakeReceipt');
  const device = {
    id: room.deviceId,
    online: room.online,
    lastSeen: status?.source === 'device' ? status.lastSeen : null,
    climate: recent(latest?.timestamp) && Boolean(latest.climate),
    light: recent(latest?.timestamp) && Boolean(latest.light),
    reader: recent(store.get('rc522')?.seen),
    clock: recent(receipt?.time) && receipt.clock === true,
    synced: recent(receipt?.time) && receipt.clock === true &&
      receipt.version === (store.get('wakeSchedules')?.version ?? 0)
  };
  return {now, members, device, week, events};
}
