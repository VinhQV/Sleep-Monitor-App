# XIAO ESP32S3 Sense — công tắc nguồn pin, DHT11 và ánh sáng ADC

Mở thư mục firmware trong VS Code + PlatformIO, chọn environment
`xiao_sensors` (đã là environment mặc định). Bản này tự đọc cảm biến và
gửi heartbeat khi được cấp nguồn. D1 không còn dùng để bật/tắt bằng phần mềm.

## Sơ đồ chân

Rút USB và tháo pin khỏi khay trước khi đấu/hàn dây. Dùng nhãn chân in trên
XIAO và module. Tháo toàn bộ dây D1–GND cũ khỏi công tắc trước khi đổi sang
ngắt nguồn pin; không được để dương pin nối với GND hoặc GPIO.

| Thiết bị | Chân thiết bị | Chân XIAO |
| --- | --- | --- |
| DHT11 | VCC | 3V3 |
| DHT11 | GND | GND |
| DHT11 | OUT / DATA | D4 / GPIO5 |
| Module ánh sáng trong ảnh | VCC | 3V3 |
| Module ánh sáng | GND | GND |
| Module ánh sáng | AO | D0 / GPIO1 / ADC1 |
| Khay pin Li-ion 1 cell 3,7 V (đầy 4,2 V) | Âm (−) | BAT− ở mặt dưới XIAO |
| Khay pin | Dương (+) | Chân giữa COM của công tắc nguồn |
| Công tắc nguồn 3 chân | Một chân ngoài | BAT+ ở mặt dưới XIAO |
| Công tắc nguồn | Chân ngoài còn lại | Để trống, không nối GND |
| XIAO | D1 / GPIO2 | Để trống khi dùng bản cơ bản, SS khi dùng RC522 |

Đầu DO của module ánh sáng để trống. Cấp module bằng 3V3 để AO phù hợp
với điện áp GPIO của XIAO. Nguồn 3V3 và GND dùng chung cho hai cảm biến.
Nếu cảm biến rời chưa có điện trở kéo lên, dùng 4,7–10 kΩ từ OUT lên 3V3. D5 để trống.

D0 dùng ADC1, phù hợp khi Wi-Fi đang chạy. DHT11 dùng một chân dữ liệu D4. Firmware đọc mỗi 5 giây, kể cả khi mất Wi-Fi. Lỗi đọc cho kết quả trống ở cả nhiệt độ và độ ẩm. Khi thẻ thay đổi, bo gửi ngay kết quả gần nhất.
D3 và D6/D7 dành cho báo thức. GPIO3/D2, USB GPIO19/20 và chân camera/micro được dành lại.

## Thẻ ngủ RC522

Chọn môi trường PlatformIO `xiao_sensors_rfid` khi lắp thêm RC522 loại SPI. Bản `xiao_sensors` dành cho mạch cũ để trống D1. Rút nguồn và tháo dây công tắc D1–GND cũ trước khi đấu. Với bản Sense, tháo thẻ microSD vì bo mở rộng dùng chung bus SPI, chân chọn thẻ SD dùng chung với LED báo thức.

| RC522 | XIAO ESP32S3 Sense |
| --- | --- |
| 3.3V | 3V3 |
| GND | GND |
| SDA / SS / NSS | D1 / GPIO2 |
| SCK | D8 / GPIO7 |
| MISO | D9 / GPIO8 |
| MOSI | D10 / GPIO9 |
| RST | Kéo lên 3V3 qua điện trở 10 kΩ |
| IRQ | Để trống |

Chân SDA trên RC522 là chân chọn chip SPI. Firmware dùng reset bằng phần mềm. DHT11 nối OUT vào D4. Cảm biến ánh sáng dùng D0. Dùng thẻ 13,56 MHz ISO 14443A. Đầu đọc chỉ báo có hoặc vắng thẻ, mọi thẻ tương thích đều có thể kích hoạt.

