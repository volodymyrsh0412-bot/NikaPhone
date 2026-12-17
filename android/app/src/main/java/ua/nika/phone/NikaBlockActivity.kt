package ua.nika.phone

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast

/**
 * Version 6: «Caller ID and blocking». The first page lists the parts; every part opens on its own page
 * (the same screen with the extra «page», and «sim» for the parts of a SIM card).
 */
class NikaBlockActivity : Activity() {
  private lateinit var box: LinearLayout
  private var page = ""
  private var sim = 0

  private fun t(key: String, vararg a: Any): String = BT.t(this, key, *a)

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    page = intent.getStringExtra("page") ?: ""
    sim = intent.getIntExtra("sim", 0)
    title = t("bk_title")
    val scroll = ScrollView(this)
    scroll.fitsSystemWindows = true
    box = LinearLayout(this)
    box.orientation = LinearLayout.VERTICAL
    val pad = NikaPhone.dp(this, 12)
    box.setPadding(pad, pad, pad, pad)
    scroll.addView(box)
    setContentView(scroll)
  }

  override fun onResume() {
    super.onResume()
    build()
  }

  private fun build() {
    box.removeAllViews()
    when (page) {
      "sim" -> simPage()
      "common" -> commonPage()
      "black" -> listPage(NikaBlock.BLACK)
      "white" -> listPage(NikaBlock.WHITE)
      "cid" -> cidPage()
      "log" -> logPage()
      "fwd" -> fwdPage()
      "bar" -> barPage()
      "out" -> outPage()
      else -> mainPage()
    }
  }

  // ---- small helpers

  private fun heading(text: String) {
    val v = NikaPhone.makeLabel(this, text, 20f)
    v.setPadding(0, NikaPhone.dp(this, 14), 0, NikaPhone.dp(this, 4))
    if (Build.VERSION.SDK_INT >= 28) v.isAccessibilityHeading = true
    box.addView(v)
  }

  private fun label(text: String) {
    val v = NikaPhone.makeLabel(this, text, 17f)
    v.setPadding(0, NikaPhone.dp(this, 4), 0, NikaPhone.dp(this, 4))
    box.addView(v)
  }

  private fun button(text: String, r: Runnable) {
    box.addView(NikaPhone.makeButton(this, text, r))
  }

  private fun go(p: String, s: Int = 0) {
    startActivity(Intent(this, NikaBlockActivity::class.java).putExtra("page", p).putExtra("sim", s))
  }

  private fun check(text: String, key: String, def: Boolean, onChange: ((Boolean) -> Unit)? = null) {
    val cb = CheckBox(this)
    cb.text = text
    cb.textSize = 18f
    cb.isChecked = NikaBlock.b(this, key, def)
    cb.setOnCheckedChangeListener { _, on ->
      NikaBlock.setB(this, key, on)
      onChange?.invoke(on)
    }
    box.addView(cb)
  }

  /** A button «Title: value»; a press gives the list of the values. */
  private fun choice(title: String, key: String, def: Int, names: List<String>, values: List<Int>) {
    val cur = NikaBlock.i(this, key, def)
    var at = values.indexOf(cur)
    if (at < 0) at = 0
    button(title + ": " + names[at], Runnable {
      AlertDialog.Builder(this)
        .setTitle(title)
        .setSingleChoiceItems(names.toTypedArray(), at) { d, w ->
          NikaBlock.setI(this, key, values[w])
          d.dismiss()
          build()
        }
        .setNegativeButton(t("bk_cancel"), null)
        .show()
    })
  }

  private fun input(title: String, type: Int, start: String, done: (String) -> Unit) {
    val f = EditText(this)
    f.inputType = type
    f.setText(start)
    f.hint = title
    AlertDialog.Builder(this)
      .setTitle(title)
      .setView(f)
      .setPositiveButton(t("bk_save")) { _, _ -> done(f.text.toString().trim()) }
      .setNegativeButton(t("bk_cancel"), null)
      .show()
  }

  private fun toast(s: String) = Toast.makeText(this, s, Toast.LENGTH_LONG).show()

  // ---- pages

  private fun mainPage() {
    title = t("bk_title")
    heading(t("bk_title"))
    when {
      NikaPhone.isDefault(this) -> label(t("bk_status_def"))
      roleHeld() -> label(t("bk_status_role"))
      else -> {
        label(t("bk_need_default"))
        button(t("bk_make_default"), Runnable { NikaPhone.requestDefault(this, 51) })
        if (Build.VERSION.SDK_INT >= 29) button(t("bk_role"), Runnable { requestRole() })
      }
    }
    check(t("bk_on"), "bk_on", true)
    for (n in 0 until NikaBlock.simCount(this)) {
      button(t("bk_sim_block", NikaBlock.simName(this, n)), Runnable { go("sim", n) })
    }
    button(t("bk_common"), Runnable { go("common") })
    button(t("bk_black", NikaBlock.list(this, NikaBlock.BLACK).size), Runnable { go("black") })
    button(t("bk_white", NikaBlock.list(this, NikaBlock.WHITE).size), Runnable { go("white") })
    button(t("bk_cid"), Runnable { go("cid") })
    button(t("bk_log", NikaBlock.logLines(this).size), Runnable { go("log") })
    for (n in 0 until NikaBlock.simCount(this)) {
      button(t("bk_fwd", NikaBlock.simName(this, n)), Runnable { go("fwd", n) })
    }
    for (n in 0 until NikaBlock.simCount(this)) {
      button(t("bk_bar", NikaBlock.simName(this, n)), Runnable { go("bar", n) })
    }
    button(t("bk_out"), Runnable { go("out") })
  }

  private fun roleHeld(): Boolean {
    if (Build.VERSION.SDK_INT < 29) return false
    return try {
      val rm = getSystemService(android.app.role.RoleManager::class.java)
      rm != null && rm.isRoleHeld(android.app.role.RoleManager.ROLE_CALL_SCREENING)
    } catch (e: Throwable) {
      false
    }
  }

  private fun requestRole() {
    if (Build.VERSION.SDK_INT < 29) return
    try {
      val rm = getSystemService(android.app.role.RoleManager::class.java)
      if (rm != null && rm.isRoleAvailable(android.app.role.RoleManager.ROLE_CALL_SCREENING)) {
        startActivityForResult(rm.createRequestRoleIntent(android.app.role.RoleManager.ROLE_CALL_SCREENING), 52)
      }
    } catch (e: Throwable) {
      toast(getString(R.string.nika_ph_failed))
    }
  }

  private fun simPage() {
    val name = NikaBlock.simName(this, sim)
    title = t("bk_sim_block", name)
    heading(t("bk_sim_block", name))
    choice(t("bk_hidden"), "bk_hidden_" + sim, NikaBlock.H_ALLOW, listOf(t("bk_h0"), t("bk_h1")), listOf(NikaBlock.H_ALLOW, NikaBlock.H_BLOCK))
    choice(
      t("bk_unknown"), "bk_unknown_" + sim, NikaBlock.U_ALLOW,
      listOf(t("bk_u0"), t("bk_u1"), t("bk_u2"), t("bk_u3"), t("bk_u4")),
      listOf(NikaBlock.U_ALLOW, NikaBlock.U_BLOCK, NikaBlock.U_AFTER_REJECT, NikaBlock.U_REPEAT, NikaBlock.U_MARK),
    )
    val cb = CheckBox(this)
    cb.text = t("bk_all")
    cb.textSize = 18f
    cb.isChecked = NikaBlock.blockAll(this, sim)
    cb.setOnCheckedChangeListener { v, on ->
      if (!on) {
        NikaBlock.setB(this, "bk_all_" + sim, false)
      } else if (!NikaBlock.blockAll(this, sim)) {
        AlertDialog.Builder(this)
          .setMessage(t("bk_all_warn", name))
          .setPositiveButton(t("bk_turn_on")) { _, _ -> NikaBlock.setB(this, "bk_all_" + sim, true) }
          .setNegativeButton(t("bk_cancel"), null)
          .setOnDismissListener {
            if (v.isChecked != NikaBlock.blockAll(this, sim)) {
              v.isChecked = NikaBlock.blockAll(this, sim)
            }
          }
          .show()
      }
    }
    box.addView(cb)
    button(t("bk_common"), Runnable { go("common") })
  }

  private fun commonPage() {
    title = t("bk_common")
    heading(t("bk_common"))
    check(t("bk_ask"), "bk_ask", true)
    choice(t("bk_window"), "bk_window", 24, listOf(t("bk_w1"), t("bk_w24"), t("bk_w0")), listOf(1, 24, 0))
    check(t("bk_urgent"), "bk_urgent", true)
    check(t("bk_silent"), "bk_silent", false)
    check(t("bk_calllog"), "bk_calllog", true)
    check(t("bk_notify"), "bk_notify", true)
    heading(t("bk_r_night"))
    check(t("bk_night"), "bk_night", false)
    val tt = InputType.TYPE_CLASS_DATETIME or InputType.TYPE_DATETIME_VARIATION_TIME
    button(t("bk_from") + ": " + NikaBlock.s(this, "bk_night_from", "22:00"), Runnable {
      input(t("bk_from"), tt, NikaBlock.s(this, "bk_night_from", "22:00")) { v -> NikaBlock.setS(this, "bk_night_from", v); build() }
    })
    button(t("bk_to") + ": " + NikaBlock.s(this, "bk_night_to", "07:00"), Runnable {
      input(t("bk_to"), tt, NikaBlock.s(this, "bk_night_to", "07:00")) { v -> NikaBlock.setS(this, "bk_night_to", v); build() }
    })
  }

  private fun listPage(name: String) {
    val black = name == NikaBlock.BLACK
    val list = NikaBlock.list(this, name)
    title = t(if (black) "bk_black" else "bk_white", list.size)
    heading(title.toString())
    val add: (String, Boolean) -> Unit = { raw, prefix ->
      val e = if (black) NikaBlock.addBlack(this, raw, prefix) else NikaBlock.addWhite(this, raw, prefix)
      if (e.isNotEmpty()) toast(t("bk_added", NikaBlock.entryText(this, e)))
      build()
    }
    button(t("bk_add_num"), Runnable { input(t("bk_number"), InputType.TYPE_CLASS_PHONE, "") { v -> if (v.isNotEmpty()) add(v, false) } })
    button(t("bk_add_prefix"), Runnable { input(t("bk_number"), InputType.TYPE_CLASS_PHONE, "") { v -> if (v.isNotEmpty()) add(v, true) } })
    button(t("bk_from_log"), Runnable { fromRecents { n -> add(n, false) } })
    if (!black) button(t("bk_from_contacts"), Runnable { fromContacts { n -> add(n, false) } })
    if (black) {
      check(t("bk_sms"), "bk_sms", false) { on ->
        if (!NikaBlock.setSms(this, on) && on) toast(t("bk_sys_fail"))
      }
      label(t("bk_sms_note"))
      button(t("bk_sys_open"), Runnable { NikaBlock.openSystemList(this) })
    }
    heading(title.toString())
    if (list.isEmpty()) label(t("bk_empty")) else label(t("bk_tap_remove"))
    for (e in list) {
      val text = NikaBlock.entryText(this, e)
      button(text, Runnable {
        AlertDialog.Builder(this)
          .setMessage(t("bk_remove_q", text))
          .setPositiveButton(t("bk_remove")) { _, _ ->
            if (black) NikaBlock.removeBlack(this, e) else NikaBlock.removeWhite(this, e)
            build()
          }
          .setNegativeButton(t("bk_cancel"), null)
          .show()
      })
    }
  }

  private fun fromRecents(done: (String) -> Unit) {
    val items = NikaCallLog.load(this, null)
    if (items == null) {
      toast(getString(R.string.nika_ph_no_perm))
      return
    }
    val numbers = ArrayList<String>()
    val texts = ArrayList<String>()
    for (x in items) {
      val n = NikaBlock.normalize(x.number)
      if (n.isEmpty() || numbers.contains(n)) continue
      numbers.add(n)
      texts.add(NikaCallLog.describe(this, x))
      if (numbers.size >= 60) break
    }
    if (numbers.isEmpty()) {
      toast(t("bk_empty"))
      return
    }
    AlertDialog.Builder(this)
      .setTitle(t("bk_from_log"))
      .setItems(texts.toTypedArray()) { _, w -> done(numbers[w]) }
      .setNegativeButton(t("bk_cancel"), null)
      .show()
  }

  private fun fromContacts(done: (String) -> Unit) {
    val list = NikaContacts.load(this)
    if (list == null || list.isEmpty()) {
      toast(getString(R.string.nika_ph_no_perm))
      return
    }
    val names = ArrayList<String>()
    for (c in list) names.add(c.name)
    AlertDialog.Builder(this)
      .setTitle(t("bk_from_contacts"))
      .setItems(names.toTypedArray()) { _, w ->
        val c = list[w]
        if (c.numbers.size == 1) {
          done(c.numbers[0])
        } else if (c.numbers.size > 1) {
          AlertDialog.Builder(this)
            .setTitle(c.name)
            .setItems(c.numbers.toTypedArray()) { _, w2 -> done(c.numbers[w2]) }
            .show()
        }
      }
      .setNegativeButton(t("bk_cancel"), null)
      .show()
  }

  private fun cidPage() {
    title = t("bk_cid")
    heading(t("bk_cid"))
    check(t("bk_cid_on"), "bk_cid", true)
    label(t("bk_cid_note"))
    val tags = NikaBlock.tags(this)
    heading(t("bk_tags", tags.size))
    button(t("bk_add_tag"), Runnable {
      input(t("bk_number"), InputType.TYPE_CLASS_PHONE, "") { n ->
        if (n.isNotEmpty()) input(t("bk_tag"), InputType.TYPE_CLASS_TEXT, "") { l -> NikaBlock.setTag(this, n, l); build() }
      }
    })
    button(t("bk_from_log"), Runnable {
      fromRecents { n -> input(t("bk_tag"), InputType.TYPE_CLASS_TEXT, NikaBlock.tagOf(this, n)) { l -> NikaBlock.setTag(this, n, l); build() } }
    })
    if (tags.isNotEmpty()) label(t("bk_tap_remove"))
    for (tg in tags) {
      val text = tg.first + ", " + tg.second
      button(text, Runnable {
        AlertDialog.Builder(this)
          .setMessage(t("bk_remove_q", text))
          .setPositiveButton(t("bk_remove")) { _, _ -> NikaBlock.setTag(this, tg.first, ""); build() }
          .setNegativeButton(t("bk_cancel"), null)
          .show()
      })
    }
  }

  private fun logPage() {
    val lines = NikaBlock.logLines(this)
    title = t("bk_log", lines.size)
    heading(title.toString())
    if (lines.isEmpty()) {
      label(t("bk_empty"))
      return
    }
    button(t("bk_log_clear"), Runnable { NikaBlock.clearLog(this); build() })
    for (l in lines) label(l)
  }

  // ---- forwarding

  private fun fwdPage() {
    val name = NikaBlock.simName(this, sim)
    title = t("bk_fwd", name)
    heading(t("bk_fwd", name))
    label(t("bk_fwd_note"))
    fwdItem("bk_f21", "21")
    fwdItem("bk_f67", "67")
    fwdItem("bk_f61", "61")
    fwdItem("bk_f62", "62")
    fwdItem("bk_f004", "004")
    button(t("bk_f_cancel_all"), Runnable { NikaBlock.sendCode(this, "##002#", sim) })
  }

  private fun fwdItem(key: String, code: String) {
    button(t(key), Runnable {
      val names = arrayOf(t("bk_turn_on"), t("bk_turn_off"), t("bk_check"))
      AlertDialog.Builder(this)
        .setTitle(t(key))
        .setItems(names) { _, w ->
          when (w) {
            0 -> askForward(code)
            1 -> NikaBlock.sendCode(this, "##" + code + "#", sim)
            else -> NikaBlock.sendCode(this, "*#" + (if (code == "004") "61" else code) + "#", sim)
          }
        }
        .setNegativeButton(t("bk_cancel"), null)
        .show()
    })
  }

  private fun askForward(code: String) {
    val last = NikaBlock.s(this, "bk_fwd_last", "")
    input(t("bk_fwd_to"), InputType.TYPE_CLASS_PHONE, last) { raw ->
      val num = raw.filter { it.isDigit() || it == '+' }
      if (num.isEmpty()) return@input
      NikaBlock.setS(this, "bk_fwd_last", num)
      if (code == "61" || code == "004") {
        val secs = intArrayOf(5, 10, 15, 20, 25, 30)
        val names = Array(secs.size) { t("bk_sec_n", secs[it]) }
        AlertDialog.Builder(this)
          .setTitle(t("bk_secs"))
          .setItems(names) { _, w -> NikaBlock.sendCode(this, "**" + code + "*" + num + "**" + secs[w] + "#", sim) }
          .setNegativeButton(t("bk_cancel"), null)
          .show()
      } else {
        NikaBlock.sendCode(this, "**" + code + "*" + num + "#", sim)
      }
    }
  }

  // ---- barring by the operator

  private fun barPage() {
    val name = NikaBlock.simName(this, sim)
    title = t("bk_bar", name)
    heading(t("bk_bar", name))
    label(t("bk_bar_note"))
    val pwKey = "bk_bar_pw_" + sim
    button(t("bk_pw") + ": " + NikaBlock.s(this, pwKey, "0000"), Runnable {
      input(t("bk_pw"), InputType.TYPE_CLASS_NUMBER, NikaBlock.s(this, pwKey, "0000")) { v ->
        if (v.isNotEmpty()) NikaBlock.setS(this, pwKey, v)
        build()
      }
    })
    barItem("bk_b33", "33")
    barItem("bk_b331", "331")
    barItem("bk_b35", "35")
    barItem("bk_b351", "351")
    button(t("bk_b330"), Runnable { NikaBlock.sendCode(this, "#330*" + NikaBlock.s(this, pwKey, "0000") + "#", sim) })
    button(t("bk_b_pw_change"), Runnable {
      input(t("bk_old_pw"), InputType.TYPE_CLASS_NUMBER, NikaBlock.s(this, pwKey, "0000")) { old ->
        input(t("bk_new_pw"), InputType.TYPE_CLASS_NUMBER, "") { neu ->
          if (old.isNotEmpty() && neu.length == 4) {
            NikaBlock.sendCode(this, "**03*330*" + old + "*" + neu + "*" + neu + "#", sim)
            NikaBlock.setS(this, pwKey, neu)
            build()
          }
        }
      }
    })
  }

  private fun barItem(key: String, code: String) {
    button(t(key), Runnable {
      val pw = NikaBlock.s(this, "bk_bar_pw_" + sim, "0000")
      val names = arrayOf(t("bk_turn_on"), t("bk_turn_off"), t("bk_check"))
      AlertDialog.Builder(this)
        .setTitle(t(key))
        .setItems(names) { _, w ->
          when (w) {
            0 -> NikaBlock.sendCode(this, "**" + code + "*" + pw + "#", sim)
            1 -> NikaBlock.sendCode(this, "#" + code + "*" + pw + "#", sim)
            else -> NikaBlock.sendCode(this, "*#" + code + "#", sim)
          }
        }
        .setNegativeButton(t("bk_cancel"), null)
        .show()
    })
  }

  // ---- outgoing restriction in this app

  private fun outPage() {
    title = t("bk_out")
    heading(t("bk_out"))
    label(t("bk_out_note"))
    val cb = CheckBox(this)
    cb.text = t("bk_out_on")
    cb.textSize = 18f
    cb.isChecked = NikaBlock.b(this, "bk_out_only", false)
    cb.setOnCheckedChangeListener { v, on ->
      val pin = NikaBlock.s(this, "bk_pin", "")
      if (on || pin.isEmpty()) {
        NikaBlock.setB(this, "bk_out_only", on)
      } else {
        // turning it off needs the PIN
        input(t("bk_pin_ask"), InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD, "") { typed ->
          if (typed == pin) NikaBlock.setB(this, "bk_out_only", false) else toast(t("bk_pin_wrong"))
          build()
        }
        v.isChecked = true
      }
    }
    box.addView(cb)
    val pin = NikaBlock.s(this, "bk_pin", "")
    button(t("bk_pin_set") + (if (pin.isEmpty()) "" else ": ****"), Runnable {
      val change: () -> Unit = {
        input(t("bk_pin_set"), InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD, "") { v ->
          NikaBlock.setS(this, "bk_pin", v)
          build()
        }
      }
      if (pin.isEmpty()) {
        change()
      } else {
        input(t("bk_pin_ask"), InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_VARIATION_PASSWORD, "") { typed ->
          if (typed == pin) change() else toast(t("bk_pin_wrong"))
        }
      }
    })
    button(t("bk_white", NikaBlock.list(this, NikaBlock.WHITE).size), Runnable { go("white") })
  }
}
