# MEDI-SYNC – Smart Pill Box with Medication Tracking

<p align="center">
  <b>An IoT-based smart medication assistant built using ESP32-C3, BLE, Android app control, RTC reminders, OLED display, intake detection and 3D CAD enclosure design.</b>
</p>

<p align="center">
  <img src="docs/assets/project-photo.jpg" alt="MEDI-SYNC Smart Pill Box" width="650">
</p>

<p align="center">
  <a href="https://krishnanbasudeo.github.io/medi-sync-smart-pill-box/">Live Website</a> ·
  <a href="docs/assets/medi-sync-report.pdf">Project Report</a> ·
  <a href="firmware/esp32-c3/medi_sync_firmware/medi_sync_firmware.ino">Firmware</a>
</p>

---

## Overview

**MEDI-SYNC** is a smart pill box project designed to help users take medicines on time and track medication intake more reliably.

The system combines embedded hardware, real-time reminders, Bluetooth Low Energy communication, an Android mobile application, OLED status display, LED-guided pill compartments, buzzer alerts, reed switch based intake detection and a 3D-designed pill box enclosure.

The project is especially useful for elderly users, chronic-care patients and caregivers who need a simple way to reduce missed doses and maintain medication history.

---

## Problem Statement

Medication non-adherence is a common issue among patients who need to take medicines regularly. Users may forget medicine timings, get confused between compartments or be unsure whether a dose was already taken.

MEDI-SYNC addresses this problem by providing:

* Time-based medicine reminders
* Visual compartment indication
* Audible buzzer alerts
* Intake detection using lid opening
* Medication history tracking through an Android app
* A connected pill box experience using BLE

---

## Key Features

| Feature                 | Description                                                     |
| ----------------------- | --------------------------------------------------------------- |
| RTC-Based Alarms        | Uses DS3231 RTC to trigger medication reminders accurately      |
| ESP32-C3 Controller     | Handles reminder logic, BLE communication and hardware control  |
| OLED Display            | Shows time, reminder messages and device status                 |
| BLE Android App         | Allows users to configure schedules and view medication history |
| LED-Guided Compartments | Indicates the correct pill compartment during reminder time     |
| Buzzer Alerts           | Provides audible notification for medicine intake               |
| Reed Switch Detection   | Detects pill box opening and logs dose activity                 |
| Find My Pill Box        | Helps locate the pill box using buzzer and LED indication       |
| 3D CAD Enclosure        | Custom-designed bottom, middle and top pill box structure       |

---

## System Architecture

The ESP32-C3 acts as the main controller of the smart pill box. It communicates with the Android application through BLE, stores schedule information, checks the current time using the RTC module and activates the appropriate reminder actions.

### Working Flow

1. User connects the Android app to the pill box using BLE.
2. Medicine schedules are configured from the app.
3. ESP32-C3 stores and manages the reminder data.
4. DS3231 RTC keeps accurate time.
5. At the scheduled time, the buzzer and compartment LED are activated.
6. Reed switch detects whether the pill box is opened.
7. The dose is recorded as taken or missed.
8. The app displays medication status and history.

---

## Hardware Components

| Component              | Purpose                                    |
| ---------------------- | ------------------------------------------ |
| ESP32-C3               | Main microcontroller and BLE communication |
| DS3231 RTC Module      | Accurate real-time clock for reminders     |
| SH1106 OLED Display    | Displays time, reminders and device status |
| Reed Switch            | Detects pill box lid opening               |
| Piezo Buzzer           | Provides medicine reminder alerts          |
| LEDs                   | Indicates the correct medicine compartment |
| TP4056 Charging Module | Battery charging circuit                   |
| Li-Po Battery          | Portable power source                      |
| 3D Printed Enclosure   | Physical structure of the pill box         |

---

## Software and Tools Used

| Tool / Technology     | Usage                                |
| --------------------- | ------------------------------------ |
| Arduino IDE           | ESP32-C3 firmware development        |
| Embedded C / Arduino  | Hardware control and reminder logic  |
| Android Studio        | Mobile application development       |
| BLE GATT              | Communication between app and device |
| HTML, CSS, JavaScript | GitHub Pages project website         |
| 3D CAD Design         | Pill box enclosure design            |

---

## Mobile Application

The Android app provides a clean interface for managing the smart pill box.

Main app screens include:

* Home dashboard
* Schedule setup
* User profile
* Medication history
* Settings
* BLE connection control
* Find My Pill Box option

<p align="center">
  <img src="docs/assets/app-home-screen.png" alt="App Home Screen" width="170">
  <img src="docs/assets/app-schedule-screen.png" alt="App Schedule Screen" width="170">
  <img src="docs/assets/app-history-screen.png" alt="App History Screen" width="170">
</p>

---

## 3D CAD Design

The pill box enclosure is designed in three main mechanical layers:

| CAD Part    | Description                                                   |
| ----------- | ------------------------------------------------------------- |
| Bottom Part | Base enclosure section for electronics and structural support |
| Middle Part | Pill compartment tray with separated medicine slots           |
| Top Part    | Cover section that completes the pill box enclosure           |

<p align="center">
  <img src="docs/assets/cad-view-1.jpg" alt="CAD Bottom Part" width="250">
  <img src="docs/assets/cad-view-2.jpg" alt="CAD Middle Part" width="250">
  <img src="docs/assets/cad-view-3.jpg" alt="CAD Top Part" width="250">
</p>

---

## Circuit Diagram

<p align="center">
  <img src="docs/assets/circuit-diagram.png" alt="MEDI-SYNC Circuit Diagram" width="750">
</p>

---

## Testing Highlights

| Test Parameter             | Result |
| -------------------------- | ------ |
| Alarm Timing Accuracy      | 96%    |
| BLE Command Success Rate   | 99.8%  |
| Reed Switch Detection      | 100%   |
| Approximate Prototype Cost | ₹1570  |

---

## Folder Structure

```text
medi-sync-smart-pill-box
├── app
│   └── Android application source code
├── docs
│   ├── index.html
│   ├── style.css
│   ├── script.js
│   └── assets
│       └── Website images, app screenshots, CAD images and report
├── firmware
│   └── esp32-c3
│       └── medi_sync_firmware
│           └── medi_sync_firmware.ino
├── hardware
│   └── Circuit diagram, pin mapping and wiring notes
├── media
│   └── Project media files
├── research
│   └── Research and supporting documents
├── .gitignore
├── LICENSE
└── README.md
```

---

## Project Website

The project website is hosted using GitHub Pages.

```text
https://krishnanbasudeo.github.io/medi-sync-smart-pill-box/
```

The website includes:

* Project overview
* Features
* System architecture
* 3D CAD design
* Android app screens
* Technology stack
* Gallery
* Testing results
* Team details
* Project report link

---

## Team Members

* Arna Acharyya
* Arpan Gupta
* Basudeo Krishnan
* Bhargavi Siva

---

## Future Improvements

* Cloud-based caregiver dashboard
* Medicine refill reminders
* Push notifications
* Multiple user profiles
* Improved enclosure locking mechanism
* Battery percentage monitoring
* Voice alert support
* Integration with healthcare monitoring systems

---

## License

This project is licensed under the **MIT License**.

See the [LICENSE](LICENSE) file for more details.

---

<p align="center">
  <b>MEDI-SYNC – Making medication reminders smarter, simpler and more reliable.</b>
</p>
