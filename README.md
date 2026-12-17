# SchoolUHC

UHC pro třídní LAN party: každý sám za sebe, nebo 2 až 8 týmů. Všechno se nastavuje ve hře přes `/uhc settings`. Plugin pro Paper, otestovaný na 1.21.10 a 26.1.2.

- Hotový plugin: [dist/SchoolUHC-2.0.0.jar](dist/SchoolUHC-2.0.0.jar)
- Jak ho nasadit a odehrát zápas: [NAVOD.md](NAVOD.md)
- Jak vznikl, proč je udělaný takhle a co není ověřené: [docs/KONTEXT.md](docs/KONTEXT.md)

![Menu nastavení](docs/menu.png)

## Sestavení

Je potřeba JDK 21 a složka Paper serveru 1.21.10, který byl aspoň jednou spuštěný.

```bash
JDK=/cesta/k/jdk-21 ./build.sh /cesta/k/serveru
```

## Testy

Testy pustí server, připojí boty a odehrají zápas. **Používej jen prázdný testovací server**: mění nastavení pluginu, staví ve světě a zabíjejí hráče.

Server musí mít v `server.properties` `online-mode=false`, `server-ip=127.0.0.1`, `level-name=uhc` a `enforce-secure-profile=false`.

```bash
cd test && npm install
node rezimy.js   <server> <java> <port> 1.21.9            # režimy, nastavení, diváci, pád serveru
node navrat.js   <server> <java> <port> 1.21.9            # odpojení a návrat
node pravidla.js <server> <java> <port> 1.21.9            # ochrana, léčení, hlavy, menu
node velky.js    <server> <java> <port> 1.21.9 60 ffa     # 60 botů, každý sám za sebe
node velky.js    <server> <java> <port> 1.21.9 60 6       # 60 botů v šesti týmech
```

Verze protokolu `1.21.9` platí i pro server 1.21.10.
