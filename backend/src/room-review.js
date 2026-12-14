import { assert } from './domain.js';

const signals = [
  {
    key: 'temperature', metric: 'TEMP', label: 'Nhiệt độ', unit: ' °C', scale: 1,
    min: 'temperatureMin', max: 'temperatureMax',
    low: ['Nếu đang dùng điều hòa, thử giảm mức làm lạnh.', 'Chuyển hướng gió ra xa giường.'],
    high: ['Làm mát phòng trước khi lên giường.', 'Thử che nắng từ chiều để phòng bớt tích nhiệt.']
  },
  {
    key: 'humidity', metric: 'HUMID', label: 'Độ ẩm', unit: '%', scale: 5,
    min: 'humidityMin', max: 'humidityMax',
    low: ['Nếu đang dùng máy hút ẩm, thử giảm mức hút.', 'Đặt cảm biến xa cửa gió và đo lại trước khi điều chỉnh độ ẩm.'],
    high: ['Kiểm tra nguồn ẩm như quần áo đang phơi trong phòng.', 'Nếu có máy hút ẩm, thử bật trước giờ ngủ.']
  },
  {
    key: 'lux', metric: 'LUX', label: 'Ánh sáng', unit: ' lux', scale: 50, max: 'lightMax',
    high: ['Thử hạ độ sáng của đèn đầu giường.', 'Kéo rèm hoặc che nguồn sáng chiếu thẳng vào giường.']
  }
];

const display = value => Number(value.toFixed(1)).toLocaleString('vi-VN');

function neighbours(group) {
  if (!group || !Number.isInteger(group.days) || group.days < 3 || group.days > 5) return '';
  const values = [];
  if (group.averageMinutes > 0) {
    const minutes = Math.round(group.averageMinutes);
    values.push(Math.floor(minutes / 60) + ' giờ ' + minutes % 60 + ' phút');
  }
  if (group.rating >= 1 && group.rating <= 5) values.push(display(group.rating) + '/5 điểm');
  if (group.sessionsWithCount > 0 && group.recordedAwakenings != null) {
    values.push(display(group.recordedAwakenings / group.sessionsWithCount) + ' lần thức giấc mỗi đêm có ghi nhận');
  }
  return values.length ? group.days + ' đêm tương tự có trung bình ' + values.join(', ') + '.' : '';
}

// Only the choice of a suitable intervention is delegated. Measurements, ranges,
// units and sample counts always come from the validated request.
export function roomReview(context) {
  const {analysis, environment} = context || {};
  const historical = analysis?.reference === 'selected';
  const limits = historical ? analysis.limits : environment?.limits;
  assert(limits && (historical ? analysis.selected && analysis.selectedDate : environment.online),
    'Cần số đo phòng và ngưỡng đã đặt để phân tích.');
  const demo = context.source === 'demo' || ['demo','simulator'].includes(environment?.source);
  const source = demo ? 'Dữ liệu mô phỏng' : 'Số đo phòng';
  const facts = [source + (historical ? ' · Trung bình đêm ' + analysis.selectedDate : ' · 2 giờ gần nhất')];
  const issues = [];
  let measured = 0;
  for (const signal of signals) {
    const value = historical ? analysis.selected[signal.metric]
      : environment[signal.key === 'lux' ? 'light' : signal.key];
    if (value == null) continue;
    measured++;
    const min = limits[signal.min], max = limits[signal.max];
    const low = min != null && value < min;
    const delta = low ? min - value : value - max;
    const range = min == null ? 'tối đa ' + display(max) : display(min) + '–' + display(max);
    const relation = delta <= 0 ? 'trong ngưỡng' : low ? 'dưới ngưỡng' : 'trên ngưỡng';
    const recent = historical ? null : environment.recent;
    const count = recent?.[signal.key + 'Count'];
    const outside = recent?.[signal.key + 'Outside'];
    const samples = count > 0 ? ', ' + outside + '/' + count + ' mẫu ngoài ngưỡng' : '';
    facts.push(signal.label + ' ' + display(value) + signal.unit + ' ' + relation + ' ' + range + signal.unit + samples + '.');
    if (delta > 0) {
      const score = delta / signal.scale + (count ? outside / count : 0);
      issues.push({score, options: low ? signal.low : signal.high});
    }
  }
  if ((historical ? analysis.selected.ADC : environment.lightAdc) != null) {
    facts.push('Ánh sáng ADC cần được hiệu chuẩn trước khi so với lux.');
  }
  if (historical || analysis?.reference === 'current') {
    const peers = neighbours(analysis.similar);
    if (peers) facts.push(peers);
  }
  const options = issues.sort((a,b) => b.score - a.score).flatMap(issue => issue.options);
  if (!options.length) {
    if (measured < 2) options.push('Kiểm tra cảm biến và đo lại nhiệt độ, độ ẩm trước khi thay đổi phòng.');
    else options.push('Giữ thiết lập phòng và ghi lại cảm nhận khi thức dậy.',
      'So sánh biểu đồ ban đêm với thời điểm bạn nhớ đã thức giấc.');
  }
  const followUp = issues.length
    ? 'Đo lại sau 15 phút. Giữ các yếu tố khác ổn định và so sánh điểm khi thức dậy.'
    : 'Ghi thêm vài đêm để so sánh trong cùng điều kiện.';
  const labels = options.map((_, i) => String.fromCharCode(65 + i));
  const choices = options.map((value, i) => labels[i] + '. ' + value);
  return {
    instructions: 'Chọn một hành động phù hợp nhất với số đo, số mẫu ngoài ngưỡng và nhật ký. ' +
      'Ưu tiên vấn đề vượt ngưỡng kéo dài, dễ kiểm tra lại. Chỉ trả về một chữ cái trong ' +
      labels.join(', ') + '.\n' + facts.concat(choices).join('\n'),
    render(output) {
      const index = labels.indexOf(output.trim().toUpperCase().replace(/[.)]$/, ''));
      const action = options[index < 0 ? 0 : index];
      return facts.join('\n') + '\n\nThử tối nay · ' + action + ' ' + followUp;
    }
  };
}
