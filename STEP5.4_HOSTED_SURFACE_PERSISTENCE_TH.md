# Step 5.4 — Hosted Surface Persistence

## เป้าหมาย
แก้เฉพาะ Hosted Apps ให้ Hosted Virtual Display ไม่ถูกปล่อยทันทีเมื่อ `TextureView` แจ้ง `onSurfaceTextureDestroyed()` และให้สามารถนำ Virtual Display/Activity เดิมกลับมาแสดงบน Surface ใหม่ได้

## การเปลี่ยนแปลง
- `HostedAppScreen.kt`
  - เมื่อ TextureView ถูก detach จะคืนค่า `false` จาก `onSurfaceTextureDestroyed()` เพื่อไม่ให้ TextureView ปล่อย SurfaceTexture ที่ controller ยังใช้อยู่
  - ไม่เรียก `controller.release()` ใน callback นี้
  - เมื่อ Surface กลับมา จะไม่สั่ง `am start` ซ้ำ หาก Hosted Activity เคยเริ่มแล้ว
- `HostedAppDisplayController.kt`
  - เก็บ SurfaceTexture ที่ controller เป็นเจ้าของ
  - เมื่อได้ SurfaceTexture ใหม่ จะเรียก `VirtualDisplay.setSurface()` เพื่อ rebind จอเดิม แทนการสร้าง/ปล่อย Hosted Virtual Display ใหม่
  - ปล่อย Surface และ SurfaceTexture เมื่อ controller ถูก release จริงเท่านั้น

## ขอบเขตและข้อควรทราบ
- แก้เฉพาะ Hosted App path ไม่แก้ `ProjectionDisplay` หรือ Touch path ของแอป AARE ที่รองรับตามปกติ
- ยังไม่ได้แก้ Live Drag: Step 5.2 ยังคงส่ง `input swipe` หลัง `ACTION_UP` เพราะยังไม่มีเส้นทางส่ง MotionEvent แบบต่อเนื่องที่ยืนยันว่าใช้งานได้กับ Hosted Virtual Display บนอุปกรณ์เป้าหมาย
- ยังไม่ได้ยืนยันว่าการปิดจอในอุปกรณ์จริงทำให้ TextureView ถูก detach เสมอหรือไม่ การเปลี่ยนแปลงนี้ป้องกันกรณี detach/recreate แต่ต้องทดสอบกับเครื่องจริง
- ไม่สามารถยืนยันผล Build ในสภาพแวดล้อมนี้ได้ เนื่องจาก Gradle Wrapper ต้องดาวน์โหลด Gradle 9.8.2 แต่สภาพแวดล้อมไม่มีการเชื่อมต่อเครือข่าย

## วิธีทดสอบ
1. Build และติดตั้ง APK จากโปรเจกต์นี้
2. เปิด Hosted App บนจอรถและตรวจว่าภาพ/Touch แบบเดิมยังทำงาน
3. ปิดเฉพาะหน้าจอมือถือ รอประมาณ 30–60 วินาที แล้วเปิดหน้าจออีกครั้ง
4. ตรวจว่า Hosted App กลับมาแสดงต่อโดยไม่เริ่มแอปใหม่ และ AARE ยังทำงานตามปกติ
5. หากยังดำ ให้เก็บ logcat โดยกรอง `AareHostedApp`, `BufferQueue`, `VirtualDisplay`, `DisplayManager` ตั้งแต่ก่อนปิดจอจนหลังเปิดจอ

## สิ่งที่ต้องรายงานหลังทดสอบ
- Hosted App ยังดำหลังเปิดจอมือถืออีกครั้งหรือไม่
- แอป Hosted ถูกเริ่มใหม่หรือกลับมาจากหน้าก่อนหน้า
- Touch ยังตอบสนองเหมือน Step 5.2 หรือไม่
