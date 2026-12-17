package ua.nika.phone

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.os.Build
import android.provider.BlockedNumberContract
import android.telecom.Call
import android.telecom.CallScreeningService
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.widget.Toast
import java.util.Calendar
import java.util.Locale

/**
 * Version 6: the caller ID and the blocking.
 * For every SIM card: hidden numbers (allow / block), unknown numbers (allow / block at once / block after the first
 * reject / let the first ring and block repeats / only say who calls), and «block all except the white list».
 * Common: black list (numbers and starts of numbers), white list, night mode, a repeat call within 3 minutes passes,
 * reject or ring silently, call log, notification, a log of the blocked calls. SMS: through the system blocked list
 * of Android (both SIM cards together). Caller ID without the internet: operator by the code, country, own labels.
 */
object NikaBlock {
  const val H_ALLOW = 0
  const val H_BLOCK = 1

  const val U_ALLOW = 0
  const val U_BLOCK = 1
  const val U_AFTER_REJECT = 2
  const val U_REPEAT = 3
  const val U_MARK = 4

  const val BLACK = "bk_black"
  const val WHITE = "bk_white"
  private const val TAGS = "bk_tags"
  private const val SEEN = "bk_seen"
  private const val TRIES = "bk_tries"
  private const val SYS = "bk_sys"
  private const val LOG = "bk_log"
  private const val CH = "nika_block"
  const val ASK_NOTE = 7120
  private const val BLOCK_NOTE = 7121

  private fun p(c: Context): SharedPreferences = NikaPhone.prefs(c)

  @JvmStatic fun b(c: Context, key: String, def: Boolean): Boolean = p(c).getBoolean(key, def)

  @JvmStatic fun setB(c: Context, key: String, v: Boolean) = p(c).edit().putBoolean(key, v).apply()

  @JvmStatic fun i(c: Context, key: String, def: Int): Int = p(c).getInt(key, def)

  @JvmStatic fun setI(c: Context, key: String, v: Int) = p(c).edit().putInt(key, v).apply()

  @JvmStatic fun s(c: Context, key: String, def: String): String = p(c).getString(key, def) ?: def

  @JvmStatic fun setS(c: Context, key: String, v: String) = p(c).edit().putString(key, v).apply()

  // ---- SIM cards

  @JvmStatic
  fun simIndex(c: Context, h: PhoneAccountHandle?): Int {
    if (h == null) return 0
    val list = NikaPhone.accounts(c)
    val k = NikaPhone.handleKey(h)
    for (n in list.indices) if (NikaPhone.handleKey(list[n]) == k) return n
    return 0
  }

  @JvmStatic fun simCount(c: Context): Int = Math.max(1, NikaPhone.accounts(c).size)

  @JvmStatic
  fun simName(c: Context, n: Int): String {
    val list = NikaPhone.accounts(c)
    return if (n < list.size) NikaPhone.accountLabel(c, n, list[n]) else "SIM " + (n + 1)
  }

  @JvmStatic fun hiddenMode(c: Context, sim: Int): Int = i(c, "bk_hidden_" + sim, H_ALLOW)

  @JvmStatic fun unknownMode(c: Context, sim: Int): Int = i(c, "bk_unknown_" + sim, U_ALLOW)

  @JvmStatic fun blockAll(c: Context, sim: Int): Boolean = b(c, "bk_all_" + sim, false)

  // ---- numbers

  /** +380… for Ukrainian numbers written as 0…, 380…, 00380…; digits and a leading + only. */
  @JvmStatic
  fun normalize(raw: String?): String {
    if (raw == null) return ""
    val sb = StringBuilder()
    for (ch in raw.trim()) {
      if (ch.isDigit()) sb.append(ch) else if (ch == '+' && sb.isEmpty()) sb.append(ch)
    }
    var n = sb.toString()
    if (n.startsWith("00")) n = "+" + n.substring(2)
    if (!n.startsWith("+")) {
      if (n.length == 10 && n.startsWith("0")) n = "+38" + n
      else if (n.length == 12 && n.startsWith("380")) n = "+" + n
    }
    return n
  }

