package nl.lrvdlinden.bingr

/**
 * Build 199 (versie 1.1.3): een "Nieuwe aflevering"-tegel (Verder kijken) en een titel uit Mijn lijst spelen ALTIJD af (of
 * openen), via de server waar de titel vandaan komt, zonder de actieve server te wisselen. Pure logica zonder Android, met
 * unittests (tools/test/Build199LogicTest.kt). Dezelfde regels gelden op Apple en in de webspeler (web/js/build199.js).
 *
 * Wat mis ging: de tegel zocht bij het tikken de aflevering opnieuw op via de voortgangssleutel en de titel in de bibliotheek
 * (ResumePlayer). Voor een serie van een andere server dan de actieve gaf dat bij elke misser (server niet te laden,
 * titel anders gespeld, aflevering-id niet gevonden) stil niets. Nu draagt de tegel de serie en de aflevering waarvoor hij is
 * gemaakt ([Route.PLAY]) en speelt die rechtstreeks; lukt dat niet, dan opent de seriepagina ([Route.OPEN]), nooit niets.
 * Ook "Afspelen" op een titel uit Mijn lijst die alleen als tegel uit de meta bekend is (nog niet van zijn server geladen)
 * speelde een lege titel; die wordt nu eerst geladen ([needsLoad]).
 */
object Build199Logic {
    enum class Route {
        /** Rechtstreeks afspelen met de serie en aflevering van de tegel (vanaf het begin). */
        PLAY,
        /** Seriepagina openen: de tegel heeft geen bruikbare aflevering, of het profiel heeft een leeftijdsgrens (classificatiecontrole). */
        OPEN,
    }

    /** Wat een tik op een "Nieuwe aflevering"-tegel doet. */
    fun route(hasSeries: Boolean, hasEpisode: Boolean, ageLimited: Boolean): Route =
        if (hasSeries && hasEpisode && !ageLimited) Route.PLAY else Route.OPEN

    /** De aflevering met dit seizoen en nummer uit een lijst (de eerste bij dubbelen), of null. */
    fun <T> find(eps: List<T>, season: Int, number: Int, seasonOf: (T) -> Int, numberOf: (T) -> Int): T? =
        eps.firstOrNull { seasonOf(it) == season && numberOf(it) == number }

    /**
     * Een titel van een andere server die alleen als tegel uit de meta bekend is moet eerst van zijn server geladen worden
     * (zonder stream-adres valt er niets af te spelen); van de actieve server of al geladen is niets te laden.
     */
    fun needsLoad(isActiveServer: Boolean, isStub: Boolean, isLoaded: Boolean): Boolean = !isActiveServer && isStub && !isLoaded
}
