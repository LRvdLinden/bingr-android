package nl.lrvdlinden.bingr

/**
 * Build 224 (Android), versie 1.1.8: serverlijst in het profielmenu (de avatar bovenin). Alle servers van het account staan er
 * met een vinkje bij de actieve; een tik wisselt (dezelfde keuze als Instellingen, Servers). Alleen bij 2 of meer servers.
 * Pure logica zonder Android, geen netwerk en geen persoonsgegevens, met unittests (tools/test/Build224LogicTest.kt).
 */
object Build224Logic {
    /** Een regel in de serverlijst van het profielmenu. */
    data class Entry(val id: String, val title: String, val active: Boolean)

    /** De lijst verschijnt pas bij 2 of meer servers; bij 0 of 1 server is er niets te kiezen. */
    fun showsList(serverCount: Int): Boolean = serverCount >= 2

    /**
     * De regels voor het menu, in de volgorde van de servers. [servers] = (id, getoonde naam). Een lege naam wordt
     * [fallbackTitle]; precies één regel is actief (de eerste met [activeID]); een onbekend of leeg [activeID] = geen vinkje.
     * Bij minder dan 2 servers is de lijst leeg.
     */
    fun entries(servers: List<Pair<String, String>>, activeID: String?, fallbackTitle: String = "Server"): List<Entry> {
        if (!showsList(servers.size)) return emptyList()
        var marked = false
        return servers.map { (id, name) ->
            val isActive = !marked && activeID != null && id == activeID
            if (isActive) marked = true
            Entry(id, name.trim().ifEmpty { fallbackTitle }, isActive)
        }
    }

    /** Wisselen alleen als de getikte server bestaat en niet al actief is (tik op de actieve doet niets). */
    fun shouldSwitch(tappedID: String, activeID: String?, knownIDs: Collection<String>): Boolean =
        tappedID != activeID && tappedID in knownIDs
}
