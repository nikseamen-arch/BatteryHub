# Battery Hub

Небольшое автономное Android-приложение: заряд Bluetooth-аксессуаров в одном месте, с уведомлениями 20/10/5 %, виджетами для домашнего экрана и для строки под часами на экране блокировки One UI и управлением JBL Go 5 (подсветка, эквалайзер, Playtime Boost) и AirPods Max/Pro (режимы шума, Android 17). Без интернета, рекламы и сторонних библиотек.

- Android 14+, Java 17, пакет `app.steklo.batteryhub`
- Текущая версия: 1.5.2 (versionCode 11)
- APK: [Releases](https://github.com/nikseamen-arch/BatteryHub/releases)
- Источники заряда: события Android, стандартный BLE Battery Service (180F/2A19), JBL Go 5, AirPods Max (Android 17: точный процент; раньше: шаг 10 %)

Поддержка моделей экспериментальная. JBL Go 5 (заряд, зарядка, управление) проверена на одной колонке, AirPods Max проверены на Samsung Fold с Android 17.

## Сборка

Нужны JDK 17, `zip`, Android SDK Platform 34 и Build Tools 34.0.0, переменная `ANDROID_HOME`.

    cd source
    bash test.sh
    bash check-build.sh

`check-build.sh` собирает неподписанный APK. Для подписанной сборки `build.sh` ждёт каталог `signing/` рядом с `source/`; ключа в репозитории нет.

Документы: [PROJECT.md](PROJECT.md), [TZ.md](TZ.md), [TEST-PLAN.md](TEST-PLAN.md), [CHANGELOG.md](CHANGELOG.md).

## Эквалайзер Go 5

Приложение не содержит готовых стилей JBL, их нужно один раз записать со своей колонки. Откройте страницу Go 5 в приложении JBL, затем «Управление» → «Записать стили», вернитесь в JBL и нажмите Vocal, Energetic, Chill, Signature с паузой 10 секунд.

Описание протокола JBL сверено с [JBLControl](https://github.com/ffrafat/JBLControl) (MIT, см. JBLControl-LICENSE.txt) и [OpenJBL](https://github.com/NiceDayZc/openjbl) (MIT).

Факты о протоколе AirPods взяты из описаний [LibrePods](https://github.com/kavishdevar/librepods) и [PairFree](https://github.com/Omega-Destroyer/PairFree), их код не использован. Доступ к скрытому конструктору BluetoothSocket: сокращённый [AndroidHiddenApiBypass](https://github.com/LSPosed/AndroidHiddenApiBypass) (Apache-2.0, см. AndroidHiddenApiBypass-LICENSE.txt).
