package email.dakiya.android.ui

import java.time.LocalDate
import java.time.LocalDateTime

/*
 * Times typed in words, for snoozing and sending later, as the web reads them (apps/web/src/lib/when.ts): "tomorrow 9am",
 * "in 2 hours", "friday 14:30", "next week", "oct 12 3pm", "2026-10-12". A day with no time means 8:00, the hour the
 * other choices use for a morning. Only times in the future are given back. English is always read; French, Hindi and
 * Punjabi too when the phone is in that language ("demain 9 h", "कल सुबह 9 बजे", "2 ਘੰਟਿਆਂ ਵਿੱਚ"), by putting their
 * words into the English ones first, with the same words as the web's.
 */

/** A word of another language put after its noun that is "next" before it in English: "vendredi prochain". */
private const val NEXT_AFTER = "<next>"
/** A word that makes an amount a span from now when it ends the words: "2 घंटे में", "2 ਘੰਟਿਆਂ ਵਿੱਚ". */
private const val LATER = "<later>"

/** Each language's words and phrases, as the English the reading knows; "" drops a word. Accents and nuktas are ignored. */
private val WORDS: Map<String, Map<String, String>> = mapOf(
    "fr" to mapOf(
        "aujourd'hui" to "today", "demain" to "tomorrow", "après-demain" to "day after tomorrow", "après demain" to "day after tomorrow",
        "matin" to "morning", "après-midi" to "afternoon", "l'après-midi" to "afternoon", "soir" to "evening", "nuit" to "night",
        "ce soir" to "this evening", "cette nuit" to "tonight", "midi" to "noon", "minuit" to "midnight",
        "dimanche" to "sunday", "dim" to "sunday", "lundi" to "monday", "lun" to "monday", "mardi" to "tuesday", "mar" to "tuesday",
        "mercredi" to "wednesday", "mer" to "wednesday", "jeudi" to "thursday", "jeu" to "thursday", "vendredi" to "friday", "ven" to "friday",
        "samedi" to "saturday", "sam" to "saturday",
        "janvier" to "january", "janv" to "january", "février" to "february", "févr" to "february", "fév" to "february", "mars" to "march",
        "avril" to "april", "avr" to "april", "mai" to "may", "juin" to "june", "juillet" to "july", "juil" to "july", "août" to "august",
        "septembre" to "september", "sept" to "september", "octobre" to "october", "novembre" to "november", "décembre" to "december", "déc" to "december",
        "semaine" to "week", "semaines" to "weeks", "week-end" to "weekend", "dans" to "in", "heure" to "hours", "heures" to "hours",
        "minute" to "minutes", "minutes" to "minutes", "min" to "minutes", "jour" to "days", "jours" to "days",
        "une demi-heure" to "30 minutes", "demi-heure" to "30 minutes", "un" to "1", "une" to "1",
        "ce" to "this", "cet" to "this", "cette" to "this", "prochain" to NEXT_AFTER, "prochaine" to NEXT_AFTER,
        "à" to "at", "le" to "", "la" to "", "du" to "", "de" to "",
    ),
    "hi" to mapOf(
        "आज" to "today", "कल" to "tomorrow", "परसों" to "day after tomorrow",
        "सुबह" to "morning", "सवेरे" to "morning", "दोपहर" to "afternoon", "शाम" to "evening", "रात" to "night", "आधी रात" to "midnight",
        "रविवार" to "sunday", "सोमवार" to "monday", "मंगलवार" to "tuesday", "बुधवार" to "wednesday", "गुरुवार" to "thursday", "बृहस्पतिवार" to "thursday",
        "शुक्रवार" to "friday", "शनिवार" to "saturday",
        "जनवरी" to "january", "फ़रवरी" to "february", "मार्च" to "march", "अप्रैल" to "april", "मई" to "may", "जून" to "june", "जुलाई" to "july",
        "अगस्त" to "august", "सितंबर" to "september", "सितम्बर" to "september", "अक्टूबर" to "october", "अक्तूबर" to "october",
        "नवंबर" to "november", "नवम्बर" to "november", "दिसंबर" to "december", "दिसम्बर" to "december",
        "घंटे" to "hours", "घंटा" to "hours", "घंटों" to "hours", "मिनट" to "minutes", "मिनटों" to "minutes", "दिन" to "days", "दिनों" to "days",
        "हफ़्ते" to "week", "हफ़्ता" to "week", "हफ़्तों" to "weeks", "सप्ताह" to "week", "आधे घंटे" to "30 minutes", "आधा घंटा" to "30 minutes",
        "में" to LATER, "बाद" to LATER, "के बाद" to LATER, "अगले" to "next", "अगला" to "next", "अगली" to "next", "इस" to "this",
        "वीकेंड" to "weekend", "सप्ताहांत" to "weekend", "एक" to "1", "को" to "",
        // Written in Latin letters, as many type them.
        "aaj" to "today", "aj" to "today", "kal" to "tomorrow", "kall" to "tomorrow", "parso" to "day after tomorrow",
        "parson" to "day after tomorrow", "parsoon" to "day after tomorrow", "parsun" to "day after tomorrow",
        "subah" to "morning", "subha" to "morning", "suba" to "morning", "savere" to "morning", "sawere" to "morning",
        "dopahar" to "afternoon", "dopehar" to "afternoon", "dopaher" to "afternoon", "dupahar" to "afternoon",
        "dupehar" to "afternoon", "sham" to "evening", "shaam" to "evening", "raat" to "night", "rat" to "night",
        "aadhi raat" to "midnight", "adhi raat" to "midnight", "ravivar" to "sunday", "raviwar" to "sunday", "itvar" to "sunday",
        "itwar" to "sunday", "somvar" to "monday", "somwar" to "monday", "mangalvar" to "tuesday", "mangalwar" to "tuesday",
        "budhvar" to "wednesday", "budhwar" to "wednesday", "guruvar" to "thursday", "guruwar" to "thursday",
        "brihaspativar" to "thursday", "shukravar" to "friday", "shukrawar" to "friday", "shukarvar" to "friday",
        "shukarwar" to "friday", "shanivar" to "saturday", "shaniwar" to "saturday", "janvari" to "january",
        "janwari" to "january", "farvari" to "february", "farwari" to "february", "pharvari" to "february", "aprail" to "april",
        "julai" to "july", "agast" to "august", "sitambar" to "september", "situmbar" to "september", "aktubar" to "october",
        "aktoobar" to "october", "navambar" to "november", "navumbar" to "november", "disambar" to "december",
        "disumbar" to "december", "ghante" to "hours", "ghanta" to "hours", "ghanton" to "hours", "ghantey" to "hours",
        "minat" to "minutes", "minaton" to "minutes", "din" to "days", "dino" to "days", "dinon" to "days", "hafte" to "week",
        "hafta" to "week", "hafton" to "week", "haftey" to "week", "saptah" to "week", "aadhe ghante" to "30 minutes",
        "aadha ghanta" to "30 minutes", "adhe ghante" to "30 minutes", "adha ghanta" to "30 minutes", "me" to LATER,
        "mein" to LATER, "main" to LATER, "baad" to LATER, "bad" to LATER, "ke baad" to LATER, "agle" to "next",
        "agla" to "next", "agli" to "next", "is" to "this", "ek" to "1", "ko" to "",
    ),
    "pa" to mapOf(
        "ਅੱਜ" to "today", "ਕੱਲ੍ਹ" to "tomorrow", "ਕੱਲ" to "tomorrow", "ਭਲਕੇ" to "tomorrow", "ਪਰਸੋਂ" to "day after tomorrow",
        "ਸਵੇਰੇ" to "morning", "ਸਵੇਰ" to "morning", "ਦੁਪਹਿਰ" to "afternoon", "ਦੁਪਹਿਰੇ" to "afternoon", "ਸ਼ਾਮ" to "evening", "ਸ਼ਾਮੀਂ" to "evening",
        "ਰਾਤ" to "night", "ਰਾਤੀਂ" to "night", "ਅੱਧੀ ਰਾਤ" to "midnight",
        "ਐਤਵਾਰ" to "sunday", "ਸੋਮਵਾਰ" to "monday", "ਮੰਗਲਵਾਰ" to "tuesday", "ਬੁੱਧਵਾਰ" to "wednesday", "ਵੀਰਵਾਰ" to "thursday", "ਸ਼ੁੱਕਰਵਾਰ" to "friday",
        "ਸ਼ਨੀਵਾਰ" to "saturday", "ਸ਼ਨਿੱਚਰਵਾਰ" to "saturday",
        "ਜਨਵਰੀ" to "january", "ਫ਼ਰਵਰੀ" to "february", "ਮਾਰਚ" to "march", "ਅਪ੍ਰੈਲ" to "april", "ਅਪਰੈਲ" to "april", "ਮਈ" to "may", "ਜੂਨ" to "june",
        "ਜੁਲਾਈ" to "july", "ਅਗਸਤ" to "august", "ਸਤੰਬਰ" to "september", "ਅਕਤੂਬਰ" to "october", "ਨਵੰਬਰ" to "november", "ਦਸੰਬਰ" to "december",
        "ਘੰਟੇ" to "hours", "ਘੰਟਾ" to "hours", "ਘੰਟਿਆਂ" to "hours", "ਮਿੰਟ" to "minutes", "ਮਿੰਟਾਂ" to "minutes", "ਦਿਨ" to "days", "ਦਿਨਾਂ" to "days",
        "ਹਫ਼ਤੇ" to "week", "ਹਫ਼ਤਾ" to "week", "ਹਫ਼ਤਿਆਂ" to "weeks", "ਅੱਧੇ ਘੰਟੇ" to "30 minutes", "ਅੱਧਾ ਘੰਟਾ" to "30 minutes",
        "ਵਿੱਚ" to LATER, "ਬਾਅਦ" to LATER, "ਤੋਂ ਬਾਅਦ" to LATER, "ਅਗਲੇ" to "next", "ਅਗਲਾ" to "next", "ਅਗਲੀ" to "next", "ਇਸ" to "this",
        "ਵੀਕਐਂਡ" to "weekend", "ਇੱਕ" to "1", "ਨੂੰ" to "",
        // Written in Latin letters, as many type them.
        "ajj" to "today", "aj" to "today", "aaj" to "today", "kal" to "tomorrow", "kall" to "tomorrow", "kalh" to "tomorrow",
        "kallh" to "tomorrow", "bhalke" to "tomorrow", "parson" to "day after tomorrow", "parso" to "day after tomorrow",
        "parsoon" to "day after tomorrow", "savere" to "morning", "sawere" to "morning", "saver" to "morning",
        "dupahir" to "afternoon", "dupehar" to "afternoon", "dupaihar" to "afternoon", "dupahire" to "afternoon",
        "dupehre" to "afternoon", "dopahar" to "afternoon", "sham" to "evening", "shaam" to "evening", "shami" to "evening",
        "shaami" to "evening", "raat" to "night", "rat" to "night", "raati" to "night", "raatin" to "night",
        "addhi raat" to "midnight", "adhi raat" to "midnight", "aitvar" to "sunday", "aitwar" to "sunday", "etvar" to "sunday",
        "etwar" to "sunday", "somvar" to "monday", "somwar" to "monday", "mangalvar" to "tuesday", "mangalwar" to "tuesday",
        "budhvar" to "wednesday", "budhwar" to "wednesday", "buddhvar" to "wednesday", "veervar" to "thursday",
        "veerwar" to "thursday", "virvar" to "thursday", "virwar" to "thursday", "shukarvar" to "friday",
        "shukarwar" to "friday", "shukkarvar" to "friday", "shukravar" to "friday", "shanivar" to "saturday",
        "shaniwar" to "saturday", "shanicharvar" to "saturday", "sanicharvar" to "saturday", "janvari" to "january",
        "janwari" to "january", "farvari" to "february", "farwari" to "february", "aprail" to "april", "julai" to "july",
        "agast" to "august", "satambar" to "september", "aktubar" to "october", "navambar" to "november",
        "dasambar" to "december", "ghante" to "hours", "ghanta" to "hours", "ghantian" to "hours", "ghanteyan" to "hours",
        "mint" to "minutes", "mintan" to "minutes", "din" to "days", "dinan" to "days", "hafte" to "week", "hafta" to "week",
        "haftian" to "week", "hafteyan" to "week", "addhe ghante" to "30 minutes", "adhe ghante" to "30 minutes",
        "addha ghanta" to "30 minutes", "adha ghanta" to "30 minutes", "vich" to LATER, "wich" to LATER, "ch" to LATER,
        "baad" to LATER, "bad" to LATER, "ton baad" to LATER, "to baad" to LATER, "agle" to "next", "agla" to "next",
        "agli" to "next", "is" to "this", "ikk" to "1", "ik" to "1", "ek" to "1", "nu" to "", "nun" to "",
    ),
)

