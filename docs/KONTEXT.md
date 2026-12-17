# Kontext projektu

Stav k 17. 12. 2026, verze 1.3.0.

## Zadání
Třídní LAN party potřebuje UHC plugin na server. Verzi 1.1.0 napsala jiná AI (Astra 6.3). Další práce, tedy kontrola, testy, opravy a doplnění, vznikla s Claude Code. Verze Minecraftu pro akci zatím není rozhodnutá, doporučená je 1.21.10.

## Proč se upravuje jar a ne zdroják
K verzi 1.1.0 byl k dispozici jen jar. `tool/Patch.java` proto přes knihovnu ASM vloží do `UhcPlugin.class` volání a samotná logika je v běžných zdrojácích v `src/`. `Roster` zůstal beze změny.

| Místo v UhcPlugin | Vložené volání |
|---|---|
| `onEnable()` první řádek | `UhcExtras.enable(this)` |
| `onCommand()` první řádek | `if (UhcExtras.command(this, sender, args)) return true` |
| `onTabComplete()` výsledek | `UhcExtras.tab(list, sender, args)` |
| `setSpawn()` první řádek | `UhcExtras.clearPlants(player)` |
| `enablePvp()` první řádek | `UhcExtras.pvpStarted(this)` |
| `begin()` po `setFallDistance(0)` | `MatchFixes.reset(player)` |
| `announce()` místo `arena.getPlayers()` | `MatchFixes.recipients(arena, roster)` |
| `quit()` místo `out(player)` | `MatchFixes.left(this, player)` |
| `join()` první řádek | `MatchFixes.returned(this, event)` |
| `finish()` první řádek | `MatchFixes.clear()` |

Patch také ruší `private` u polí a metod a mění dvě hlášky na „Dlouhé odpojení“. Kontroluje, že provedl přesně 12 zásahů, jinak skončí chybou. Pokud se najde původní zdroják, stačí tahle volání dopsat ručně a patch zahodit.

## Historie
- **1.1.0:** původní plugin. Týmy, spawny, ochrana před PvP, zmenšování hranice, žádné přirozené léčení, spectator po smrti, vyrovnání týmů.
- **1.1.1:** hráči začínali se zraněním a hladem z lobby a třeba v noci. Kdo zůstal na obrazovce smrti, nedostal zprávu o vítězi, protože `World.getPlayers()` mrtvé po chvíli vynechá. Druhou chybu ukázal až skutečný klient, boti se oživují hned.
- **1.2.0:** návrat po odpojení.
- **1.3.0:** příprava světa a běžná UHC pravidla podle rešerše.

## Rozhodnutí
- **120 s na návrat je součet za celý zápas**, aby se odpojováním nedalo opakovaně utíkat z boje. Po vyčerpání hráč vypadne a věci spadnou tam, kde se odpojil. Odpojeného nejde zabít.
- **`/uhc prepare`** vznikl, protože testovací seed měl u startu oceán. Pevninu hledá podle biomů počítaných ze seedu, takže při hledání negeneruje chunky. Pak vygeneruje celou arénu.
- **`/uhc clean` je samostatný příkaz.** Start sám odmítne hráče s věcmi, XP nebo efekty a nic jim nemaže.
- **Láva, oheň a TNT** jsou během ochrany zakázané jen do 10 bloků od soupeře, jinde jsou potřeba ke hře.
- **Svícení ve finále** brání tomu, aby se poslední hráči schovávali donekonečna.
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
| Načtení a základní příkazy | ano | ano | ano |
| Zápas s boty | 15 na 15 | 3 na 3, verze 1.2.0 | ne |
| Odpojení a návrat s boty | ano | ano | ne |
| Nová pravidla a příprava světa | ano | ano | ne |
| Skutečný klient: start, odpojení z menu, pád hry, návrat | ano | ne | ne |

Paper 26.4 byl v době testu alfa.

## Co ověřené není
- 30 skutečných počítačů v síti a zápas v plné délce, testy mají zkrácené časy.
- Skutečný výpadek wifi. Server si ho může všimnout až po chvíli a do té doby postava stojí na místě a dá se zabít.
- Souboj ze skutečného klienta, PvP zkoušeli jen boti.

## Známá omezení
- `/msg` od vyřazených plugin nehlídá.
- Po pádu serveru se zápas neobnoví.
- Anti-cheat a anti-xray plugin neřeší, viz NAVOD.md.
- Na Windows se může stát, že Java při startu spadne na „Unable to establish loopback connection“. Pomohl parametr `-Djdk.net.unixdomain.tmpdir=C:/nonexistent-dir`, testy ho používají.
