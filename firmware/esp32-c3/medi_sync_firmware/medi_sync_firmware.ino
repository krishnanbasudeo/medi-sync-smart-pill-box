#include <Arduino.h>
#include <U8g2lib.h>
#include <Wire.h>
#include "RTClib.h"
#include <BLEDevice.h>
#include <BLEUtils.h>
#include <BLEServer.h>
#include <Preferences.h>

// ==================== PIN DEFINITIONS ====================
#define BATTERY_PIN A0  // Battery ADC
#define LED_POWER   D10 // Power LED - ON when box CLOSED
#define LED_C1      D1  // Compartment 1 LED
#define LED_C2      D2  // Compartment 2 LED
#define BUZZER_PIN  D3  // Buzzer
#define LED_C3      D6  // Compartment 3 LED
#define LED_C4      D9  // ✅ MOVED from D7 to D9
#define BTN_PIN     D8  // Push button
#define REED_PIN    D7  // ✅ MOVED from D9 to D7 (SAFE PIN)
// ==================== HARDWARE ====================
U8G2_SH1106_128X64_NONAME_F_HW_I2C u8g2(U8G2_R0, U8X8_PIN_NONE);
RTC_DS3231 rtc;
Preferences preferences;

// ==================== BLE ====================
BLEServer* pServer = NULL;
BLECharacteristic* pCharacteristic = NULL;
bool isBTConnected = false;
#define SERVICE_UUID        "00001234-0000-1000-8000-00805f9b34fb"
#define CHARACTERISTIC_UUID "0000ABCD-0000-1000-8000-00805f9b34fb"

// ==================== COMPARTMENT ====================
struct Compartment {
  bool active;
  int hour;
  int minute;
  char pillName[30];
  int pillCount;
  bool alarmRinging;
  unsigned long alarmStartTime;
};
Compartment compartments[4];

// ==================== PROFILE ====================
String userName = "";
String userAge = "";
String userBloodGroup = "";
String userMedicalCondition = "";
String emergencyPhone = "";

// ==================== SETTINGS ====================
int buzzerVolume = 80;  // 0-100%
int selectedTone = 1;   // 1-5 (tone_1 to tone_5)

// ==================== STATE ====================
bool boxClosed = true;
bool lastBoxState = true;
bool isFindingBox = false;
int displayMode = 0;  // 0=clock, 1=reminders, 2=profile
unsigned long lastButtonPress = 0;
bool systemReady = false;  // ✅ NEW: Track if initialization complete

// Face animation for boot
bool bootAnimationDone = false;
unsigned long bootAnimationStart = 0;
unsigned long lastEyeBlink = 0;
bool eyesOpen = true;

// ==================== BATTERY VARIABLES ====================
float batteryVoltage = 4.2;
int batteryPercent = 100;
bool isCharging = false;
unsigned long lastBatteryRead = 0;
const unsigned long BATTERY_READ_INTERVAL = 2000;
int chargingAnimFrame = 0;
unsigned long lastChargingAnim = 0;

// ==================== BATTERY FUNCTIONS ====================
void readBattery() {
  uint32_t vBattSum = 0;
  
  for(int i = 0; i < 16; i++) {
    vBattSum += analogReadMilliVolts(BATTERY_PIN);
    delay(1);
  }
  
  batteryVoltage = 2.0 * vBattSum / 16.0 / 1000.0;
  
  if (batteryVoltage > 4.2) batteryVoltage = 4.2;
  if (batteryVoltage < 3.0) batteryVoltage = 3.0;
  
  batteryPercent = (int)((batteryVoltage - 3.0) / 1.2 * 100.0);
  
  if (batteryPercent > 100) batteryPercent = 100;
  if (batteryPercent < 0) batteryPercent = 0;
  
  isCharging = (batteryVoltage > 4.1);
  
  Serial.printf("🔋 Battery: %.2fV (%d%%) %s\n", 
                batteryVoltage, 
                batteryPercent,
                isCharging ? "[CHARGING]" : "");
}