/** Lower case, without accents or nuktas, with ’ as ' and Indian digits as 0–9, so a word matches however it was typed. */
private fun plain(text: String): String {
    val decomposed = java.text.Normalizer.normalize(text.lowercase().replace('’', '\''), java.text.Normalizer.Form.NFD)
    val out = StringBuilder()
    for (ch in decomposed) when (ch) {
        in '\u0300'..'\u036f', '\u093c', '\u0a3c' -> {}
        in '\u0966'..'\u096f' -> out.append('0' + (ch - '\u0966'))
        in '\u0a66'..'\u0a6f' -> out.append('0' + (ch - '\u0a66'))
        else -> out.append(ch)
    }
    return out.toString()
}

/** A language's words made plain, the longest phrases first. */
private val prepared: Map<String, List<Pair<String, String>>> by lazy {
    WORDS.mapValues { (_, words) -> words.map { (from, to) -> plain(from) to to }.sortedByDescending { it.first.split(' ').size } }
}

/** Hindi's and Punjabi's words for an hour and a fraction, and for o'clock, in their script and in Latin letters. */
private val FRACTIONS = mapOf(
    "hi" to mapOf("half" to "साढ़े saadhe sadhe sade", "quarter" to "सवा sava sawa", "less" to "पौने paune pone", "oneHalf" to "डेढ़ dedh derh deedh", "twoHalf" to "ढाई dhai dhaai", "oclock" to "बजे baje bje bajey"),
    "pa" to mapOf("half" to "ਸਾਢੇ saadhe sadhe sade", "quarter" to "ਸਵਾ sava sawa", "less" to "ਪੌਣੇ paune pone", "oneHalf" to "ਡੇਢ dedh derh", "twoHalf" to "ਢਾਈ dhai dhaai", "oclock" to "ਵਜੇ vaje waje baje vajey"),
)

