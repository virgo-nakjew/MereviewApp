# Mereview No-Root App Container POC (Thai)

สถานะ: เริ่มต้นการตรวจสอบและออกแบบ — ยังไม่มีการนำ VirtualApp runtime เข้ามาใน APK

## เป้าหมาย

ให้ Mereview สามารถนำ APK ที่ผู้ใช้เลือกเข้ามาเปิดภายในสภาพแวดล้อมของ Mereview และส่งภาพ/การสัมผัสไปยังจอรถได้ โดยไม่บังคับ Root หรือ Shizuku

เงื่อนไขสำคัญ:
- ต้องทำงานใน Standard Mode โดยไม่เรียก `su`, Shizuku หรือ ADB shell
- แยกจาก `HostedAppDisplayController` และ `AppLauncher` เดิม จนกว่าจะพิสูจน์ว่า runtime ใหม่ทำงานได้
- ไม่เปลี่ยน Mereview Browser, Keyboard, projection, wireless หรือระบบสิทธิ์เดิม
- ต้องแสดงข้อจำกัดรายแอป ไม่สัญญาว่า APK ทุกตัวจะทำงานได้

## สิ่งที่ตรวจพบใน Mereview

ปัจจุบัน `HostedAppDisplayController` สร้าง/ผูก Surface สำหรับ hosted app แต่การเชื่อมต่อและเริ่มแอปทำผ่าน `AppLauncher` ซึ่งใช้ Root หรือ Shizuku helper ในเส้นทางนี้ ดังนั้นการเปลี่ยนเฉพาะ Surface หรือ VirtualDisplay ไม่ได้ทำให้ Standard Mode สามารถเริ่ม Activity ของแพ็กเกจอื่นได้

Mereview ใช้ Android Gradle Plugin/Gradle และ Kotlin/Compose รุ่นใหม่กว่าโครงการ VirtualApp fork ที่ตรวจพบ จึงไม่ควรนำ Gradle project เดิมมาต่อเป็น subproject โดยตรง

## ผู้สมัครที่ตรวจสอบ

### ISEKHON/VirtualApp (ผู้สมัครสำหรับ isolated feasibility test)

- Repository: https://github.com/ISEKHON/VirtualApp
- License file ใน branch `main` ระบุ Apache License 2.0
- README ระบุว่าเป็น fork ที่ยังไม่เสถียรและไม่แนะนำสำหรับ production
- README ระบุช่วง Android 5–14; commit ที่พบมีการปรับ compatibility สำหรับ Android 11–16 แต่ข้อความ commit ไม่ใช่หลักฐานการทดสอบครบทุกเวอร์ชัน
- โครงสร้างใช้ Java, JNI/NDK, reflection และ framework internals; ไม่ใช่ Android SDK API ปกติ
- Build ของ fork ใช้ Gradle 7.5, Android Gradle Plugin รุ่นเก่า, compileSdk 34 และ NDK 21.4.7075529 ซึ่งต่างจาก Mereview

ข้อควรระวังด้านสิทธิ์: แม้ LICENSE ที่ repository แสดงจะเป็น Apache-2.0 แต่โค้ดมีที่มา/ประวัติจาก VirtualApp ตระกูลเดิม จึงต้องตรวจ provenance, copyright headers, notices และสิทธิ์ของไฟล์ Native/third-party ทั้งหมดก่อน vendoring หรือแจกจ่ายใน Mereview ห้ามถือว่า LICENSE ไฟล์เดียวตัดสินสิทธิ์ของทุกไฟล์ได้

### asLody/VirtualApp

- Repository: https://github.com/asLody/VirtualApp
- หน้า repository ปัจจุบันระบุให้ซื้อ commercial authorization สำหรับการใช้งานโค้ด
- **ไม่เลือกเป็น dependency และไม่คัดลอกโค้ดเข้ามา** หากยังไม่มีใบอนุญาตที่ถูกต้อง

## สถาปัตยกรรม POC ที่จะพิสูจน์

1. **Container runtime adapter** — interface ภายใน Mereview เพื่อไม่ผูก UI กับ engine รายใดรายหนึ่ง
2. **APK intake** — เลือก APK ผ่าน Android Storage Access Framework; ตรวจ package name, ABI, minSdk และ split APK ก่อนรับเข้า
3. **Guest lifecycle** — install/launch/stop/list ผ่าน API ของ engine โดยไม่ใช้ Root/Shizuku
4. **Guest surface** — ตรวจว่า engine สามารถแสดง Activity บน Surface/Display ที่ Mereview ควบคุมได้จริงหรือไม่
5. **Input bridge** — ตรวจ touch, keyboard/IME, Back, rotation และ lifecycle
6. **Car integration** — ทำหลังจาก standalone host POC ผ่านแล้วเท่านั้น