  /** The start of a number for a list: 0… becomes +380…; «*» marks a start. */
  @JvmStatic
  fun normalizePrefix(raw: String): String {
    val sb = StringBuilder()
    for (ch in raw.trim()) {
      if (ch.isDigit()) sb.append(ch) else if (ch == '+' && sb.isEmpty()) sb.append(ch)
    }
    var n = sb.toString()
    if (n.startsWith("00")) n = "+" + n.substring(2)
    if (n.startsWith("0")) n = "+38" + n
    return n
  }

  @JvmStatic fun isPrefix(entry: String): Boolean = entry.endsWith("*")

  @JvmStatic
  fun entryMatches(entry: String, num: String): Boolean {
    if (num.isEmpty()) return false
    if (isPrefix(entry)) {
      val pre = entry.substring(0, entry.length - 1)
      if (pre.isEmpty()) return false
      return num.startsWith(pre) || num.removePrefix("+").startsWith(pre.removePrefix("+"))
    }
    return entry == num
  }

  @JvmStatic
  fun list(c: Context, name: String): List<String> {
    val set = p(c).getStringSet(name, null) ?: return ArrayList()
    return set.toList().sorted()
  }

  private fun addRaw(c: Context, name: String, entry: String) {
    val set = HashSet(p(c).getStringSet(name, null) ?: HashSet<String>())
    set.add(entry)
    p(c).edit().putStringSet(name, set).apply()
  }

  private fun removeRaw(c: Context, name: String, entry: String) {
    val set = HashSet(p(c).getStringSet(name, null) ?: HashSet<String>())
    set.remove(entry)
    p(c).edit().putStringSet(name, set).apply()
  }

  @JvmStatic
  fun inList(c: Context, name: String, raw: String?): Boolean {
    val num = normalize(raw)
    if (num.isEmpty()) return false
    for (e in list(c, name)) if (entryMatches(e, num)) return true
    return false
  }

  @JvmStatic fun blacklisted(c: Context, raw: String?): Boolean = inList(c, BLACK, raw)

  @JvmStatic fun whitelisted(c: Context, raw: String?): Boolean = inList(c, WHITE, raw)

  /** Adds a number (or a start of a number when prefix is true) to the black list; also to the system list for SMS. */
  @JvmStatic
  fun addBlack(c: Context, raw: String, prefix: Boolean): String {
    val e = if (prefix) normalizePrefix(raw) + "*" else normalize(raw)
    if (e.isEmpty() || e == "*") return ""
    addRaw(c, BLACK, e)
    removeRaw(c, WHITE, e)
    if (!prefix && b(c, "bk_sms", false)) systemBlock(c, e)
    return e
  }

  @JvmStatic
  fun removeBlack(c: Context, entry: String) {
    removeRaw(c, BLACK, entry)
    // the number may be written in the list in another way: remove what matches
    if (!isPrefix(entry)) {
      for (e in list(c, BLACK)) if (e == normalize(entry)) removeRaw(c, BLACK, e)
      systemUnblock(c, normalize(entry))
    }
  }

  @JvmStatic
  fun addWhite(c: Context, raw: String, prefix: Boolean): String {
    val e = if (prefix) normalizePrefix(raw) + "*" else normalize(raw)
    if (e.isEmpty() || e == "*") return ""
    addRaw(c, WHITE, e)
    if (!prefix) removeBlack(c, e)
    return e
  }

  @JvmStatic fun removeWhite(c: Context, entry: String) = removeRaw(c, WHITE, entry)

  /** The text of a list item: a number or «all numbers starting with …». */
  @JvmStatic
  fun entryText(c: Context, e: String): String {
    if (isPrefix(e)) return BT.t(c, "bk_prefix_item", e.substring(0, e.length - 1))
    val name = NikaPhone.lookupName(c, e)
    val tag = tagOf(c, e)
    val sb = StringBuilder(e)
    if (!name.isNullOrEmpty()) sb.append(", ").append(name)
    if (tag.isNotEmpty()) sb.append(", ").append(tag)
    return sb.toString()
  }

  // ---- the system list (blocks calls and SMS for both SIM cards)

