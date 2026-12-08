package com.bos.sphere.feature.search

/**
 * Wave 86: owner request - searching "uber" (or "ola", "rapido"...) should also surface the other ride-hailing
 * apps installed on the phone, and searching "swiggy" should do the same for food delivery, when "Semantic
 * search" is turned on in Radar's settings (off by default: this is a guess about intent, not a literal match,
 * and the owner should opt into it).
 *
 * A small, static, hand-maintained table: a handful of "kind of app" categories, each with the well-known
 * package names that belong to it and the query words that should trigger it. There is no live classification
 * here (no network call, no on-device ML) - just a short list the owner can grow by editing this file. A package
 * name that turns out wrong is harmless (it simply never matches anything installed); a missing one just means
 * that app isn't offered yet.
 */
object SemanticCategories {
    class Category(val id: String, val packages: Set<String>, val aliases: Set<String>)

    private val rideHailing = Category(
        id = "ride_hailing",
        packages = setOf(
            "com.ubercab", // Uber
            "com.olacabs.customer", // Ola
            "com.rapido.passenger", // Rapido
            "me.lyft.android", // Lyft
            "sinet.startup.inDriver", // inDrive
            "ee.mtakso.client", // Bolt
            "in.juspay.nammayatri", // Namma Yatri
        ),
        aliases = setOf("uber", "ola", "rapido", "lyft", "indrive", "bolt", "nammayatri", "namma yatri", "cab", "cabs", "taxi"),
    )

    private val foodDelivery = Category(
        id = "food_delivery",
        packages = setOf(
            "in.swiggy.android", // Swiggy
            "com.application.zomato", // Zomato
            "com.ubercab.eats", // Uber Eats
            "com.dd.doordash", // DoorDash
            "com.grofers.customerapp", // Blinkit (formerly Grofers)
        ),
        aliases = setOf("swiggy", "zomato", "ubereats", "uber eats", "doordash", "blinkit", "foodpanda"),
    )

    private val all = listOf(rideHailing, foodDelivery)

    /** The category [queryLower] (already trimmed and lower-cased) names, if any - its [Category.packages] are the apps to also offer. */
    fun categoryFor(queryLower: String): Category? = all.firstOrNull { c -> c.aliases.any { it == queryLower } }
}