## ลำดับการทดลอง

### POC-0: provenance และ buildability
- ตรวจ license/provenance ของ source และ native code ทั้งหมด
- ตรวจ build ด้วย toolchain ที่แยกจาก Mereview
- ห้ามนำ dependency เข้า app หลักในขั้นนี้

### POC-1: host app บนโทรศัพท์
- ใช้ APK ทดสอบที่ไม่มี DRM และไม่มี Google Play Services dependency
- ติดตั้งเข้า sandbox โดยไม่ติดตั้งเป็น package ปกติของ Android
- เปิด Activity และรับ touch ภายใน host app
- ทดสอบ process restart และ app data isolation

### POC-2: surface/display
- ตรวจว่ามี API ที่ส่ง guest Activity ไปยัง Surface/VirtualDisplay ที่ Mereview ควบคุมได้หรือไม่
- หาก engine แสดงได้เฉพาะ Activity ภายในหน้าต่างของ host launcher แต่ไม่สามารถส่งไปยัง car surface ได้ ให้ถือว่ายังไม่ผ่านเป้าหมายจอรถ

### POC-3: Mereview integration
- เพิ่มโมดูลแยกและหน้า App Center เฉพาะเมื่อ POC-1/2 ผ่าน
- เชื่อม guest surface เข้ากับ Display Engine โดยไม่เปลี่ยนเส้นทาง Root/Shizuku เดิม
- เพิ่ม fallback ให้แอปที่ไม่รองรับแจ้งสาเหตุชัดเจน

## เกณฑ์ผ่านขั้นต่ำ

- Standard Mode ทำงานโดยไม่มี Root/Shizuku/ADB shell
- APK ทดสอบติดตั้งใน sandbox และเปิด Activity ได้
- Activity ถูก render บนพื้นผิวที่ Mereview ควบคุมได้จริง ไม่ใช่เพียงเปิดแอปภายนอก
- รับ touch และ Back ได้
- Browser และ Keyboard เดิมไม่ regress
- มีผลทดสอบบน Galaxy A52s 5G และ Android version ที่ระบุได้

## ข้อจำกัดที่ต้องสื่อสาร

App virtualization อาศัยการจำลอง/Hook Android framework internals ที่ไม่ใช่ public SDK ทั้งหมด Android จำกัด non-SDK interfaces และอาจเปลี่ยนตาม Android release/OEM ดังนั้นการทำงานบน Android รุ่นหนึ่งไม่ได้รับประกันรุ่นถัดไป นอกจากนี้ Google Play Services, Play Integrity, DRM/EME, banking apps, hardware-backed keystore, camera, Bluetooth, location และ notification อาจมีข้อจำกัดแยกกัน

## สถานะปัจจุบัน

- [x] ตรวจพบว่า Hosted App path ปัจจุบันพึ่ง Root/Shizuku
- [x] พบผู้สมัคร VirtualApp fork สำหรับการศึกษาต่อ
- [x] แยกความเสี่ยง license/toolchain ออกจากโค้ด Mereview
- [ ] ยืนยัน provenance และ license ของไฟล์ทั้งหมดใน fork
- [ ] Build isolated host POC
- [ ] พิสูจน์ guest Activity surface ที่ส่งออกไปยัง Mereview ได้
- [ ] เชื่อมเข้ากับ Mereview App Center

**ข้อสรุป:** เริ่มจาก isolated POC เท่านั้น ยังไม่เพิ่ม VirtualApp runtime เข้า APK หลัก และยังไม่กล่าวว่า Mereview รองรับการรัน APK แบบไม่ใช้ Root/Shizuku จนกว่าจะผ่านเกณฑ์ข้างต้น


## แนวทางเพิ่มเติม: ศึกษาแอปกลุ่ม App Cloner

ข้อเสนอของผู้ใช้: ทดลองแนวทางเดียวกับแอปโคลนนิ่ง เช่น Parallel Space / Dual Space โดยไม่จำเป็นต้องเริ่มจากการเขียน virtualization engine เองทั้งหมด

### ความแตกต่างของสองแนวทาง

- **Work Profile / Android profile clone:** ใช้ระบบผู้ใช้/โปรไฟล์ของ Android จริง ช่วยแยกข้อมูลแอปได้ แต่แอปที่ติดตั้งในโปรไฟล์ยังเป็นแอปที่ระบบ Android จัดการตามปกติ การเปิดอีก instance ผ่าน CrossProfileApps ไม่ได้ให้สิทธิ์ฝัง Activity ลง VirtualDisplay ของ Mereview โดยอัตโนมัติ จึงไม่ใช่คำตอบหลักสำหรับการแสดงแอปบนจอรถ
- **Userspace app virtualization:** ติดตั้ง APK ลง virtual package manager/process ภายใน host app แล้ว hook/redirect บริการ Android บางส่วน นี่คือแนวทางของ BlackBox/VirtualApp และใกล้เคียงกับแอปโคลนนิ่งเชิงพาณิชย์มากกว่า แต่ยังต้องพิสูจน์ guest Activity → Mereview Surface/VirtualDisplay เป็นพิเศษ

