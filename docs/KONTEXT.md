# Kontext projektu

Stav k 17. 12. 2026, verze 2.0.0.

## Zadání
Třídní LAN party potřebuje UHC plugin na server. Verzi 1.1.0 napsala jiná AI (Astra 6.3). Další práce, tedy kontrola, testy, opravy a doplnění, vznikla s Claude Code. Verze Minecraftu pro akci zatím není rozhodnutá, doporučená je 1.21.10.

## Jak je plugin postavený
Do verze 1.3.0 se upravoval původní jar, protože k němu nebyl zdroják. Ten měl natvrdo dva týmy, takže verze 2.0.0 je celá přepsaná a sestavuje se jen ze `src/`. Starý postup je v historii gitu.

| Soubor | Co dělá |
|---|---|
| `UhcPlugin` | příkazy a přihlášky |
| `Setting` | všechny parametry: rozsah, krok, popis, čtení z příkazu |
| `SettingsMenu` | klikací menu |
| `Arena` | hledání pevniny, generování, rozmístění spawnů |
| `Match` | start, strany, hranice, vyřazení, návrat, vítěz |
| `MatchListener` | pravidla: PvP, léčení, hlavy, chat, portály |

Nový parametr znamená jeden řádek v `Setting` a jeden v `resources/config.yml`. Menu, příkaz i napovídání ho převezmou samy.

## Historie
- **1.1.0:** původní plugin. Týmy, spawny, ochrana před PvP, zmenšování hranice, žádné přirozené léčení, spectator po smrti, vyrovnání týmů.
- **1.1.1:** hráči začínali se zraněním a hladem z lobby a třeba v noci. Kdo zůstal na obrazovce smrti, nedostal zprávu o vítězi, protože `World.getPlayers()` mrtvé po chvíli vynechá. Druhou chybu ukázal až skutečný klient, boti se oživují hned.
- **1.2.0:** návrat po odpojení.
- **1.3.0:** příprava světa a běžná UHC pravidla podle rešerše.
- **2.0.0:** přepis na vlastní zdroják. Režim každý sám za sebe, 2 až 8 týmů, nastavení ve hře, automatické spawny, diváci, přihlášky zůstávají pro další kolo.

## Rozhodnutí
- **120 s na návrat je součet za celý zápas**, aby se odpojováním nedalo opakovaně utíkat z boje. Po vyčerpání hráč vypadne a věci spadnou tam, kde se odpojil. Odpojeného nejde zabít.
- **`/uhc prepare`** vznikl, protože testovací seed měl u startu oceán. Pevninu hledá podle biomů počítaných ze seedu, takže při hledání negeneruje chunky. Pak vygeneruje celou arénu.
- **`/uhc clean` je samostatný příkaz.** Start sám odmítne hráče s věcmi, XP nebo efekty a nic jim nemaže.
- **Láva, oheň a TNT** jsou během ochrany zakázané jen do 10 bloků od soupeře, jinde jsou potřeba ke hře.
- **Svícení ve finále** brání tomu, aby se poslední hráči schovávali donekonečna.
- **Spawny nejdou nastavit ručně.** Plugin je rozmístí po kruhu (do 12 stran) nebo po ploše. `setspawn` z verze 1 zrušen, místo arény určí `/uhc prepare here`.
- **Opozdilec je divák**, dřív ho server vyhodil. Značka je uložená u hráče, takže se po pádu serveru vrátí do survivalu.
- **Původní hranice světa** se při startu zapíše do configu (`old-border`) a vrátí se i po pádu serveru.
- **Ukazatel hráčů na liště zkušeností** (Minecraft od 1.21.6) je během zápasu vypnutý, prozrazoval by směr ke všem. Objevil ho až skutečný klient.
- **Lobby je střed bloku na povrchu.** Na celých souřadnicích se hráči po zápase dusili ve vedlejší stěně.
- **Nether** je během zápasu vypnutý, stejně jako v původní verzi.

## Rešerše pravidel
| Pravidlo | Zdroje | Tady |
|---|---|---|
| Bez přirozeného léčení | shoda | ano |
| Ochrana před PvP 15–20 min | Badlion, MineGuard | 10 min |
| Bez lávy a ohně během ochrany | Stratus, Badlion jako volba | ano |
| Návrat po odpojení | 2 min Enhanced UHC, 5 min Badlion | 2 min celkem |
| Poslední léčení | Badlion po 10 min | při začátku PvP |
| Jídlo na start | Badlion 10 kusů | 10 steaků |
| Zlaté hlavy | tři pluginy | 4 srdce |
| Zákaz těžení naslepo pod y=32 | Badlion, Stratus | jen v pravidlech, plugin nevynucuje |
| Hranice na začátku 2000, konec 25–100 | zdroje se liší | 1000 a 50 |

Zdroje: [příručka hostitele Badlion, 2015](https://pastebin.com/dffgCemj), [Stratus](https://stratus.network/topic/5b80ef50ba15960001004c77), [MineGuard, 2026](https://mineguard.pro/blog/uhc-ultra-hardcore-server-setup-guide), [Minecraft Wiki: UHC](https://minecraft.wiki/w/Tutorial:Ultra_hardcore_survival), [Minecraft Wiki: zlaté jablko](https://minecraft.wiki/w/Golden_Apple), [Enhanced UHC](https://modrinth.com/plugin/enhanced-uhc), [Nurture UHC](https://github.com/diegoccorrea/nurture-uhc), [UHPlugin](https://github.com/zDevelopers/UHPlugin). Pravidla r/ultrahardcore a fórum Badlionu se nepodařilo načíst.

## Co je ověřené
| Co | 1.21.10 | 26.1.2 | 26.4 |
|---|---|---|---|
| Načtení a příkazy | ano | ano | ano |
| Režimy, nastavení, diváci, pád serveru uprostřed zápasu | ano | ano | ne |
| Odpojení a návrat | ano | ano | ne |
| Pravidla a menu | ano | ano | ne |
| Zápas 60 botů, ffa i 6 týmů | ano | ne | ne |
| Zápas 15 na 15 | ano | ano | ne |
| Skutečný klient: menu, start ffa, zabití soupeře | ano | ne | ne |
| Skutečný klient: odpojení z menu, pád hry, návrat | verze 1.3.0 | ne | ne |

Paper 26.4 byl v době testu alfa.

Výkon na vývojovém počítači, kde běžel server i všichni boti: 60 hráčů ve ffa na aréně 1000 s `view-distance=6` a `simulation-distance=4` mělo průměrný tick 29 ms (limit je 50). Na plugin připadlo 0,6 % času hlavního vlákna. Se 100 hráči na aréně 600 zápas doběhl, ale průměr byl 62 ms, takže už se sekal.

## Co ověřené není
- 30 skutečných počítačů v síti a zápas v plné délce, testy mají zkrácené časy.
- Skutečný výpadek wifi. Server si ho může všimnout až po chvíli a do té doby postava stojí na místě a dá se zabít.

## Známá omezení
- Po pádu serveru se zápas neobnoví.
- Anti-cheat a anti-xray plugin neřeší, viz NAVOD.md.
- Na Windows se může stát, že Java při startu spadne na „Unable to establish loopback connection“. Pomohl parametr `-Djdk.net.unixdomain.tmpdir=C:/nonexistent-dir`, testy ho používají.
