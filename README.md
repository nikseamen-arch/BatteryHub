# Battery Hub

Небольшое автономное Android-приложение: заряд Bluetooth-аксессуаров в одном месте, с историей, уведомлениями 20/10/5 % и тремя виджетами. Без интернета, рекламы и сторонних библиотек.

- Android 14+, Java 17, пакет `app.steklo.batteryhub`
- Версия в этой ветке: 1.1.3 (versionCode 5), на телефоне ещё не проверена
- Источники заряда: события Android, стандартный BLE Battery Service (180F/2A19), JBL Go 5, AirPods Max (шаг 10 %)

Поддержка моделей экспериментальная. Для JBL Go 5 с приложением JBL One сверена одна точка (50 %), AirPods Max на устройстве не проверены.

## Сборка

Нужны JDK 17, `zip`, Android SDK Platform 34 и Build Tools 34.0.0, переменная `ANDROID_HOME`.

    cd source
    bash test.sh
    bash check-build.sh

`check-build.sh` собирает неподписанный APK. Для подписанной сборки `build.sh` ждёт каталог `signing/` рядом с `source/`; ключа в репозитории нет.

Документы: [PROJECT.md](PROJECT.md), [TZ.md](TZ.md), [TEST-PLAN.md](TEST-PLAN.md), [CHANGELOG.md](CHANGELOG.md).

Описание протокола JBL сверено с [JBLControl](https://github.com/ffrafat/JBLControl) (MIT, см. JBLControl-LICENSE.txt).
