# Step 4 — ทดลองเปิดแอป Android ทั่วไปภายใน AARE

## สิ่งที่เพิ่มใน Source Code รุ่นทดลอง

- `GenericAppCatalog.kt` ค้นหาแอปที่ติดตั้งและมี `MAIN` / `LAUNCHER` activity ไม่จำกัดเฉพาะ Car App Library
- เพิ่ม `CarAppKind.GENERIC_APP` และเพิ่มรายการแอปทั่วไปใน Launcher โดยไม่เพิ่มซ้ำกับแอปที่มี Car UI หรือ Media UI อยู่แล้ว
- `HostedAppDisplayController.kt` สร้าง Virtual Display ส่วนตัวของ AARE และเปิด Activity ที่ผู้ใช้เลือกผ่าน `su -c am start --display ...`
- `HostedAppScreen.kt` แสดงผล Virtual Display ภายในพื้นที่หน้าจอ AARE ผ่าน TextureView
- รุ่นแก้ไข Input: `HostedAppScreen.kt` ส่ง Tap/Swipe ผ่าน Root `input -d DISPLAY_ID` ไปยังจอแยกโดยตรง แทน Accessibility Gesture ที่ไม่ตอบสนองในการทดสอบของผู้ใช้
- `MirrorTouchService.kt` ยังคงใช้กับ Phone Screen ตามเดิม ไม่ใช้เป็นช่องทางหลักสำหรับ Generic App Hosting
- ปุ่ม Back ลอยส่ง KEYCODE_BACK ไปยัง display ของแอปที่เปิดอยู่ ส่วน Home ของ AARE กลับไปหน้า Dashboard/Launcher ตามการทำงานเดิม

## เหตุผลที่ต้องใช้ Root

Android จำกัดการเปิด Activity ของแอปอื่นลงใน Virtual Display ที่แอปทั่วไปสร้างขึ้น เพื่อป้องกันแอปเจ้าของ Display อ่านข้อมูลของแอปอื่นได้ การเรียก `ActivityOptions.setLaunchDisplayId()` จาก UID ของ AARE ตามปกติจึงไม่เพียงพอสำหรับแอปทั่วไป รุ่นทดลองนี้ให้ Root เป็นผู้สั่ง `am start --display` เพื่อผ่านข้อจำกัดด้านสิทธิ์ของระบบ

## ข้อจำกัดที่ยังต้องทดสอบ

- ไม่ได้หมายความว่าทุกแอปจะทำงานได้ แอปที่ใช้ `FLAG_SECURE` อาจถูกแสดงเป็นภาพดำบน Virtual Display ที่ไม่ secure
- แอปที่บังคับให้ทำงานบน Default Display หรือมีนโยบายป้องกัน Multi-display อาจเปิดไม่สำเร็จ
- หน้าต่าง Permission, Keyboard, Dialog, Multi-window และการเปิด Activity ใหม่จากแอป ต้องทดสอบบนอุปกรณ์จริง
- การเปลี่ยน/ยกเลิก Virtual Display อาจทำให้ Activity ของแอปถูกย้ายหรือถูกปิดตามนโยบายของ Android/OEM
- Swipe ในรุ่นวินิจฉัยนี้จะถูกจำลองหลัง ACTION_UP จึงยังไม่ใช่การลากแบบเรียลไทม์ เป้าหมายแรกคือพิสูจน์ว่า Tap/Touch เข้าถึงแอปบน Display ID ได้จริง
- ยังไม่ได้ยืนยัน Build APK หรือทดสอบจริงบน Galaxy A52s Android 14 และจอ PANASONIC T1

---

## แนวทางต่อยอดเพิ่มเติม: AARE Native Apps (เพิ่มใหม่)

งาน Generic App Hosting เดิมยังคงอยู่ตามเดิม ไม่ถูกแทนที่หรือยกเลิก โดยเพิ่มระบบแอปที่สร้าง UI และการทำงานอยู่ภายใน AARE เองเป็นอีกประเภทหนึ่ง

### Native App ตัวแรก: AARE Browser

- แสดงเป็นรายการ `AARE Browser` ใน Launcher ของ AARE
- ใช้ Android WebView ภายในหน้าจอ AARE โดยตรง ไม่เปิด Chrome Activity และไม่สร้าง Virtual Display สำหรับ Browser
- มีช่อง URL/ค้นหา, ย้อนกลับ, ไปข้างหน้า, โหลดใหม่
- ปุ่ม Back ของ AARE ย้อนประวัติ WebView ก่อนออกกลับ Launcher
- ใช้หน้าจอและระบบ Floating Back / Home ของ AARE ร่วมกับแอปอื่น

### ขอบเขตของงาน

- `GENERIC_APP` ยังคงใช้ `HostedAppScreen` และ `HostedAppDisplayController` ตามงานเดิม
- `BROWSER` เป็นชนิดใหม่ แสดงผ่าน `BrowserScreen` ภายใน AARE
- ไม่เปลี่ยนการทำงานของ Phone Screen, Car Apps, Media, Navigation หรือ Floating controls
- การทำงานขณะหน้าจอโทรศัพท์ดับต้องทดสอบบนอุปกรณ์จริงแยกต่างหาก เพราะ WebView/Android อาจมีการจำกัดการเรนเดอร์เมื่ออุปกรณ์เข้าสู่สถานะไม่ Interactive
