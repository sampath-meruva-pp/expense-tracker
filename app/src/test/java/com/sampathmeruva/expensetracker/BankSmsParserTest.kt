package com.sampathmeruva.expensetracker

import com.sampathmeruva.expensetracker.sms.BankDebit
import com.sampathmeruva.expensetracker.sms.BankSmsParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Every message here is made up. Never paste a real SMS into this public repo. */
class BankSmsParserTest {
    private fun check(sender: String, body: String, rupees: Int, merchant: String?, bank: String?, last4: String?, ref: String? = null, paise: Int = 0) =
        assertEquals(body, BankDebit(rupees * 100L + paise, merchant, bank, last4, ref), BankSmsParser.parse(sender, body))

    private val ref = "600000000001"

    @Test
    fun hdfc() {
        check("AX-HDFCBK-S", "Sent Rs.250.00\nFrom HDFC Bank A/C *1234\nTo SWIGGY\nOn 25/12/26\nRef $ref\nNot You?\nCall 18000000000/SMS BLOCK UPI to 7000000000", 250, "Swiggy", "HDFC Bank", "1234", ref)
        check("VM-HDFCBK", "Spent Rs.1,499 On HDFC Bank Card 1234 At AMAZON On 2026-12-25:10:10:10.Not You? To Block+Reissue Call 18000000000", 1499, "Amazon", "HDFC Bank", "1234")
        check("VM-HDFCBK", "Rs.500 debited from A/c XX1234 on 25-12-26 to VPA fuelpump@okaxis (UPI Ref No $ref). Not you? Call 18000000000", 500, "Fuelpump", "HDFC Bank", "1234", ref)
        check("VM-HDFCBK", "Rs.2000 withdrawn from HDFC Bank Card x1234 at MG ROAD ATM on 2026-12-25:10:10:10 Avl bal Rs.9000. Not you? Call 18000000000", 2000, "ATM", "HDFC Bank", "1234")
    }

    @Test
    fun axis() {
        check("JD-AXISBK-S", "INR 250.00 debited\nA/c no. XX1234\n25-12-26, 10:10:10\nUPI/P2M/$ref/ZEPTO\nNot you? SMS BLOCKUPI Cust ID to 919000000000\nAxis Bank", 250, "Zepto", "Axis Bank", "1234", ref)
        check("JD-AXISBK-S", "Spent INR 899\nAxis Bank Card no. XX1234\n25-12-26 10:10:10 IST\nMYNTRA\nAvl Limit: INR 50000\nNot you? SMS BLOCK 1234 to 919000000000", 899, "Myntra", "Axis Bank", "1234")
    }

    @Test
    fun rbl() {
        check("VK-RBLBNK-S", "Rs.750.00 spent on your RBL Bank credit card ending 1234 at BIG BAZAAR on 25-12-2026. Avl limit Rs.40000.00. Not you? Call 18000000000", 750, "Big Bazaar", "RBL Bank", "1234")
        check("VK-RBLCRD", "INR 750.00 spent at DMART on RBL Bank credit card (1234) on 25-12-2026. Avl limit- INR 40000", 750, "Dmart", "RBL Bank", "1234")
        check("VK-RBLBNK-S", "Your a/c XX1234 is debited for Rs.300.00 on 25-12-2026 towards UPI/$ref/OLA CABS. Avl Bal Rs.1000", 300, "Ola Cabs", "RBL Bank", "1234", ref)
    }

    @Test
    fun sbi() {
        check("AD-SBIUPI-S", "Dear UPI user A/C X1234 debited by 250.0 on date 25Dec26 trf to RAMESH STORES Refno $ref. If not u? call 1800000000. -SBI", 250, "Ramesh Stores", "SBI", "1234", ref)
        check("AD-ATMSBI", "Dear Customer, transaction number 1234 for Rs.2000 withdrawn at SBI ATM S1AB000001 from A/cX1234 on 25Dec26. Avl Bal Rs.5000. If not withdrawn by you, call", 2000, "ATM", "SBI", "1234")
        check("AD-SBICRD-S", "Rs.1,250.00 spent on your SBI Credit Card ending with 1234 at SWIGGY on 25/12/26. Trxn. not done by you? Report at", 1250, "Swiggy", "SBI Card", "1234")
    }