  @JvmStatic
  fun systemBlock(c: Context, num: String): Boolean {
    try {
      if (!BlockedNumberContract.canCurrentUserBlockNumbers(c)) return false
      if (BlockedNumberContract.isBlocked(c, num)) {
        addRaw(c, SYS, num)
        return true
      }
      val v = ContentValues()
      v.put(BlockedNumberContract.BlockedNumbers.COLUMN_ORIGINAL_NUMBER, num)
      c.contentResolver.insert(BlockedNumberContract.BlockedNumbers.CONTENT_URI, v)
      addRaw(c, SYS, num)
      return true
    } catch (e: Throwable) {
      NikaCrash.note(c, "systemBlock", e)
      return false
    }
  }

  @JvmStatic
  fun systemUnblock(c: Context, num: String) {
    if (!list(c, SYS).contains(num)) return
    try {
      BlockedNumberContract.unblock(c, num)
    } catch (e: Throwable) {
      NikaCrash.note(c, "systemUnblock", e)
    }
    removeRaw(c, SYS, num)
  }

  /** The SMS switch: copies the black list to the system list, or takes back what this app put there. */
  @JvmStatic
  fun setSms(c: Context, on: Boolean): Boolean {
    setB(c, "bk_sms", on)
    var ok = true
    if (on) {
      for (e in list(c, BLACK)) if (!isPrefix(e)) ok = systemBlock(c, e) && ok
    } else {
      for (e in list(c, SYS)) systemUnblock(c, e)
    }
    return ok
  }

