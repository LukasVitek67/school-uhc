# SchoolUHC 1.3.0

## Příprava serveru
1. Paper 1.21.10, v `server.properties` nastav `level-name=uhc`, `difficulty=hard` (stačí i normal) a `spawn-protection=0`.
2. Jar dej do `plugins` a spusť server. Starší verzi pluginu smaž.
3. Aspoň 10 minut předem napiš `/uhc prepare`. Najde pevninu, uloží spawny a vygeneruje arénu.

## Zápas
1. Hráči: `/uhc join red` nebo `/uhc join blue`. Kdo nehraje, jde do spectatoru.
2. Pořadatel: `/uhc clean` (smaže přihlášeným věci, XP a efekty), pak `/uhc start`.
3. Týmový chat: `/uhc team zpráva`. Pravidla: `/uhc rules`. Předčasný konec: `/uhc stop`.

## Nastavení v plugins/SchoolUHC/config.yml
| Klíč | Výchozí | Význam |
|---|---|---|
| grace-seconds | 600 | ochrana před PvP |
| border-start, border-end | 1000, 50 | strana hranice na začátku a na konci |
| shrink-seconds | 1800 | jak dlouho se hranice zmenšuje |
| reconnect-seconds | 120 | kolik smí být hráč celkem odpojený |
| starter-food | 10 | steaky na start |
| final-heal | true | doplnění životů při začátku PvP |
| golden-heads | true | hlava + 8 zlatých ingotů = 4 srdce |
| show-health | true | životy v TAB a pod jménem |
| final-glow | true | po zastavení hranice živí svítí skrz zdi |

Po změně configu restartuj server.
Pokud config na serveru už máš z dřívějška, nové klíče v něm nebudou a platí výchozí hodnoty.

## Co hlídá pořadatel
- Cheaty a x-ray. V `config/paper-world-defaults.yml` zapni `anticheat.anti-xray.enabled: true`.
- Koukání na cizí monitor a rady od vyřazených.
- Těžení naslepo pod y=32 (časté pravidlo UHC serverů, plugin ho nevynucuje).
