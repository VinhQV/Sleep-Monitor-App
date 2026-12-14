# Hoc code Android cua Sleep Monitor

Mo ca thu muc **android** trong Android Studio. Trong VS Code, bam Ctrl+P va go ten file. Bam Ctrl+Shift+V trong VS Code de mo ban xem truoc va bam vao ten file.

## Bat dau voi nut ghi ngu

1. [MainActivity.kt](app/src/main/java/com/example/sleepmonitor/MainActivity.kt) chon man hinh dau tien theo tai khoan. Voi nguoi dung thuong, ham `setContent` goi `SleepApp`.
2. [SleepApp.kt](app/src/main/java/com/example/sleepmonitor/SleepApp.kt) khai bao cac duong dan. Tim `composable("home")`. Cu phap `vm::startSleep` truyen ham cho man hinh de goi khi bam nut.
3. [HomeScreen.kt](app/src/main/java/com/example/sleepmonitor/ui/home/HomeScreen.kt) tim phien co `end == null`. Khi co phien dang mo, nut chuyen thanh Thuc day va goi `wake`.
4. [SleepViewModel.kt](app/src/main/java/com/example/sleepmonitor/viewmodel/SleepViewModel.kt) nhan su kien `startSleep()` hoac `wakeUp()`. Ham `work` dung chung khoa voi `refresh` de cac lan ghi va dong bo chay lan luot.
5. [SleepDiary.kt](domain/src/main/java/com/example/sleepmonitor/domain/SleepDiary.kt) kiem tra phien dang mo va tao hoac ket thuc [SleepSession.kt](domain/src/main/java/com/example/sleepmonitor/domain/SleepSession.kt). Trong `wake()`, tim ly do tai sao app tra ve id cua phien.
6. [SleepRepository.kt](domain/src/main/java/com/example/sleepmonitor/domain/SleepRepository.kt) dinh nghia cac thao tac luu doc. [LocalSleepRepository.kt](data/src/main/java/com/example/sleepmonitor/data/LocalSleepRepository.kt) thuc hien chung bang [LocalStore.kt](data/src/main/java/com/example/sleepmonitor/data/LocalStore.kt) va dong bo phien that qua [Api.kt](data/src/main/java/com/example/sleepmonitor/data/Api.kt).
7. ViewModel cap nhat [AppState.kt](app/src/main/java/com/example/sleepmonitor/viewmodel/AppState.kt). Compose nhan gia tri moi, doi nut va mo `RatingDialog` trong [SleepScreen.kt](app/src/main/java/com/example/sleepmonitor/ui/sleep/SleepScreen.kt) khi co `ratingId`.

**Tu kiem tra bang debugger**

Dat breakpoint tai `SleepDiary.start()`, chay `doubleTapCannotCreateTwoActiveSessions` trong [SleepDiaryTest.kt](domain/src/test/java/com/example/sleepmonitor/domain/SleepDiaryTest.kt). Xem bien `rows` sau hai lan goi. Vi sao chi co mot phien? Sau do doc [DiaryFlowTest.kt](app/src/androidTest/java/com/example/sleepmonitor/DiaryFlowTest.kt) va [DemoDiary.kt](app/src/androidTest/java/com/example/sleepmonitor/DemoDiary.kt) de theo doi tu nut bam den khi mo lai SQLite.

## Bon module trong Gradle

| Thu muc | Trach nhiem | Phu thuoc noi bo |
| --- | --- | --- |
| app | Activity, dieu huong, cac man hinh, ViewModel va dich vu Android | domain, data, designsystem |
| domain | Quy tac Kotlin, mo hinh, thoi gian, thong ke va goi y tai may | Doc lap |
| data | SQLite, JSON, ket noi phong, truy van may chu va AI | domain |
| designsystem | Mau sac, thanh dieu huong, the, nut va bieu do Compose dung chung | domain |

Xem [settings.gradle.kts](settings.gradle.kts) de tim cac module. Trong moi module, code chinh nam o `src/main/java/com/example/sleepmonitor`. Thu muc `app/src/admin` chua diem vao rieng cua ban Admin. Vinh, Jizy va Admin la cac ban build cua app.

## Doc theo chuc nang