void drawBatteryIcon(int x, int y) {
  const int battW = 20;
  const int battH = 10;
  const int tipW = 2;
  const int tipH = 4;
  
  u8g2.drawFrame(x, y, battW, battH);
  u8g2.drawBox(x + battW, y + (battH - tipH)/2, tipW, tipH);
  
  int fillW = (battW - 4) * batteryPercent / 100;
  if (fillW < 0) fillW = 0;
  if (fillW > battW - 4) fillW = battW - 4;
  
  if (fillW > 0) {
    u8g2.drawBox(x + 2, y + 2, fillW, battH - 4);
  }
  
  if (isCharging) {
    if (millis() - lastChargingAnim > 500) {
      chargingAnimFrame = (chargingAnimFrame + 1) % 2;
      lastChargingAnim = millis();
    }
    
    if (chargingAnimFrame == 0) {
      int boltX = x + battW/2 - 2;
      int boltY = y + 2;
      
      u8g2.setDrawColor(2);
      u8g2.drawLine(boltX + 3, boltY, boltX + 1, boltY + 3);
      u8g2.drawLine(boltX + 1, boltY + 3, boltX + 2, boltY + 3);
      u8g2.drawLine(boltX + 2, boltY + 3, boltX, boltY + 6);
      u8g2.setDrawColor(1);
    }
  }
  
  u8g2.setFont(u8g2_font_4x6_tr);
  char percentStr[6];
  sprintf(percentStr, "%d%%", batteryPercent);
  int textW = u8g2.getStrWidth(percentStr);
  u8g2.drawStr(x + (battW + tipW - textW)/2, y + battH + 7, percentStr);
}

// ==================== BUZZER ====================
void playTone(int frequency, int duration) {
  if (buzzerVolume == 0) {
    delay(duration);
    return;
  }
  
  tone(BUZZER_PIN, frequency, duration);
  delay(duration);
  noTone(BUZZER_PIN);
}

void playConnectTune() {
  if (buzzerVolume == 0) return;
  playTone(2000, 100); delay(20);
  playTone(3000, 100); delay(20);
  playTone(4000, 200); delay(20);
  noTone(BUZZER_PIN);
}

void playDisconnectTune() {
  if (buzzerVolume == 0) return;
  playTone(4000, 150); delay(20);
  playTone(2000, 300); delay(20);
  noTone(BUZZER_PIN);
}

void playBeep() {
  if (buzzerVolume == 0) return;
  playTone(2500, 200);
  delay(50);
  noTone(BUZZER_PIN);
}

void playSweetAlarmTune() {
  if (buzzerVolume == 0) return;
  
  switch(selectedTone) {
    case 1:
      for (int i = 0; i < 3; i++) {
        playTone(523, 200);
        playTone(659, 200);
        playTone(784, 400);
        delay(200);
      }
      break;
    case 2:
      for (int i = 0; i < 5; i++) {
        playTone(262 + (i*100), 300);
        delay(100);
      }
      break;
    case 3:
      for (int i = 0; i < 4; i++) {
        playTone(880, 300);
        delay(300);
      }
      break;
    case 4:
      for (int i = 0; i < 6; i++) {
        playTone(1000 + (i%2)*200, 150);
        delay(100);
      }
      break;
    case 5:
      for (int i = 0; i < 5; i++) {
        playTone(2000, 200);
        delay(200);
      }
      break;
  }
  noTone(BUZZER_PIN);
}

// ==================== FIND BOX ====================
void startFindBox() {
  isFindingBox = true;
  
  u8g2.clearBuffer();
  u8g2.setFont(u8g2_font_logisoso20_tf);
  u8g2.drawStr(10, 35, "I AM HERE");
  u8g2.sendBuffer();
  
  unsigned long start = millis();
  unsigned long lastToggle = millis();
  bool buzzerHigh = true;
  
  while (millis() - start < 5000) {
    digitalWrite(LED_POWER, (millis() / 500) % 2 ? HIGH : LOW);
    
    if (millis() - lastToggle >= 800) {
      tone(BUZZER_PIN, buzzerHigh ? 2200 : 1800);
      buzzerHigh = !buzzerHigh;
      lastToggle = millis();
    }
    delay(10);
  }
  
  digitalWrite(LED_POWER, boxClosed ? HIGH : LOW);
  noTone(BUZZER_PIN);
  isFindingBox = false;
  displayMode = 0;
}

