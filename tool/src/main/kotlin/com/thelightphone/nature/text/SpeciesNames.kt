package com.thelightphone.nature.text

/**
 * Which of a species' names leads, for the interface language: English names in English,
 * Norwegian names in Norsk. The other names are still shown beneath it on the species page.
 * Latin comes before the other language in English, since a reader of English is more
 * likely to know a Latin name than a Norwegian one.
 */
fun speciesName(language: Language, norwegian: String?, english: String?, latin: String?): String? =
    when (language) {
        Language.English -> english ?: latin ?: norwegian
        Language.Norwegian -> norwegian ?: english ?: latin
    }