    @Test
    fun otherBanks() {
        check("VM-ICICIB", "ICICI Bank Acct XX123 debited for Rs 240.00 on 25-Dec-26; BLINKIT credited. UPI:$ref. Call 18000000000 for dispute.", 240, "Blinkit", "ICICI Bank", "123", ref)
        check("VM-ICICIT", "INR 999.00 spent using ICICI Bank Card XX1234 on 25-Dec-26 on NETFLIX. Avl Limit: INR 90000. If not you, call 18000000000", 999, "Netflix", "ICICI Bank", "1234")
        check("AX-KOTAKB-S", "Sent Rs.120.00 from Kotak Bank AC X1234 to teashop@ybl on 25-12-26.UPI Ref $ref. Not you, https://example.com", 120, "Teashop", "Kotak Bank", "1234", ref)
        check("VM-BOBTXN", "Rs.80.00 Dr. from A/C XXXXXX1234 and Cr. to 9000004321@ybl. Ref:$ref. AvlBal:Rs500.00(2026:12:25 10:10:10). Not you? Call 1800", 80, "UPI ••4321", "Bank of Baroda", "1234", ref)
        check("VM-CANBNK", "Rs.60.00 paid thru A/C XX1234 on 25-12-26 10:10:10 to METRO RAIL, UPI Ref $ref. If not done, SMS BLOCKUPI to 9000000000.-Canara Bank", 60, "Metro Rail", "Canara Bank", "1234", ref)
        check("VM-PNBSMS", "A/c XX1234 debited INR 250.00 Dt 25-12-26 10:10 thru UPI:$ref.Bal INR 900.00 Not u?Fwd this SMS", 250, null, "PNB", "1234", ref)
        check("VM-UNIONB", "A/c *1234 Debited for Rs:250.00 on 25-12-2026 10:10:10 by Mob Bk ref no $ref Avl Bal Rs:900.00", 250, null, "Union Bank", "1234", ref)
        check("VM-NEWBNK-S", "Rs 45 debited from your a/c XX1234 at CITY CAFE on 25-12-26", 45, "City Cafe", null, "1234")
    }

    @Test
    fun trickyWording() {
        check("VM-HDFCBK", "UPDATE: INR 4,500.00 debited from HDFC Bank XX1234 on 05-DEC-26. Info: ACH D- ACME FINANCE-77. Avl bal:INR 9,000.00", 4500, "Acme Finance-77", "HDFC Bank", "1234")
        check("VM-HDFCBK", "Rs.350 spent on HDFC Bank Card x1234 at AMAZON.IN on 2026-12-25. Never share your OTP with anyone. Not you? Call 1800", 350, "Amazon.in", "HDFC Bank", "1234")
        // These start with the same letters as "a/c", "ur" and "the".
        check("VM-HDFCBK", "Rs.10 spent on HDFC Bank Card x1234 at ACCESSORY WORLD on 2026-12-25", 10, "Accessory World", "HDFC Bank", "1234")
        check("VM-HDFCBK", "Rs.10 spent on HDFC Bank Card x1234 at URBAN SALON on 2026-12-25", 10, "Urban Salon", "HDFC Bank", "1234")
        check("VM-HDFCBK", "Rs.10 spent on HDFC Bank Card x1234 at THE CAFE on 2026-12-25", 10, "The Cafe", "HDFC Bank", "1234")
        check("AX-AXISBK", "Avl Bal INR 9,000.00. INR 90.00 debited from A/c no. XX1234 at METRO on 25-12-26", 90, "Metro", "Axis Bank", "1234")
        check("AD-SBIUPI-S", "Dear UPI user A/C X1234 debited by 1,250.50 on date 25Dec26 trf to 9000004321@ybl Refno $ref. If not u? call 1800 to report a failed transaction", 1250, "UPI ••4321", "SBI", "1234", ref, paise = 50)
    }

    @Test
    fun ignoresMessagesThatAreNotCompletedDebits() {
        listOf(
            "123456 is the OTP for txn of INR 250.00 at SWIGGY on HDFC Bank card ending 1234. Do not share",
            "OTP for Rs.250 spent at AMAZON on card 1234 is 123456",
            "Rs.5000.00 credited to HDFC Bank A/c XX1234 on 25-12-26 from VPA friend@ybl (UPI $ref)",
            "Credit Alert! Rs.10.00 received in A/c XX1234",
            "Your A/c X1234-credited by Rs.500 on 25Dec26 transfer from RAMESH Ref No $ref",
            "Payment of Rs.5000 received on your credit card ending 1234 on 25-12-26",
            "Rs.499 will be debited from A/c XX1234 on 28-12-26 for NETFLIX mandate",
            "Your EMI of Rs.4500 is due on 05-01-27 for loan a/c 1234",
            "Transaction of Rs.250 at SWIGGY on card 1234 was declined due to insufficient balance",
            "FRIEND has requested Rs.250 from you. On approving, Rs.250 will be debited from your a/c",
            "Refund of Rs.250 credited to card 1234 from AMAZON",
            "Rs.250 debited from A/c XX1234 has been reversed",
            "Get up to Rs.500 cashback when Rs.2000 is spent on card 1234",
            "Avl Bal in A/c XX1234 is Rs.9000 as on 25-12-26",
            "USD 10.00 spent on card 1234 at OPENAI. Avl Limit: INR 50000",
        ).forEach { assertNull(it, BankSmsParser.parse("AX-HDFCBK-S", it)) }
    }

    @Test
    fun ignoresSendersThatAreNotBanks() {
        val body = "Rs.250 debited from A/c XX1234 at SWIGGY on 25-12-26"
        assertNotNull(BankSmsParser.parse("AX-HDFCBK-S", body))
        listOf("+919000000000", "9000000000", "AX-HDFCBK-P", "").forEach {
            assertNull(it, BankSmsParser.parse(it, body))
        }
        // An unknown sender that names no account or card is not trusted.
        assertNull(BankSmsParser.parse("VM-SHOPPE-S", "Rs.250 debited from your wallet"))
    }
}
