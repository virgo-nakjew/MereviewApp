# AARE 1.4.0 – Step 5.1 Touch Restore

## เหตุผลของรุ่นแก้ไข

รุ่น Step 5 Live Touch ทดลองส่ง Gesture ผ่าน `AccessibilityService.dispatchGesture()` ไปยัง Hosted Virtual Display โดยตรง แต่ในอุปกรณ์เป้าหมายพบว่าเส้นทางนี้ทำให้การสัมผัสไม่ทำงาน จึงปิดการทดลองดังกล่าวและคืนเส้นทาง Input Routing ที่ใช้งานได้ใน Step 4

## การเปลี่ยนแปลง

- คืน `HostedAppScreen.kt` ให้ส่ง Tap/Swipe ผ่าน `HostedAppDisplayController` ด้วยคำสั่ง root `input -d <displayId> tap/swipe` หลังจบ gesture
- คืน `MirrorTouchService.kt` เป็นเส้นทางเดิมสำหรับ Mirror Phone Display ไม่ใช้ส่งสัมผัสให้ Hosted Virtual Display
- ไม่เปลี่ยนระบบสร้าง Hosted Display, การเปิดแอป หรือการแสดงภาพ

## ข้อจำกัดที่ทราบ

- Tap ควรกลับมาใช้งานผ่านเส้นทาง root input
- Swipe ยังเป็นการจำลองหลังปล่อยนิ้ว (ACTION_UP) จึงยังมีอาการภาพไม่เลื่อนตามนิ้วระหว่างลาก
- รุ่นนี้เป็นการกู้คืนการสัมผัส ไม่ใช่การแก้ Live Drag ให้เสร็จสมบูรณ์

## วิธีทดสอบ

1. ติดตั้ง APK ที่ Build จาก Source Code รุ่นนี้
2. เปิดแอป Hosted บนจอรถ
3. ทดสอบแตะปุ่มหรือไอคอนภายในแอป ต้องมีการตอบสนอง
4. ทดสอบลากรายการหรือแผนที่ ภาพจะเลื่อนหลังยกนิ้วตามข้อจำกัดที่ระบุ
5. หาก Tap ยังไม่ทำงาน ให้เก็บ Logcat ที่มี Tag `AareHostedApp` และข้อความ `root command failed`

## แนวทาง Live Drag รุ่นถัดไป

ต้องตรวจสอบการรองรับการฉีด MotionEvent ไปยัง Virtual Display บนอุปกรณ์จริงก่อนเปิดใช้เป็นค่าเริ่มต้น โดยต้องมี fallback ที่ตรวจจับความล้มเหลวแบบ asynchronous แล้วส่งผ่าน root input ได้ ห้ามถือว่า `dispatchGesture()` คืนค่า accepted หมายถึง gesture ถูกส่งถึงแอปปลายทางสำเร็จแล้ว