// ==================== BLE ====================
class MyServerCallbacks: public BLEServerCallbacks {
    void onConnect(BLEServer* pServer) {
      isBTConnected = true;
      playConnectTune();
    }
    void onDisconnect(BLEServer* pServer) {
      isBTConnected = false;
      playDisconnectTune();
      delay(500);
      pServer->getAdvertising()->start();
    }
};

class MyCharacteristicCallbacks: public BLECharacteristicCallbacks {
    void onWrite(BLECharacteristic *pCharacteristic) {
      String cmd = pCharacteristic->getValue().c_str();
      if (cmd.length() > 0) handleBLECommand(cmd);
    }
};

void handleBLECommand(String cmd) {
  cmd.trim();
  
  if (cmd.startsWith("SET_TIME:")) {
    String data = cmd.substring(9);
    int h = data.substring(0, data.indexOf(":")).toInt();
    int m = data.substring(data.indexOf(":") + 1, data.lastIndexOf(":")).toInt();
    int s = data.substring(data.lastIndexOf(":") + 1).toInt();
    DateTime now = rtc.now();
    rtc.adjust(DateTime(now.year(), now.month(), now.day(), h, m, s));
  }
  else if (cmd.startsWith("SET_ALARM:")) {
    String data = cmd.substring(10);
    int id = data.substring(0, data.indexOf(",")).toInt() - 1;
    data = data.substring(data.indexOf(",") + 1);
    int hour = data.substring(0, data.indexOf(",")).toInt();
    data = data.substring(data.indexOf(",") + 1);
    int minute = data.substring(0, data.indexOf(",")).toInt();
    data = data.substring(data.indexOf(",") + 1);
    String name = data.substring(0, data.indexOf(","));
    data = data.substring(data.indexOf(",") + 1);
    int count = data.substring(0, data.indexOf(",")).toInt();
    
    if (id >= 0 && id < 4) {
      compartments[id].active = true;
      compartments[id].hour = hour;
      compartments[id].minute = minute;
      compartments[id].pillCount = count;
      name.toCharArray(compartments[id].pillName, 30);
      compartments[id].alarmRinging = false;
      
      String key = "c" + String(id);
      preferences.putBool((key+"_a").c_str(), true);
      preferences.putInt((key+"_h").c_str(), hour);
      preferences.putInt((key+"_m").c_str(), minute);
      preferences.putString((key+"_n").c_str(), name);
      preferences.putInt((key+"_c").c_str(), count);
      
      playBeep();
      u8g2.clearBuffer();
      u8g2.setFont(u8g2_font_6x10_tr);
      u8g2.drawStr(10, 30, "Alarm set for");
      u8g2.drawStr(10, 45, compartments[id].pillName);
      u8g2.sendBuffer();
      delay(2000);
    }
  }
  else if (cmd.startsWith("CLEAR_ALARM:")) {
    int id = cmd.substring(12).toInt() - 1;
    if (id >= 0 && id < 4) {
      compartments[id].active = false;
      compartments[id].pillName[0] = '\0';
      compartments[id].pillCount = 0;
      compartments[id].hour = 0;
      compartments[id].minute = 0;
      compartments[id].alarmRinging = false;

      int led = (id==0)?LED_C1:(id==1)?LED_C2:(id==2)?LED_C3:LED_C4;
      digitalWrite(led, LOW);
      noTone(BUZZER_PIN);

      String key = "c" + String(id);
      preferences.putBool((key+"_a").c_str(), false);
      preferences.putInt((key+"_h").c_str(), 0);
      preferences.putInt((key+"_m").c_str(), 0);
      preferences.putString((key+"_n").c_str(), "");
      preferences.putInt((key+"_c").c_str(), 0);

      Serial.printf("✓ Cleared C%d\n", id + 1);
    }
  }
  else if (cmd.startsWith("SET_PROFILE:")) {
    String data = cmd.substring(12);
    userName = data.substring(0, data.indexOf(","));
    data = data.substring(data.indexOf(",") + 1);
    userAge = data.substring(0, data.indexOf(","));
    data = data.substring(data.indexOf(",") + 1);
    userBloodGroup = data.substring(0, data.indexOf(","));
    data = data.substring(data.indexOf(",") + 1);
    userMedicalCondition = data.substring(0, data.indexOf(","));
    emergencyPhone = data.substring(data.indexOf(",") + 1);

    preferences.putString("userName", userName);
    preferences.putString("userAge", userAge);
    preferences.putString("userBloodGroup", userBloodGroup);
    preferences.putString("userMedCond", userMedicalCondition);
    preferences.putString("emergencyPhone", emergencyPhone);
  }
  else if (cmd == "CLEAR_PROFILE") {
    userName = userAge = userBloodGroup = userMedicalCondition = emergencyPhone = "";
    preferences.putString("userName", "");
    preferences.putString("userAge", "");
    preferences.putString("userBloodGroup", "");
    preferences.putString("userMedCond", "");
    preferences.putString("emergencyPhone", "");
  }
  else if (cmd.startsWith("SET_VOLUME:")) {
    buzzerVolume = cmd.substring(11).toInt();
    if (buzzerVolume < 0) buzzerVolume = 0;
    if (buzzerVolume > 100) buzzerVolume = 100;
    preferences.putInt("buzzerVolume", buzzerVolume);
    Serial.printf("✓ Volume set to %d%%\n", buzzerVolume);
  }
  else if (cmd.startsWith("SET_TONE:")) {
    String toneId = cmd.substring(9);
    if (toneId == "tone_1") selectedTone = 1;
    else if (toneId == "tone_2") selectedTone = 2;
    else if (toneId == "tone_3") selectedTone = 3;
    else if (toneId == "tone_4") selectedTone = 4;
    else if (toneId == "tone_5") selectedTone = 5;
    preferences.putInt("selectedTone", selectedTone);
    Serial.printf("✓ Alarm tone changed to tone_%d\n", selectedTone);
  }
  else if (cmd == "FIND_BOX") {
    startFindBox();
  }
  else if (cmd == "GET_BATTERY") {
    char battMsg[50];
    sprintf(battMsg, "BATTERY:%.2f,%d,%d", batteryVoltage, batteryPercent, isCharging ? 1 : 0);
    sendBLE(battMsg);
  }
}

