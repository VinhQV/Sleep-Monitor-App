# Sleep Monitor 4.6 · Cài đặt và kiểm tra

## Chạy thử nhanh

1. Cài SleepMonitor-4.6-debug.apk trên Android 8 trở lên. Với bản ký cùng khóa, dùng `adb install -r SleepMonitor-4.6-debug.apk` để cập nhật. Nếu Android báo chữ ký khác, giữ bản có nhật ký và thử trên máy ảo riêng.
2. Từ Tổng quan, chọn Nhạc thư giãn hoặc Báo thức. Cho phép thông báo và quyền Báo thức và lời nhắc. Trên Android 14 trở lên, kiểm tra thêm quyền thông báo toàn màn hình. Khi đang mở khóa, Android có thể hiển thị thông báo nổi thay cho màn hình báo thức.
3. Chọn Thống kê → 30 ngày mẫu để xem 30 đêm gần nhất có giờ thức dậy đã qua. Mỗi đêm có 25 bộ số đo phòng giả lập. Cuộn xuống Sleep AI · Kỳ đã chọn để so sánh các đêm ngủ tốt và kém. Chọn Theo tuần để quay lại nhật ký đang dùng. Để xem từng phiên mẫu trong Lịch sử khi có mục kết nối nâng cao, vào Cài đặt → Kết nối thiết bị & máy chủ → Dùng dữ liệu trải nghiệm → Lưu kết nối. Nhật ký trải nghiệm được lưu riêng.
4. Mở Thống kê, chọn kỳ và chạm từng điểm. Vuốt ngang các dãy dài. Chạm Sửa mục tiêu để đặt mục tiêu ngày. Mỗi ngày được tính theo ngày thức dậy, bao gồm các giấc ngắn. Mức thay đổi tính theo số phút trung bình trên ngày có ghi nhận so với kỳ lịch liền trước. Tùy chọn so với khoảng cùng độ dài ngay trước đó.
5. Nhấn Thức dậy và đánh giá. Có thể nhập số lần thức giấc từ 0 đến 99 hoặc để trống. Báo cáo phiên mới nhất và gợi ý cục bộ nằm ở Tổng quan. Chạm Phân tích thêm với Sleep AI khi cần nhận xét từ máy chủ. Cài đặt → Trợ lý giấc ngủ điều khiển chia sẻ số liệu. Tổng hợp 7 ngày, 30 ngày hoặc kỳ đã chọn dùng số liệu nhật ký và môi trường. Ghi chú được loại khỏi yêu cầu AI.

## Máy chủ và ứng dụng

Giải nén dự án vào đường dẫn ngắn. Mở PowerShell tại thư mục dự án. Dùng Node.js 24+, JDK 17 hoặc 21, Android SDK 36 và PlatformIO. Đặt JAVA_HOME, ANDROID_HOME theo máy.

```powershell
cd backend
npm.cmd ci
npm.cmd test
npm.cmd start
```

Máy ảo Android truy cập máy chủ trên máy tính qua http://10.0.2.2:8080. Với điện thoại và XIAO cùng Wi-Fi, đặt biến HOST bằng địa chỉ IPv4 LAN của máy tính trước khi khởi động máy chủ. Dùng cùng URL và cấu hình API của máy chủ cho thiết bị. Dùng [hướng dẫn kết nối từ xa](REMOTE-ACCESS.md) khi ở hai mạng. Cần nâng cấp cả backend và gateway để dùng API mới. SQLite thêm cột awakenings khi mở cơ sở dữ liệu hiện có. Sao lưu thư mục backend/data của bản đang dùng trước khi cập nhật và giữ cấu hình cũ.

Chạy Configure-Cloud-AI.cmd trên máy chủ để cấu hình Gemini theo [AI.md](AI.md). Khóa nhà cung cấp chỉ đặt ở máy chủ. Khi dịch vụ AI gián đoạn, các gợi ý tính bằng quy tắc vẫn hiển thị trên máy. Báo cáo dùng trung bình từng phiên thực có mẫu. So sánh môi trường yêu cầu mỗi nhóm 4–5 và 1–2 sao có ít nhất hai phiên có chỉ số tương ứng. Biểu đồ phân tán yêu cầu ít nhất ba phiên được đánh giá có số đo. Các khác biệt quan sát được cần thêm dữ liệu để kiểm chứng.

Build từ mã nguồn tại cửa sổ khác ở gốc dự án.

```powershell
cd android
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest --max-workers=2
```

## Nhạc thư giãn

Sáu tệp Ogg Vorbis mono 24 kHz, 36 giây mỗi tệp, được tổng hợp riêng bằng tín hiệu âm thanh và giai điệu gốc. Chạm bản nhạc để phát, chạm trái tim để lưu. Nút lặp chuyển giữa lặp một bài và lặp thư viện. Tệp riêng được mở bằng bộ chọn Android và cần còn truy cập được tại nơi lưu.

Một lịch nhạc tại một thời điểm. Đặt số phút chờ hoặc giờ mở, sau đó đặt thời lượng tính từ lúc phát hoặc giờ tắt. Giờ tắt sớm hơn giờ mở được hiểu là ngày hôm sau. Tăng âm trong 6 giây đầu và giảm âm trong 15 giây cuối. Có thể hủy hoặc thay lịch. Khởi động lại khôi phục mốc sắp tới sau khi mở khóa. Mốc mở đã qua được bỏ qua. Báo thức dừng nhạc và hủy hẹn nhạc đang có.