/** Any of the words, as a whole word, in a regular expression. */
private fun anyOf(words: String) = "(?<!\\p{L})(?:${plain(words).split(' ').joinToString("|")})(?![\\p{L}\\p{M}])"

/**
 * An hour said with a fraction before it, in Hindi and Punjabi: साढ़े 9 is 9:30, सवा 9 is 9:15, पौने 9 is 8:45. Each is
 * marked ~, an hour on the clock's face (below).
 */
private fun fraction(text: String, lang: String): String {
    val w = FRACTIONS.getValue(lang)
    fun of(key: String) = anyOf(w.getValue(key))
    return text.replace(Regex("${of("half")}\\s*(\\d{1,2})"), "$1:30~")
        .replace(Regex("${of("quarter")}\\s*(\\d{1,2})"), "$1:15~")
        .replace(Regex("${of("less")}\\s*(\\d{1,2})")) { "${(it.groupValues[1].toInt() - 1).takeIf { h -> h != 0 } ?: 12}:45~" }
        .replace(Regex("${of("oneHalf")}\\s*${of("oclock")}"), "1:30~")
        .replace(Regex("${of("twoHalf")}\\s*${of("oclock")}"), "2:30~")
        .replace(Regex("(\\d{1,2})(?::(\\d{2}))?~?\\s*${of("oclock")}")) { "${it.groupValues[1]}:${it.groupValues[2].ifEmpty { "00" }}~" }
}

