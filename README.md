# SchoolUHC

Týmové UHC pro třídní LAN party: červení proti modrým, nejvýš 15 hráčů na tým. Plugin pro Paper, otestovaný na 1.21.10 a 26.1.2.

- Hotový plugin: [dist/SchoolUHC-1.3.0.jar](dist/SchoolUHC-1.3.0.jar)
- Jak ho nasadit a odehrát zápas: [NAVOD.md](NAVOD.md)
- Jak vznikl, proč je udělaný takhle a co není ověřené: [docs/KONTEXT.md](docs/KONTEXT.md)

![Hráč po návratu do zápasu](docs/po-navratu.png)

## Sestavení

Je potřeba JDK 21 a složka Paper serveru 1.21.10, který byl aspoň jednou spuštěný.

```bash
JDK=/cesta/k/jdk-21 ./build.sh /cesta/k/serveru
```

## Testy

Testy pustí server, připojí boty a odehrají zápas. **Používej jen prázdný testovací server**: přepisují `plugins/SchoolUHC/config.yml`, staví ve světě a zabíjejí hráče.

Server musí mít v `server.properties` `online-mode=false`, `server-ip=127.0.0.1`, `level-name=uhc` a `enforce-secure-profile=false`.

```bash
cd test && npm install
node zapas.js    <server> <java> <port> 1.21.9 30
node navrat.js   <server> <java> <port> 1.21.9
node pravidla.js <server> <java> <port> 1.21.9
```

Verze protokolu `1.21.9` platí i pro server 1.21.10.
