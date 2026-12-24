# ตรวจเทียบ AARE 1.5.0 กับ Mereview

วันที่ตรวจ: 15 พฤศจิกายน 2026  
ต้นทาง: https://github.com/prototux/AARE/releases/tag/v1.5.0  
Branch ตรวจและพัฒนา: `work/aare-1.5-audit`

## หลักการ

ไม่อัปเดตทับ AARE ทั้งชุด เพราะ Mereview มีส่วนที่พัฒนาต่อเองแล้ว เช่น Browser, Generic App Hosting ผ่าน VirtualDisplay, การส่ง Touch เข้า Hosted Display, Floating Back/Home และหน้าตั้งค่า Mereview ต้องพิจารณาเป็นรายฟีเจอร์และคง applicationId `net.prototux.aare` ไว้

## รายการที่นำมาใช้ใน Branch นี้แล้ว

| ฟีเจอร์ AARE 1.5.0 | สถานะ | หมายเหตุ |
|---|---|---|
| General touch mapper สำหรับขนาดจอ/แผงสัมผัสที่ไม่ตรงกัน | นำมาใช้ | รองรับขนาด 0/ค่าติดลบ, visible-pixel geometry, fallback แยกแกน และ clamp ขอบเขต |
| Touch mapper regression tests | นำมาใช้ | เพิ่มกรณี Ford-style visible pixel, panel ขนาดผิด, fallback และ clamp |
| MediaCodec callback หลัง reset | นำมาใช้ | ตั้ง callback ใหม่ก่อน configure ทุกครั้ง ป้องกัน encoder ค้างบน Android 8.x |
| Black screen เมื่อไม่ได้รับ video focus | นำมาใช้ | redraw เมื่อได้ focus/ต้องการ keyframe และ retry ขอ projected focus สูงสุด 3 ครั้ง ทุก 3 วินาที |
| Car App ไม่ตอบหลัง bind | นำมาใช้ | timeout 10 วินาที พร้อมข้อความแจ้งเหตุ |
| Car App ขอเปิดหน้าจอ permission บน Android 14+ | นำมาใช้ | เพิ่ม BIND_ALLOW_ACTIVITY_STARTS สำหรับ host ที่อยู่ foreground |

## มีอยู่แล้วใน Mereview ไม่ควรทำซ้ำ

| ฟีเจอร์ | สถานะปัจจุบัน |
|---|---|
| เลือกแอปแสดงบนรถ | มี Checkbox และบันทึกรายการซ่อน/แสดงแล้ว |
| Generic App Hosting | มี VirtualDisplay, TextureView และ Root input routing |
| Mereview Browser | มี Browser ของโครงการเอง |
| Custom Keyboard | แก้ไขและทดสอบแล้ว รวมถึง Favorites editor |
| ระดับสิทธิ์ Standard / Shizuku / Root | มี UI ตรวจสอบเบื้องต้นแล้ว ต้อง audit การตรวจ capability จริงต่อ |

## ต้องตรวจสอบก่อนเลือกนำมาใช้

