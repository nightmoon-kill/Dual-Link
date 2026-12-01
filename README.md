# Dual Link

[English](#english) · [ภาษาไทย](#ภาษาไทย) · [Releases](https://github.com/nightmoon-kill/Dual-Link/releases)

## English

Dual Link runs two Game Boy, Game Boy Color, or Game Boy Advance games in one Android app. Connect compatible games with an emulated Link Cable to trade Pokémon or play a link battle on one device.

**By นักป้ายยา.** This is a vibe-coded project inspired by **TGB Dual on Windows**. Dual Link uses the **mGBA** emulation core. TGB Dual inspired the two-instance experience.

### Features

- Two independent game instances with separate cartridge saves. You can load the same ROM on both sides.
- Local Link Cable for compatible GB/GBC games or for a GBA pair.
- Stacked or side-by-side layouts on a single display. On supported dual-screen devices, the app can place one game on each display.
- Game Boy-inspired UI, on-screen gamepad, Android controller support, and a Screen 1/2 control indicator.
- A speaker icon on each game toggles its audio. The app plays one stream at a time and prefers the screen you control when it is unmuted.
- Import and export in-game saves as `.sav` or mGBA-compatible RetroArch `.srm`. Export suggests the loaded ROM's base name.
- English by default. Use **EN/TH** on the home or game screen to switch languages.

### Getting started

1. Install the ARM64 APK from Releases on an Android 8.0+ device. Load your own `.gb`, `.gbc`, or `.gba` files for both players.
2. Use **Import save** for each side if you want to continue from existing in-game saves. Screen **1** is Player **A**, and screen **2** is Player **B**.
3. Tap **Start Link**. Tap a game screen or the **Control 1/2** button to switch controls. Use the layout button to change the screen arrangement.
4. Enter each game's **Link Cable** menu on both sides. In Pokémon FireRed or LeafGreen, go to Pokémon Center 2F and speak to the rightmost **Cable Club** attendant. Select **Trade Center** on both sides. The Union Room uses the GBA Wireless Adapter, which this build does not emulate.
5. After trading, save in-game on both sides. Dual Link uses those saves when you reopen the same ROMs on the same sides. To make a backup or move a save to another emulator, end the session, choose **Export save** for the relevant side, and select the extension and destination.

### Architecture

| Component | Role |
| --- | --- |
| [Android UI](src/main/java/com/nakpaaiyaa/duallink) | Java activities, two game views, touch and controller input, display arrangement, and AudioTrack output |
| [JNI bridge](native/jni.c) | Passes ROM and save paths, inputs, video frames, and PCM audio between Java and C |
| [Native session](native/engine.c) | Creates two mGBA instances on separate threads and coordinates serial Link Cable timing |
| [Save storage](src/main/java/com/nakpaaiyaa/duallink/SaveStore.java) | Keys private saves by ROM SHA-256 and player slot. Uses Android's document picker for importing and exporting |
| [mGBA source preparation](prepare-mgba.sh) | Pins mGBA 0.10.5 and applies the included GBA graphics fixes |

ROM files are supplied by the user. Dual-display availability depends on whether Android exposes a usable second display. Link compatibility depends on the game and its in-game connection options.

### Build

Use Android SDK Platform 35, Build Tools 35.0.0, NDK r27 or newer, Java 17+, CMake, and Git. Set `ANDROID_SDK_ROOT` and `ANDROID_NDK_HOME`, then run the following commands.

```sh
./prepare-mgba.sh
./build-apk.sh
```

If building from the release source archive, the patched mGBA source is already present. Find the APK under `build/`. Use the same signing key for install-over updates. See [third-party notices](THIRD_PARTY.md) for core and font licenses.

## ภาษาไทย

Dual Link คือแอป Android ที่เปิดเกม Game Boy, Game Boy Color หรือ Game Boy Advance พร้อมกันสองฝั่ง แล้วเชื่อมเกมที่รองรับผ่าน Link Cable จำลองเพื่อเทรด Pokémon หรือแบตเทิลบนเครื่องเดียว

**โดย นักป้ายยา** โปรเจกต์นี้พัฒนาด้วยการ **Vibe Code** และได้แรงบันดาลใจจาก **TGB Dual บน Windows** โดยเฉพาะการเปิดเกมสองฝั่งพร้อมกัน ส่วนแกนจำลองของ Dual Link ใช้ **mGBA**

### ฟีเจอร์

- รันเกมสองฝั่งและเก็บเซฟแยกกัน แม้เลือก ROM ไฟล์เดียวกัน
- เชื่อมเกม GB/GBC ที่เข้ากันได้ หรือเชื่อม GBA กับ GBA ผ่าน Link Cable จำลอง
- สลับเลย์เอาต์บน–ล่างและซ้าย–ขวาบนเครื่องจอเดียว หรือแยกเกมละจอบนเครื่องสองจอที่รองรับ
- UI กลิ่นอาย Game Boy มีปุ่มสัมผัส รองรับจอย Android และมีไอคอนบอกว่าคุมจอ 1 หรือจอ 2
- แตะไอคอนลำโพงเพื่อเปิดหรือปิดเสียงแยกจอ แอปเล่นเสียงทีละฝั่งและให้จอที่กำลังคุมมาก่อนเมื่อเปิดเสียงไว้
- นำเข้าและส่งออกเซฟในเกมเป็น `.sav` หรือ `.srm` ที่เข้ากันได้กับคอร์ mGBA ใน RetroArch โดยแอปเสนอชื่อไฟล์ตาม ROM ที่โหลด
- ภาษาเริ่มต้นคืออังกฤษ สลับได้ด้วยปุ่ม **EN/TH** ทั้งหน้าหลักและระหว่างเล่น

### วิธีใช้งานเบื้องต้น

1. ติดตั้ง APK รุ่น ARM64 จากหน้า Releases บน Android 8.0 ขึ้นไป แล้วเลือก ROM `.gb`, `.gbc` หรือ `.gba` ของตัวเองให้ทั้งสองฝั่ง
2. ถ้ามีเซฟเดิม กด **นำเข้าเซฟ** ให้ตรงฝั่ง จอ **1** คือฝั่ง **A** และจอ **2** คือฝั่ง **B**
3. กด **เริ่มเล่นสองฝั่ง** แล้วแตะจอเกมหรือไอคอน **คุมจอ 1/2** เพื่อสลับการควบคุม ใช้ปุ่มเลย์เอาต์เพื่อเปลี่ยนการจัดวาง
4. เข้าเมนู **Link Cable** ในเกมทั้งสองฝั่ง สำหรับ Pokémon FireRed หรือ LeafGreen ให้ขึ้น Pokémon Center ชั้น 2 คุยกับพนักงาน **Cable Club ขวาสุด** และเลือก **Trade Center** ทั้งคู่ ส่วน Union Room ต้องใช้ GBA Wireless Adapter ซึ่งรุ่นนี้ยังไม่รองรับ
5. หลังเทรดให้เซฟในเกมทั้งสองฝั่ง เปิด ROM เดิมในฝั่งเดิมเพื่อเล่นต่อได้เลย หากต้องการสำรองหรือย้ายกลับไปอีมูเลเตอร์เดิม ให้กด **จบเกม** แล้วเลือก **ส่งออกเซฟ** ของฝั่งที่ต้องการ

### โครงสร้างการทำงาน

| ส่วน | หน้าที่ |
| --- | --- |
| [Android UI](src/main/java/com/nakpaaiyaa/duallink) | จัดหน้าจอเกมด้วย Java รับปุ่มจากจอสัมผัสและจอย จัดการจอที่สองและส่งเสียงผ่าน AudioTrack |
| [JNI](native/jni.c) | เชื่อม Java กับ C เพื่อส่งไฟล์ ROM ปุ่มควบคุม เฟรมภาพ และข้อมูลเสียง |
| [แกนจำลอง](native/engine.c) | รัน mGBA สองอินสแตนซ์บนคนละเธรดและประสานจังหวะส่งข้อมูล Link Cable |
| [เซฟเกม](src/main/java/com/nakpaaiyaa/duallink/SaveStore.java) | แยกไฟล์ตามค่า SHA-256 ของ ROM และฝั่ง A/B พร้อมนำเข้าและส่งออกผ่านตัวเลือกไฟล์ Android |
| [เตรียมแกน mGBA](prepare-mgba.sh) | ดึงซอร์ส mGBA 0.10.5 ตาม revision ที่ระบุ แล้วลงแพตช์กราฟิก GBA ที่แนบมา |

การใช้จอที่สองขึ้นอยู่กับการรองรับของ Android บนเครื่องนั้น การเชื่อมต่อขึ้นอยู่กับคู่เกมและโหมดที่เลือกในเกม ดูวิธีคอมไพล์ในหัวข้อ [Build](#build) และรายละเอียดไลเซนส์ของส่วนประกอบใน [THIRD_PARTY.md](THIRD_PARTY.md)
