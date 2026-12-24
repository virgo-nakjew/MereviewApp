# Mereview Native Apps — แผนพัฒนาแอปภายใน

เอกสารนี้ติดตามแอปที่เรนเดอร์อยู่ภายใน Mereview โดยตรง ไม่ต้องเปิด Activity ของแอปภายนอกผ่าน Privileged Virtual Display

## หลักการ

Mereview มีแอปสองกลุ่มที่ต้องแยกให้ชัดเจน:

1. **Hosted Android Apps:** แอปที่ติดตั้งในโทรศัพท์และเปิดบน Virtual Display ต้องใช้ Root หรือ Shizuku ที่รองรับ
2. **Mereview Native Apps:** หน้าจอที่พัฒนาและเรนเดอร์ภายใน Mereview ใช้งานได้ใน Standard mode หากไม่พึ่งสิทธิ์พิเศษ

Native Apps เป็นแนวทางหลักในการทำให้โทรศัพท์ที่ไม่มี Root และไม่สามารถใช้ Shizuku ยังมีฟังก์ชันบนจอรถได้

## Native App 1 — Mereview Browser

- [x] เพิ่มชนิดแอป Browser แยกจาก Generic App
- [x] เพิ่ม WebView ภายใน Mereview
- [x] เพิ่มช่อง URL/ค้นหา, Back, Forward และ Reload
- [x] เพิ่มรายการโปรด
- [x] เพิ่มแป้นพิมพ์ไทย/อังกฤษและสัญลักษณ์
- [ ] ปรับขนาดคีย์บอร์ดให้เหมาะกับพื้นที่จอรถ
- [ ] ทดสอบการสัมผัสและการทำงานเมื่อหน้าจอโทรศัพท์ดับ
- [ ] เพิ่มการจัดการดาวน์โหลดและสิทธิ์เว็บไซต์

## Native App 2 — Mereview Maps (พักการพัฒนา)

- [ ] พักการแสดง Mereview Maps ใน Launcher และ Split Screen ตามขอบเขตงานวันที่ 19 พ.ย. 2026
- [ ] เก็บแนวคิด/โค้ดไว้เป็นงานระยะหลัง ไม่แสดงเป็นแอปใช้งานในรุ่นปัจจุบัน

## Native Split Screen

- [ ] อนุญาตให้เลือก Native Apps เป็น pane ได้โดยไม่ต้องใช้สิทธิ์ Root/Shizuku
- [ ] เริ่มจาก Browser และ Maps
- [ ] รองรับ layout สองและสามช่อง
- [ ] แยกการรับสัมผัสและสถานะของแต่ละ pane
- [ ] คงการใช้งาน Hosted Android Apps สำหรับ Root/Shizuku
- [ ] ซ่อนแอปภายนอกที่เปิดไม่ได้ใน Standard mode


## F-Auto modernization — งานที่เพิ่มเข้ามา

- [x] เพิ่ม Wireless Adapter Compatibility: Auto / On / Off
- [x] บันทึก Handshake ที่เชื่อมต่อถึง AAP TCP สำเร็จแยกตาม Bluetooth address
- [x] Auto ทดลอง Handshake อีกแบบหนึ่งเมื่ออุปกรณ์ใหม่ปฏิเสธวิธีแรก
- [x] เพิ่มปุ่มล้างโปรไฟล์อะแดปเตอร์ที่จดจำไว้
- [x] เพิ่ม Dusk layout แบบแถบเมนูลอยและยุบเป็น edge handle ได้
- [ ] ตรวจ Build/CI ของ commit ล่าสุด
- [ ] ทดสอบ Auto / On / Off กับจอรถและ Wireless Adapter จริง
- [ ] ทดสอบ Dusk ทั้งจอแนวนอน แนวตั้ง และพวงมาลัยซ้าย/ขวา

สถานะ [x] หมายถึงมีการแก้ไข Source Code แล้วเท่านั้น ยังไม่ถือว่าผ่าน Build หรือทดสอบบนรถจริง

## ข้อจำกัด

Native Apps ไม่สามารถทำให้แอป Android ภายนอกทุกตัวทำงานบนจอรถได้โดยอัตโนมัติ ต้องพัฒนาหน้าจอและการทำงานที่จำเป็นของแต่ละแอปขึ้นมาใหม่ภายใน Mereview


## Native Streaming Apps — YouTube / WeTV / Netflix / Disney+ / iQIYI

ขอบเขตงานวันที่ 19 พ.ย. 2026:

- [x] แยกแอปสตรีมมิงออกจาก Mereview Browser ด้วยชนิดแอป WEB_APP
- [x] เอา URL toolbar และแถบสถานะที่โผล่เมื่อแตะออกจากหน้าแอปสตรีมมิง
- [x] คง Mereview Browser เดิมไว้ ไม่เปลี่ยนพฤติกรรมของ Browser ปกติ
- [ ] เพิ่มการเลือกคุณภาพ/ความละเอียดโดยเชื่อมกับตัวเลือกของ player แต่ละบริการ
- [ ] ตรวจ DRM / EME, codec และข้อจำกัด WebView แยกตามบริการ
- [ ] ทดสอบการเล่น, คุณภาพ, เสียง, คำบรรยาย และ Split Screen บนจอรถจริง

หมายเหตุ: ตัวเลือกความละเอียดของวิดีโอในเว็บ player เป็นคนละเรื่องกับความละเอียดภาพฉาย Android Auto (maxVideoHeight) จึงห้ามนำ setting ฝั่ง projection มาแสดงเสมือนว่าเป็นการเปลี่ยนคุณภาพ stream ของ YouTube/WeTV/Netflix/Disney+/iQIYI
