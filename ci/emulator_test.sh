#!/bin/bash
# Uruchamia Breakdown na emulatorze: zrzuty ekranu + logi awarii -> out/
set -x
mkdir -p out
anr() { TRIES=1 python3 ci/tap.py "^Wait$" >/dev/null 2>&1 || true; }
shot() { sleep "${2:-2}"; anr; adb exec-out screencap -p > "out/$1.png"; }
swipe_up() { adb shell input swipe 540 1900 540 700 400; }

adb install -r Breakdown.apk
adb shell pm grant pl.sciszacz android.permission.RECORD_AUDIO || true
adb shell pm grant pl.sciszacz android.permission.POST_NOTIFICATIONS || true
adb logcat -c

# ---- 1. pierwsze uruchomienie (angielski)
adb shell am start -W -n pl.sciszacz/.MainActivity
shot 01_onboarding 5
swipe_up; shot 02_onboarding_more
swipe_up; swipe_up; shot 03_onboarding_end
python3 ci/tap.py "LET'S GO" ; shot 03c1_coach 2
for i in 2 3 4 5 6 7 8 9; do python3 ci/tap.py "^NEXT$" ; shot 03c${i}_coach 1; done
python3 ci/tap.py "^NEXT$" ; shot 03s1_scenarios 1
swipe_up; shot 03s2_scenarios
python3 ci/tap.py "^DONE$" ; shot 04_main 3
swipe_up; shot 05_main_settings
swipe_up; shot 06_main_settings_end
python3 ci/tap.py "^SETTINGS$" ; shot 07_settings_easy
swipe_up; shot 07b_settings_easy_2
python3 ci/tap.py "^SETTINGS$" ; python3 ci/tap.py "^PRO$" ; shot 07c_settings_pro 2
swipe_up; shot 08_advanced_2
swipe_up; shot 09_advanced_3
swipe_up; shot 10_advanced_4
swipe_up; shot 11_advanced_5
python3 ci/tap.py "^INFO$" ; shot 12_info
python3 ci/tap.py "^MAIN$" ; python3 ci/tap.py "^SURROUNDINGS$" ; shot 12b_ambient 2
swipe_up; shot 12c_ambient_2
python3 ci/tap.py "^BOOST$" ; shot 12d_ambient_boost 1
python3 ci/tap.py "^ALARM$" ; shot 12e_ambient_alarm 1
swipe_up; shot 12f_ambient_alarm_2 1
adb shell input swipe 500 600 500 1800 300; adb shell input swipe 500 600 500 1800 300; sleep 1; python3 ci/tap.py "^NOTHING$" ; sleep 1
python3 ci/tap.py "^MAIN$" ; sleep 1; adb shell input swipe 500 500 500 2000 200; adb shell input swipe 500 500 500 2000 200; sleep 1
python3 ci/tap.py "^MEDIA$" ; sleep 2
python3 ci/tap.py "^MAIN$" ; shot 13_main_top
python3 ci/tap.py "Turn listening" ; shot 14_listening 5
python3 ci/tap.py "^Calibrate background$" ; shot 14b_calibrating 1; shot 14c_calibrated 3
python3 ci/tap.py "^Collapse / expand$" ; shot 14d_mon_collapsed 2
NTH=2 python3 ci/tap.py "^Collapse / expand$" ; shot 14e_both_collapsed 2
python3 ci/tap.py "^Collapse / expand$" ; NTH=2 python3 ci/tap.py "^Collapse / expand$" ; shot 14f_expanded 2
python3 ci/tap.py "^STOP$" ; sleep 1; shot 14g_media_stop 1
python3 ci/tap.py "^LOWER$" ; sleep 1
adb shell dumpsys activity services pl.sciszacz > out/services.txt
adb shell dumpsys notification --noredact | grep -A3 "pl.sciszacz" > out/notification.txt || true
python3 ci/tap.py "PROFILES" ; shot 15_help 2
python3 ci/tap.py "PROFILES" ; sleep 1
n=0
for th in TOXIC ASH DARK; do
  n=$((n+1))
  python3 ci/tap.py "^SETTINGS$"; sleep 1
  for i in 1 2 3; do swipe_up; done
  [ $n -eq 1 ] && shot 15a_advanced_look 1
  python3 ci/tap.py "^$th$" || { adb shell input swipe 900 1200 200 1200 300; sleep 1; python3 ci/tap.py "^$th$"; }
  sleep 3; python3 ci/tap.py "^MAIN$"; shot "15t_$(printf %02d $n)_$th" 2
done
python3 ci/tap.py "^INFO$" ; shot 15e_dark_info 2

# ---- 2. restart aplikacji (wznowienie nasłuchu, ponowne otwarcie)
adb shell am force-stop pl.sciszacz
adb shell am start -W -n pl.sciszacz/.MainActivity
shot 16_reopen 5

# ---- 3. polski
adb root; sleep 3
adb shell "setprop persist.sys.locale pl-PL; setprop ctl.restart zygote"
sleep 25
adb shell am start -W -n pl.sciszacz/.MainActivity
shot 17_polski 6
swipe_up; shot 18_polski_2

adb logcat -d > out/logcat.txt
adb logcat -d -b crash > out/crash.txt
adb logcat -d | grep -iE "AndroidRuntime|FATAL|pl.sciszacz|Breakdown" > out/app_log.txt || true
ls -la out