void sendBLE(String msg) {
  if (isBTConnected && pCharacteristic) {
    pCharacteristic->setValue(msg.c_str());
    pCharacteristic->notify();
  }
}

// ==================== ALARM CHECKER ====================
void checkAlarms() {
  DateTime now = rtc.now();
  
  for (int i = 0; i < 4; i++) {
    if (!compartments[i].active) continue;
    
    if (now.hour() == compartments[i].hour && 
        now.minute() == compartments[i].minute && 
        now.second() == 0 &&
        !compartments[i].alarmRinging) {
      
      compartments[i].alarmRinging = true;
      compartments[i].alarmStartTime = millis();
      
      int led = (i==0)?LED_C1:(i==1)?LED_C2:(i==2)?LED_C3:LED_C4;
      digitalWrite(led, HIGH);
      
      u8g2.clearBuffer();
      u8g2.setFont(u8g2_font_6x10_tr);
      u8g2.drawStr(30, 30, "PILL TIME");
      u8g2.drawStr(10, 45, compartments[i].pillName);
      u8g2.sendBuffer();
      
      playSweetAlarmTune();
      
      sendBLE("ALARM:" + String(i + 1));
    }
    
    if (compartments[i].alarmRinging) {
      unsigned long elapsed = millis() - compartments[i].alarmStartTime;
      
      if (elapsed > 60000) {
        sendBLE("PILL_MISSED:" + String(i + 1));
        compartments[i].alarmRinging = false;
      }
    }
  }
}

// ==================== REED SWITCH ====================
void handleReed() {
  bool closed = (digitalRead(REED_PIN) == LOW);
  
  // ✅ FIX: Only control LED_POWER after system is ready
  if (systemReady) {
    digitalWrite(LED_POWER, closed ? HIGH : LOW);
  }
  
  if (closed != lastBoxState) {
    boxClosed = closed;
    lastBoxState = closed;
    
    if (!closed) {
      sendBLE("BOX_OPENED");
      
      for (int i = 0; i < 4; i++) {
        if (compartments[i].alarmRinging) {
          unsigned long elapsed = millis() - compartments[i].alarmStartTime;
          
          if (elapsed <= 60000) {
            sendBLE("PILL_TAKEN:" + String(i + 1));
            noTone(BUZZER_PIN);
            compartments[i].alarmRinging = false;
          }
        }
      }
    } else {
      sendBLE("BOX_CLOSED");
      
      digitalWrite(LED_C1, LOW);
      digitalWrite(LED_C2, LOW);
      digitalWrite(LED_C3, LOW);
      digitalWrite(LED_C4, LOW);
    }
  }
}

