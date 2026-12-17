# SchoolUHC 2.0.0

## Příprava serveru
1. Paper 1.21.10. V `server.properties` nastav:
   - `level-name=uhc`
   - `difficulty=hard` (stačí i normal)
   - `spawn-protection=0`
   - `allow-flight=true`, jinak server může vyhodit hráče, kterému se seká internet nebo počítač
   - `max-players` podle počtu lidí
   - `view-distance=6` a `simulation-distance=4`, pokud hraje hodně lidí
2. Jar dej do `plugins`, starší verzi smaž a spusť server.
3. Aspoň 10 minut předem napiš `/uhc prepare`. Najde pevninu a vygeneruje arénu.

## Nastavení
`/uhc settings` otevře menu. Levý klik přidá, pravý ubere, se Shiftem po pěti krocích. Přepínače se přehodí klikem, zapnuté se lesknou. Číslo na ikoně je nastavená hodnota, u časů v minutách.

Totéž jde příkazem, tabulátor napovídá:

```
/uhc set mode ffa
/uhc set teams 4
/uhc set grace-seconds 10m
/uhc set final-glow ne
```

Změny platí hned a uloží se. Během zápasu je nastavení zamčené.

| Název | Výchozí | Význam |
|---|---|---|
| mode | teams | `teams` = týmy, `ffa` = každý sám za sebe |
| teams | 2 | počet týmů, 2 až 8 |
| team-size | 15 | nejvíc hráčů v týmu |
| auto-balance | ano | při startu vyrovná velikost týmů |
| friendly-fire | ne | jestli se spoluhráči zraní |
| grace-seconds | 600 | ochrana před PvP |
| border-start, border-end | 1000, 50 | strana hranice na začátku a na konci |
| shrink-seconds | 1800 | jak dlouho se hranice zmenšuje |
| reconnect-seconds | 120 | kolik smí být hráč celkem odpojený |
| starter-food | 10 | steaky na start |
| final-heal | ano | doplnění životů při začátku PvP |
| golden-heads | ano | hlava a 8 zlatých ingotů vyléčí 4 srdce |
| show-health | ano | životy v TAB a pod jménem |
| final-glow | ano | po zastavení hranice živí svítí skrz zdi |
| locator-bar | ne | tečky na liště zkušeností, které ukazují směr k ostatním |

Když zvětšíš `border-start`, spusť znovu `/uhc prepare`.

## Zápas
1. Hráči napíšou `/uhc join`. V týmech dostanou tým při startu, nebo si ho vyberou: `/uhc join red` (jde i `cervena`).
2. Pořadatel dá `/uhc clean` (smaže přihlášeným věci, XP a efekty) a `/uhc start`.
3. Spawny se rozmístí samy po aréně, pokaždé jinak.
4. Další kolo: znovu `clean` a `start`, přihlášky zůstávají. Čerstvou nevytěženou mapu připraví `/uhc prepare new`.

Kdo přijde během zápasu, je do konce divák. `/uhc stop` zápas ukončí a zruší přihlášky.

Další příkazy: `/uhc status`, `/uhc rules`, `/uhc leave`, `/uhc team <zpráva>` a `/uhc prepare here` (aréna kolem místa, kde stojíš).

## Co hlídá pořadatel
- Cheaty a x-ray. V `config/paper-world-defaults.yml` zapni `anticheat.anti-xray.enabled: true`.
- Koukání na cizí monitor, rady od vyřazených a v režimu ffa domlouvání.
- Těžení naslepo pod y=32 (časté pravidlo UHC serverů, plugin ho nevynucuje).
