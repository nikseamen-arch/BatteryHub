# Проверки на имитации Android 14

`AppTest.java` запускает приложение в Robolectric 4.14.1 с поддельными событиями Bluetooth и сохраняет снимки экранов в `shots/`. Настоящий Bluetooth, службы прошивки и рабочий стол Samsung здесь не проверяются.

Нужны `org.robolectric:robolectric:4.14.1`, `junit:junit:4.13.2`, классы из `source/out/classes` после `check-build.sh` и файл `com/android/tools/test_config.properties` с путями к `out/AndroidManifest.xml` и `out/base.apk`.
