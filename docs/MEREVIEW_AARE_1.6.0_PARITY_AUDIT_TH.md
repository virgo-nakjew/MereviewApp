# Mereview — AARE v1.6.0 parity audit (Thai)

## ขอบเขตบังคับของ Mereview parity

เป้าหมายคือพอร์ตความสามารถของ AARE v1.6.0 ที่อยู่ในขอบเขตด้านล่างให้ครบ โดยรักษา UI, architecture และ implementation ของ Mereview เป็นหลัก ไม่ใช่แทนที่ Mereview ด้วย AARE

### สิ่งที่ห้ามนำเข้าจาก AARE

- **ห้ามนำ AARE Keyboard มาใช้** ทั้งรูปลักษณ์ โค้ด และ input flow; ต้องคง Mereview Keyboard ที่ผู้ใช้ยืนยันแล้วว่าใช้งานได้
- **ไม่พัฒนาและไม่พอร์ต Driving Rules หรือ App Restrictions** เช่น Parked Only, Audio Only, Navigation Only, การห้ามใช้แอปบางตัว หรือการบังคับให้แอปเปิดได้เฉพาะสถานการณ์ที่กำหนด
- ห้ามเพิ่ม UI, setting, service หรือ policy ที่จำกัดการเปิด/ใช้งานแอปด้วยเงื่อนไขข้างต้น
- การขอสิทธิ์ Android ตามระบบปฏิบัติการยังคงทำได้ตามปกติ แต่ต้องไม่สร้างกฎจำกัดการใช้แอปของผู้ใช้ขึ้นมาเอง

### ข้อกำหนดรักษาฟีเจอร์เดิม

- คง Mereview Keyboard และ Browser keyboard; ห้ามแก้ไขโดยไม่เกี่ยวกับงานและไม่มีเหตุจำเป็นที่พิสูจน์ได้
- คง Root > Shizuku > Standard ตามความสามารถและสิทธิ์ที่อุปกรณ์มี ห้ามเลือก backend ที่ไม่มีสิทธิ์รองรับ
- คง Virtual Display, Fullscreen, Split Screen, Phone Screen, Dashboard, App Launcher, Browser, Settings Backup/Restore และระบบเดิมที่ผ่านการทดสอบ
- เพิ่มงานแบบแยกส่วน ตรวจ dependency และผลกระทบก่อนแก้ shared components; หลีกเลี่ยงการแทนที่ไฟล์ทั้งโมดูลจาก upstream
- ฟีเจอร์ใหม่ที่ต้องใช้สิทธิ์หรือเข้าถึงข้อมูลส่วนตัวต้องมี opt-in และ fallback ที่ไม่ทำให้ฟีเจอร์เดิมหยุดทำงาน
- ไม่ถือว่าการเพิ่ม source code เท่ากับเสร็จ ต้องมี build/test และผลทดสอบจริงก่อนปิดงาน โดยไม่ให้ผู้ช่วยรัน Build/CI เอง เว้นแต่ผู้ใช้สั่งโดยตรง

---