1. Cập nhật máy chủ theo [hướng dẫn cài đặt](../docs/UPGRADE-4.6.md#máy-chủ-và-ứng-dụng). Khởi động lại backend và gateway nếu dùng kết nối từ xa. Máy chủ và XIAO cần duy trì kết nối trong khi ghi.
2. Chạy lệnh sau trong thư mục firmware. Thay COMx bằng cổng USB của XIAO.

~~~powershell
pio device list
pio run -e xiao_sensors_rfid -t upload --upload-port COMx
pio device monitor -p COMx -b 115200
~~~

3. Cấu hình Wi-Fi và địa chỉ máy chủ như phần dưới. Kiểm tra các dòng “RC522 ready” và “Sensors synced”. Sau vài giây, trường rfid trong gói cảm biến sẽ chuyển giữa true và false khi thử thẻ.
4. Với máy chủ có tài khoản, bản Jizy dùng Wi-Fi Jizy và máy chủ tại 172.20.10.7 cổng 8080. Cấp quyền vị trí chính xác để nhận diện mạng. Admin tạo tài khoản khách ở màn hình quản trị. Dùng tài khoản khách trên điện thoại đã kết nối máy chủ. Mở **Nhạc thư giãn**, nghe thử bài muốn dùng rồi tạm dừng. Ở **Cài đặt → Thẻ ngủ RC522**, bật công tắc và chờ “Sẵn sàng”. Mỗi phòng dùng một tài khoản điều khiển thẻ. Chỉ bật trên điện thoại bạn muốn dùng làm loa. Sau khi khởi động lại điện thoại, mở app để kết nối lại nhạc.
5. Đặt thẻ nằm yên sát đầu đọc. Sau hai lần nhận liên tiếp, máy chủ mở một phiên và điện thoại phát bài gần nhất, mặc định là Dạ khúc. Mỗi lần đặt thẻ chỉ mở một phiên. Hẹn tắt nhạc và báo thức vẫn có hiệu lực.
6. Nhấc thẻ ra hẳn. Đầu đọc chờ khoảng hai giây để loại trừ tín hiệu chập chờn. Khi xác nhận vắng thẻ, máy chủ lưu giờ thức và điện thoại dừng nhạc, hiện đánh giá. Thời gian phản hồi còn phụ thuộc đường truyền và chu kỳ kiểm tra trên điện thoại.

Khi mất kết nối, hệ thống chờ lần xác nhận kế tiếp. Nếu thẻ được nhấc lúc XIAO mất mạng, thời điểm kết thúc là lúc máy chủ nhận tín hiệu vắng thẻ. Nút **Thức dậy** cho phép kết thúc sớm. Nhấc thẻ và đặt lại để mở phiên mới. Thẻ không đóng phiên được mở bằng tay. Tắt công tắc khi đang ghi sẽ để bạn kết thúc phiên bằng tay.

[Sơ đồ chân XIAO của Seeed Studio](https://wiki.seeedstudio.com/xiao_esp32s3_getting_started/) · [Thư viện MFRC522](https://github.com/miguelbalboa/rfid/tree/1.4.12)

## Bật và tắt

Công tắc nguồn phải có định mức phù hợp dòng tải của XIAO và cảm biến.
Đo thông mạch để xác định chân COM và vị trí ON/OFF trước khi lắp pin.

```text
Pin (+) ---- công tắc ---- BAT+ XIAO
Pin (−) ----------------- BAT− XIAO
```

- Khi chỉ chạy bằng pin: ON cấp nguồn, ESP32 tự khởi động, kết nối Wi-Fi,
  gửi trạng thái ON trước số đo đầu tiên; sau đó cập nhật mỗi 5 giây.
- OFF cắt nguồn pin khỏi XIAO và các cảm biến lấy nguồn từ 3V3 của XIAO.
  Không có bản tin OFF khi nguồn bị cắt đột ngột. Backend xác định ngoại tuyến
  sau 15 giây không có heartbeat; app kiểm tra mỗi 5 giây, nên thường hiển thị
  “Mất kết nối thiết bị” trong khoảng 15–20 giây kể từ tín hiệu cuối.
- Bật lại tự kết nối và hiển thị số đo mới. Không cần nối D1 xuống GND.
- Cắm USB-C vẫn cấp điện cho board dù công tắc pin OFF. Vì vậy phải rút USB
  và các nguồn phụ khi thử ngắt nguồn hoàn toàn.
- Công tắc ON cho phép sạc pin qua USB-C; OFF ngắt pin khỏi bộ sạc nên pin
  không sạc được. Pin không nối vào chân 3V3 hoặc 5V.
- Mất Wi-Fi hoặc máy chủ không truy cập được cũng khiến app báo ngoại tuyến.
  Thiết bị tự thử kết nối lại khi mạng trở về.

Firmware không đo phần trăm pin và không thay thế mạch bảo vệ pin.

## Đo ánh sáng

ADC 12-bit cho kết quả 0–4095, lấy trung bình 16 mẫu.
App hiện giá trị ADC, điện áp AO theo mV và biểu đồ ADC.
Giá trị này phụ thuộc module và vị trí đặt cảm biến. Hãy che rồi chiếu sáng
để quan sát chiều thay đổi. Muốn đo lux cần hiệu chuẩn hoặc dùng cảm biến lux.
Ngưỡng lux của các cấu hình cũ được lưu riêng và không áp dụng lên ADC.

## Cấu hình và nạp

`include/secrets.h` trên máy đã có cấu hình Wi-Fi và backend riêng.
Nếu đổi IP máy tính, cập nhật VOICE_SERVER_URL trước khi nạp.
Để tạo cấu hình trên máy khác, sao chép `include/VoiceConfig.example.h`
thành `include/secrets.h` rồi điền thông tin kết nối.

Terminal tại thư mục firmware:

```powershell
pio run -e xiao_sensors
pio run -e xiao_sensors -t upload
pio device monitor -e xiao_sensors --baud 115200 --dtr 0 --rts 0
```

Mở `Start-Sleep-AI.cmd` để chạy backend. App chọn nguồn thiết bị thật.
Máy ảo dùng http://10.0.2.2:8080. Board dùng IP LAN của máy tính,
cùng mạng Wi-Fi 2.4 GHz.

## Demo

1. Nạp bản `xiao_sensors` mới qua USB. Xác nhận dữ liệu gửi được kể cả khi D1 hở.
2. Rút USB, đấu công tắc nối tiếp BAT+ như trên, kiểm tra cực tính rồi lắp pin.
3. Bật công tắc, vào Môi trường trên app.
4. Xem nhiệt độ, độ ẩm, ADC và mV cập nhật; che/chiếu sáng để xem ADC thay đổi.
5. Tắt công tắc khi USB đã rút, đợi khoảng 15–20 giây, kiểm tra app báo mất
   kết nối và ô số đo chuyển thành gạch ngang.
6. Bật lại, kiểm tra số đo mới xuất hiện sau khi kết nối Wi-Fi/máy chủ.

Thông báo Serial khi gửi thành công là `Sensors synced` và
`Heartbeat synced (powered ON)`. Dòng `Power-switch firmware` xác nhận bản
firmware mới. Gửi `{"diagnose":true}` và ký tự xuống dòng để xem trạng thái Wi-Fi. Không còn log `OFF status synced`.

## Tài liệu chân

https://wiki.seeedstudio.com/xiao_esp32s3_getting_started/
