package com.sampathmeruva.expensetracker.sms

import com.sampathmeruva.expensetracker.util.Money

/** What is kept from a bank SMS. The message text itself is never stored. */
data class BankDebit(
    val amountPaise: Long,
    val merchant: String?,
    val bank: String?,
    val last4: String?,
    /** UPI reference, used only to spot two messages about the same payment. */
    val reference: String?,
)

/** Finds completed debits in SMS from Indian banks. Plain Kotlin, so it runs in unit tests. */
object BankSmsParser {
    private val I = RegexOption.IGNORE_CASE

    /** Sender code fragments, most specific first. A sender looks like AX-HDFCBK-S. */
    private val BANKS = listOf(
        "HDFC" to "HDFC Bank", "AXIS" to "Axis Bank", "RBL" to "RBL Bank",
        "SBICRD" to "SBI Card", "SBICARD" to "SBI Card", "SBI" to "SBI",
        "ICICI" to "ICICI Bank", "KOTAK" to "Kotak Bank", "PNB" to "PNB",
        "BOBCRD" to "BOB Card", "BOBONE" to "BOB Card", "BOB" to "Bank of Baroda",
        "CANBNK" to "Canara Bank", "CANARA" to "Canara Bank", "UNIONB" to "Union Bank",
        "UBOI" to "Union Bank", "IDFC" to "IDFC First Bank", "INDUS" to "IndusInd Bank",
        "YESB" to "Yes Bank", "FEDBNK" to "Federal Bank", "FEDSCP" to "Federal Bank",
        "FEDERL" to "Federal Bank", "IDBI" to "IDBI Bank", "INDBNK" to "Indian Bank",
        "IOBCHN" to "Indian Overseas Bank", "CENTBK" to "Central Bank", "CBOI" to "Central Bank",
        "BOIIND" to "Bank of India", "UCOB" to "UCO Bank", "MAHAB" to "Bank of Maharashtra",
        "AUBANK" to "AU Bank", "BANDHN" to "Bandhan Bank", "DBSBNK" to "DBS Bank",
        "HSBC" to "HSBC", "SCBANK" to "Standard Chartered", "SCBNK" to "Standard Chartered",
        "CITI" to "Citibank", "AMEX" to "American Express", "KVB" to "Karur Vysya Bank",
        "KTKBNK" to "Karnataka Bank", "KBLBNK" to "Karnataka Bank", "SIBSMS" to "South Indian Bank",
        "EQUTAS" to "Equitas Bank", "UJJIVN" to "Ujjivan Bank", "JKBANK" to "J&K Bank",
        "AIRBNK" to "Airtel Payments Bank", "IPBMSG" to "India Post Payments Bank",
        "ONECRD" to "OneCard",
    )

    private val OTP = listOf(
        Regex("""\b\d{4,8}\s+is\b.{0,40}\b(otp|one[ -]time|password|verification code)""", I),
        Regex("""\b(otp|one[ -]time password|verification code)\b.{0,90}?(\bis\b|:)\s*\d{4,8}\b""", I),
    )

    /** Messages about money that has not left, or that came in. */
    private val NOT_A_DEBIT = listOf(
        Regex("""\b(will|would|shall|to|can) (be )?(auto[ -]?)?(debit|deduct)""", I),
        Regex("""\b(not|n't) (been )?(debited|charged|deducted)""", I),
        Regex("""\b(has |have )?request(ed|ing)? (money|payment|rs|inr|₹)|collect request|requested money""", I),
        Regex("""\b(txn|transaction|payment|purchase|transfer|withdrawal|upi)\b[^.\n]{0,80}\b(declined|failed|unsuccessful|rejected)""", I),
        Regex("""\b(declined|failed|unsuccessful)\b[^.\n]{0,40}\b(txn|transaction|payment|purchase|transfer)""", I),
        Regex("""\bpayment\b[^\n]{0,80}\b(received|credited)\b(?! by)""", I),
        Regex("""\b(refund|cashback|reversal|reversed)\b[^.\n]{0,60}\b(credited|processed|initiated)|\breversed\b""", I),
        Regex("""\b(is|are|falls?) due\b|\b(min(imum)?|total) (amt|amount)?\s*due\b|\bdue (date|on)\b""", I),
        Regex("""\bpre-?approved|\bapply now\b|\beligible for\b|\bget (upto|up to|flat)\b""", I),
    )

    private val STRONG_DEBIT =
        Regex("""\b(debited|spent|withdrawn|deducted|debit(?= (of|for|alert)))|\bdr\b(?=\.? from)|\bpurchase of\b""", I)
    private val WEAK_DEBIT = Regex("""\b(sent|paid|transferred|payment of|used (for|at))\b""", I)
    private val INCOMING = Regex("""\bcredited (to|in|into) (your|ur)\b|\breceived (from|in|rs|inr|₹)|\bcredit alert\b""", I)

    private const val NUMBER = """(\d[\d,]*(?:\.\d{1,2})?)"""
    private val AMOUNT = Regex("""(?:\brs\b|\binr\b|₹|\brs(?=\d))\s*[.:]?\s*$NUMBER""", I)
    /** SBI writes "debited by 250.0" with no currency. */
    private val BARE_AMOUNT = Regex("""\bdebited (?:by|for|with) $NUMBER""", I)
    private val BALANCE_BEFORE =
        Regex("""\b(bal|balance|limit|lmt|avl|avlbal|available|outstanding|o/s)\b[^\d]{0,20}$""", I)

