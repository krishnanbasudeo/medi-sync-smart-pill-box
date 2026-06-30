\# Wiring Notes



\## Main Controller



The ESP32-C3 works as the main controller for BLE communication, alarm logic, display control, LED indication, buzzer control and intake detection.



\## I2C Bus



The DS3231 RTC and SH1106 OLED display are connected on the same I2C bus.



| Device | I2C Address | SDA | SCL |

|---|---|---|---|

| DS3231 RTC | 0x68 | GPIO 21 | GPIO 22 |

| SH1106 OLED | 0x3C | GPIO 21 | GPIO 22 |



External 4.7kΩ pull-up resistors are used on SDA and SCL.



\## Compartment LEDs



Each medicine compartment has one LED indicator. The selected compartment LED turns on during the scheduled pill reminder.



Each LED uses a 100Ω resistor for current limiting.



\## Reed Switch



The reed switch is used for lid open/close detection.



\- Box closed: magnet near reed switch

\- Box opened: magnet moves away

\- ESP32 detects this state and logs medication intake if an alarm is active



\## Buzzer



The buzzer provides audible alerts for medication reminders and Find My Pill Box mode.



\## Battery Monitoring



A voltage divider is used to measure battery level through the ESP32 ADC pin.



\## Charging



The TP4056 charging module is used for charging the 3.7V Li-Po battery.