## XIAO ESP32S3 Sense

Khi dùng thẻ ngủ, xem [sơ đồ RC522 và hướng dẫn thử thẻ](../firmware/XIAO-SENSORS.md#thẻ-ngủ-rc522). Nạp môi trường xiao_sensors_rfid để dùng D1 làm chân chọn RC522. Phần sau mô tả bản xiao_sensors cơ bản.

Bản firmware xiao_sensors đọc DHT11 trên D4, tín hiệu ánh sáng AO tại D0. Dữ liệu XIAO là ADC và mV. Lux chỉ dùng cho nguồn đã hiệu chuẩn. Xem [hướng dẫn phần cứng](../firmware/XIAO-SENSORS.md) để cấu hình Wi-Fi và nguồn pin.

Đèn tích hợp nháy khi đến giờ. Để thêm chuông và thao tác trên bo, chuẩn bị một buzzer chủ động 3,3 V, MOSFET kênh N có thông số dẫn ở 2,5–3,3 V như AO3400A, điện trở 100 Ω, 100 kΩ, hai nút nhấn thường hở, dây và nguồn 3,3 V phù hợp tải. Với loại buzzer điện từ, thêm diode dập xung song song tải. Có thể dùng module buzzer kích mức cao 3,3 V đã tích hợp mạch công suất thay cho mạch rời.

Ngắt nguồn USB và pin trong khi đấu dây. Sơ đồ mạch rời dùng nhãn in trên bo.

```text
XIAO D3 (GPIO4) ── 100 Ω ── G MOSFET
                            G ── 100 kΩ ── GND
Nguồn 3V3 ── (+) buzzer (−) ── D MOSFET
                            S ── GND chung
D6 (GPIO43) ── nút Tắt ───────── GND
D7 (GPIO44) ── nút Báo lại ───── GND
Diode nếu dùng   K → 3V3, A → D MOSFET
```

D6/D7 dùng kéo lên nội. D1 để trống. D3 chỉ cấp tín hiệu điều khiển. Với module có sẵn mạch công suất, nối SIG với D3, VCC với 3V3 và GND chung. Nút trên bo báo lại 5 phút. Điện thoại có 5, 10 và 15 phút. Buzzer hoạt động theo nhịp bật/tắt. Âm báo tùy chọn và tăng âm lượng áp dụng cho điện thoại.

```powershell
cd firmware
pio run -e xiao_sensors
pio device list
pio run -e xiao_sensors -t upload --upload-port COMx
pio device monitor -p COMx -b 115200
```

Thay COMx bằng cổng của XIAO. Thiết lập URL và mạng qua portal BOOT theo tài liệu XIAO. Chờ đồng bộ giờ NTP và dòng Sensors synced. Chọn IoT hoặc Cả hai khi tạo lịch. XIAO nhận lịch và gửi xác nhận theo chu kỳ đo 5 giây. Đợi trạng thái XIAO đã xác nhận lịch trước khi ngắt mạng. Thao tác từ điện thoại khi bo ngoại tuyến chỉ đến bo sau khi kết nối lại. Đồng hồ hệ thống cần còn chính xác để báo ngoại tuyến. Sau mất nguồn hoàn toàn, bo cần lấy lại giờ mạng. Lưu tối đa 16 lịch IoT trên mỗi phòng. Giờ lặp ngoại tuyến dùng độ lệch UTC trong lần đồng bộ, phù hợp giờ Việt Nam.

Kiểm tra với bo thật bằng cách đặt giờ sau 2 phút, thử nút D7 và D6, thử tắt từ điện thoại, rồi ngắt Wi-Fi sau khi lịch được xác nhận. Với chế độ IoT, điện thoại dự phòng sau 7 giây nếu chưa nhận tín hiệu đang báo. Các lịch trùng giờ được tắt hoặc báo lại cùng nhau. Báo thức tự ngừng sau 10 phút.

## Kết quả kiểm tra bản Debug ngày 12/12/2026

- Build APK Debug và APK kiểm thử thành công. 23 kiểm thử đơn vị Android và 29 kiểm thử backend đạt.
- 10 kiểm thử trên máy ảo Android 16 đạt trong UpgradeFlowTest, TabNavigationTest và DiaryRedesignTest. Đã kiểm tra phát nhạc khi màn hình tắt, chuyển sang hai báo thức cùng giờ, báo lại, chọn nhạc, tạm dừng, chuyển bài, mở trình sửa báo thức, điều hướng, nhật ký và bộ lọc biểu đồ.
- Đã khởi động lại máy ảo và đối chiếu AlarmManager trước và sau. Cả mốc mở nhạc, tắt nhạc và báo thức 07 giờ đều được khôi phục đúng.
- Đã build PlatformIO xiao_sensors và thử giao thức nhận lịch, xác nhận, báo lại, tắt, đồng bộ lại trên backend bằng các gói tin kiểm thử. Kiểm thử AI dùng dữ liệu kiểm thử và phản hồi mô phỏng. Cần xác minh trực tiếp đường truyền Gemini với khóa của chủ dự án và kiểm tra phần cứng XIAO, cảm biến, LED, còi, nút nhấn và âm thanh trên điện thoại thật.