// ==================== BUTTON ====================
void handleButton() {
  if (digitalRead(BTN_PIN) == LOW && millis() - lastButtonPress > 300) {
    displayMode = (displayMode + 1) % 3;
    lastButtonPress = millis();
  }
}

// ==================== FACE ANIMATION ====================
void drawFace() {
  u8g2.clearBuffer();
  
  if (eyesOpen) {
    u8g2.drawRBox(35, 12, 18, 30, 7);
    u8g2.drawRBox(75, 12, 18, 30, 7);
  } else {
    u8g2.drawRBox(35, 25, 18, 4, 2);
    u8g2.drawRBox(75, 25, 18, 4, 2);
  }
  
  u8g2.drawDisc(64, 52, 5, U8G2_DRAW_LOWER_RIGHT | U8G2_DRAW_LOWER_LEFT);
  
  u8g2.sendBuffer();
}

void handleBootAnimation() {
  unsigned long elapsed = millis() - bootAnimationStart;
  
  if (elapsed < 5000) {
    unsigned long blinkElapsed = millis() - lastEyeBlink;
    
    if (eyesOpen && blinkElapsed >= 4000) {
      eyesOpen = false;
      lastEyeBlink = millis();
    } else if (!eyesOpen && blinkElapsed >= 150) {
      eyesOpen = true;
      lastEyeBlink = millis();
    }
    
    drawFace();
  } else {
    bootAnimationDone = true;
  }
}

// ==================== OLED ====================
void drawClock(int h24, int m, bool colon) {
  u8g2.clearBuffer();
  
  int h12 = h24 % 12;
  if (h12 == 0) h12 = 12;
  bool isPM = (h24 >= 12);
  
  u8g2.drawLine(5, 18, 122, 18);
  
  DateTime now = rtc.now();
  char dateStr[12];
  sprintf(dateStr, "%02d/%02d/%04d", now.day(), now.month(), now.year());
  u8g2.setFont(u8g2_font_6x10_tr);
  u8g2.drawStr(5, 12, dateStr);
  
  if (isBTConnected) {
    u8g2.drawLine(115, 5, 115, 15);
    u8g2.drawLine(115, 5, 119, 8);
    u8g2.drawLine(119, 8, 111, 12);
    u8g2.drawLine(111, 8, 119, 12);
    u8g2.drawLine(119, 12, 115, 15);
  } else {
    u8g2.drawLine(115, 5, 115, 15);
    u8g2.drawLine(111, 5, 119, 15);
  }
  
  u8g2.setFont(u8g2_font_logisoso28_tf);
  
  char hourStr[3];
  sprintf(hourStr, "%2d", h12);
  u8g2.drawStr(18, 48, hourStr);
  
  if (colon) {
    u8g2.drawStr(53, 48, ":");
  }
  
  char minStr[3];
  sprintf(minStr, "%02d", m);
  u8g2.drawStr(62, 48, minStr);
  
  u8g2.drawLine(5, 52, 122, 52);
  
  u8g2.setFont(u8g2_font_6x10_tr);
  u8g2.drawStr(100, 48, isPM ? "PM" : "AM");
  
  drawBatteryIcon(100, 54);
  
  u8g2.sendBuffer();
}

void drawReminders() {
  u8g2.clearBuffer();
  u8g2.setFont(u8g2_font_6x10_tr);
  u8g2.drawStr(5, 10, "Medication Reminders");
  u8g2.drawLine(0, 12, 128, 12);

  int y = 24;
  bool hasAny = false;

  for (int i = 0; i < 4; i++) {
    if (compartments[i].active && strlen(compartments[i].pillName) > 0) {
      hasAny = true;
      char line[40];
      sprintf(line, "C%d: %s (%02d:%02d)",
              i+1, compartments[i].pillName,
              compartments[i].hour, compartments[i].minute);
      u8g2.drawStr(2, y, line);
      y += 12;
    }
  }

  if (!hasAny) {
    u8g2.drawStr(20, 38, "No Reminders");
  }

  u8g2.sendBuffer();
}