    private val ACCOUNT = Regex(
        """(?:a/?c|acct|account|card|bank)\s*(?:no\b\.?|number|ending(?: with| in)?)?\s*[:\-(]?\s*[\dx*•.]*?(\d{3,4})(?![\d,])""", I,
    )
    private val REFERENCE = Regex("""(?<!\d)\d{12}(?!\d)""")

    /** Help text after the facts, full of phone numbers and stray words like "to". */
    private val FOOTER = Regex(
        """\bnot (done by )?(you|u)\b|\bif (this |txn )?(is )?not\b|\bnot by you|\bdispute\b|\bsms block|\bcall\b|\bto block\b|\bfor (help|queries)""", I,
    )

    private const val STOP = """(?=\s+on\b|\s+dt\b|\s+ref|\s+upi\b|\s+via\b|\s+using\b|\s+from\b|\s+avl|\s*[,;(\n]|\.(?:\s|$|(?-i:[A-Z][a-z]))|\s*$)"""
    private val MERCHANT = listOf(
        Regex("""\bUPI/(?:P2[AMP]/)?\d{6,}/(.+?)(?=/|\n|\.\s|\.?$)""", I),
        Regex("""[;,]\s*([^;,\n]+?)\s+credited\b""", I),
        Regex("""\bcr\.?\s+to\s+(\S+?)(?=\.?\s|\.?$)""", I),
        Regex("""\bat\s+(.+?)$STOP""", I),
        Regex("""\bon\s+\d{1,2}[-/ ]\w{2,3}[-/ ]\d{2,4}\s+(?:on|at)\s+(.+?)$STOP""", I),
        Regex("""\b(?:to|towards)\s+(?:vpa\s+)?(.+?)$STOP""", I),
        Regex("""\d{2}:\d{2}(?::\d{2})?(?: IST)?\s*\n\s*([^\n]+)""", I),
        Regex("""\binfo\s*[:\-]\s*(.+?)$STOP""", I),
    )
    private val NOT_A_MERCHANT = Regex(
        """^(?:(?:your|ur|a/?c|acct|account|upi|avl|bal|available|rs|inr|mob)\b|\d{1,2}[-/:]).*|^[\W\d]*$""", I,
    )

    fun bankOf(sender: String): String? {
        val code = senderCode(sender) ?: return null
        return BANKS.firstOrNull { code.contains(it.first) }?.second
    }

    fun parse(sender: String, body: String): BankDebit? {
        senderCode(sender) ?: return null
        val bank = bankOf(sender)
        val text = body.replace("\r", "\n").replace(Regex("[ \t\u00A0]+"), " ").replace(Regex(" ?\n\\s*"), "\n").trim()
        if (OTP.any { it.containsMatchIn(text) }) return null
        val facts = FOOTER.find(text)?.takeIf { it.range.first > 20 }?.let { text.substring(0, it.range.first) } ?: text
        if (NOT_A_DEBIT.any { it.containsMatchIn(facts) }) return null

        val account = ACCOUNT.find(facts)?.groupValues?.get(1)
        val strong = STRONG_DEBIT.containsMatchIn(facts)
        if (!strong && !(WEAK_DEBIT.containsMatchIn(facts) && !INCOMING.containsMatchIn(facts) && account != null)) return null
        // An unknown sender must also name an account or card.
        if (bank == null && account == null) return null

        val amount = amountIn(facts) ?: return null
        val atm = Regex("""\bwithdrawn\b|\batm\b""", I).containsMatchIn(facts)
        return BankDebit(
            amountPaise = amount,
            merchant = if (atm) "ATM" else merchantIn(facts),
            bank = bank,
            last4 = account,
            reference = REFERENCE.find(facts)?.value,
        )
    }

    /**
     * Returns the middle part of a registered sender ID, or null for phone numbers and
     * for senders marked as promotional (-P).
     */
    private fun senderCode(sender: String): String? {
        val parts = sender.trim().uppercase().split("-")
        if (parts.size > 1 && parts.last() == "P") return null
        val code = if (parts.size > 1 && parts[0].length == 2) parts[1] else parts[0]
        return code.takeIf { it.length in 3..11 && it.any(Char::isLetter) && it.all(Char::isLetterOrDigit) }
    }

    private fun amountIn(facts: String): Long? =
        (AMOUNT.findAll(facts) + BARE_AMOUNT.findAll(facts))
            .filterNot { BALANCE_BEFORE.containsMatchIn(facts.substring(0, it.range.first)) }
            .minByOrNull { it.range.first }
            ?.let { Money.parse(it.groupValues[1]) }

    private fun merchantIn(facts: String): String? =
        MERCHANT.asSequence()
            .flatMap { it.findAll(facts) }
            .map { it.groupValues[1].trim() }
            .firstOrNull { !NOT_A_MERCHANT.matches(it) || it.contains('@') }
            ?.let(::tidy)

    private fun tidy(raw: String): String? {
        var name = raw.trim(' ', '.', '-', '*', '_', ':')
        if ('@' in name) {
            name = name.substringBefore('@')
            // A phone-number UPI ID belongs to a person, so keep only enough to recognise it.
            if (name.count(Char::isDigit) >= 8) return "UPI ••" + name.filter(Char::isDigit).takeLast(4)
        }
        name = name.replace(Regex("""^(?:ACH|NACH|ECS|IMPS|NEFT)\b[ -]*(?:DR?\b)?[ -]*""", I), "")
        name = name.replace(Regex("""\s+"""), " ").take(40).trim()
        if (name.none(Char::isLetter)) return null
        // Banks shout names in capitals; one spelling also keeps a merchant in one group.
        return name.lowercase().split(" ").joinToString(" ") { it.replaceFirstChar(Char::uppercase) }
    }
}