ฐานเทียบ: [AARE v1.6.0](https://github.com/prototux/AARE/releases/tag/v1.6.0)
สาขาพัฒนา: `beta/package-name` — PR #3

เอกสารนี้เป็นรายการติดตามงาน ไม่ใช่คำยืนยันว่าฟีเจอร์ที่มีชื่อคล้ายกันทำงานเทียบเท่า AARE แล้ว
ทุกการพอร์ตต้องตรวจ dependency, สิทธิ์ที่ต้องใช้, การทำงานบน Root/Shizuku/Standard และผลกระทบต่อ Virtual Display/Keyboard ก่อนปิดงาน

## สถานะที่ลงโค้ดแล้วในสาขานี้

| ฟีเจอร์ | สถานะ | หมายเหตุ |
|---|---|---|
| Settings Backup / Restore JSON | เพิ่มแล้ว — ยังไม่ Build/Test | ใช้ SAF, ตรวจชนิดข้อมูล, จำกัดขนาดไฟล์, ไม่ส่งออก browser URL / ปลายทางล่าสุด และบล็อกค่าที่มีผลต่อความปลอดภัย |
| Shizuku one-tap permission setup | เพิ่มแล้ว — ยังไม่ Build/Test | ให้เฉพาะ runtime permissions ที่แอปประกาศขอใน Android เวอร์ชันนั้น และ notification access; มีหน้ารายงานผล |
| ป้องกัน Android Auto แย่งการเชื่อมต่อ | เพิ่มแล้ว — ยังไม่ Build/Test | ปิด/เปิด Android Auto ด้วย Shizuku; ต้องยืนยันก่อนปิด; ใช้ disable-user/enable เท่านั้น ไม่ถอนแอปหรือล้างข้อมูล |

## ฟีเจอร์ที่มีฐานใน Mereview แต่ต้องเทียบกับ v1.6.0

| กลุ่ม | สิ่งที่มีอยู่ | งานที่ยังต้องตรวจ/เติม |
|---|---|---|
| Split screen | มี SplitScreenContent และ SmartNavigationLayer ของ Mereview | เทียบ divider/knob/D-pad, การจำสัดส่วน, การจัดการพื้นที่จอจริง และพฤติกรรมตอนหมุนจอ |
| Dashboard / App rail | มี DashboardInfo, DashboardWidgets และ rail UI; มี Calendar Agenda 1–3 รายการ, แสดง/ซ่อนสถานที่, สลับ Calendar/Notifications, Map always big, media-before-map, เลือกแอป Rail, Compact Rail, spacing และ toggles สำหรับ Phone/Notifications ใน App Launcher — ยังไม่ Build/Test | ยังต้องเพิ่ม agenda สูงสุด 5 รายการพร้อม fit ตามพื้นที่จริง, widget visibility/order แบบอิสระ, dashboard presets และ default media app |
| App hosting / permissions | มี GenericAppCatalog และ HostedAppDisplayController | เทียบ standalone app permissions, assistant flow และข้อจำกัดด้านสิทธิ์ Root/Shizuku/Standard เท่านั้น; ไม่ทำ Driving Rules หรือ App Restrictions |
| Audio | มี CarAudioOut, MicRouter และ capture หลายวิธี | เพิ่ม Car Microphone และ Root audio split แยกเพลง/เสียงนำทางแล้ว (ยังไม่ Build/Test); ยังต้องตรวจ Shizuku audio capture และการ fallback |
| Wireless | มี WirelessReceiver, WirelessAutoStarter และ WirelessConnector | เพิ่ม Android Companion Device association และปรับ wireless reconnect ให้ตรวจสถานะ Bluetooth/การจับคู่ก่อน retry แล้ว (ยังไม่ Build/Test); ยังต้องเทียบ Shizuku Wi-Fi approval และ compatibility ของ adapter |
| Touch / input | มี TouchMapper และ MirrorTouchService | เพิ่ม touchpad navigation, key injection, long-press/metastate และ feedback แล้ว (ยังไม่ Build/Test); ยังต้องเทียบ D-pad/knob และ key remapping เพิ่มเติม |
| Navigation / sensors | มี navigation status และ sensor channel พื้นฐาน | เทียบ maneuver/lane/turn arrows, signal strength, night sensor และข้อมูลรถเพิ่มเติม |

## ฟีเจอร์ที่ยังต้องพอร์ตจาก AARE v1.6.0

1. ปรับปรุง Shizuku audio capture และตรวจการ fallback ระหว่าง Root / Shizuku / Standard
3. Media video บนจอรถขณะจอด
4. Assistant invocation และลิงก์ `aare://` สำหรับ car tools
5. Vehicle-specific quirks จาก `vehicles.json` และหน้าตั้งค่ารถ
6. หน้า Car Data/DTC viewer (เพิ่ม decoder/catalogue แล้ว แต่ยังไม่ผูก UI)
7. Navigation/sensor protocol fields และข้อมูลรถที่เพิ่มใน v1.6.0
8. ปรับปรุง Desktop Head Unit simulator และ regression tests

### Car Microphone ที่เพิ่มแล้ว (ยังไม่ Build/Test)

- เปิดใช้งานได้เฉพาะเมื่อผู้ใช้ opt-in ในหน้า Audio settings
- ทำงานบน Android 10+ เมื่อ Shizuku ทำงานและได้รับอนุญาต
- ใช้ไมโครโฟนรถแทนไมโครโฟนมือถือสำหรับ voice typing / voice recorder / voice messages ที่ใช้ audio source ที่รองรับ
- ไม่เปลี่ยนเส้นทางเสียงการโทร และยกเว้น UID ของ Mereview เอง
- ตรวจจับเมื่อแอปเริ่ม/หยุดบันทึกเสียง เปิดไมค์รถเมื่อจำเป็น และคืนไมค์มือถือหลังไม่มีแอปบันทึกเสียง 1.5 วินาที
- หาก Shizuku หรือ Audio Policy ใช้ไม่ได้ จะไม่เปลี่ยนไมค์ของแอปอื่น

## ลำดับพอร์ตถัดไป

1. Dashboard / Rail / Widgets / Compact mode และการเลือกแอปบน Rail
2. Car Data / DTC / Vehicle Quirks / Sensors
3. Media Video และการปรับปรุง Audio
4. Assistant Links / Calls / WhatsApp Calls
5. AAP Protocol / Wireless Adapter / USB / Desktop Head Unit
6. เมนูเลือก implementation AARE หรือ Mereview เฉพาะฟีเจอร์ที่มีระบบคู่กันจริง

## กติกาป้องกัน regression

- ไม่แทนที่ไฟล์ทั้งโมดูลจาก upstream โดยไม่เทียบ diff และ dependency ก่อน
- ไม่แก้โค้ด Virtual Display, AppLauncher, Keyboard หรือ permission selection นอกเหนือจากที่จำเป็นต่อฟีเจอร์นั้น
- ฟีเจอร์ Root ต้องไม่ถูกเรียกบนเครื่องที่ไม่มี Root; ฟีเจอร์ Shizuku ต้องตรวจ binder/permission ก่อน; Standard ต้องยังใช้งานฟีเจอร์พื้นฐานได้
- ฟีเจอร์ที่เปิดพอร์ตหรือเปลี่ยนสิทธิ์ต้องเป็น opt-in และมีคำอธิบาย/การยืนยันที่ชัดเจน
- ทุกกลุ่มต้องมี unit tests และตรวจ build ในเครื่องก่อนให้ผู้ใช้ทดสอบบนโทรศัพท์/จอรถ
- ระหว่างที่ยังไม่ได้ Build/Test ห้ามระบุว่าฟีเจอร์พร้อมใช้งานจริง


### Bluetooth Pairing ที่เพิ่มแล้ว (ยังไม่ Build/Test)

- ส่ง phone Bluetooth address ใน AAP Bluetooth pairing request; ผู้ใช้กำหนด address เองได้เมื่อ Android ซ่อนไว้
- รับ passkey/PIN ที่จอรถส่งมา แล้วตรวจเทียบกับ Android pairing request
- ส่งผล authentication กลับไปยังจอรถเฉพาะเมื่อข้อมูลครบและโปรโตคอลรองรับ
- การจับคู่ผ่าน Shizuku เป็น opt-in และปิดไว้เป็นค่าเริ่มต้น
- จำกัดอุปกรณ์เป้าหมายเป็น Bluetooth address ที่จอรถประกาศใน session ปัจจุบันเท่านั้น
- PIN หรือ numeric comparison จะถูกยืนยันผ่าน helper เมื่อการตรวจสอบตรงกัน; หาก helper ใช้ไม่ได้จะปล่อยให้ Android แสดงหน้าต่างจับคู่ตามปกติ
- มี timeout และยุติ helper เมื่อจับคู่สำเร็จ/ล้มเหลวหรือ session จบ


### Root audio split ที่เพิ่มแล้ว (ยังไม่ Build/Test)

- เพิ่ม root helper แบบ multiplex เพื่อเปิด audio policy แยก media กับ navigation guidance ใน process เดียว
- มี framed PCM streams, command/reply protocol, bounded ring buffer และการแยก stream เพื่อไม่ให้ audio thread ของเพลงบล็อกเสียงนำทาง
- เมื่อ Root audio policy เริ่มไม่ได้ จะลอง root mixed capture ต่อ แล้วค่อย fallback ไปยังวิธีอื่นตามลำดับที่มี
- ไม่เปิด root เองอัตโนมัติ: ต้องผ่านการตรวจสิทธิ์ Root และเปิดการตั้งค่า root audio ก่อน


### Touchpad / key input ที่เพิ่มแล้ว (ยังไม่ Build/Test)

- อ่าน touchpad descriptor ของจอรถ และเปิด focus navigation เฉพาะเมื่อรถระบุว่า touchpad ใช้ควบคุม UI
- คำนวณระยะ swipe จากขนาดจริงและ sensitivity ของ touchpad; ปรับ threshold ได้ระหว่าง session
- swipe เลื่อน focus ด้วย D-pad และส่ง feedback กลับไปยังรถเมื่อ focus เปลี่ยนหรือเลือก
- แปลง key reports เป็น Android key events ที่รักษา metastate, repeat count, downTime และ long-press
- HOME ยังคงใช้ long-press เฉพาะเมื่อรถส่ง flag มา เพื่อไม่ให้การกดสั้นกลายเป็นออกจากหน้าจอ
- เพิ่ม unit tests สำหรับ touchpad thresholds, swipe และ key injection


### Android Companion Device สำหรับ Wireless ที่เพิ่มแล้ว (ยังไม่ Build/Test)

- จดจำที่อยู่ Bluetooth ของรถคันที่เชื่อมต่อไร้สายล่าสุด
- บน Android 13+ แสดงปุ่มผูกรถคันล่าสุดกับ Android Companion Device Manager พร้อมหน้าต่างยืนยันของระบบ
- Android เริ่ม CarPresenceService เมื่อรถที่ผูกไว้กลับมาอยู่ในระยะ Bluetooth และบริการจะเริ่มการเชื่อมต่อไร้สายของ Mereview
- แสดงรายการรถที่ผูกไว้และให้ยกเลิกการผูกได้
- ปิด service โดยค่าเริ่มต้นบน Android ต่ำกว่า 13


### Wireless reconnect ที่ปรับปรุงแล้ว (ยังไม่ Build/Test)

- จำกัดการ reconnect เป็น 5 ครั้ง โดยรอ 3, 6, 9, 12 และ 15 วินาที
- รีเซ็ตงบ retry เมื่อ session ทำงานต่อเนื่องอย่างน้อย 60 วินาที
- ไม่ reconnect เมื่อผู้ใช้สั่งหยุด ปิด Wireless ยกเลิก pairing หรือรถส่งคำสั่งจบ session ตามปกติ
- เฝ้าดู Bluetooth ACL disconnect ของรถ หาก Bluetooth หลุดใกล้ช่วง Wi-Fi หลุด จะถือว่าอาจปิดรถ/ดับเครื่องและยุติการ retry
- ตรวจว่ารถยัง paired อยู่ก่อนเริ่ม retry แต่ละครั้ง


## เพิ่มเติมจากการตรวจเทียบซอร์ส v1.6.0

### รายการฟีเจอร์ที่ต้องทำ parity (ครอบคลุม v1.5.0–v1.6.0)

| กลุ่ม | รายการจาก AARE | สถานะ Mereview หลังตรวจ | แนวทาง |
|---|---|---|---|
| Browser | Browser บนจอรถ, address/search, page keyboard | Mereview Browser มีระบบของตนเอง; เพิ่ม AARE Browser แยกเป็นรายการอีกตัว | แสดงทั้งสองแอปให้เลือก ไม่รวม/เขียนทับกัน |
| Apps / hosting | Car App Library, media, messaging, phone apps, standalone apps, app permissions (ไม่รวม driving restrictions) | มีฐาน Car App/Media/Messaging/Virtual Display; ต้องตรวจ parity ต่อรายระบบ | เพิ่มกฎเลือก backend AARE/Mereview เฉพาะส่วนที่ทับซ้อน |
| Dashboard / rail | configurable dashboard, widget ordering, rail apps/widgets, compact layout, home presets | มี Calendar Agenda 1–3 รายการ, media/map order, map size, rail app selection/compact/spacing และ launcher visibility; ยังต้องเพิ่ม arbitrary widget order/visibility, presets และ default media app | ใช้ UI Mereview เป็นค่าเริ่มต้น เพิ่มตัวเลือก AARE เมื่อมี implementation คู่กัน |
| Car appearance | AARE/Android Auto/CarPlay styles, Night, Retro, High Contrast, accent colors | มีธีม Mereview บางส่วน; ต้องตรวจรายการสี/เลย์เอาต์กับ v1.6.0 | แยกตัวเลือกธีม AARE และ Mereview |
| Media | media browsing, search, metadata, playback source, media video while parked, video codec/bitrate controls | มี MediaHub และหน้าเล่นเพลง; Video และ codec options ยังต้องพอร์ต/ตรวจ | แสดง Media ของทั้งสองระบบถ้าตัว catalog แยกกันได้ |
| Calls / voice | phone screen, call controls, movable in-call bar, speaker/mic routing, VoIP | มี Phone/Call UI และ Car Mic บางส่วน; ต้องเทียบ HFP, VoIP, speaker routing | เลือก provider เฉพาะระบบที่ชนกัน |
| Assistant | assistant bar, assistant selection, invocation, assistant links (`aare://`) | มี assistant bar/invocation พื้นฐาน; deep links ยังไม่ครบ | เพิ่ม AARE Assistant Links แยกจาก Mereview intents |
| Vehicle / diagnostics | `vehicles.json`, per-car quirks, DTC catalog/decoder, Car Data viewer, sensor data | มี CarData พื้นฐาน; DTC/vehicle overrides และ UI ยังไม่ครบ | แยกข้อมูลรถตามรุ่น และให้เลือกแหล่งข้อมูลเมื่อซ้ำกัน |
| Navigation / cluster | navigation status bridge, maneuver/lane/turn icons, cluster display, phone guidance | มี navigation status/cluster พื้นฐาน; ต้องเทียบ protocol fields และ edge cases | รักษาระบบเดิม เพิ่มความสามารถ AARE ที่ขาด |
| Input | touch mapping, touchpad/rotary/D-pad, key mapping, feedback | เพิ่ม touchpad/key injection ใน PR; ยังไม่ Build/Test | ตรวจ parity กับรถจริงและมี fallback |
| Wireless / transport | WPP, pairing, companion device, reconnect, USB reattach, local network security | เพิ่ม pairing/companion/reconnect บางส่วน; protocol และ USB edge cases ยังต้องตรวจ | พอร์ตเฉพาะ protocol/transport ที่ยังขาด |
| Certificates / security | download/update/expiry, trust, refusal reasons, protocol trace/redaction | มี certificate flow บางส่วนจากฐาน 1.4; ต้องตรวจ expiry/refusal/trace | ไม่ลดระดับ trust หรือข้ามการยืนยันความปลอดภัย |
| Developer tools | Desktop Head Unit, simulator, connection log, protocol trace | มี Desktop Head Unit จากฐานเดิม; ต้องเทียบ simulator/input/audio/GPS/trace | ทำให้ใช้ทดสอบ Mereview โดยไม่กระทบ release app |
| Setup / maintenance | Shizuku setup, settings backup, update/about | เพิ่ม backup/restore และ Shizuku setup ใน PR; About/update parity ยังต้องตรวจ | แยกการตั้งค่าของแต่ละระบบเมื่อมีความหมายต่างกัน |

### การแยกแอป Browser

- เพิ่มรายการ `AARE Browser` แยกจาก `Mereview Browser` ในเมนูแอปและรายการจัดลำดับแอป
- ทั้งสองรายการเปิดหน้าจอคนละ implementation และมี WebView แยกกัน; URL เริ่มต้นยังใช้ Google เป็นค่าเริ่มต้นเหมือนกัน แต่การตั้งค่าและข้อมูลภายในไม่ควรถูกรวมกัน
- เพิ่ม AARE Browser ลงในรายการ Split Screen ด้วย
- ใช้ไอคอน Browser เดียวกันในรอบแรกเพื่อไม่เพิ่ม asset ที่ยังไม่ได้ออกแบบ; ชื่อแอปเป็นตัวแยก
- โค้ดเพิ่มแล้ว แต่ยังไม่ได้ Build/Test จึงยังไม่ถือว่าพฤติกรรมพร้อมใช้งาน

### ลำดับงานต่อจากนี้

1. ตรวจและพอร์ต Dashboard/rail configuration, launcher search และแอปคู่ขนานให้ครบ
2. พอร์ต Car Data/DTC/vehicle overrides และ sensor/navigation fields
3. พอร์ต Media Video, codec/bitrate และ audio fallback
4. พอร์ต Assistant Links, calls/VoIP และ standalone app permissions ที่จำเป็นต่อการเปิดแอป
5. ปิดงาน protocol/wireless/certificates/Desktop Head Unit ด้วย regression coverage

## ตรวจ Release Notes แบบแยกเวอร์ชัน: AARE 1.5.0 และ 1.6.0

ผลตรวจจาก GitHub tags/release:
- ฐานของ Mereview คือ AARE v1.4.0 ตามที่กำหนด
- AARE v1.5.0 เพิ่มกลุ่มความสามารถด้าน browser, hosted phone apps, ICarProjection, vehicle quirks, car data, certificate handling, themes, configurable dashboard, car microphone, Bluetooth pairing, touchpad และ settings backup/setup
- AARE v1.6.0 มีการเปลี่ยนแปลงจาก v1.5.0 จำนวน 473 commits และ 300 ไฟล์ (13,279 additions / 1,012 deletions) จึงต้องตรวจทั้ง UI, protocol, transport, audio และ diagnostics ไม่ใช่ดูเฉพาะเมนูแอป

### AARE 1.5.0 — รายการที่ต้องเทียบ

| หมวด | ฟีเจอร์ที่เพิ่มใน AARE 1.5.0 | สถานะ Mereview |
|---|---|---|
| Transport / compatibility | wireless phone_info + ping, Bluetooth phone announcement, input-service selection, USB reconnect/re-attach, Wi-Fi projection channel, protocol 1.5 message compatibility, accessory permission handling | มีระบบ USB/Wireless พื้นฐาน; เพิ่ม companion/reconnect/pairing ใน PR แต่ protocol edge cases และ announcement ยังต้องเทียบ |
| Audio | AAC sink handling, audio recovery เมื่อ head unit ไม่ ACK, audio crackle/nav voice fixes, root audio ผ่าน su/app_process, Shizuku audio แยก music/nav | มี capture หลายวิธีและเพิ่ม root split ใน PR; ยังต้องเทียบ sink negotiation, ACK/backpressure และ fallback |
| Video / display | codec negotiation (รวม H.265), encoder reset/recovery, redraw เมื่อไม่มี frame, pinch routing, keep standalone apps alive during screen sleep | มี Virtual Display/Video พื้นฐาน; ต้องตรวจ codec, encoder recovery, pinch, wake/sleep และ focus |
| Touch / input | unified touch mapper, input feedback, key mapping, in-call bar movable | เพิ่ม touchpad/key injection ใน PR; touch mapping geometry และ in-call bar ยังต้องตรวจ |
| Apps / host | AARE Browser, ordinary phone apps via Root/Shizuku while parked, Google Maps ICarProjection host core, Xposed host-compatibility hooks (optional), navigation app recognition, messaging classification, phone-screen permission diagnostics | มี Mereview Browser/Virtual Display; เพิ่ม AARE Browser แยกแล้ว; ICarProjection, Xposed hooks และ per-app host compatibility ยังขาด |
| Car apps | permission prompts, navigation apps excluded from messaging, numbered search results, map card behavior on narrow screens, surface rebuild on resize, timeout for apps that do not answer | มี Car App Library hosting; ต้องเทียบ permission, filtering, resize/failure recovery และ map card |
| Dashboard / UI | music-before-map option, animated media progress, usable map card zoom + slim turn card, configurable dashboard, multiple car styles and accent color | มี dashboard/rail และธีมของ Mereview; ต้องเพิ่มตัวเลือกและการจัดลำดับตาม AARE ให้ครบ |
| Vehicle / diagnostics | per-vehicle overrides in vehicles.json, car data viewer | มี CarData พื้นฐาน; ยังขาด vehicles.json matching/override และหน้า viewer ให้ครบ |
| Certificates / setup | certificate download on refusal, classify refusal vs dropped link, expired cert handling, automatic update/warning, About page | มี certificate flow บางส่วน; ต้องตรวจ expiry/update/reason handling และ About |
| Calls / microphone | calls use phone speaker/mic option, car microphone for phone apps (Shizuku, opt-in) | เพิ่ม Car Microphone แล้ว; speaker/mic call routing ยังต้องเทียบ |

### AARE 1.6.0 — รายการที่ต้องเทียบ

| หมวด | ฟีเจอร์ที่เพิ่ม/ปรับใน AARE 1.6.0 | สถานะ Mereview |
|---|---|---|
| Dashboard | Map always big, configurable calendar agenda, map fallback, dashboard map/media ordering | เพิ่ม Map always big และสลับ Map/Media ก่อนแล้ว — ยังไม่ Build/Test; Calendar ยังเป็น next event รายการเดียว ไม่ใช่ agenda ที่ปรับแต่งได้เต็มรูปแบบ |
| App launcher / rail | search in car app list, choose rail apps, compact rail, configurable status widgets and spacing, hide built-in Phone/Notifications, default media app, calendar icons | เพิ่ม app search, เลือกแอปบน Rail, Compact Rail, spacing และ status widget toggles แล้ว — ยังไม่ Build/Test; hide built-ins จาก App Launcher, default media app และ calendar icons ยังต้องตรวจ/เติม |
| Car appearance | car screen text/control size, auto night mode from phone light sensor, hide clock/signal/battery drawn by head unit, dropdowns for long settings lists, knob/D-pad control audit | มี scaling/theme/focus บางส่วน; sensor-driven night mode, hide native status, sizing controls และ control audit ยังต้องทำ |
| App behavior | per-app workarounds ที่ไม่จำกัดการใช้งาน, keep recents, app theme colors, default action countdown, map header refresh rule | มี app hosting; per-app workarounds, quirks, theme color และ countdown ยังขาด (ไม่ทำ driving rules หรือ app restrictions) |
| Assistant | assistant links (aare://), phone assistant without car app, voice button second press stops, stop button in assistant bar | มี assistant invocation/bar พื้นฐาน; deep link และ stop lifecycle ยังขาด |
| Calls | WhatsApp contact calls, Bluetooth call fixes, optional phone speaker/mic | มี phone/call UI; WhatsApp call integration และ call audio routing ยังขาด |
| Home automation | Home actions with MQTT/HTTP buttons and values on car screen | ยังไม่มี |
| Media / video | show media app video while parked, media timestamps/UI config updates/key frames, overflow recovery, ACK accounting/audio format choice, music ducking under assistant speech | มี MediaHub/audio; video-on-car และ protocol-level media stream handling ยังต้องพอร์ต |
| Navigation / sensors | newer sensor protocol, one sensor request at a time, energy model, always-on signal strength, maneuver types, legacy turn events, lanes and turn arrows | มี navigation/sensor basics; fields และ protocol behavior ยังไม่ครบ |
| Car data / diagnostics | DTC decoding, vehicles.json year/head-unit/protocol matching, built-in per-car quirks and a Car quirks settings page | มี CarData บางส่วน; DTC decode, matching rules และ UI override ยังขาด |
| Protocol | newer protobuf messages/fields, protocol 6.2 response for newer head units, control channel/frame/ping/bye-bye hardening | ต้องตรวจเทียบ AAP protocol schema และ session state machine ทั้งชุด |
| Wireless / USB | wireless adapter compatibility handshake, self-reconnect, companion association, USB bootstrap/accessory fixes and fresh-link recovery | เพิ่ม companion/reconnect แล้ว; adapter handshake และ USB lifecycle ยังต้องเทียบ |
| Input / split | steering-wheel key remapping, touch at lower resolution, 480dp rail layout, touchpad sensitivity updates, split divider control by knob/D-pad | เพิ่ม touchpad/key injection แล้ว; key remapping, responsive geometry และ split divider control ยังต้องตรวจ |
| Audio permissions | Shizuku capture priority/buffer/recovery, root-only split audio, persistent screen-capture consent | เพิ่ม Car Mic/root split; capture priority/buffer/consent persistence ยังต้องเทียบ |
| Settings / updates | update check on resume/every 6 hours and Check now, Shizuku one-tap permission setup, JSON backup/restore, About | เพิ่ม Shizuku setup/backup แล้ว; update checker/About parity ยังต้องตรวจ |
| Developer / diagnostics | verbose protocol trace, sent-message/video-channel details, car keys in connection log, Desktop Head Unit identity/fault/discovery options | มี Desktop Head Unit/log พื้นฐาน; simulator controls, privacy redaction และ trace coverage ยังขาด |

### กติกาเลือก implementation AARE / Mereview

1. แอปที่ทำหน้าที่ใกล้เคียงกันแต่เป็นคนละแอป: แสดงแยกใน App Launcher เช่น Mereview Browser และ AARE Browser; ผู้ใช้เลือกเปิดได้เอง และทั้งคู่ต้องมีรายการจัดลำดับ/ซ่อน/แสดงแยกกัน
2. ฟีเจอร์เดียวกันที่มี implementation สองชุดจริง: เพิ่มตัวเลือกใน Settings เป็นรายฟีเจอร์ เช่น AARE / Mereview / อัตโนมัติ; ค่าที่เลือกต้องเปลี่ยน implementation จริง ไม่ใช่แค่เปลี่ยนป้ายชื่อ
3. ฟีเจอร์ที่มี implementation เดียว: ไม่แสดงตัวเลือกหลอก ให้ใช้ implementation ที่มี และระบุว่าเป็นฟีเจอร์ของระบบใด
4. ความสามารถที่ต้องใช้สิทธิ์: แสดงทางเลือกตาม Root > Shizuku > Standard ตามที่กำหนดไว้; ห้ามเปลี่ยนไปใช้ backend ที่อุปกรณ์ไม่มีสิทธิ์
5. การย้ายข้อมูล: ค่าตั้งค่าของ AARE และ Mereview ต้องแยก namespace เพื่อไม่ให้ bookmark, layout, app order หรือ preference ชนกัน เว้นแต่ผู้ใช้สั่งนำเข้า/ส่งออกเอง
6. ความปลอดภัย: ฟีเจอร์ที่เปิดแอปภายนอก, ไมโครโฟน, location, calls หรือ smart-home ต้องเป็น opt-in และมีการตรวจสิทธิ์/ยืนยันตามความเสี่ยง

### หมายเหตุสถานะ

- AARE Browser ถูกเพิ่มเป็นแอปแยกจาก Mereview Browser ใน PR นี้แล้ว ทั้งใน App Launcher, App Order และ Split Screen; ยังไม่ Build/Test
- เพิ่มช่องค้นหาใน Car App Launcher ให้ค้นด้วยชื่อแอปหรือ package name และใช้ Mereview Keyboard สำหรับพิมพ์บนจอรถ; ยังไม่ Build/Test
- การตรวจ parity ในตารางนี้เป็น source-level audit จาก tag/release v1.5.0 และ v1.6.0 ไม่ใช่ผลทดสอบบน PANASONIC T1
- ห้ามเริ่ม Build/Test จนกว่าผู้ใช้สั่ง เพราะกำหนดให้รวบงานแล้ว Build ครั้งเดียว


## Progress update — parity implementation

### เพิ่มใน Mereview แล้ว (ยังไม่ Build/Test)

- เพิ่ม OBD-II DTC decoder สำหรับ raw AAP diagnostics bytes รองรับ P/C/B/U, เก็บ raw bytes, แยก generic/manufacturer-specific code ตาม SAE J2012 และจัดกลุ่ม powertrain/chassis/body/network
- เพิ่ม generic DTC catalogue จาก AARE v1.6.0 ที่ `app/src/main/assets/dtc/generic.json` และ lazy loader/cache
- เพิ่ม Unit Tests สำหรับ decoding, padding/malformed bytes, classification และ catalogue validation
- **ยังไม่ถือว่า DTC feature เสร็จ:** ต้องเพิ่มหน้าจอ Car Data/DTC viewer และเชื่อมกับ `CarData.State.diagnostics`

### ตรวจพบว่ามีอยู่แล้ว ไม่ต้องเขียนซ้ำ

- Calendar Agenda แสดงได้ 1–3 รายการ, แสดงสถานที่ และเลือกลำดับ Calendar/Notifications
- App Launcher มีตัวเลือกแสดง/ซ่อน Phone และ Notifications
- Dashboard มี Map always big และสลับลำดับ Map/Media
- Rail มี Compact mode, spacing, app selection และ status widget toggles

รายการข้างต้นยังต้อง Build/Test ก่อนยืนยันว่าใช้งานได้จริง
