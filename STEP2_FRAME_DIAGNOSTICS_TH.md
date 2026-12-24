# AARE Step 2 — วัดความหน่วงภาพ Phone Screen

รุ่นนี้เพิ่มการวัดอัตราเฟรมที่ TextureView ได้รับจากเส้นทาง MediaProjection → VirtualDisplay → Surface/TextureView โดยไม่เปลี่ยนความละเอียด ไม่เปลี่ยน codec และไม่เปลี่ยนเส้นทางการแสดงภาพ เพื่อให้ได้ค่าพื้นฐานก่อนปรับระบบเรนเดอร์

## สิ่งที่เพิ่ม

- Log ขนาด Surface เมื่อเริ่มแสดง Phone Screen
- Log การสร้าง/ปรับขนาด VirtualDisplay พร้อมความละเอียดและ DPI
- รายงานทุก 5 วินาที: incoming FPS, เวลาเฉลี่ยระหว่างเฟรม, ช่องว่างเฟรมที่ยาวที่สุด และจำนวนช่วงที่ห่างกันตั้งแต่ 100 ms ขึ้นไป
- Tag สำหรับกรอง Logcat: `AareMirrorFrames` และ `AareMirror`

## เก็บผลบน Windows

เปิด CMD ในโฟลเดอร์ที่มี `adb.exe` แล้วทำตามนี้:

```bat
adb logcat -c
```

เปิด AARE และเข้า Phone Screen ทดสอบการเลื่อนแผนที่/หน้าเว็บต่อเนื่องประมาณ 20–30 วินาที จากนั้นใช้คำสั่ง:

```bat
adb logcat -d -s AareMirrorFrames:I AareMirror:I > phone-screen-frame-log.txt
```

ส่งไฟล์ `phone-screen-frame-log.txt` กลับมาเพื่อวิเคราะห์ได้

## วิธีอ่านค่าเบื้องต้น

- 30 FPS ≈ มีเฟรมใหม่ทุก 33.3 ms
- 60 FPS ≈ มีเฟรมใหม่ทุก 16.7 ms
- `maxGapMs` สูง หรือ `gaps>=100ms` เพิ่มขึ้นมาก แปลว่ามีช่วงภาพขาดตอน
- FPS ต่ำอย่างสม่ำเสมออาจเกิดจากอัตราเฟรมต้นทางหรือการ render; Log นี้เพียงอย่างเดียวยังระบุไม่ได้ว่าคอขวดอยู่ที่ Android compositor, การส่งข้อมูล AA, การถอดรหัส หรือจอแสดงผลจริง

## ข้อจำกัดการวัดและสถาปัตยกรรม

จากโค้ด Phone Screen ใน `PhoneMirror.kt` เส้นทางที่เห็นคือ `MediaProjection.createVirtualDisplay()` ส่งภาพเข้าพื้นผิวแสดงผลโดยตรง ไม่พบขั้นตอนสร้างไฟล์วิดีโอหรือ encode ภาพเป็น H.264/JPEG ในคลาสนี้ จึงไม่ควรสมมติว่ามี Encode/USB/Decode แยกอยู่ในเส้นทางนี้ การวัดนี้นับเฟรมที่ TextureView ได้รับ ไม่ใช่เวลาสแกนภาพจริงของแผงจอ และไม่ใช่ end-to-end touch-to-photon latency

หลังได้ log จาก Emulator และจอ PANASONIC T1 จึงค่อยตัดสินใจว่าควรทดลอง `SurfaceView` แทน `TextureView` หรือปรับพารามิเตอร์ VirtualDisplay ต่อไป โดยเปลี่ยนทีละอย่างและเปรียบเทียบผล
