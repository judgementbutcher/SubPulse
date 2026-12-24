package dev.subpulse.app.ui.components

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import dev.subpulse.app.data.model.PaymentMethodDto

/**
 * Payment method brand catalog, bank auto-detection, network list, and card face colors
 * aligned 1:1 with Web `app/src/derive.ts`, `shared/banks.ts`, and `shared/icon.ts`.
 */
object WalletBrandCatalog {
    /** Exact Web ordering of all 12 payment method kinds. */
    val METHOD_KINDS: List<Pair<String, String>> = listOf(
        "debit" to "银行卡",
        "credit" to "信用卡",
        "alipay" to "支付宝",
        "wechat" to "微信支付",
        "paypal" to "PayPal",
        "appstore" to "App Store 余额",
        "googleplay" to "Google Play 余额",
        "giftcard" to "礼品卡",
        "prepaid" to "商家余额",
        "phone" to "手机话费",
        "crypto" to "加密卡",
        "other" to "其他",
    )

    val CARD_KINDS = setOf("debit", "credit", "crypto")
    val BALANCE_KINDS = setOf("appstore", "googleplay", "giftcard", "prepaid", "phone", "carrier", "balance", "alipay", "wechat", "paypal", "crypto")

    /** Card networks matching `app/public/networks/<key>.svg`. */
    val NETWORKS: List<Pair<String, String>> = listOf(
        "visa" to "Visa",
        "mastercard" to "Mastercard",
        "unionpay" to "银联",
        "jcb" to "JCB",
        "american-express" to "American Express",
        "discover" to "Discover",
        "diners" to "Diners Club",
        "maestro" to "Maestro",
    )

    /** Platform brands whose SVG logos are bundled in `assets/brands/<key>.svg`. */
    private val BRAND_KINDS = mapOf(
        "appstore" to "appstore",
        "googleplay" to "googleplay",
        "paypal" to "paypal",
        "alipay" to "alipay",
        "wechat" to "wechat",
    )

    /** Common Chinese & international bank names -> `app/public/banks/<code>-rect.svg` (longest name matched first). */
    val BANKS: List<Pair<String, String>> = listOf(
        "中国邮政储蓄银行" to "psbc",
        "中国工商银行" to "icbc",
        "中国农业银行" to "abchina",
        "中国建设银行" to "ccb",
        "中国光大银行" to "cebbank",
        "中国民生银行" to "cmbc",
        "北京农商银行" to "bjrcb",
        "上海农商银行" to "srcb",
        "深圳农商银行" to "4001961200",
        "中国银行" to "boc",
        "交通银行" to "bankcomm",
        "上海银行" to "bosc",
        "中信银行" to "citicbank",
        "招商银行" to "cmbchina",
        "江苏银行" to "jsbchina",
        "北京银行" to "bankofbeijing",
        "广发银行" to "cgbchina",
        "平安银行" to "pingan",
        "华夏银行" to "hxb",
        "浦发银行" to "spdb",
        "兴业银行" to "cib",
        "渤海银行" to "cbhb",
        "恒丰银行" to "hfbank",
        "南京银行" to "njcb",
        "广州银行" to "gzcb",
        "浙商银行" to "czbank",
        "宁波银行" to "nbcb",
        "杭州银行" to "hzbank",
        "成都银行" to "bocd",
        "重庆银行" to "cqcbank",
        "徽商银行" to "hsbank",
        "厦门银行" to "xmbank",
        "邮储银行" to "psbc",
        "工商银行" to "icbc",
        "建设银行" to "ccb",
        "农业银行" to "abchina",
        "民生银行" to "cmbc",
        "光大银行" to "cebbank",
        "汇丰银行" to "hsbc",
        "渣打银行" to "sc",
        "花旗银行" to "citibank",
        "东亚银行" to "hkbea",
        "星展银行" to "dbs",
        "华侨银行" to "ocbc",
        "大华银行" to "uob",
        "中银香港" to "bochk",
        "恒生银行" to "hangseng",
        "富邦银行" to "fubon",
        "摩根大通" to "jpmorganchina",
        "巴克莱" to "barclays",
        "工行" to "icbc",
        "建行" to "ccb",
        "农行" to "abchina",
        "招行" to "cmbchina",
        "交行" to "bankcomm",
        "中行" to "boc",
        "中信" to "citicbank",
        "浦发" to "spdb",
        "兴业" to "cib",
        "平安" to "pingan",
        "广发" to "cgbchina",
        "民生" to "cmbc",
        "光大" to "cebbank",
        "邮储" to "psbc",
        "汇丰" to "hsbc",
        "HSBC" to "hsbc",
        "BOC" to "boc",
        "CMB" to "cmbchina",
        "ICBC" to "icbc",
        "CCB" to "ccb",
        "ABC" to "abchina",
        "Citi" to "citibank",
        "DBS" to "dbs",
        "OCBC" to "ocbc",
        "SC" to "sc",
    )

