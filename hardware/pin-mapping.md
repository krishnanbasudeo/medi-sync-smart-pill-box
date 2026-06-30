# Pin Mapping

| Function | ESP32-C3 Pin |
|---|---|
| RTC SDA | GPIO 21 |
| RTC SCL | GPIO 22 |
| OLED SDA | GPIO 21 |
| OLED SCL | GPIO 22 |
| Compartment LED 1 | D1 |
| Compartment LED 2 | D2 |
| Compartment LED 3 | D6 |
| Compartment LED 4 | D9 |
| Buzzer | D3 |
| Reed Switch | D7 |
| User Button | D8 |
| Power / Status LED | D10 |
| Battery Monitoring | A0 |

## Notes

- DS3231 RTC and SH1106 OLED share the same I2C bus.
- Each compartment LED uses a current-limiting resistor.
- Reed switch is used for lid open/close detection.
- Battery voltage is measured using a voltage divider.

> Verify pin mapping with the final firmware before reproduction.