| ฟีเจอร์ AARE 1.5.0 | เหตุผล / งานต่อ |
|---|---|
| Wireless phone_info และ ping ระหว่าง bootstrap | Mereview มี instanceId อยู่แล้ว แต่ยังไม่ส่ง phone_info ใน WPP bootstrap; ตรวจการใช้งาน wireless และความเข้ากันได้กับ head unit ก่อน |
| H.265 / VP9 / AV1 codec negotiation | **ยังไม่มีใน Mereview**: ปัจจุบันบังคับ H.264 ทั้งการเลือก config และ MediaCodec; AARE 1.5.0 มี `VideoCodecKind`, ตรวจ hardware encoder และเลือก codec จาก intersection กับที่รถประกาศ พร้อม fallback H.264; ต้อง port แบบเลือกเฉพาะและเพิ่ม regression tests ก่อนเปิดใช้จริงกับ PANASONIC T1 |
| Audio sink timing / priming / underflow recovery | นำมาใช้แบบเลือกเฉพาะใน CarAudioOut: ใช้ขนาด PCM chunk ตาม sample rate, timestamp อิง System.nanoTime ให้ตรง clock วิดีโอ, prime buffer ก่อนส่ง และเพิ่ม diagnostic ของ ACK/underflow; ต้องทดสอบเสียงจริงกับรถ |
| USB reattach / reconnect และ session recovery | ตรวจ ProjectionService และ UsbAccessoryTransport เทียบกับ upstream |
| Vehicle overrides (vehicles.json) | ต้องตรวจ fingerprint/protocol ของ Panasonic T1 ก่อนใส่ rule เฉพาะรถ |
| Dashboard themes, layouts และ configurable cards | เชื่อมกับแผนออกแบบ UI Mereview; นำเฉพาะโครงสร้างที่ไม่บังคับหน้าตา AARE |
| In-car browser keyboard | ตรวจว่า Mereview Browser ครอบคลุม WebView text input และ IME ทุกกรณีแล้วหรือไม่ |
| Car data viewer | เป็นฟีเจอร์เสริม เหมาะเพิ่มภายหลัง UI หลัก |
| Xposed host-compatibility module | แยกเป็น optional module; ต้องประเมิน LSPosed scope/ความเสี่ยงและไม่ผูกกับ Standard/Shizuku |
| Projected app host / ICarProjection | เป็นคนละแนวทางกับ VirtualDisplay Hosting ปัจจุบัน ต้องทำ proof-of-concept แยกก่อนตัดสินใจ |

## อัปเดตหลังทดสอบบนอุปกรณ์จริง

ผู้ใช้ยืนยันว่า APK จาก CI Run #10 ผ่านการทดสอบกับเครื่องและจอรถแล้ว จากนั้นนำ audio timing/priming/underflow recovery จาก AARE 1.5.0 มาใช้เฉพาะ CarAudioOut โดยยังไม่เปลี่ยน protocol channel หรือ capture source; รอ CI รอบใหม่และทดสอบเสียงจริงอีกครั้ง

## ผลตรวจเพิ่มเติม (15 พ.ย. 2026)

- Wireless Bootstrap ใน Mereview มี state machine, การขอ credentials, ping/keepalive และการคง RFCOMM link อยู่แล้ว; ไม่พบเหตุผลให้แทนที่ทั้งไฟล์จาก AARE 1.5.0 ในรอบนี้
- พบช่องว่างด้านวิดีโอที่ชัดเจน: Mereview ยังเลือกเฉพาะ H.264 ทั้งตอนกรอง `VideoConfiguration` และตอนสร้าง `MediaFormat` ขณะที่ AARE 1.5.0 มี codec negotiation ครบชุด (AV1 > H.265 > VP9 > H.264) โดยเลือกเฉพาะ codec ที่รถประกาศและโทรศัพท์มี hardware encoder; บนอุปกรณ์ก่อน Android 10 upstream จำกัด fallback เป็น H.264
- แนวทางที่ปลอดภัย: port `VideoCodecKind` + hardware capability check + matcher และ regression tests ก่อน จากนั้นเชื่อม `VideoEncoder` / `CarSession` แบบรักษา touch, focus retry, audio และ projection fixes ของ Mereview; หากรถไม่ประกาศ codec ใหม่หรือเครื่อง encode ไม่ได้ จะกลับไป H.264
- ยังไม่ใส่ vehicle override เฉพาะ PANASONIC T1 เพราะยังไม่มีข้อมูล discovery/fingerprint จากรถมายืนยัน

## ลำดับตรวจต่อ

1. ให้ CI ผ่านหลังแก้ไข Touch, Video focus และ Car App startup
2. ตรวจ audio path / ACK recovery กับอุปกรณ์จริง
3. port video codec negotiation แบบ fallback-safe พร้อม regression tests
4. ตรวจ USB reattach / reconnect และ vehicle overrides
5. ทำ UI Mereview ตาม roadmap โดยคง Checkbox และ Keyboard ที่ผ่านแล้ว
6. ทดสอบ Standard / Shizuku / Root แยกตาม capability จริง

## ข้อจำกัดการยืนยัน

CI เป็นการทดสอบอัตโนมัติและ build APK บน GitHub Actions เท่านั้น ไม่แทนการทดสอบจริงกับ Galaxy A52s 5G และ PANASONIC T1 ในรถ ต้องแยกผล build/test ออกจากผลทดสอบบนอุปกรณ์จริงเสมอ