    private val CCY_REGION = mapOf(
        "CNY" to "CN", "TRY" to "TR", "NGN" to "NG", "PHP" to "PH",
        "JPY" to "JP", "HKD" to "HK", "MOP" to "MO", "TWD" to "TW",
        "KRW" to "KR", "INR" to "IN", "PKR" to "PK", "EGP" to "EG",
        "BRL" to "BR", "ARS" to "AR", "GBP" to "GB", "MYR" to "MY",
        "THB" to "TH", "VND" to "VN", "IDR" to "ID", "SGD" to "SG",
        "CAD" to "CA", "AUD" to "AU", "RUB" to "RU", "UAH" to "UA",
        "KZT" to "KZ", "CHF" to "CH", "MXN" to "MX", "USD" to "US",
    )

    fun brandOf(m: PaymentMethodDto): String? = BRAND_KINDS[m.kind.lowercase()]

    fun isSim(m: PaymentMethodDto): Boolean = m.kind.equals("phone", true) || m.kind.equals("carrier", true)

    fun isLightFace(m: PaymentMethodDto): Boolean =
        isSim(m) || brandOf(m) == "appstore" || m.kind.equals("googleplay", true)

    fun bankOf(m: PaymentMethodDto): String? {
        if (!m.bank.isNullOrBlank()) return m.bank
        val k = m.kind.lowercase()
        if (k != "debit" && k != "credit") return null
        return BANKS.firstOrNull { (name, _) ->
            if (name.all { it.code < 128 } && name.length <= 4) {
                Regex("(?i)(?<![A-Za-z])${Regex.escape(name)}(?![A-Za-z])").containsMatchIn(m.name)
            } else {
                m.name.contains(name, ignoreCase = true)
            }
        }?.second
    }

    fun methodRegion(m: PaymentMethodDto): String? {
        if (!m.region.isNullOrBlank()) return m.region.uppercase()
        val k = m.kind.lowercase()
        if (k in setOf("appstore", "googleplay", "giftcard", "phone", "carrier", "alipay", "wechat")) {
            return CCY_REGION[m.currency.uppercase()]
        }
        return null
    }

    fun networkLabel(code: String?): String =
        NETWORKS.firstOrNull { it.first == code?.lowercase() }?.second ?: code.orEmpty()

    /** Exact card background gradients matching Web `KIND_BG` & `.paycard.sim` / `.paycard.apple`. */
    fun cardBrush(m: PaymentMethodDto): Brush {
        if (isSim(m)) {
            return Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF4F6F9), Color(0xFFE9EDF2)))
        }
        if (brandOf(m) == "appstore") {
            return Brush.linearGradient(listOf(Color(0xFFFDFDFE), Color(0xFFF1F1F4), Color(0xFFE1E1E6)))
        }
        if (m.kind.equals("googleplay", true)) {
            return Brush.linearGradient(listOf(Color(0xFFFFFFFF), Color(0xFFF7F7FA)))
        }
        return when (m.kind.lowercase()) {
            "debit" -> Brush.linearGradient(listOf(Color(0xFF3A3F47), Color(0xFF1C1F24)))
            "credit" -> Brush.linearGradient(listOf(Color(0xFF2C2C30), Color(0xFF111113)))
            "alipay" -> Brush.linearGradient(listOf(Color(0xFF2184FF), Color(0xFF1677FF), Color(0xFF0E62DA)))
            "wechat" -> Brush.linearGradient(listOf(Color(0xFF14CC6C), Color(0xFF07C160), Color(0xFF05A04F)))
            "paypal" -> Brush.linearGradient(listOf(Color(0xFF0045A5), Color(0xFF003087), Color(0xFF001F5C)))
            "giftcard" -> Brush.linearGradient(listOf(Color(0xFFF08A4B), Color(0xFFD4532B)))
            "prepaid", "balance" -> Brush.linearGradient(listOf(Color(0xFF3A3F47), Color(0xFF1C1F24)))
            "crypto" -> Brush.linearGradient(listOf(Color(0xFF1F2933), Color(0xFF4A3B10)))
            else -> Brush.linearGradient(listOf(Color(0xFF55626C), Color(0xFF262E34)))
        }
    }

    /** Formats phone numbers nicely like `+63 917 123 4567`. */
    fun fmtPhone(p: String): String {
        val cleaned = p.replace(Regex("[^\\d+]"), "")
        val m = Regex("^\\+(\\d{1,3})(\\d{3})(\\d{3})(\\d{3,4})$").matchEntire(cleaned)
        return if (m != null) "+${m.groupValues[1]} ${m.groupValues[2]} ${m.groupValues[3]} ${m.groupValues[4]}" else p
    }
}