| Muon tim hieu | Thu tu mo file |
| --- | --- |
| Ghi tay, sua, xoa | [SleepScreen.kt](app/src/main/java/com/example/sleepmonitor/ui/sleep/SleepScreen.kt) → [SleepDiary.kt](domain/src/main/java/com/example/sleepmonitor/domain/SleepDiary.kt) → [HistoryScreen.kt](app/src/main/java/com/example/sleepmonitor/ui/history/HistoryScreen.kt) → [DetailScreen.kt](app/src/main/java/com/example/sleepmonitor/ui/history/DetailScreen.kt) |
| The RC522 va nhac | [RfidService.kt](app/src/main/java/com/example/sleepmonitor/audio/RfidService.kt) → [CardReading.kt](domain/src/main/java/com/example/sleepmonitor/domain/CardReading.kt) → [MusicService.kt](app/src/main/java/com/example/sleepmonitor/audio/MusicService.kt). May chu quan ly phien. Dien thoai theo doi id phien de bat va tat nhac. |
| Nhac va bao thuc | [MusicScreen.kt](app/src/main/java/com/example/sleepmonitor/audio/MusicScreen.kt) → [MusicLibrary.kt](app/src/main/java/com/example/sleepmonitor/audio/MusicLibrary.kt) → [MusicTimer.kt](app/src/main/java/com/example/sleepmonitor/audio/MusicTimer.kt) → [Scheduler.kt](app/src/main/java/com/example/sleepmonitor/alarm/Scheduler.kt) → [Timing.kt](domain/src/main/java/com/example/sleepmonitor/alarm/Timing.kt) → [WakeService.kt](app/src/main/java/com/example/sleepmonitor/alarm/WakeService.kt) |
| Moi truong va du lieu mau | [EnvironmentScreen.kt](app/src/main/java/com/example/sleepmonitor/ui/environment/EnvironmentScreen.kt) → [DeviceRepository.kt](data/src/main/java/com/example/sleepmonitor/data/DeviceRepository.kt) → [IoTRepository.kt](data/src/main/java/com/example/sleepmonitor/data/IoTRepository.kt) → [RoomSimulation.kt](domain/src/main/java/com/example/sleepmonitor/domain/RoomSimulation.kt) va [DemoMonth.kt](domain/src/main/java/com/example/sleepmonitor/domain/DemoMonth.kt) |
| Thong ke tuan, thang, tuy chon | [StatisticsScreen.kt](app/src/main/java/com/example/sleepmonitor/ui/stats/StatisticsScreen.kt) → [NightReport.kt](domain/src/main/java/com/example/sleepmonitor/domain/NightReport.kt) → [NightRepository.kt](data/src/main/java/com/example/sleepmonitor/data/NightRepository.kt) → [ReportCharts.kt](app/src/main/java/com/example/sleepmonitor/ui/stats/ReportCharts.kt), [RatingCharts.kt](app/src/main/java/com/example/sleepmonitor/ui/stats/RatingCharts.kt) va [HeatCalendar.kt](app/src/main/java/com/example/sleepmonitor/ui/stats/HeatCalendar.kt) |
| Goi y tai may | [PersonalCoach.kt](domain/src/main/java/com/example/sleepmonitor/domain/PersonalCoach.kt) va [RoomInsights.kt](domain/src/main/java/com/example/sleepmonitor/domain/RoomInsights.kt) xu ly so lieu va nguong da dat. |
| Tro ly AI | [ChatScreen.kt](app/src/main/java/com/example/sleepmonitor/ui/chat/ChatScreen.kt) → [ChatViewModel.kt](app/src/main/java/com/example/sleepmonitor/viewmodel/ChatViewModel.kt) → [AssistantContext.kt](app/src/main/java/com/example/sleepmonitor/viewmodel/AssistantContext.kt) → [AssistantApi.kt](data/src/main/java/com/example/sleepmonitor/data/AssistantApi.kt) → [ChatStream.kt](data/src/main/java/com/example/sleepmonitor/data/ChatStream.kt) |
| Bao cao AI | [CoachCard.kt](app/src/main/java/com/example/sleepmonitor/ui/stats/CoachCard.kt) → [ReportContext.kt](data/src/main/java/com/example/sleepmonitor/data/ReportContext.kt). Xem cac truong duoc gui di khi bat ca nhan hoa. |
| Quan tri | [AdminActivity.kt](app/src/admin/java/com/example/sleepmonitor/AdminActivity.kt) → [AdminConsole.kt](app/src/main/java/com/example/sleepmonitor/ui/admin/AdminConsole.kt) → [AdminViewModel.kt](app/src/main/java/com/example/sleepmonitor/ui/admin/AdminViewModel.kt) → [AdminData.kt](app/src/main/java/com/example/sleepmonitor/ui/admin/AdminData.kt) |
| Cac tab Admin | [OverviewPage.kt](app/src/main/java/com/example/sleepmonitor/ui/admin/OverviewPage.kt) · [MemberPage.kt](app/src/main/java/com/example/sleepmonitor/ui/admin/MemberPage.kt) · [DevicePage.kt](app/src/main/java/com/example/sleepmonitor/ui/admin/DevicePage.kt) · [EventPage.kt](app/src/main/java/com/example/sleepmonitor/ui/admin/EventPage.kt) |
| Giao dien dung chung | [Theme.kt](designsystem/src/main/java/com/example/sleepmonitor/ui/theme/Theme.kt) → [Layout.kt](designsystem/src/main/java/com/example/sleepmonitor/ui/components/Layout.kt) → [Actions.kt](designsystem/src/main/java/com/example/sleepmonitor/ui/components/Actions.kt) → [SleepCards.kt](designsystem/src/main/java/com/example/sleepmonitor/ui/components/SleepCards.kt) va [SensorCards.kt](designsystem/src/main/java/com/example/sleepmonitor/ui/components/SensorCards.kt) |