/** The words typed, in the English the reading below knows. */
fun inEnglish(input: String, lang: String = "en"): String {
    var text = plain(input).replace(",", " ").replace(Regex("\\s+"), " ").trim()
    val words = prepared[lang] ?: return text
    if (lang == "fr") {
        text = text.replace(Regex("\\b(\\d{1,2})er\\b"), "$1")
        // "9 h", "14h30", "15 heures": a clock, but not "dans 2 h", a span.
        if (!text.startsWith("dans ")) text = text.replace(Regex("(\\d{1,2})\\s*h(?:eures?)?\\s*(\\d{2})?(?![\\p{L}\\d])")) { "${it.groupValues[1]}:${it.groupValues[2].ifEmpty { "00" }}~" }
    }
    if (lang == "hi" || lang == "pa") text = fraction(text, lang)
    var padded = " $text "
    for ((from, to) in words) {
        if (!from.contains(' ')) break
        while (padded.contains(" $from ")) padded = padded.replaceFirst(" $from ", " $to ")
    }
    val single = words.toMap()
    val out = mutableListOf<String>()
    for (word in padded.trim().split(' ')) {
        val to = single[word] ?: word
        if (to == NEXT_AFTER) out.add(maxOf(out.size - 1, 0), "next") else if (to.isNotEmpty()) out.add(to)
    }
    // "2 घंटे में" is "in 2 hours"; a span word anywhere else says nothing.
    val later = out.lastOrNull() == LATER
    val kept = out.filter { it != LATER }.joinToString(" ")
    return if (later && Regex("^\\S+ (minutes|hours|days|weeks?)$").matches(kept)) "in $kept" else kept
}

