<p align="center">
  <img src="NothingHapp_dark.png#gh-dark-mode-only" width="220" alt="NothingHapp Dark" />
  <img src="NothingHapp_light.png#gh-light-mode-only" width="220" alt="NothingHapp Light" />
</p>

# NOTHINGHAPP // 3.0

Индустриальный Android-клиент прокси/VPN в строгой монохромной эстетике **Nothing Design** на базе **Xray-core v26** + **hev-socks5-tunnel**.

## Возможности
- **Протоколы:** VLESS (Reality, TLS, XTLS-Vision), VMess, Trojan, Shadowsocks, SOCKS5, Hysteria2
- **Транспорты:** TCP, WebSocket, gRPC, HTTPUpgrade, XHTTP
- **Совместимость с Happ:** импорт подписок по URL и `happ://crypt...`, отображение квоты трафика (`Subscription-Userinfo`), срока действия и `X-HWID`
- **Маршрутизация и обход DPI:** GeoIP/GeoSite (`Bypass RU + LAN`, `Bypass LAN`, `Global`), блокировка рекламы (`geosite:category-ads-all`), FakeDNS, Sniffing, TLS Fragmentation, UDP Noises, Mux
- **Split Tunneling:** выбор приложений в обход или строго через VPN-туннель, локальные порты `SOCKS5 :10808` / `HTTP :10809` (`Allow LAN`)
- **Дизайн:** OLED Dark (`#000000`) и Warm Light (`#F5F5F0`) с адаптивной иконкой под тему системы

## Скачать APK
Готовый установочный файл `.apk` доступен во вкладке **[Releases](../../releases)**.

## Сборка из исходников
```bash
JAVA_HOME="$HOME/.local/jdk-17" gradle assembleDebug --no-daemon
```
