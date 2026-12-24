# Mereview — แผนพัฒนาหลัก

เอกสารนี้เป็น Roadmap ของ Mereview โดยแยกสถานะที่ทำแล้วออกจากงานที่ยังต้องพัฒนาและทดสอบจริง

## หลักการพัฒนา

- รักษาฟังก์ชันที่ผู้ใช้ทดสอบผ่านแล้ว ไม่รื้อส่วนที่ไม่เกี่ยวกับปัญหา
- ตรวจสิทธิ์ตามความสามารถจริง: Root ก่อน, Shizuku เมื่อ Root ใช้ไม่ได้, และ Standard เมื่อไม่มีทั้งสอง
- ฟังก์ชันที่ไม่ต้องใช้สิทธิ์พิเศษต้องยังใช้งานได้ใน Standard mode
- ทุกการแก้ไขต้องผ่าน CI และต้องทดสอบบนอุปกรณ์จริงก่อนประกาศว่าเสร็จ
- คง applicationId/namespace เดิมในช่วงเปลี่ยนผ่าน เพื่อให้อัปเดตทับแอปเดิมได้
- รักษาเครดิตและเงื่อนไข GPL-3.0 ของโครงการ AARE ต้นทาง

## สถานะที่ยืนยันแล้ว

- เปลี่ยนชื่อแสดงผลและองค์ประกอบ UI หลักเป็น Mereview
- Mereview Browser มี WebView ภายในและแป้นพิมพ์ไทย/อังกฤษ
- พัก Mereview Maps ตามขอบเขตงาน 19 พ.ย. 2026: นำรายการ Mereview Maps ออกจาก Launcher/Split Screen แล้ว โดยไม่ปิดกั้น Google Maps ใน Hosted Android App
- การป้อนข้อความไทย/อังกฤษใน Hosted Virtual Display ผ่าน clipboard paste ใช้งานได้จากการทดสอบของผู้พัฒนา
- Split Screen รองรับโครงสร้างหลาย Virtual Display และการขยาย/ยุบ session เดิม
- ปุ่มไมโครโฟนของ Split Screen ใช้ SpeechRecognizer แปลงเสียงเป็นข้อความ
- ระบบ Root → Shizuku fallback และ Standard mode มีโครงสร้างรองรับ แต่ความสามารถของแต่ละโหมดต้องตรวจสอบตามอุปกรณ์
- CI #300 ผ่านสำหรับ commit `30be2bb`; การผ่าน CI ไม่ได้ยืนยันว่าปัญหาสัมผัสครั้งแรกหายบนอุปกรณ์จริง

## งานค้างจากผลทดสอบ #300

1. แก้เสียงนำทางจาก Maps ให้ส่งผ่านช่องเสียงที่ Head Unit ยอมรับ โดยไม่ย้าย Maps ออกจากหมวด Navigation แบบสุ่ม
2. ลดความสูงแป้นพิมพ์ทั้ง Hosted Virtual Display, Split Screen และ Mereview Browser
3. ทดสอบ Mereview Maps ต้นแบบบน WebView และต่อยอดเป็นระบบค้นหา/เส้นทาง/เสียงนำทางสำหรับ Standard mode
4. ทำ Split Screen สำหรับ Standard mode โดยจำกัดเฉพาะแอปภายในที่ไม่ต้องเปิด Activity ภายนอก
5. แก้และตรวจสอบปุ่ม Mute/Unmute ด้วยการอ่านสถานะ AppOps กลับ
6. แก้การเริ่มต้น Virtual Display ให้สัมผัสได้ตั้งแต่ครั้งแรกโดยไม่ต้องขยาย/ยุบ
7. ซ่อนแอป Android ภายนอกที่ต้องใช้สิทธิ์พิเศษ เมื่อไม่มี Root และ Shizuku ที่ใช้งานได้

## งานต่อเนื่อง

### Mereview Maps (พักการพัฒนา)

- ยังไม่พัฒนาต่อในรอบนี้ และไม่แสดงเป็นแอป Mereview Maps ใน Launcher/Split Screen
- เก็บการรองรับ Google Maps ใน Hosted Android App ตามระบบสิทธิ์เดิม

<!-- งานด้านล่างเก็บไว้เป็นแนวทางระยะหลัง ไม่ใช่งานที่กำลังทำ -->

- เลือกแหล่งแผนที่และข้อมูลเส้นทางที่ใช้ได้จริง พร้อมตรวจเงื่อนไขการใช้งานและ attribution
- แสดงตำแหน่งปัจจุบันและค้นหาสถานที่
- ทดลองวางเส้นทางและคำแนะนำการเลี้ยว
- ตรวจการใช้ GPS, อินเทอร์เน็ต และเสียงนำทางใน Standard mode
- เชื่อม Dashboard กับ Mereview Maps โดยไม่ทำให้การเลือก Navigation app เดิมเสีย

### Standard Split Screen

- เพิ่มรายการแอปภายในที่รองรับ เช่น Mereview Browser และ Mereview Maps
- แสดงเฉพาะแอปที่เรนเดอร์ภายใน Mereview ได้โดยไม่ใช้ Virtual Display
- คง Split Screen แบบแอปภายนอกไว้สำหรับ Root/Shizuku
- แยกเส้นทาง Render และ Input ของ native pane ออกจาก HostedAppScreen

### เสียงและการควบคุม

- ตรวจสอบเสียง Media และ Navigation แยกตาม Capture Method
- ทดสอบ Root, Shizuku, Audio Policy และ Playback Capture แยกกัน
- ยืนยันสถานะ Mute/Unmute จาก AppOps ก่อนเปลี่ยน UI state
- ระบุข้อจำกัด Android/OEM ที่ไม่รองรับอย่างชัดเจน

### GitHub และการเผยแพร่

- ใช้ชื่อ Mereview ใน README, Issue Templates, CI artifacts และ Release notes
- คงชื่อ Secret/Package/Module ID ภายในที่จำเป็นต่อการอัปเกรดและความเข้ากันได้
- เก็บเครดิต AARE และ License GPL-3.0 ไว้ครบถ้วน

## เกณฑ์ปิดงาน

งานจะถือว่าเสร็จเมื่อ:
- CI ของ commit ล่าสุดผ่าน
- ติดตั้ง APK จาก commit เดียวกันบน Galaxy A52s 5G และจอ PANASONIC T1 แล้วทดสอบได้
- ฟังก์ชันเดิมที่ผ่านแล้ว เช่น Keyboard และการไม่ค้าง/หลุด ไม่ถอยกลับ
- มีผลทดสอบแยก Root, Shizuku และ Standard ตามความสามารถจริง
