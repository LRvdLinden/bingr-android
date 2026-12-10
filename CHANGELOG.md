# Changelog · Android en Android TV

Alle versies van Bingr voor Android-telefoon en -tablet, Android TV, Google TV en Fire TV. iPhone, iPad, Apple TV en Mac: [iptv-ios-appletv](https://github.com/LRvdLinden/iptv-ios-appletv/blob/main/CHANGELOG.md) · alles: [bingr.online/changelog](https://bingr.online/changelog/).

Per versie (met het nieuwste buildnummer van die versie), ingedeeld per apparaatsoort: **Nieuw**, **Verbeterd** en **Opgelost**.

## Versie 1.1.10 · Build 232
_10 december 2026_

### iOS, iPadOS, tvOS, macOS, Android, Android TV en Website

**Verbeterd**

- BingrTV in Live TV: het BingrTV-logo in het zwarte vlak van de zender is iets kleiner en loopt niet meer tegen de randen aan.

## Versie 1.1.9 · Build 231
_9 december 2026_

### Alle apps, de website en de server

**Nieuw**

- BingrTV: eigen video's van Bingr in een eigen categorie in Live TV én in Series, met het BingrTV-logo in de categoriebalk en een watermerk tijdens het afspelen. In Live TV is elke video een extra tv-programma; in Series staan ze als series met seizoenen en afleveringen. Je ziet BingrTV zodra je een server hebt toegevoegd, niet in kinderprofielen, en je kunt het uitzetten in de instellingen. Nieuwe video's komen er vanzelf bij.

### Alle apps en de website

**Nieuw**

- BingrTV onthoudt waar je gebleven was: hervatten, Verder kijken en Mijn lijst, alleen op dit apparaat.

**Verbeterd**

- Verversen is lichter: heeft je aanbieder niets veranderd, dan worden zenders, films en series niet opnieuw verwerkt en getekend en wordt alleen de tv-gids bijgewerkt.
- Een veranderde lijst verschijnt pas als je niet in Live TV, de tv-gids of de speler zit, zodat de app niet hapert tijdens het bijwerken.

### iOS, iPadOS, tvOS, macOS, Android, Android TV en Website

**Verbeterd**

- BingrTV in Live TV: BingrTV is nu één zender zoals een echte zender. Onder de zender staan al je video's als programma's onder elkaar, van oud naar nieuw, elk met zijn eigen cover en titel; kies een titel om die video te starten. Eerder kon je in de gids alleen de nieuwste video kiezen.

### Android en Android TV

**Verbeterd**

- Minder geheugengebruik bij grote servers, vooral op tv-boxen en Fire TV-sticks: op apparaten met weinig geheugen start het live voorbeeld in de gids later en gebruikt de app minder geheugen voor afbeeldingen.

## Versie 1.1.8 · Build 224
_8 december 2026_

### Alle apps en de website

**Nieuw**

- Wissel van server direct vanuit het profielmenu: bij twee of meer servers staan al je servers in de lijst, met een vinkje bij de actieve. Zonder eerst naar Instellingen te gaan.

## Versie 1.1.7 · Build 223
_4 december 2026_

### iOS, iPadOS, tvOS, macOS, Android, Android TV en Website

**Nieuw**

- Met Trakt gekoppeld loopt Mijn lijst voortaan synchroon met je Trakt-kijklijst en Bingr Track: toevoegen en verwijderen gaan beide kanten op.
- Met Trakt gekoppeld toont Voor jou je Trakt-aanbevelingen en staat er een nieuwe rij Populair onder de Top 10 films vandaag.

**Opgelost**

- De melding Alle streams bezet verschijnt niet meer onterecht: een stream die je net zelf hebt gestopt of vervangen telt een minuut niet mee, pauze en laden tellen als jouw eigen stream en Bingr controleert een bezette server nog een keer vers voordat de melding komt. De melding toont nu per server hoeveel verbindingen bezet zijn en welk profiel op welk apparaat al kijkt.
- De knop Mijn lijst herkent een titel nu ook als die onder een andere server staat of via Bingr Track is toegevoegd, en haalt hem bij uitzetten overal weer uit je lijst.
- Opgelost: een titel in Mijn lijst, favorieten of Verder kijken waarvan de server is verwijderd, wordt nu ook op je andere servers teruggevonden als hij daar een paar tekens anders heet, een label voor de titel heeft (bijvoorbeeld ‘NF - ’) of als serie in plaats van film staat.

### Android en Android TV

**Verbeterd**

- Het scherm Verbinding vereist onderscheidt nu geen verbinding van een server die weigert of faalt: bereikt Bingr de server wel, dan staat er geen Verbind met het internet meer, maar een neutrale melding, met onderaan een korte foutcode in kleine tekst (bijvoorbeeld 503 · entitlements) die ook in de diagnose voor support staat.

**Opgelost**

- Een nieuw account wordt niet meer vastgezet op het scherm Verbinding vereist als de server even niet goed antwoordt: bij een onbekende of tijdelijke serverfout kun je Bingr de eerste minuten gewoon gebruiken en probeert Bingr het op de achtergrond opnieuw. Bij een duidelijke weigering of zonder internet blijft het scherm staan.

## Versie 1.1.6 · Build 219
_2 december 2026_

### iOS, iPadOS, tvOS, macOS, Android, Android TV en Server

**Verbeterd**

- De intro en het inlogscherm tonen nu de echte covers van de 10 populairste films en 10 populairste series van de week, ook als je nog geen afspeellijst hebt. De lijst wordt elke dag ververst.

### tvOS en Android TV

**Verbeterd**

- Verbeterd: de tv-gids (Live TV, Tv & gids) toont nu 3 zenders naast elkaar in plaats van 6, met een grotere voorbeeldafbeelding en groter lettertype, zodat titels en tijden op de tv goed leesbaar zijn.

### Android en Android TV

**Nieuw**

- Nieuw: in categorie- en serverlijsten (films en series) kun je nu filteren op genre, naast Sorteren. Je kiest meerdere genres tegelijk (bijvoorbeeld Komedie en Actie), het menu toont alleen genres die in die lijst voorkomen met het aantal titels, en je wist het filter met één tik. Werkt met touch en met de afstandsbediening.

### Server

**Nieuw**

- Nieuw: bij een nieuwe versie krijgen gebruikers met een oudere build automatisch een pushmelding met een link naar de update. Voor Apple pas als de nieuwe versie van iPhone, iPad en Apple TV in de App Store staat; voor Android zodra de nieuwe versie klaar staat om te downloaden.

## Versie 1.1.5 · Build 210
_1 december 2026_

### Alle apps en de website

**Nieuw**

- Nieuw: is een stream op een server bezet (het maximale aantal verbindingen van de provider is bereikt), dan zoekt Bingr dezelfde zender, film of aflevering automatisch op je andere servers en speelt die daar af, met een korte melding. Zijn alle streams van alle servers bezet, dan krijg je de melding Alle streams bezet. Wat je al kijkt, blijft gewoon doorspelen.

### iOS, iPadOS, tvOS, macOS, Android, Android TV en Website

**Verbeterd**

- Verbeterd: het welkomscherm bij de eerste start heet nu Kies je plan, met de knop Kies een plan in plaats van Koop Lifetime met een prijs. Op Android, Android TV en web opent de knop bingr.online/upgrade.

## Versie 1.1.4 · Build 207
_30 november 2026_

### iOS, iPadOS, tvOS, macOS en Server

**Verbeterd**

- TestFlight: een nieuw account krijgt 3 dagen volledige toegang, daarna kies je een plan. De 48 uur zonder plan gaan pas na die 3 dagen lopen.

### iOS, iPadOS, tvOS, macOS, Android, Android TV en Website

**Nieuw**

- Nieuw: beoordelingen op de detailschermen: de Trakt-score met aantal stemmen en een klein staafdiagram, plus IMDb, TMDB, Rotten Tomatoes en Metascore (als ze bekend zijn), ook voor seizoenen en afleveringen. Je hebt er geen Trakt-account voor nodig.

**Verbeterd**

- Trakt: koppelen en inloggen gaan nu via auth.trakt.tv, zoals Trakt het voorschrijft. Is die server even niet bereikbaar, dan valt Bingr terug op de oude weg.
- Trakt: wat je kijkt komt betrouwbaarder in je Trakt-geschiedenis: ook bij een serie met afwijkend jaar, op de aftiteling, bij opnieuw kijken en bij een haperende verbinding. Als Trakt niet meedoet, zie je nu waarom.

**Opgelost**

- Trakt: een oude koppeling die Trakt niet meer accepteert (sessie niet gevonden, van vóór de nieuwe Trakt-aanmelding) geeft nu meteen de melding 'Opnieuw koppelen met Trakt' in plaats van eindeloos opnieuw te proberen.
- Trakt: stoppen met kijken in de eerste seconden van een film of aflevering geeft geen foutmelding meer in de diagnose.

### Server

**Opgelost**

- De Trakt-koppeling in je account blijft behouden als meerdere apparaten tegelijk verversen.

## Versie 1.1.3 · Build 201
_29 november 2026_

### Alle apps en de website

**Nieuw**

- Een rode banner "Nieuwe aflevering(en)" op de cover in Verder kijken en Mijn lijst.
- Live TV heeft nu een eigen categorie Terugkijken met alle zenders waarvan je kunt terugkijken. Heeft een zender zelf geen terugkijken, maar een gelijke zender op dezelfde server wel, dan kijk je via die zender terug (klokje en Vanaf het begin kijken in alle categorieën).

**Verbeterd**

- Bekeken geldt over al je servers: dezelfde film of serie op een andere server telt ook als bekeken (en het aantal bekeken afleveringen klopt), ook als die titel daar geen jaar of een ander jaar heeft.
- Live TV-gids opgeruimd: één menuknop met Alle zenders (kies een andere categorie), Radio, Multiview en Lijstweergave, een aparte zoekknop, alleen de gekozen dag als pil en alleen de dagen waarvan terugkijk-historie is. Programmategels tonen een afbeelding van het programma waar de gids die meegeeft.
- Nergens meer emoji's: pictogrammen in de app zijn nu echte iconen.
- Verder kijken: de tegel Nieuwe aflevering werkt nu voor alle series in je lijst op al je servers, ook als je een eerdere aflevering hebt overgeslagen, en wordt elke 2 uur ververst.

**Opgelost**

- Terugkijken uit de gids: je kunt nu spoelen (balk slepen, 10 seconden terug of vooruit, naar een tijdstip), ook bij zenders waarvan de server geen duur meegeeft

### iOS, iPadOS, macOS, Android en Website

**Verbeterd**

- Op een smal scherm toont de knop Afspelen de eerstvolgende aflevering ("Afspelen S2:E5") en opent de seizoenkeuze als onderste blad.

### iOS, iPadOS, tvOS, macOS, Android, Android TV en Website

**Nieuw**

- Verder kijken: staat een serie in je lijst, heb je hem bij en is er een nieuwe aflevering die je nog niet zag, dan staat die erin als volgende.

### tvOS, Android, Android TV, Windows en Website

**Verbeterd**

- Live TV-gids, weergave Nu: heeft de gids zelf geen afbeelding bij een programma, dan toont Bingr een passende afbeelding van de serie of film (nooit bij nieuws, weer en sport). Het Nu-programma wordt elke minuut bijgewerkt.

### Android en Android TV

**Opgelost**

- Mijn lijst: een film of serie van een andere server dan de open server wordt bij Afspelen in het menu nu eerst van zijn eigen server geladen, in plaats van dat er niets gebeurt.
- Een account zonder plan komt na inloggen of aanmaken meteen bij het kiezen van een plan uit en kan niets anders: geen server toevoegen, niets afspelen en geen instellingen, alleen uitloggen.

### Android, Android TV, Windows en Website

**Verbeterd**

- Serie-detailpagina opgeruimd: één voortgang naast de seizoenknop ("4 van 6 bekeken") met één dunne balk in plaats van twee, het percentage van de hele serie als kleine grijze regel, en een seizoenkeuze met per seizoen de status (Alles bekeken, N van M bekeken, Nog niet gekeken).

**Opgelost**

- Een serie krijgt het vinkje "bekeken" niet meer (of niet meer terug) als er een nieuwe, onbekeken aflevering is. Zodra er een aflevering bijkomt, staat de serie weer als niet bekeken en komt de teller "N bekeken" terug.
- Alle teksten van de nieuwste builds staan nu in alle talen van Bingr (Arabisch, Chinees, Duits, Frans, Italiaans, Nederlands, Pools, Portugees, Spaans, Turks en Engels), ook de foutmeldingen, het afspeelvenster en de meldingen bij andere servers.
- Verder kijken: een tegel "Nieuwe aflevering" speelt nu altijd de nieuwe aflevering af, vanaf het begin en via de server waar de serie vandaan komt, zonder van server te wisselen. Lukt dat niet, dan opent de seriepagina in plaats van dat er niets gebeurt. Op het web opende de tegel alleen de seriepagina; nu start de aflevering meteen.

### Android TV

**Verbeterd**

- Android TV: de seizoenknop en de Trailer-knop worden bij focus een witte gevulde pil die iets groter wordt, zonder rode rand; de seizoenkeuze opent als menu onder de knop.

### Server

**Nieuw**

- Een account dat een plan nodig heeft maar er nog geen heeft, krijgt een herinnering om een plan te kiezen (na 24 uur) en een laatste waarschuwing (na 40 uur). Is er na 48 uur nog steeds geen plan gekozen, dan wordt het account met alles erin verwijderd. Met een abonnement krijg je 3 dagen gratis proberen.

**Verbeterd**

- De nieuwsbrief met nieuwe en populaire films en series komt nu één keer per week, op zondag, in plaats van op woensdag en zondag. Een zondag die al is verstuurd, gaat niet nog een keer. De tekst in de welkomstmail is aangepast.
- Intro overslaan: Bingr vraagt naast TheIntroDB nu ook introdb.app als de intro-tijden van een aflevering daar ontbreken (bijvoorbeeld bij nieuwere series).

**Opgelost**

- Geen Chinese, Japanse, Koreaanse of andere niet-Latijnse tekens meer in de nieuwsbrief en het maandoverzicht: een titel met zulke tekens wordt vervangen door de originele Latijnse titel of overgeslagen, en omschrijvingen en genres met zulke tekens blijven weg.
- Een account zonder plan kan ook niet meer via de server een nieuwe server toevoegen of een tv koppelen (foutmelding activation_required), zoals de apps al niets konden zonder plan.

## Versie 1.1.2 · Build 193
_28 november 2026_

### iOS, iPadOS, macOS, Android en Android TV

**Verbeterd**

- Schakelaars die aan staan zijn nu groen in plaats van rood. Rood blijft voor afspelen en waarschuwingen

### iOS, iPadOS, tvOS, macOS, Android en Android TV

**Nieuw**

- Detailpagina van een film of serie: tabbladen Afleveringen, Meer zoals dit en Trailers (alleen als er iets in staat), met een rode lijn boven het gekozen tabblad; op Apple TV met een witte focus

**Verbeterd**

- Kijk je nog?: je hebt nu 30 seconden om te antwoorden (was 60) voordat het afspelen stopt

### Android

**Verbeterd**

- Detailpagina: de donkergrijze knop Downloaden onder Afspelen staat nu ook op tablets, bij een serie met het aantal afleveringen erbij
- Detailpagina op de telefoon: onder de rode afspeelknop staat een donkergrijze knop Downloaden voor een film of serie, met dezelfde keuzes als onder Meer

### Android en Android TV

**Verbeterd**

- Schakelaars in de instellingen hebben weer de accentkleur (rood) in plaats van groen
- Speler: op Android TV staat de tijdbalk nu boven de knoppenrij, dus de knoppen staan eronder; op de telefoon staat onder elk symbool in de knoppenrij nu ook de tekst
- Nieuw pincodescherm: je ziet de ronde profielfoto bovenaan, de pincode vul je in vier losse vakjes in (het laatste cijfer is even zichtbaar) en er is een link Pincode vergeten? voor wie is ingelogd: met het wachtwoord van je Bingr-account verwijder je de pincode en kies je daarna zelf een nieuwe. Op de telefoon zijn de cijfertoetsen rustiger; op Android TV heeft de toets waar je op staat een duidelijke witte markering
- Audio en ondertitels in de speler: sporen met dezelfde naam krijgen een nummer, zodat je ze uit elkaar houdt

### Server

**Verbeterd**

- Pushmelding van een nieuwe versie: tikken brengt je meteen bij de update. Op Android start de download van de nieuwe versie, op iPhone, iPad en Mac opent de App Store-pagina van Bingr.

## Versie 1.1.1 · Build 188
_27 november 2026_

### iOS, iPadOS, tvOS, macOS, Android en Android TV

**Verbeterd**

- Intro markeren staat niet meer in de speler als de tijden van de intro of samenvatting al bekend zijn

### iOS, iPadOS, tvOS, macOS, Android, Android TV en Website

**Opgelost**

- Intro overslaan en Samenvatting overslaan werken nu ook bij series waarvoor je IPTV-server geen TMDB-id meestuurt

### Server

**Verbeterd**

- De server zoekt zelf de serie op bij TMDB om de tijden van intro, samenvatting en aftiteling te vinden

## Versie 1.1.0 · Build 185
_21 november 2026_

### iOS, iPadOS, tvOS, macOS en Server

**Verbeterd**

- Bingr Premium in de App Store: nieuwe abonnementen per Apple-account, zonder delen met het gezin

### iOS, iPadOS, tvOS, macOS, Android, Android TV, Website en Server

**Nieuw**

- Bingr Premium: kies maandelijks, halfjaarlijks of jaarlijks, of één keer Lifetime. Nieuwe accounts proberen Premium 3 dagen gratis

**Verbeterd**

- Wie Lifetime al heeft, houdt altijd volledige toegang. Je servers, profielen en instellingen blijven altijd bewaard

### Android, Android TV en Website

**Nieuw**

- Kies je plan en betaal veilig via Stripe; op Android TV met een QR-code. Abonnement beheren of opzeggen kan in Instellingen

### Server

**Verbeterd**

- Nieuwe accounts van de webspeler, Windows en Android kiezen Bingr Premium, ook als ze daarna de Apple-apps gebruiken

**Opgelost**

- De statuscontrole van e-mail geeft geen onterechte storingen meer bij een korte hapering van de mailserver

## Versie 1.0.8 · Build 180
_20 november 2026_

### iOS, iPadOS en Android

**Nieuw**

- Helderheid regelen door in de speler te vegen (Android ook volume)

### iOS, iPadOS, macOS en Android

**Verbeterd**

- Wedstrijdmelding met het logo van de club of competitie

### iOS, iPadOS, Android en Website

**Nieuw**

- Data besparen op mobiel netwerk

### iOS, iPadOS, tvOS, macOS en Android

**Verbeterd**

- Kaart Meer apps zonder de regel lrvdlinden.app

### iOS, iPadOS, tvOS, macOS, Website en Server

**Nieuw**

- Meer beoordelingen op de detailpagina: IMDb, Rotten Tomatoes, Metacritic, Letterboxd, Trakt en TMDB

**Verbeterd**

- Intro en samenvatting overslaan met tijden per aflevering uit IntroDB

### iOS, iPadOS, tvOS, macOS, Android en Android TV

**Opgelost**

- Tv-gids per zender toont de hele dag: je kunt terug naar eerder op de dag

### iOS, iPadOS, macOS, Android, Android TV en Website

**Nieuw**

- Voorvertoning: na 2 seconden op een poster of bovenaan Home speelt de trailer zonder geluid. Uit te zetten in Instellingen

### iOS, iPadOS, tvOS, macOS, Android, Android TV en Website

**Nieuw**

- Zenders, films, series en de tv-gids verversen vanzelf, met een eigen termijn per apparaat
- Duim omhoog of omlaag en een betere rij Voor jou
- In Diagnose zie je per server hoeveel zenders terugkijken hebben en tot hoeveel dagen
- Sport: club- en competitielogo's en vlaggen van landenteams bij de wedstrijden en in Mijn teams en competities
- Automatisch de volgende aflevering afspelen kun je per profiel aan- of uitzetten
- Zoeken vindt ook programma's in de beschrijvingen van de tv-gids
- Nieuw en populair: binnenkort, nieuwe seizoenen en populair, met een herinnering op de releasedatum
- Zenders, films en series vergrendelen met de pincode van het hoofdprofiel
- Helpcentrum in de app
- Momenten bewaren in de speler en later verder kijken vanaf dat moment

**Verbeterd**

- Start een stream niet, dan probeert Bingr vanzelf de andere speler en onthoudt welke werkt
- De tv-gids gaat terug tot de terugkijktermijn van je server en tot 7 dagen vooruit
- Moment bewaren is weer weggehaald
- Lichtere posters en kleine animaties

**Opgelost**

- Terugkijken in de tv-gids werkt: zenders met terugkijken worden in alle servervarianten herkend en eerdere programma's spelen met een tik vanaf het begin
- Terugkijken start het juiste programma, ook als je server in een andere tijdzone staat
- Tv-gids per zender staat op volgorde, zonder dubbele programma's

### Android

**Nieuw**

- Live tv in de mediamelding met wat er nu is en wat er straks komt
- Knop in de speler om de audio-uitvoer te kiezen, zoals een Bluetooth-koptelefoon

### Android en Android TV

**Nieuw**

- Live scores, standen en teamkleuren in Sport
- Meer beoordelingen op de detailpagina, en intro en samenvatting overslaan met tijden van IntroDB
- Sorteren per categorie, en titels die je aanbieder verwijderde worden opgeruimd
- WebDAV als bron

**Verbeterd**

- Zaplijst met categorieën en zoeken
- Snellere netwerklaag voor afspelen en posters, met terugval op apparaten zonder Google Play services zoals Fire TV
- Servergegevens zoals inloggegevens en afspeellijstlinks worden versleuteld op het apparaat bewaard, zonder opnieuw in te loggen

**Opgelost**

- Live tv verbindt vanzelf opnieuw als de server de stream afsluit, nooit twee verbindingen tegelijk; Diagnose toont waarom de laatste stream stopte
- Crash bij het openen van Opties in de speler opgelost

### Android TV

**Nieuw**

- Op Android TV en Google TV staat Verder kijken in de Watch Next-rij van het beginscherm, en op Android TV is er een kanaal Bingr met je favoriete zenders

### Server

**Nieuw**

- Herinnering op de releasedatum als pushmelding

## Versie 1.0.7 · Build 175
_15 november 2026_

### iOS, iPadOS en Android

**Nieuw**

- Widget Bingr Radio met je favoriete zenders en wat er nu speelt
- Bediening vergrendelen in de speler; houd het slot vast om te ontgrendelen

**Verbeterd**

- Downloaden staat altijd onder Meer: bij series dit seizoen, de volgende 3 afleveringen of de hele serie, en bij films zie je waarom een stream niet te downloaden is

### iOS, iPadOS, Android en Website

**Nieuw**

- Dubbeltikken om 10 seconden terug of vooruit te gaan, vaker tikken spoelt verder

**Verbeterd**

- Detailpagina op de telefoon past weer op het scherm: de metaregel breekt af en onder Afspelen staan Mijn lijst, Trailer, Bronnen, Gezien en Meer

### iOS, iPadOS, tvOS, macOS, Android, Android TV en Website

**Nieuw**

- Eén menu Audio en ondertitels onderin beeld, zonder te pauzeren
- Vanaf het begin en Terug naar live in de speler, met de vraag bij een programma dat al bezig is
- Zappen als lijst en Vorige zender
- Afleveringen kiezen zonder de speler te verlaten
- Eindtijd naast de tijdbalk
- Ondertitels even aan na kort terugspoelen
- Slaaptimer in de speler en bij radio
- Sport: een eigen tabblad met de wedstrijden uit je tv-gids, Nu live met live voorbeeld, en per dag Vandaag, Morgen en verder
- Belletje bij een wedstrijd: een melding bij de start, 5 of 15 minuten eerder, met Tik om live te kijken
- Mijn teams en competities: automatisch een belletje bij elke wedstrijd van je club of competitie
- Categorieën opschonen: Bingr zoekt categorieën die bij elkaar horen (zoals Netflix, Netflix Films en Netflix Documentaires, of Disney+ en Disney Plus) en voegt ze pas samen als jij akkoord geeft, met ongedaan maken
- Kijk je nog?: na 3 afleveringen of een paar uur zonder bediening pauzeert Bingr, zodat je stream vrijkomt (in te stellen bij Afspelen)
- Zenders verbergen en films of series blokkeren per profiel, ook voor een kinderprofiel achter de pincode
- Eigen crashrapporten zonder persoonsgegevens, uit te zetten bij Privacy

**Verbeterd**

- Altijd de beste trailer uit alle bronnen (officiële trailer, eerst in je eigen taal, dan Engels), ook per seizoen
- Sport heeft zoeken en het profielmenu, en Categorieën staat in het profielmenu
- Categorieën: filter per land of regio, favoriete categorieën vastpinnen en verbergen
- Te veel streams of apparaten: stop de stream op een ander apparaat met één tik, en de langst ongebruikte apparaten staan bovenaan

**Opgelost**

- Trakt synchroniseert weer betrouwbaar
- OpenSubtitles blijft ingelogd

### tvOS en Android TV

**Verbeterd**

- Rustigere bediening op de tv: knoppen linksonder, de belangrijkste knop het grootst

### Android

**Verbeterd**

- Downloaden ook van HLS-streams, met Alleen via wifi; een download afspelen telt niet meer als stream

**Opgelost**

- De app reageert weer meteen na het laden van een grote bibliotheek

### Android en Android TV

**Nieuw**

- Trailers spelen nu in de app
- Radio met mini-speler, op de achtergrond en in Android Auto (buiten de Play Store: zet Onbekende bronnen aan in de ontwikkelaarsopties van Android Auto)

### Server

**Nieuw**

- Pushmeldingen voor wedstrijden op het gekozen moment, met de naam van de wedstrijd en de competitie
- Eigen crashrapporten, zonder derde partij: opgeschoond en na 90 dagen verwijderd

**Verbeterd**

- Te veel apparaten of streams: laatst actief, wat er speelt en stoppen op een ander apparaat

## Versie 1.0.6 · Build 170
_13 november 2026_

### iOS, iPadOS, macOS en Android

**Verbeterd**

- Bij het slepen over de tijdbalk staan de tijd en het verschil met nu boven de balk

### Android TV

**Verbeterd**

- Doorspoelen via de tijdbalk: ga met ↑ naar de balk, kies met ←/→ een plek (vasthouden gaat sneller), bevestig met OK of annuleer met Terug

## Versie 1.0.5 · Build 168
_7 november 2026_

### iOS, iPadOS, tvOS, macOS, Android en Android TV

**Nieuw**

- Nieuwe tv-gids: op de telefoon de gekozen zender live bovenaan, zenders links en programma's rechts met NU, terugkijken en herinneringen

### iOS, iPadOS, tvOS, macOS, Android, Android TV en Website

**Nieuw**

- Instelling Live voorbeeld in de gids: Altijd, Alleen wifi of Nooit

**Verbeterd**

- Vergelijking van de abonnementen toont tot wanneer Gratis loopt
- De tv-gids toont alleen nog dagen waarvoor er gids-info is; eerdere dagen alleen bij zenders met terugkijken
- Live tv opent nu altijd in de tv-gids; met de bestaande knop wissel je naar de lijst, zolang je in Live tv bent
- Het live voorbeeld speelt zonder geluid en telt mee als stream; andere zenders tonen een recent stilstaand beeld of hun logo

### iOS, iPadOS, tvOS, macOS, Android, Android TV, Website en Server

**Nieuw**

- Bingr wordt per 1 december 2026 alleen Lifetime: een melding met de datum, en wie nog Gratis heeft krijgt een persoonlijke kortingscode van 30% (in de mail, op de website en in de Android-apps)
- Nieuw bij Bingr: eerst Lifetime kopen, daarna je account maken
- Scherm Activeer Lifetime na de overgang; je servers, lijsten, profielen en instellingen blijven bewaard

### tvOS en Android TV

**Nieuw**

- Tv-gids op de tv met een dagbalk en zenderkolommen: de NU-kaart speelt de zender live als je erop staat, OK opent volledig scherm

**Verbeterd**

- Tv-gids op de tv vernieuwd: over de hele breedte met ±6 zenders in beeld, één regel met Categorie, Zoeken, de dagen en Lijst, en een strakkere NU-kaart met het beeld van rand tot rand

### Android en Android TV

**Verbeterd**

- In de tv-gids kun je nu ook een categorie kiezen en zoeken

### Server

**Nieuw**

- Nieuwe accounts kunnen per platform eerst Lifetime moeten kopen; bestaande gratis accounts blijven gratis tot 1 december 2026

## Versie 1.0.4 · Build 163
_2 november 2026_

### iOS, iPadOS, macOS, Android, Windows en Website

**Nieuw**

- Onderaan in Instellingen staat nu de kaart Meer apps van de ontwikkelaar, die lrvdlinden.app opent

## Versie 1.0.3 · Build 159
_1 november 2026_

### Alle apps, de website en de server

**Verbeterd**

- Met Gratis kun je op 2 apparaten ingelogd zijn; zijn het er meer, dan blijven de 2 apparaten ingelogd die je het laatst gebruikte
- Verder kijken, kinderprofielen en ondertitels via OpenSubtitles horen nu bij Lifetime; Mijn lijst en profielen blijven gratis

### Alle apps en de website

**Nieuw**

- Gezien geldt nu op al je servers: dezelfde film of aflevering staat overal als gezien, en wat je al gezien had gaat mee
- Een serie waarvan je alle uitgezonden afleveringen hebt gezien, staat als gezien

**Verbeterd**

- Met Gratis wordt je voortgang wel bewaard en blijft hervatten werken, zodat Verder kijken er na het upgraden meteen is; bestaande kinderprofielen blijven beschermd en ondertitels uit de stream blijven gratis
- Gezien en niet-gezien gaan via een wachtrij naar Trakt en komen er ook aan na een netwerkstoring of herstart, met dezelfde grens voor gezien als in Bingr
- Trakt-vinkjes kloppen beter: koppelen via het TMDB-nummer van je server en IMDb, ook titels zonder IMDb-nummer, en zoeken gebruikt alleen een treffer met de juiste titel en het juiste jaar
- Wijzigingen in Trakt komen sneller binnen: elke 15 minuten en bij terugkeer naar de app

**Opgelost**

- Trakt blijft gekoppeld: de koppeling wordt alleen vernieuwd als het nodig is en een mislukte vernieuwing logt je niet meer op al je apparaten uit
- Titels als NCIS: Hawaii, Blade Runner 2049 en Sub Zero worden niet meer ingekort

### Android en Android TV

**Verbeterd**

- Snellere start en minder haperingen op tv's met weinig geheugen: grote caches staan nu in aparte bestanden

**Opgelost**

- Films werden soms uitgevinkt als de lijst met gezien heel groot werd

### Website en Server

**Nieuw**

- Bij de downloadknoppen zie je nu in een rode badge welke versie live staat en welke bèta het nieuwst is

### Server

**Nieuw**

- Maandrecap "Jouw maand op Bingr" voor Lifetime: op de 1e van de maand om 20:00 je kijkmaand per mail, met je toptitels, je eerste en laatste titel en de volgende aflevering
- Maandoverzicht per e-mail: op de laatste dag van de maand om 18:00 wat er de volgende maand nieuw komt in de bioscoop, op streaming en digitaal en aan nieuwe series en seizoenen

**Verbeterd**

- Een pushmelding die even niet lukt, wordt later automatisch opnieuw verstuurd
- E-mails worden betrouwbaarder verstuurd; een tijdelijke storing bij de mailserver laat geen mails meer wegvallen

**Opgelost**

- Pushmeldingen naar iPhone, iPad en Mac komen weer allemaal aan; Apple weigerde er veel omdat de server te vaak opnieuw inlogde

## Versie 1.0.2 · Build 153
_30 oktober 2026_

### Alle apps en de website

**Nieuw**

- Nieuwe rij Nu in de bioscoop op Home: de populairste films die nu in de bioscoop draaien, meteen af te spelen als ze op je server staan

**Opgelost**

- Landaanduidingen tussen streepjes zoals ┃NL┃, ｜DE｜, |4K| en | MULTI / LINGO | staan nergens meer: niet in zendernamen, categorieën, titels, afleveringen, de tv-gids, de speler, zoeken of meldingen

### iOS, iPadOS, tvOS, macOS, Android en Android TV

**Opgelost**

- Een verborgen categorie die je weer aanzet, komt nu altijd terug: ook op je andere servers, na een herstart van de app en als er op dat moment servers werden bijgewerkt

### Android en Android TV

**Opgelost**

- Verborgen categorieën blijven ook in Mijn lijst, Verder kijken en de rij Zenders verborgen, en titels daaruit worden niet meer naar een andere server verhuisd
- Nieuw op Bingr loopt niet meer vol met titels uit een categorie die je weer aanzet

### Windows, Website en Server

**Opgelost**

- Servers laden weer in de webspeler, en lukt het niet, dan zie je een duidelijke melding in plaats van http_502

### Website en Server

**Verbeterd**

- Samsung TV en LG-tv worden niet meer ondersteund en staan niet meer op de website, de supportsite en de statuspagina

### Server

**Nieuw**

- De nieuwsbrief heeft de secties Top 10 deze week en Populair, met IMDb-score; een klik opent de titel in Bingr

**Verbeterd**

- Nieuwsbrief overzichtelijker: per onderwerp maximaal 6 titels in rijen van 3, alle covers even groot met titel, jaar, genre en score eronder, de Top 10 doorlopend genummerd en geen titel meer twee keer in dezelfde mail

**Opgelost**

- De statuspagina meldt geen onterechte storing meer bij Apple

## Versie 1.0.1 · Build 151
_25 oktober 2026_

### Alle apps en de website

**Nieuw**

- Nieuwe rij Zenders op Home met de logo's van je eigen zenders: je recente zenders en favorieten eerst, met het programma van nu eronder; klikken start de zender meteen
- Op Home een rij Ontdek categorieën met posters, een gekleurde balk en het logo van de streamingdienst
- Support in de app (Instellingen → Support): je tickets in Open, In behandeling en Gesloten bekijken, reageren, sluiten en een nieuw ticket maken, met een badge bij een nieuw antwoord
- Diagnose in Instellingen: startdiagnose en app-diagnose met je apparaat, systeem, netwerk, opslag en geheugen, zonder persoonsgegevens met één knop naar support te sturen
- Servers vernieuwen in het profielmenu, boven Wissel profiel
- Na het kiezen van een profiel vraagt Bingr of je je servers nu wilt bijwerken (Nu bijwerken of Later); je bewaarde lijst staat meteen klaar
- Nieuwe instelling Servers laden bij openen: Vragen, Altijd of Nooit, alleen handmatig (per apparaat)

**Verbeterd**

- Een titel of zender die op meerdere servers staat, staat maar één keer in de rijen op Home, uit de bron in je taal; de andere servers kies je op de detailpagina
- Categorieën met dezelfde naam worden één categorie, zonder dubbele titels en met de talen als label; aan- en uitzetten geldt voor alle bronnen tegelijk
- Zoeken vindt meer: losse woorden in elke volgorde, zonder accenten en voorvoegsels en met een kleine typefout
- Zoeken doorzoekt ook de catalogi van Stremio-add-ons
- Een heel grote catalogus wordt in kleine stukjes ingelezen en toegepast, zodat de app blijft reageren en minder geheugen gebruikt
- Diagnose in de taal van de app, met de langste hapering, het bijwerken per server, geleverd naast zichtbaar en haperingen tijdens het afspelen
- De startdiagnose toont bovenaan of de start goed, traag of vastgelopen was, met app-tijd los van wachten op jou en de vorige start
- Bij vastlopen legt de diagnose vast welke taak het was en of de app op de voorgrond stond
- De diagnose toont per server of zenders, films en series geleverd zijn, leeg waren, mislukten of allemaal verborgen zijn, plus de soort verbinding en de opslag als één totaal
- Een diagnose naar support bevat altijd de startdiagnose van deze en de vorige start
- Instellingen opnieuw ingedeeld in tabs: Algemeen, Afspelen, Taal en ondertitels, Servers, Profielen en kinderslot, Account, Koppelingen, Support, Diagnose en Over
- De tv-gids wordt samen met je servers bijgewerkt; is hij verlopen, dan zie je een melding met Bijwerken
- Windows-apparaten heten Windows, met een eigen icoon, in de apparatenlijst en bij Wie kijkt er nu
- Geen automatisch verversen op tijd meer: de vernieuwtermijn (elke dag, week enz.) is vervallen; je kiest zelf wanneer, of vernieuwt handmatig
- Bijwerken gaat één server tegelijk op de achtergrond, de open server eerst, en nooit tijdens het afspelen
- Nieuw op Bingr staat op de plek van Nieuw toegevoegd, met Film of Serie op elke tegel
- Verder kijken toont de cover van de film of serie

**Opgelost**

- Taal-, land- en kwaliteitsaanduidingen zoals "| NL |", "MULTI / LINGO", "[EN]" of "4K" verdwijnen overal uit de namen van categorieën, en namen in hoofdletters krijgen nette hoofdletters
- Ontdek categorieën toont Netflix niet meer twee keer en toont de logo's van streamingdiensten weer
- Geen haperingen meer bij sync toepassen en bewaren: datums worden niet meer per item opnieuw opgemaakt
- Na het starten loopt Bingr niet meer vast bij een grote bibliotheek: zwaar werk zoals sorteren, filteren, Mijn lijst, de tv-gids, opslaan en pincodes gebeurt op de achtergrond of in kleine stukjes
- Titels die je na zoeken aan Mijn lijst toevoegt (ook van een andere server of een aanbeveling) staan er meteen in, ook op je andere apparaten

### Alle apps, de website en de server

**Verbeterd**

- Pincodes worden alleen nog als beveiligde hash bewaard en gesynchroniseerd en zijn niet meer terug te lezen
- Profielen synchroniseren versleuteld via de Bingr-server
- Inloggen is beter beschermd tegen raden, met een duidelijke melding bij te veel pogingen
- Een nieuw wachtwoord moet minstens 8 tekens hebben

### iOS, iPadOS, macOS en Android

**Verbeterd**

- Tv koppelen toont eerst welk apparaat het is en vraagt om bevestiging

### iOS, iPadOS, tvOS, Android en Android TV

**Opgelost**

- Een heel grote server stopt netjes met een melding in plaats van de app te laten wegvallen

### iOS, iPadOS, tvOS, macOS, Android en Android TV

**Verbeterd**

- Bij Over staat nu ook de bronvermelding Streamingdata: JustWatch
- Bij het openen ververst eerst alleen de open server; je andere servers volgen later op de achtergrond
- Kinderslot uitzetten, de pincode wijzigen en een vergrendelde groep ontgrendelen vragen nu de huidige pincode
- Na 5 foute pincodes geldt een oplopende wachttijd
- Casten naar een Chromecast is beter afgeschermd: alleen wat je cast is bereikbaar, met een nieuwe sleutel per sessie
- Inloggegevens van je servers en je accountsessie worden versleuteld bewaard (sleutelhanger op Apple)
- Verbindingen met Bingr en de eigen diensten gaan altijd via HTTPS

**Opgelost**

- Diagnose: de bereikbaarheid van je eigen server en de fase toepassen worden goed gemeten
- Live tv hapert niet meer kort na een paar seconden afspelen: het audio- of ondertitelspoor wordt niet meer opnieuw gekozen als dat niet nodig is

### iOS, iPadOS, macOS, Android, Windows en Website

**Nieuw**

- Pushmelding bij een antwoord van support; tikken opent het ticket

### iOS, iPadOS, tvOS, macOS, Android, Android TV en Website

**Nieuw**

- Kinderprofielen tonen alleen kinderinhoud, afgestemd op de leeftijdsgrens; een kinderprofiel verlaten kan pas na een rekensom (Vraag een volwassene)
- Categorieën staat in het menu naast Series; Mijn Bingr open je via je profiel

**Verbeterd**

- Verborgen categorieën gelden nu voor je hele account (alle profielen behalve kinderprofielen)
- Categorieën aan- en uitzetten in Instellingen gaat veel sneller
- Voor jou is gebaseerd op wat dit profiel kijkt; zonder kijkgeschiedenis heet de rij Populair
- Nieuw op Bingr toont wat het laatst aan je bibliotheek is toegevoegd, over al je servers
- Uitgelicht op Home toont een vaste selectie die vanzelf om de 8 seconden wisselt

**Opgelost**

- Servers automatisch vernieuwen volgt weer je instelling en werkt al je servers bij, ook als de app lang openstaat
- Wat je aan Mijn lijst toevoegt, blijft er nu altijd in staan, ook op je andere apparaten

### tvOS en Android TV

**Verbeterd**

- Op de tv staat de focus bij de vraag standaard op Later

### Android

**Verbeterd**

- Downloads op Android 14 en nieuwer lopen als door jou gestarte overdracht, zonder vaste melding op de achtergrond

### Android en Android TV

**Verbeterd**

- Je gegevens komen alleen nog terug via je Bingr-account, niet meer via de Google-back-up
- Openen gaat sneller: met een bewaarde lijst wordt bij het openen niets opgehaald, verversen gebeurt pas later en één server tegelijk
- Profiel kiezen en het pincodescherm laden niets meer op de achtergrond
- Verversen gebeurt nooit tijdens het kijken, in de profielkeuze of op het pincodescherm
- Een export van je instellingen vraagt eerst je pincode en het tijdelijke bestand wordt na het delen verwijderd

**Opgelost**

- Verder kijken toont de echte poster van de film of serie, ook bij eerder bekeken titels en titels van je andere apparaten
- Een profiel kiezen gaat snel en zonder vastlopen, ook met grote servers op een Android TV

### Android, Android TV, Windows en Website

**Verbeterd**

- Grote servers laden sneller en met veel minder geheugen; verborgen categorieën worden niet meer ingelezen

### Website en Server

**Verbeterd**

- Statuspagina: een mislukte build geeft niet meer meteen een grote storing; alleen de echte build telt, en pas na twee mislukte builds op rij (of na 2 uur) is het een storing
- Een supportticket koppel je aan je account en is alleen voor jou zichtbaar

### Server

**Verbeterd**

- Een diagnose bij een supportvraag laat nu zien waar de app bij het starten en bijwerken op wacht, hoeveel van je catalogus verborgen is en of het afspelen haperde
- Mails van Bingr: de afbeelding staat niet meer in een donker kader en een afbeelding die niet laadt geeft geen groot leeg vlak meer
- Support: de diagnose uit de app is uitgebreider en adressen en servernamen worden er beter uit gehaald
- Kijkgeschiedenis, statistieken en supportberichten staan versleuteld opgeslagen
- De webproxy werkt alleen nog voor je eigen servers, met limieten per account

**Opgelost**

- Profielfoto's zijn beter afgeschermd per account
- Mails aan support@bingr.online worden weer altijd een ticket, ook als ze al gelezen waren; reacties komen in het bestaande ticket en niets wordt dubbel geïmporteerd

## Versie 1.0.0 · Build 139
_22 oktober 2026_

### Alle apps en de website

**Verbeterd**

- Voorbereiding op de eerste release (versie 1.0.0)

### Android en Android TV

**Verbeterd**

- Klaar voor Google Play: de app richt zich nu op Android 16 en wordt ook als App Bundle gebouwd

### Server

**Opgelost**

- Betere bescherming tegen nepaccounts: aanmeldingen van bots via de website worden herkend en geweigerd
- E-mails van Bingr tonen weer een afzendernaam (Bingr of Bingr Support) in plaats van alleen het adres
