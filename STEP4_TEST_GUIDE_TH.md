# คู่มือทดสอบ Step 4 (รุ่นทดลอง)

## เตรียมอุปกรณ์

1. Galaxy A52s 5G, Android 14, Magisk และ AARE รุ่นนี้
2. เปิดใช้งาน Accessibility Service ของ AARE เพื่อให้ส่ง Touch ไปยัง Display แยกได้
3. อนุญาต Root ให้ AARE ใน Magisk เมื่อแอปถาม
4. เชื่อมต่อจอ PANASONIC T1 และเปิด AARE ตามขั้นตอนเดิม

## ขั้นตอนทดสอบ

1. เปิดหน้า Launcher ของ AARE
2. เลือกแอปทั่วไปที่มีไอคอน Launcher เช่น Chrome (เริ่มทดสอบด้วย Chrome ก่อน)
3. เมื่อ Magisk แสดงหน้าขอสิทธิ์ Root ให้กด Allow
4. รอให้ Activity ของแอปแสดงภายในพื้นที่ AARE
5. ทดสอบแตะปุ่มและเลื่อนหน้า รุ่นแก้ไข Input นี้ใช้ Root `input -d DISPLAY_ID` ส่ง tap/swipe ไปยังจอแยกโดยตรง
   - Tap จะถูกส่งหลังยกนิ้ว
   - Swipe จะถูกจำลองหลังยกนิ้ว (ยังไม่ใช่ live drag)
   - หากแตะไม่ได้ ให้เก็บ Logcat tag `AareHostedApp`
6. กดปุ่ม Back ลอยเพื่อทดสอบ Back ของแอป
7. กดปุ่ม Home ลอยเพื่อกลับหน้า AARE
8. ทดลองเปิดแอปที่สอง เช่น Maps หรือ Messenger แล้วเปรียบเทียบผล

## เก็บ Logcat หากเปิดไม่สำเร็จ

บน Windows เปิด Command Prompt แล้วรัน:

```bat
adb logcat -c
adb logcat -v time AareHostedApp:I AndroidRuntime:E ActivityTaskManager:E DisplayManager:I '*:S' > step4-hosted-app-log.txt
```

ทำซ้ำขั้นตอนเปิดแอป 1 ครั้ง แล้วกด `Ctrl+C` ส่งไฟล์ `step4-hosted-app-log.txt` กลับมา

## วิธีแปลผลเบื้องต้น

- ข้อความจาก `AareHostedApp` ว่า created hosted display แสดงว่าสร้าง Virtual Display สำเร็จ
- `Status: ok` หรือ `Starting: Intent` จาก `am start` เป็นสัญญาณว่า Android รับคำสั่งเปิด Activity
- `Permission Denial` หรือ `SecurityException` บ่งชี้ว่าการเปิด Activity บน Display ยังถูกปฏิเสธ
- สร้าง Display และเปิด Activity สำเร็จแต่ภาพดำ อาจเป็นข้อจำกัด Surface/secure window/การจัดการ Display ของแอป
- ภาพขึ้นแต่แตะไม่ได้ ให้ตรวจสอบว่า AARE Accessibility Service เปิดอยู่และ Logcat ไม่มีข้อผิดพลาด `dispatchGesture`

**หมายเหตุ:** นี่เป็นการทดสอบพิสูจน์แนวทาง ไม่ใช่การรับรองว่าแอปทุกตัวรองรับแล้ว
