# Состав и лицензии

Код Vela распространяется на условиях GNU General Public License версии 3 или, по твоему выбору, любой более поздней версии. Идентификатор SPDX: `GPL-3.0-or-later`. Полный текст лежит в файле [LICENSE](LICENSE). Программа поставляется без каких-либо гарантий.

GPL относится к собственному коду Vela. Сторонние компоненты из таблицы ниже сохраняют свои лицензии и авторов. Права на фотографию `app/src/main/assets/feed_cat.jpg` принадлежат автору Vela, GPL на неё не распространяется.

| Компонент | Использование | Условия и исходники |
|---|---|---|
| AndroidLibXrayLite 26.12.22 | Android AAR | LGPL 3.0, third-party/android-core, исходный архив и rebuild-core.sh |
| Xray-core 26.12.22 | В составе AAR | MPL 2.0, исходники cb0b20ee851d и изменения в third-party/xray-android |
| sing-box 1.14.11-vela.1 | Отдельный исполняемый файл | GPL 3.0 или новее, third-party/singbox-android/source.zip, go.mod, go.sum и rebuild-box-android.sh |
| ZXing core 3.5.3 и SnakeYAML 2.5 | QR и импорт | Apache 2.0, хеши в build.sh |
| Skija 0.145.0, JWM 0.4.25 | Окно и рисование на компьютере | Apache 2.0, хеши в pc/fetch.sh. Внутри Skia, BSD 3-Clause |
| Eclipse Temurin 21 | Среда Java в архивах для компьютера | GPL 2.0 с Classpath Exception |
| v2fly/domain-list-community, выпуск 20261228130419 | Списки сайтов, geosite.dat | MIT, tools/geo.py |
| Статистика RIPE NCC, ARIN, APNIC, LACNIC, AFRINIC от 2026-12-28 | Диапазоны стран, geoip.dat | Открытые данные реестров, tools/geo.py |
| Natural Earth | Данные карты | Общественное достояние |
| Open-Meteo, GeoNames | Погода по запросу | [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/), [Open-Meteo](https://open-meteo.com/), [GeoNames](https://www.geonames.org/) |
| Nunito, Handjet, JetBrains Mono | Шрифты интерфейса, app/src/main/assets/fonts | SIL OFL 1.1, app/src/main/assets/notices/OFL-nunito.txt, OFL-pixel.txt (Handjet) и OFL-mono.txt |
| Manrope | Страница загрузки | SIL OFL, docs/OFL.txt |
| JCodec, Roboto | Архивная версия для ПК | third-party/JCodec-LICENSE и desktop/assets/LICENSE-Roboto |

Совместимость с GPL-3.0-or-later:

- Apache 2.0 совместима с GPL версии 3, но не версии 2.
- MPL 2.0 допускает объединение с GPL. В исходниках Xray-core нет отметки «Incompatible With Secondary Licenses». Изменённые файлы Xray-core остаются под MPL 2.0.
- LGPL 3.0 и BSD совместимы с GPL 3.0.
- Шрифты под SIL OFL и Apache 2.0 распространяются отдельными файлами под своими лицензиями.
- Авторы sing-box просят не использовать это имя в производных программах и не намекать на связь с ними без согласия. Vela не связана с проектом sing-box и не одобрена им.

В APK сохраняются [уведомления и тексты лицензий](app/src/main/assets/notices/NOTICE.txt). Для замены AAR доступен параметр CUSTOM_AAR. Собственные сборки подписываются собственным ключом и не обновляют чужую установку. Версии транзитивных компонентов Go перечислены в модульных файлах. Реестр фактически включённых модулей приведён в [COMPONENTS.json](COMPONENTS.json). Этот перечень не заменяет правовую проверку всех транзитивных лицензий.
