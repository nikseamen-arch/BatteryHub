# Battery Hub

Небольшое автономное Android-приложение: заряд Bluetooth-аксессуаров в одном месте, с уведомлениями 20/10/5 %, тремя виджетами и управлением JBL Go 5 (подсветка, эквалайзер, Playtime Boost). Без интернета, рекламы и сторонних библиотек.

- Android 14+, Java 17, пакет `app.steklo.batteryhub`
- Текущая версия: 1.2.0 (versionCode 7)
- Источники заряда: события Android, стандартный BLE Battery Service (180F/2A19), JBL Go 5, AirPods Max (шаг 10 %)

Поддержка моделей экспериментальная. JBL Go 5 (заряд, зарядка, управление) проверена на одной колонке, AirPods Max на устройстве не проверены.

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
