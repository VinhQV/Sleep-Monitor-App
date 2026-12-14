import {assert,checkTime} from './domain.js';

// Use telemetry_time for bounded interval scans. Only aggregates leave the server.
export function nightMetrics(db, deviceId, windows) {
  assert(Array.isArray(windows) && windows.length <= 64,'Chọn tối đa 64 phiên mỗi lượt');
  const aggregate = db.prepare(`SELECT count(*) AS samples, min(timestamp) AS first, max(timestamp) AS last,
    avg(temperature) AS temperature, avg(humidity) AS humidity, avg(lightAdc) AS lightAdc,
    avg(lightMillivolts) AS lightMillivolts, avg(light) AS light
    FROM telemetry WHERE deviceId=? AND timestamp>=? AND timestamp<? AND source='device'`);
  return windows.map(({start,end}) => {
    assert(checkTime(start) && checkTime(end) && end > start && end-start <= 48*3600000,'Phiên không hợp lệ');
    return aggregate.get(deviceId,start,end);
  });
}