void drawProfile() {
  u8g2.clearBuffer();
  u8g2.setFont(u8g2_font_6x10_tr);
  u8g2.drawStr(40, 10, "PROFILE");
  u8g2.drawLine(0, 12, 128, 12);
  u8g2.drawStr(2, 24, "Name:");
  u8g2.drawStr(40, 24, userName.length() ? userName.c_str() : "Not set");
  u8g2.drawStr(2, 35, "Age:");
  u8g2.drawStr(40, 35, userAge.length() ? userAge.c_str() : "Not set");
  u8g2.drawStr(2, 46, "Blood:");
  u8g2.drawStr(40, 46, userBloodGroup.length() ? userBloodGroup.c_str() : "Not set");
  u8g2.drawStr(2, 57, "Cond:");
  u8g2.drawStr(40, 57, userMedicalCondition.length() ? userMedicalCondition.substring(0,10).c_str() : "Not set");
  
  u8g2.sendBuffer();
}

// ==================== SETUP ====================
void setup() {
  Serial.begin(115200);
  delay(2000);
  
  Serial.println("\n\n");
  Serial.println("========================================");
  Serial.println("SmartPillBox Starting...");
  Serial.println("========================================");
  
  Serial.println("Initializing GPIO...");
  pinMode(BATTERY_PIN, INPUT);
  pinMode(LED_POWER, OUTPUT);
  pinMode(LED_C1, OUTPUT);
  pinMode(LED_C2, OUTPUT);
  pinMode(LED_C3, OUTPUT);
  pinMode(LED_C4, OUTPUT);
  pinMode(BUZZER_PIN, OUTPUT);
  pinMode(BTN_PIN, INPUT_PULLUP);
  pinMode(REED_PIN, INPUT_PULLUP);
  
  // ✅ FIX: Read box state but DON'T turn on LED yet
  bool initialBoxState = (digitalRead(REED_PIN) == LOW);
  boxClosed = initialBoxState;
  lastBoxState = initialBoxState;
  // LED_POWER will be set AFTER all initialization
  
  Serial.println("✓ GPIO initialized");
  Serial.printf("  Box state: %s (LED will activate after init)\n", 
                initialBoxState ? "CLOSED" : "OPEN");
  
  Serial.println("Testing hardware...");
  digitalWrite(LED_C1, HIGH);
  digitalWrite(LED_C2, HIGH);
  digitalWrite(LED_C3, HIGH);
  digitalWrite(LED_C4, HIGH);
  delay(300);
  digitalWrite(LED_C1, LOW);
  digitalWrite(LED_C2, LOW);
  digitalWrite(LED_C3, LOW);
  digitalWrite(LED_C4, LOW);
  Serial.println("✓ LEDs tested");
  
  Serial.println("Starting I2C...");
  Wire.begin();
  Serial.println("✓ I2C started");
  
  Serial.println("Initializing OLED...");
  u8g2.begin();
  u8g2.clearBuffer();
  u8g2.setFont(u8g2_font_6x10_tr);
  u8g2.drawStr(20, 32, "Booting...");
  u8g2.sendBuffer();
  Serial.println("✓ OLED initialized");
  
  Serial.println("Initializing RTC...");
  if (!rtc.begin()) {
    Serial.println("⚠️  RTC not found - continuing anyway");
  } else {
    if (rtc.lostPower()) {
      Serial.println("RTC lost power, setting default time");
      rtc.adjust(DateTime(F(__DATE__), F(__TIME__)));
    }
    Serial.println("✓ RTC initialized");
  }
  
  Serial.println("Loading preferences...");
  preferences.begin("medisync", false);
  Serial.println("✓ Preferences loaded");
  
  Serial.println("Loading compartments...");
  for (int i = 0; i < 4; i++) {
    String k = "c" + String(i);
    compartments[i].active = preferences.getBool((k+"_a").c_str(), false);
    compartments[i].hour = preferences.getInt((k+"_h").c_str(), 0);
    compartments[i].minute = preferences.getInt((k+"_m").c_str(), 0);
    String n = preferences.getString((k+"_n").c_str(), "");
    n.toCharArray(compartments[i].pillName, 30);
    compartments[i].pillCount = preferences.getInt((k+"_c").c_str(), 0);
    compartments[i].alarmRinging = false;
    
    if (compartments[i].active) {
      Serial.printf("  C%d: %s at %02d:%02d\n", i+1, 
                    compartments[i].pillName,
                    compartments[i].hour,
                    compartments[i].minute);
    }
  }
  Serial.println("✓ Compartments loaded");
  
  Serial.println("Loading profile...");
  userName = preferences.getString("userName", "");
  userAge = preferences.getString("userAge", "");
  userBloodGroup = preferences.getString("userBloodGroup", "");
  userMedicalCondition = preferences.getString("userMedCond", "");
  emergencyPhone = preferences.getString("emergencyPhone", "");
  if (userName.length() > 0) {
    Serial.printf("  User: %s\n", userName.c_str());
  }
  Serial.println("✓ Profile loaded");
  
  Serial.println("Loading settings...");
  buzzerVolume = preferences.getInt("buzzerVolume", 80);
  selectedTone = preferences.getInt("selectedTone", 1);
  Serial.printf("  Volume: %d%%, Tone: %d\n", buzzerVolume, selectedTone);
  Serial.println("✓ Settings loaded");
  
  readBattery();
  
  Serial.println("Initializing BLE...");
  try {
    BLEDevice::init("SmartPillBox");
    Serial.println("  BLE device initialized");
    
    pServer = BLEDevice::createServer();
    pServer->setCallbacks(new MyServerCallbacks());
    Serial.println("  BLE server created");
    
    BLEService *pService = pServer->createService(SERVICE_UUID);
    Serial.println("  BLE service created");
    
    pCharacteristic = pService->createCharacteristic(
      CHARACTERISTIC_UUID,
      BLECharacteristic::PROPERTY_READ |
      BLECharacteristic::PROPERTY_WRITE |
      BLECharacteristic::PROPERTY_NOTIFY
    );
    pCharacteristic->setCallbacks(new MyCharacteristicCallbacks());
    Serial.println("  BLE characteristic created");
    
    pService->start();
    Serial.println("  BLE service started");
    
    BLEAdvertising *pAdvertising = BLEDevice::getAdvertising();
    pAdvertising->addServiceUUID(SERVICE_UUID);
    pAdvertising->setScanResponse(true);
    pAdvertising->start();
    Serial.println("✓ BLE advertising started");
    
  } catch (...) {
    Serial.println("❌ BLE initialization FAILED!");
    Serial.println("Continuing without BLE...");
  }
  
  Serial.println("========================================");
  Serial.println("✓✓✓ SYSTEM READY ✓✓✓");
  Serial.println("========================================");
  Serial.println();
  
  // ✅ FIX: NOW it's safe to turn on LED_POWER
  systemReady = true;
  digitalWrite(LED_POWER, boxClosed ? HIGH : LOW);
  Serial.printf("✓ LED_POWER set (%s)\n", boxClosed ? "ON" : "OFF");
  
  playConnectTune();
  
  bootAnimationStart = millis();
  lastEyeBlink = millis();
  eyesOpen = true;
  bootAnimationDone = false;
  
  Serial.println("Starting boot animation...");
  Serial.println("Waiting for BLE connection...");
}

// ==================== LOOP ====================
void loop() {
  if (!bootAnimationDone) {
    handleBootAnimation();
    return;
  }
  
  if (millis() - lastBatteryRead >= BATTERY_READ_INTERVAL) {
    readBattery();
    lastBatteryRead = millis();
  }
  
  DateTime now = rtc.now();
  
  checkAlarms();
  handleReed();
  handleButton();
  
  if (!isFindingBox) {
    if (displayMode == 0) drawClock(now.hour(), now.minute(), now.second()%2);
    else if (displayMode == 1) drawReminders();
    else drawProfile();
  }
  
  delay(20);
}