private val WEEKDAYS = listOf("sunday", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday")
private val MONTHS = listOf("january", "february", "march", "april", "may", "june", "july", "august", "september", "october", "november", "december")
private const val MORNING = 8

private fun weekdayIn(word: String) = WEEKDAYS.indexOfFirst { word.length >= 3 && it.startsWith(word) }
private fun monthIn(word: String) = MONTHS.indexOfFirst { word.length >= 3 && it.startsWith(word) }

/** Sunday as 0, as the web counts the days of the week. */
private val LocalDate.weekday get() = dayOfWeek.value % 7

private class Clock(val hour: Int, val minute: Int, val half: Boolean, val dial: Boolean, val rest: String)

/** A clock time in the words: "9am", "9:30 pm", "21:00", "9.30", "noon", "midnight". */
private fun readClock(text: String): Clock? {
    Regex("""\b(noon|midday|midnight)\b""").find(text)?.let { named ->
        return Clock(if (named.groupValues[1] == "midnight") 0 else 12, 0, true, false, text.replaceFirst(named.value, " "))
    }
    for (clock in Regex("""(?:\bat\s+)?\b(\d{1,2})(?:[:.](\d{2}))?(~)?\s*(am|pm|a\.m\.|p\.m\.)?(?=\s|$)""").findAll(text)) {
        val h = clock.groupValues[1]
        val m = clock.groupValues[2]
        val half = clock.groupValues[4]
        // A bare number is only a time when it says am or pm, or has minutes: "12" alone could be a date.
        if (half.isEmpty() && m.isEmpty()) continue
        var hour = h.toInt()
        val minute = if (m.isEmpty()) 0 else m.toInt()
        if (minute > 59) return null
        if (half.isNotEmpty()) {
            if (hour < 1 || hour > 12) return null
            hour = hour % 12 + if (half.startsWith("p")) 12 else 0
        } else if (hour > 23) return null
        return Clock(hour, minute, half.isNotEmpty(), clock.groupValues[3].isNotEmpty(), text.replaceFirst(clock.value, " "))
    }
    return null
}

/**
 * The moment typed, or null when the words are not a time Dakiya understands, or it has passed. [dayFirst] reads 12/10
 * as 12 October; [lang] is the phone's language, read beside English.
 */
fun parseWhen(input: String, now: LocalDateTime = LocalDateTime.now(), dayFirst: Boolean = true, lang: String = "en"): LocalDateTime? {
    var text = " " + inEnglish(input, lang) + " "
    if (text.isBlank()) return null

    // "in 2 hours", "in 30 minutes", "in 3 days", "in a week".
    Regex("""^\s*in\s+(an?|\d+(?:\.\d+)?)\s*(minutes?|mins?|m|hours?|hrs?|h|days?|d|weeks?|w)\s*$""").find(text)?.let { span ->
        val amount = if (span.groupValues[1].startsWith("a")) 1.0 else span.groupValues[1].toDouble()
        val unit = span.groupValues[2]
        val minutes = when {
            unit.startsWith("m") -> 1.0
            unit.startsWith("h") -> 60.0
            unit.startsWith("d") -> 1440.0
            else -> 7 * 1440.0
        }
        return if (amount > 0) now.plusSeconds((amount * minutes * 60).toLong()) else null
    }

    // Words for parts of the day name their hour.
    var partHour: Int? = null
    for ((pattern, hour) in listOf(Regex("""\b(this )?morning\b""") to 8, Regex("""\b(this )?afternoon\b""") to 13, Regex("""\b(this )?evening\b""") to 18, Regex("""\btonight\b""") to 20, Regex("""\bnight\b""") to 20)) {
        if (pattern.containsMatchIn(text)) {
            partHour = hour
            text = text.replace(pattern, " ")
        }
    }
    val clock = readClock(text)
    if (clock != null) text = clock.rest
    var hour = clock?.hour ?: partHour
    val minute = clock?.minute ?: 0
    // A clock with no am or pm is read by the part of the day said with it: "evening 7:00" is 19:00, "night 2:00" the
    // small hours after that day, as "शाम 7 बजे" and "रात 2 बजे" are said.
    var after = 0L
    if (clock != null && !clock.half && partHour != null && hour != null) {
        if (partHour == 20 && (hour < 6 || hour == 12)) {
            hour %= 12
            after = 1
        } else if (partHour >= 13 && hour < 12) hour += 12
    }
    // An hour on the clock's face ("3 बजे", "sava 3 baje", "9 h") with no part of the day is read as people mean it: 1 to
    // 6 the afternoon, 12 noon, and 7 to 11 the morning on a day named, or else whichever of the two comes round next.
    var either = false
    if (clock != null && clock.dial && partHour == null && hour != null && hour in 1..11) {
        if (hour <= 6) hour += 12 else either = true
    }
    val words = text.trim().split(' ').filter { it.isNotEmpty() && it != "at" && it != "on" && it != "the" }

    val today = now.toLocalDate()
    val rest = words.joinToString(" ")
    val weekdayWord = rest.replace(Regex("^(next|this) "), "")
    val day: LocalDate = when {
        rest == "" || rest == "today" -> {
            if (hour == null) return null
            if (either && !today.atTime(hour, minute).isAfter(now) && today.atTime(hour + 12, minute).isAfter(now)) hour += 12
            // A time alone that has passed today means tomorrow, as people mean "9am" at night.
            if (rest == "" && !today.plusDays(after).atTime(hour, minute).isAfter(now)) today.plusDays(1) else today
        }
        rest == "tomorrow" || rest == "tmrw" || rest == "tmr" -> today.plusDays(1)
        rest == "day after tomorrow" -> today.plusDays(2)
        rest == "next week" -> today.plusDays(((8 - today.weekday) % 7).let { if (it == 0) 7 else it }.toLong())
        rest == "weekend" || rest == "this weekend" || rest == "next weekend" -> {
            val ahead = ((6 - today.weekday + 7) % 7).let { if (it == 0) 7 else it }
            today.plusDays((ahead + if (rest == "next weekend") 7 else 0).toLong())
        }
        Regex("^(next |this )?[a-z]+$").matches(rest) && weekdayIn(weekdayWord) >= 0 -> {
            // "friday" is the coming one; "next friday" the one a week after that when today is before Friday.
            val target = weekdayIn(weekdayWord)
            var ahead = (target - today.weekday + 7) % 7
            if (ahead == 0) ahead = 7
            if (rest.startsWith("next ") && ahead < 7 && target > today.weekday) ahead += 7
            today.plusDays(ahead.toLong())
        }
        else -> readDate(words, today, dayFirst) ?: return null
    }
    val at = day.plusDays(after).atTime(hour ?: MORNING, if (hour == null) 0 else minute)
    return at.takeIf { it.isAfter(now) }
}

/** A calendar date in the words: "oct 12", "12 october", "2026-10-12", "12/10", with an optional year. */
private fun readDate(words: List<String>, today: LocalDate, dayFirst: Boolean): LocalDate? {
    val text = words.joinToString(" ")
    Regex("""^(\d{4})-(\d{1,2})-(\d{1,2})$""").find(text)?.let { return checked(it.groupValues[1].toInt(), it.groupValues[2].toInt(), it.groupValues[3].toInt()) }
    Regex("""^(\d{1,2})[/.](\d{1,2})(?:[/.](\d{2,4}))?$""").find(text)?.let { n ->
        val a = n.groupValues[1].toInt()
        val b = n.groupValues[2].toInt()
        val (dayOf, monthOf) = if (dayFirst) a to b else b to a
        return withYear(n.groupValues[3].ifEmpty { null }, monthOf, dayOf, today)
    }
    // Month names, either way round: "oct 12", "12 oct", "october 12th 2027".
    var month = -1
    var dayOf: Int? = null
    var year: String? = null
    for (word in words) {
        val number = Regex("""^(\d{1,4})(st|nd|rd|th)?$""").find(word)
        when {
            number != null && number.groupValues[1].length == 4 -> year = number.groupValues[1]
            number != null -> dayOf = number.groupValues[1].toInt()
            monthIn(word) >= 0 && month < 0 -> month = monthIn(word)
            else -> return null
        }
    }
    if (month < 0 || dayOf == null) return null
    return withYear(year, month + 1, dayOf, today)
}

/** The date in the given year, or with no year the next time that date comes round. */
private fun withYear(year: String?, month: Int, day: Int, today: LocalDate): LocalDate? {
    if (year != null) return checked(if (year.length == 2) 2000 + year.toInt() else year.toInt(), month, day)
    val thisYear = checked(today.year, month, day) ?: return null
    return if (thisYear.isBefore(today)) checked(today.year + 1, month, day) else thisYear
}

/** The date, or null when it does not exist (31 February). */
private fun checked(year: Int, month: Int, day: Int): LocalDate? = runCatching { LocalDate.of(year, month, day) }.getOrNull()

/** Whether dates written with numbers put the day first here (12/10 is 12 October), as the phone's language does. */
fun dayFirst(locale: java.util.Locale = java.util.Locale.getDefault()): Boolean =
    java.time.format.DateTimeFormatterBuilder.getLocalizedDateTimePattern(java.time.format.FormatStyle.SHORT, null, java.time.chrono.IsoChronology.INSTANCE, locale)
        .let { p -> p.indexOf('d').let { d -> d >= 0 && (p.indexOf('M') < 0 || d < p.indexOf('M')) } }