## Doc cac bai kiem thu

- [AppFlowTest.kt](app/src/androidTest/java/com/example/sleepmonitor/AppFlowTest.kt) mo giao dien, ghi va sua phien, kiem tra thong ke va nguong moi truong. [DiaryFlowTest.kt](app/src/androidTest/java/com/example/sleepmonitor/DiaryFlowTest.kt) mo lai co so du lieu de kiem tra ket qua.
- [RoomFlowTest.kt](app/src/androidTest/java/com/example/sleepmonitor/RoomFlowTest.kt) gui nhiet do, do am, anh sang va trang thai the gia lap den backend. Theo doi bien `id` de xem nhac va nhat ky cung tham chieu den mot phien.
- [AssistantFlowTest.kt](app/src/androidTest/java/com/example/sleepmonitor/AssistantFlowTest.kt) thu bat va tat ca nhan hoa, gui cau hoi, thu lai, dung tra loi va xoa hoi thoai. [ReminderDeliveryTest.kt](app/src/androidTest/java/com/example/sleepmonitor/ReminderDeliveryTest.kt) mo app tu thong bao. [UpgradeFlowTest.kt](app/src/androidTest/java/com/example/sleepmonitor/UpgradeFlowTest.kt) thu nhac, bao thuc cung gio va bo loc thong ke.

## Tu chay kiem thu

Trong PowerShell, tai thu muc `android`, chay tung lenh phu hop.

```powershell
.\gradlew.bat :domain:testDebugUnitTest :app:testDebugUnitTest
.\gradlew.bat :app:assembleDebug :app:assembleVinh :app:assembleAdmin :app:assembleJizy
```

De thu luong ghi ngu tren may ao Android rieng co du lieu thu nghiem, mo mot may ao va chay lenh sau. Bai test tao, sua va danh dau xoa mot phien demo.

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.class=com.example.sleepmonitor.DiaryFlowTest" "-Pandroid.testInstrumentationRunnerArguments.isolated=true"
```

De thu toan bo, dung may ao Android rieng voi du lieu thu nghiem. Cac bai nay thay doi nhat ky, cai dat, bao thuc va hoi thoai tren may ao. Cap quyen thong bao va quyen dat bao thuc chinh xac cho ban Debug. Tai thu muc goc cua du an day du, chay `node backend/test/android-fixture.js` voi Node.js 24 va cac thu vien cua backend da cai. May chu thu nghiem can cong 8080, luu du lieu trong RAM va gia lap cau tra loi AI. Tu thu muc `android` o cua so PowerShell thu hai, chay lenh sau.

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest "-Pandroid.testInstrumentationRunnerArguments.isolated=true"
```