  @JvmStatic
  fun openSystemList(c: Context) {
    try {
      val tm = c.getSystemService(Context.TELECOM_SERVICE) as TelecomManager
      c.startActivity(tm.createManageBlockedNumbersIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: Throwable) {
      Toast.makeText(c, BT.t(c, "bk_sys_fail"), Toast.LENGTH_LONG).show()
    }
  }

  // ---- labels and caller ID

  @JvmStatic
  fun tags(c: Context): List<Pair<String, String>> {
    val out = ArrayList<Pair<String, String>>()
    for (e in list(c, TAGS)) {
      val at = e.indexOf('|')
      if (at > 0) out.add(Pair(e.substring(0, at), e.substring(at + 1)))
    }
    return out
  }

  @JvmStatic
  fun tagOf(c: Context, raw: String?): String {
    val n = normalize(raw)
    if (n.isEmpty()) return ""
    for (t in tags(c)) if (t.first == n) return t.second
    return ""
  }

  @JvmStatic
  fun setTag(c: Context, raw: String, label: String) {
    val n = normalize(raw)
    if (n.isEmpty()) return
    for (e in list(c, TAGS)) if (e.startsWith(n + "|")) removeRaw(c, TAGS, e)
    if (label.trim().isNotEmpty()) addRaw(c, TAGS, n + "|" + label.trim().replace("|", " "))
  }

  private val KYIVSTAR = arrayOf("67", "68", "96", "97", "98", "77")
  private val VODAFONE = arrayOf("50", "66", "95", "99", "75")
  private val LIFECELL = arrayOf("63", "73", "93")

  /** Calling codes (longest first) and their countries. */
  private val COUNTRIES =
    arrayOf(
      "380:UA", "375:BY", "373:MD", "374:AM", "370:LT", "371:LV", "372:EE", "358:FI", "359:BG", "351:PT", "381:RS",
      "385:HR", "386:SI", "387:BA", "420:CZ", "421:SK", "971:AE", "972:IL", "994:AZ", "995:GE", "996:KG", "998:UZ",
      "992:TJ", "993:TM", "353:IE", "352:LU", "356:MT", "357:CY", "48:PL", "49:DE", "40:RO", "36:HU", "39:IT",
      "34:ES", "33:FR", "44:GB", "43:AT", "41:CH", "31:NL", "32:BE", "45:DK", "46:SE", "47:NO", "30:GR", "90:TR",
      "86:CN", "91:IN", "81:JP", "82:KR", "55:BR", "52:MX", "61:AU", "20:EG", "1:US", "7:RU",
    )

  /** «Kyivstar», «Ukrainian landline», «foreign number, Poland» … or "" when nothing is known. */
  @JvmStatic
  fun operatorInfo(c: Context, raw: String?): String {
    val n = normalize(raw)
    if (!n.startsWith("+")) return ""
    if (n.startsWith("+380") && n.length == 13) {
      val code = n.substring(4, 6)
      if (KYIVSTAR.contains(code)) return BT.t(c, "bk_kyivstar")
      if (VODAFONE.contains(code)) return BT.t(c, "bk_vodafone")
      if (LIFECELL.contains(code)) return BT.t(c, "bk_lifecell")
      if (n.startsWith("+380800")) return BT.t(c, "bk_freeline")
      if (n.startsWith("+38044")) return BT.t(c, "bk_kyiv")
      if (code.startsWith("9") || code.startsWith("6") || code.startsWith("7") || code == "50") return BT.t(c, "bk_ua_mobile")
      return BT.t(c, "bk_landline")
    }
    val digits = n.substring(1)
    for (row in COUNTRIES) {
      val at = row.indexOf(':')
      val code = row.substring(0, at)
      if (digits.startsWith(code)) {
        val iso = row.substring(at + 1)
        if (iso == "UA") return ""
        val lang = arrayOf("uk", "en", "ru", "be", "pl")[BT.lang(c)]
        val name = Locale("", iso).getDisplayCountry(Locale(lang))
        return BT.t(c, "bk_foreign", if (name.isNullOrEmpty()) "+" + code else name)
      }
    }
    return ""
  }

  /** What the call screen adds after the number of a person who is not in the contacts. */
  @JvmStatic
  fun describe(c: Context, raw: String?): String {
    val parts = ArrayList<String>()
    val tag = tagOf(c, raw)
    if (tag.isNotEmpty()) parts.add(tag)
    if (b(c, "bk_cid", true)) {
      val op = operatorInfo(c, raw)
      if (op.isNotEmpty()) parts.add(op)
    }
    return parts.joinToString(", ")
  }

  // ---- the decision

  private fun nowMin(): Int {
    val cal = Calendar.getInstance()
    return cal.get(Calendar.HOUR_OF_DAY) * 60 + cal.get(Calendar.MINUTE)
  }

  private fun parseTime(s: String, def: Int): Int {
    try {
      val f = s.trim().replace('.', ':').split(":")
      val h = f[0].trim().toInt()
      val m = if (f.size > 1) f[1].trim().toInt() else 0
      if (h in 0..23 && m in 0..59) return h * 60 + m
    } catch (e: Throwable) {
      // the default time
    }
    return def
  }

  @JvmStatic
  fun nightNow(c: Context): Boolean {
    if (!b(c, "bk_night", false)) return false
    val from = parseTime(s(c, "bk_night_from", "22:00"), 22 * 60)
    val to = parseTime(s(c, "bk_night_to", "07:00"), 7 * 60)
    val now = nowMin()
    return if (from <= to) now in from until to else (now >= from || now < to)
  }

  /** Entries «number|time»: keeps only those younger than maxAge (0: all). */
  private fun stamps(c: Context, name: String, maxAge: Long): HashMap<String, Long> {
    val out = HashMap<String, Long>()
    val now = System.currentTimeMillis()
    for (e in list(c, name)) {
      val at = e.lastIndexOf('|')
      if (at <= 0) continue
      val t = e.substring(at + 1).toLongOrNull() ?: continue
      if (maxAge > 0 && now - t > maxAge) continue
      out[e.substring(0, at)] = t
    }
    return out
  }

  private fun saveStamps(c: Context, name: String, m: Map<String, Long>) {
    val set = HashSet<String>()
    for ((k, v) in m) set.add(k + "|" + v)
    p(c).edit().putStringSet(name, set).apply()
  }

  /** True when the same number called within the last 3 minutes (and «let urgent calls ring» is on). */
  private fun urgent(c: Context, num: String, tries: HashMap<String, Long>): Boolean {
    if (!b(c, "bk_urgent", true) || num.isEmpty()) return false
    val t = tries[num] ?: return false
    return System.currentTimeMillis() - t <= 3 * 60_000L
  }

  /** The reason to block the call (a key of a text), or null to let it ring. */
  @JvmStatic
  fun decide(c: Context, raw: String?, hidden: Boolean, sim: Int): String? {
    if (!b(c, "bk_on", true)) return null
    val num = normalize(raw)
    if (hidden || num.isEmpty()) {
      if (blockAll(c, sim)) return "bk_r_all"
      if (nightNow(c)) return "bk_r_night"
      if (hiddenMode(c, sim) == H_BLOCK) return "bk_r_hidden"
      return null
    }
    if (whitelisted(c, num)) return null
    if (blacklisted(c, num)) return "bk_r_black"

    val tries = stamps(c, TRIES, 10 * 60_000L)
    val isUrgent = urgent(c, num, tries)
    tries[num] = System.currentTimeMillis()
    saveStamps(c, TRIES, tries)

    if (blockAll(c, sim)) return if (isUrgent) null else "bk_r_all"
    if (NikaPhone.lookupName(c, num) != null) return null
    if (nightNow(c)) return if (isUrgent) null else "bk_r_night"
    when (unknownMode(c, sim)) {
      U_BLOCK -> return if (isUrgent) null else "bk_r_unknown"
      U_REPEAT -> {
        val hours = i(c, "bk_window", 24)
        val seen = stamps(c, SEEN, if (hours <= 0) 0L else hours * 3_600_000L)
        if (seen.containsKey(num)) return "bk_r_repeat"
        seen[num] = System.currentTimeMillis()
        saveStamps(c, SEEN, seen)
        return null
      }
    }
    return null
  }

  /** The answer to the system: reject (with or without a record in the call log) or ring silently. */
  @JvmStatic
  fun response(c: Context): CallScreeningService.CallResponse {
    val r = CallScreeningService.CallResponse.Builder()
    if (b(c, "bk_silent", false) && Build.VERSION.SDK_INT >= 29) {
      r.setSilenceCall(true)
    } else {
      r.setDisallowCall(true)
      r.setRejectCall(true)
      r.setSkipCallLog(!b(c, "bk_calllog", true))
      r.setSkipNotification(true)
    }
    return r.build()
  }

  // ---- the log of the blocked calls

  @JvmStatic
  fun logLines(c: Context): List<String> {
    val t = s(c, LOG, "")
    return if (t.isEmpty()) ArrayList() else t.split("\n")
  }

  @JvmStatic fun clearLog(c: Context) = setS(c, LOG, "")

  @JvmStatic
  fun blocked(c: Context, raw: String?, sim: Int, reason: String) {
    try {
      val who = if (raw.isNullOrEmpty()) BT.t(c, "bk_hidden_name") else normalize(raw)
      val time = java.text.SimpleDateFormat("dd.MM HH:mm", Locale.getDefault()).format(java.util.Date())
      val line = time + ", " + who + ", " + simName(c, sim) + ", " + BT.t(c, reason)
      val old = logLines(c)
      val keep = ArrayList<String>()
      keep.add(line)
      for (x in old) if (keep.size < 200) keep.add(x)
      setS(c, LOG, keep.joinToString("\n"))
      if (b(c, "bk_notify", true)) note(c, BLOCK_NOTE, BT.t(c, "bk_notif_blocked", who), BT.t(c, reason), null)
    } catch (e: Throwable) {
      NikaCrash.note(c, "blocked", e)
    }
  }

  private fun channel(c: Context): NotificationManager {
    val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    if (Build.VERSION.SDK_INT >= 26) {
      val ch = NotificationChannel(CH, BT.t(c, "bk_ch_block"), NotificationManager.IMPORTANCE_DEFAULT)
      ch.setSound(null, null)
      ch.enableVibration(false)
      nm.createNotificationChannel(ch)
    }
    return nm
  }

  private fun note(c: Context, id: Int, title: String, text: String, number: String?) {
    try {
      val nm = channel(c)
      val open = PendingIntent.getActivity(
        c, id, Intent(c, NikaBlockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
      )
      val b = Notification.Builder(c, CH)
        .setSmallIcon(android.R.drawable.ic_menu_call)
        .setContentTitle(title)
        .setContentText(text)
        .setAutoCancel(true)
        .setContentIntent(open)
      if (number != null) {
        val yes = PendingIntent.getBroadcast(
          c, id + 1, Intent(c, NikaBlockReceiver::class.java).setAction(NikaBlockReceiver.BLOCK).putExtra("n", number),
          PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        b.addAction(android.R.drawable.ic_delete, BT.t(c, "bk_ask_yes"), yes)
      }
      nm.notify(id, b.build())
    } catch (e: Throwable) {
      NikaCrash.note(c, "block note", e)
    }
  }

  /** The person pressed «Reject»: «block after the first reject» for unknown numbers. */
  @JvmStatic
  fun onUserReject(c: Context, call: Call) {
    try {
      val raw = NikaInCallService.numberOf(call)
      val num = normalize(raw)
      if (num.isEmpty() || !b(c, "bk_on", true)) return
      if (NikaPhone.lookupName(c, num) != null || whitelisted(c, num) || blacklisted(c, num)) return
      val sim = simIndex(c, call.details.accountHandle)
      if (unknownMode(c, sim) != U_AFTER_REJECT) return
      if (b(c, "bk_ask", true)) {
        note(c, ASK_NOTE, BT.t(c, "bk_ask_title", num), BT.t(c, "bk_ask_text"), num)
      } else {
        addBlack(c, num, false)
        Toast.makeText(c, BT.t(c, "bk_blocked_now", num), Toast.LENGTH_LONG).show()
      }
    } catch (e: Throwable) {
      NikaCrash.note(c, "onUserReject", e)
    }
  }

  // ---- outgoing restriction in this app

  @JvmStatic
  fun outgoingDenied(c: Context, number: String): Boolean {
    if (!b(c, "bk_out_only", false)) return false
    val t = number.trim()
    if (t.startsWith("*") || t.startsWith("#")) return false
    val digits = t.filter { it.isDigit() }
    if (digits.length <= 3) return false
    return !(whitelisted(c, t) || NikaPhone.lookupName(c, t) != null)
  }

  // ---- forwarding and barring: operator codes through the chosen SIM card

  @JvmStatic
  fun sendCode(c: Context, code: String, sim: Int) {
    val list = NikaPhone.accounts(c)
    val h = if (sim < list.size) list[sim] else null
    Toast.makeText(c, BT.t(c, "bk_sending", code, simName(c, sim)), Toast.LENGTH_SHORT).show()
    if (!NikaPhone.placeCall(c, code, h)) Toast.makeText(c, R.string.nika_ph_failed, Toast.LENGTH_LONG).show()
  }
}

/** Version 6: the system asks this service about every incoming call before it rings. */
class NikaScreening : CallScreeningService() {
  override fun onScreenCall(details: Call.Details) {
    var answer = CallScreeningService.CallResponse.Builder().build()
    try {
      val incoming = Build.VERSION.SDK_INT < 29 || details.callDirection == Call.Details.DIRECTION_INCOMING
      if (incoming) {
        val number = details.handle?.schemeSpecificPart ?: ""
        var hidden = number.isEmpty()
        if (Build.VERSION.SDK_INT >= 30) {
          val pr = details.handlePresentation
          if (pr == TelecomManager.PRESENTATION_RESTRICTED || pr == TelecomManager.PRESENTATION_UNKNOWN) hidden = true
        }
        val sim = NikaBlock.simIndex(this, details.accountHandle)
        val why = NikaBlock.decide(this, number, hidden, sim)
        if (why != null) {
          answer = NikaBlock.response(this)
          NikaBlock.blocked(this, if (hidden) "" else number, sim, why)
        }
      }
    } catch (e: Throwable) {
      NikaCrash.note(this, "screening", e)
    }
    respondToCall(details, answer)
  }
}

/** Version 6: the button «Block» in the notification after a reject. */
class NikaBlockReceiver : BroadcastReceiver() {
  companion object {
    const val BLOCK = "ua.nika.phone.BLOCK_NUMBER"
  }

  override fun onReceive(c: Context, i: Intent) {
    if (i.action != BLOCK) return
    val n = i.getStringExtra("n") ?: return
    NikaBlock.addBlack(c, n, false)
    try {
      (c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(NikaBlock.ASK_NOTE)
    } catch (e: Throwable) {
      // skip
    }
    Toast.makeText(c, BT.t(c, "bk_blocked_now", n), Toast.LENGTH_LONG).show()
  }
}