### ผู้สมัครที่ควรทดสอบเพิ่ม: ALEX5402/NewBlackbox

- Repository: https://github.com/ALEX5402/NewBlackbox
- README ระบุว่าเป็น virtual engine สำหรับ clone/run apps โดยไม่ติดตั้ง APK เป็น package ปกติ และระบุ Android 5–14+; ต้องทดสอบจริง ไม่ถือเป็นการรับรอง Android 15/16/17
- มี LICENSE ระบุ Apache-2.0 และ README ระบุเครดิต VirtualApp, VirtualAPK, Dobby, xDL, BlackReflection และ FreeReflection; ต้องตรวจ license/provenance ของแต่ละ submodule, native library, binary/AAR และไฟล์ที่นำมาจาก upstream ก่อนนำเข้า Mereview
- Toolchain ที่ตรวจจากไฟล์ build: Gradle wrapper 8.14.5, compileSdk 35, NDK 29.0.13846066 และ Java 21 ใน app module จึงใกล้กับสภาพแวดล้อม Android ปัจจุบันกว่า ISEKHON/VirtualApp fork ที่ตรวจไว้ก่อนหน้า
- แต่ตั้ง targetSdkVersion = 28 และพึ่ง hidden API/reflection/native hooks เป็นความเสี่ยงสำคัญ ไม่ควรนำทั้งแอป BlackBox มาเป็น dependency ของ Mereview โดยตรง
- แนวทาง: แยกเฉพาะ core module และ dependency ที่จำเป็นมาทำ isolated build/host POC ก่อน โดยคง UI/launcher ของ Mereview เอง

แหล่งอ้างอิงโครงการ:
- https://github.com/ALEX5402/NewBlackbox
- https://github.com/ISEKHON/VirtualApp
- https://developer.android.com/work/versions/android-9.0
- https://source.android.com/docs/core/display/multi_display/recommended-practices

### ลำดับทดสอบที่ปรับใหม่

1. ตรวจ provenance/license ของ NewBlackbox และ submodules/native dependencies
2. Build NewBlackbox แยกจาก Mereview ด้วย toolchain ของโครงการนั้น
3. ทำ host test APK ขนาดเล็กที่ import เฉพาะ core engine และทดสอบ install/launch APK ธรรมดาโดยไม่ใช้ Root/Shizuku
4. ตรวจ API ภายใน engine ว่ามีทางส่ง Activity ไปยัง Surface/VirtualDisplay ภายนอกได้จริงหรือไม่
5. หากไม่มี API ดังกล่าว ให้ทดลอง adapter หรือแก้ engine ใน POC แยก ห้ามแตะ HostedAppDisplayController/AppLauncher เดิมจนกว่าจะพิสูจน์ได้
6. เปรียบเทียบผลกับ ISEKHON/VirtualApp และเลือกจากหลักฐาน build + device test ไม่ใช่จากคำโฆษณาว่ารองรับ Android รุ่นใด

### ข้อสรุปเรื่อง App Cloning

แนวทางนี้ **เป็นไปได้ในเชิงหลักการ** และควรลอง เพราะเป็นแบบจำลองที่ใกล้กับเป้าหมาย "ติดตั้ง APK เข้า Mereview แล้วเปิดใน Mereview" มากที่สุด แต่การ clone app ไม่ได้ทำให้ Android อนุญาต Activity embedding บนทุก VirtualDisplay โดยอัตโนมัติ ต้องมีผลทดสอบแยกสำหรับการวาดภาพ, touch, keyboard/IME, Back และ lifecycle บนจอรถ

## Build error ที่พบ: AssistantBar.kt

พบสาเหตุจากการเรียก Modifier.padding(horizontal = 12.dp, bottom = 12.dp) ซึ่งไม่มี overload ที่รับพารามิเตอร์ชุดนี้ใน Compose Foundation ที่โครงการใช้

แก้เป็น Modifier.padding(start = 12.dp, end = 12.dp, bottom = 12.dp) แล้ว โดยไม่เปลี่ยน layout branch อื่นของ AssistantBar

สถานะการแก้ไข: แก้ source บน branch แล้ว แต่ยังต้องรอ CI/build เพื่อยืนยันว่า compile ผ่าน
