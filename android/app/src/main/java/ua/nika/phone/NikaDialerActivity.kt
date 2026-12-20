/*
 * Copyright 2026 Nika contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License"); you may not
 * use this file except in compliance with the License. You may obtain a copy of
 * the License at
 *
 * http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS, WITHOUT
 * WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied. See the
 * License for the specific language governing permissions and limitations under
 * the License.
 */
package ua.nika.phone

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.telecom.PhoneAccountHandle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.view.KeyEvent
import android.view.View
import android.widget.AdapterView
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast

/**
 * Nika phone: the main screen. At the top: the menu (three dots) and the title. Then three tabs: "Dial", "Recent", "Contacts".
 * One press on a row offers the call; a long press (double tap and hold) opens the menu of the row.
 */
class NikaDialerActivity : Activity() {
  private lateinit var dialPanel: LinearLayout
  private lateinit var recentPanel: LinearLayout
  private lateinit var contactsPanel: LinearLayout
  private lateinit var numberField: EditText
  private lateinit var searchField: EditText
  private lateinit var recentList: ListView
  private lateinit var contactList: ListView
  private lateinit var recentBar: LinearLayout
  private lateinit var contactBar: LinearLayout
  private lateinit var recentEmpty: TextView
  private lateinit var contactEmpty: TextView
  private lateinit var recentPerm: Button
  private lateinit var contactPerm: Button
  private val tabButtons = ArrayList<Button>()
  /** Order of the buttons on the screen: Recent, Contacts, Dial. Inside: 0 dial, 1 recent, 2 contacts. */
  private val tabOrder = intArrayOf(1, 2, 0)
  private var tab = 0
  private var recents: List<NikaCallLog.Group> = ArrayList<NikaCallLog.Group>()
  private var focusFirstRecent = false
  private var allContacts: List<NikaContacts.Contact> = ArrayList<NikaContacts.Contact>()
  private var shown: List<NikaContacts.Contact> = ArrayList<NikaContacts.Contact>()
  private var recentMulti = false
  private var contactMulti = false
  private var recentDenied = false
  private var contactDenied = false

  companion object {
    private const val REQ_PERMS = 41
    private const val REQ_DEFAULT = 42
  }

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    build()
    readIntent(intent)
    showTab(startTab(intent))
    askPermissions()
    askDefaultOnce()
    Updater.autoCheck(this) { text -> say(text) }
    checkInstallIntent(intent)
    askCrashOnce()
  }

  /** Opens on the recent calls; a number from another app (tel:) or the "Dial" button opens the dial tab. */
  private fun startTab(i: Intent?): Int {
    if (i == null) return 1
    val d: Uri? = i.data
    if (d != null && "tel" == d.scheme) return 0
    return 1
  }

  /** After a crash: the offer to copy the journal of the crash. */
  private fun askCrashOnce() {
    try {
      if (!NikaCrash.hasNew(this)) return
      NikaCrash.markSeen(this)
      AlertDialog.Builder(this)
        .setMessage(R.string.nika_ph_crash_new)
        .setPositiveButton(R.string.nika_ph_crash_copy) { _, _ ->
          copyLog()
        }
        .setNegativeButton(R.string.nika_ph_cancel, null)
        .show()
    } catch (e: Throwable) {
      // no offer
    }
  }

  private fun copyLog() {
    try {
      val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
      cm.setPrimaryClip(ClipData.newPlainText("crash", NikaCrash.read(this)))
      toast(R.string.nika_ph_copied_log)
    } catch (e: Throwable) {
      toast(R.string.nika_ph_failed)
    }
  }

  private fun crashMenu() {
    val text = NikaCrash.read(this)
    NikaCrash.markSeen(this)
    val b = AlertDialog.Builder(this).setTitle(R.string.nika_ph_m_crash)
    if (text.isEmpty()) {
      b.setMessage(R.string.nika_ph_crash_empty)
    } else {
      b.setMessage(if (text.length > 6000) text.substring(text.length - 6000) else text)
        .setPositiveButton(R.string.nika_ph_crash_copy) { _, _ -> copyLog() }
        .setNeutralButton(R.string.nika_ph_crash_clear) { _, _ -> NikaCrash.clear(this) }
    }
    b.setNegativeButton(R.string.nika_ph_ok, null).show()
  }

  /** The notification "the update is ready" opens the app with this mark: the installation starts. */
  private fun checkInstallIntent(i: Intent?) {
    if (i != null && i.getBooleanExtra("install_update", false)) {
      i.removeExtra("install_update")
      Updater.check(this, true) { text -> say(text) }
    }
  }

  private fun say(text: String) {
    Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    try {
      window.decorView.announceForAccessibility(text)
    } catch (e: Throwable) {
      // the toast is enough
    }
  }

  override fun onNewIntent(intent: Intent?) {
    super.onNewIntent(intent)
    setIntent(intent)
    readIntent(intent)
    showTab(startTab(intent))
    checkInstallIntent(intent)
  }

  /** A tel: link or "Dial" from another app fills the number. */
  private fun readIntent(i: Intent?) {
    if (i == null) return
    val d: Uri? = i.data
    if (d != null && "tel" == d.scheme) {
      val n = d.schemeSpecificPart
      if (!n.isNullOrEmpty()) {
        numberField.setText(n)
        numberField.setSelection(numberField.text.length)
      }
    }
  }

  override fun onResume() {
    super.onResume()
    NikaPhone.dialerOn = true
    Updater.resumeIfAllowed(this) { text -> say(text) }
    refreshButtons()
    if (missingPermissions().isNotEmpty()) askPermissions()
    if (tab == 1) loadRecents()
    if (tab == 2) loadContacts()
  }

  /** The phone has no permission to read calls or contacts: the settings of this app where they are given. */
  private fun openPermSettings() {
    try {
      startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + packageName)))
    } catch (e: Throwable) {
      say(getString(R.string.nika_ph_no_perm))
    }
  }

  override fun onPause() {
    super.onPause()
    NikaPhone.dialerOn = false
    NikaPhone.fieldFocused = false
  }

  // ---- the screen

  private fun build() {
    val root = LinearLayout(this)
    root.orientation = LinearLayout.VERTICAL
    root.fitsSystemWindows = true

    val top = LinearLayout(this)
    top.orientation = LinearLayout.HORIZONTAL
    val menu = NikaPhone.makeButton(this, "⋮", Runnable { showMenu() })
    menu.contentDescription = getString(R.string.nika_ph_menu)
    top.addView(menu)
    val title = NikaPhone.makeLabel(this, getString(R.string.nika_ph_app), 22f)
    title.setPadding(NikaPhone.dp(this, 12), 0, 0, 0)
    title.gravity = android.view.Gravity.CENTER_VERTICAL
    top.addView(title)
    root.addView(top)

    val tabs = LinearLayout(this)
    tabs.orientation = LinearLayout.HORIZONTAL
    val names = intArrayOf(R.string.nika_ph_tab_dial, R.string.nika_ph_tab_recent, R.string.nika_ph_tab_contacts)
    for (n in tabOrder) {
      val idx = n
      val b = NikaPhone.makeButton(this, getString(names[n]), Runnable { showTab(idx) })
      b.textSize = 16f
      tabs.addView(b, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
      tabButtons.add(b)
    }

    root.addView(tabs)

    // the dial tab
    dialPanel = LinearLayout(this)
    dialPanel.orientation = LinearLayout.VERTICAL
    numberField = EditText(this)
    numberField.inputType = InputType.TYPE_CLASS_PHONE
    numberField.hint = getString(R.string.nika_ph_number_hint)
    numberField.textSize = 26f
    numberField.setOnFocusChangeListener { _, has -> NikaPhone.fieldFocused = has }
    dialPanel.addView(numberField)
    dialPanel.addView(NikaPhone.makeButton(this, getString(R.string.nika_ph_call), Runnable { callTyped() }))
    dialPanel.addView(NikaPhone.makeButton(this, getString(R.string.nika_ph_add_contact), Runnable { addTyped() }).also { it.tag = "d_add" })
    dialPanel.addView(NikaPhone.makeButton(this, getString(R.string.nika_ph_speed), Runnable { speedList() }).also { it.tag = "d_speed" })
    root.addView(dialPanel)

    // the recent tab
    recentPanel = LinearLayout(this)
    recentPanel.orientation = LinearLayout.VERTICAL
    recentEmpty = NikaPhone.makeLabel(this, getString(R.string.nika_ph_no_calls), 18f)
    recentPanel.addView(recentEmpty)
    recentPerm = NikaPhone.makeButton(this, getString(R.string.nika_ph_give_perm), Runnable { openPermSettings() })
    recentPerm.visibility = View.GONE
    recentPanel.addView(recentPerm)
    recentList = ListView(this)
    recentList.onItemClickListener =
      AdapterView.OnItemClickListener { _, _, pos, _ ->
        if (!recentMulti) {
          val g = recents.getOrNull(pos)
          if (g != null) callChoice(NikaCallLog.who(this, g.head), g.head.number, "r_sms")
        }
      }
    recentList.onItemLongClickListener =
      AdapterView.OnItemLongClickListener { _, _, pos, _ ->
        if (!recentMulti) recentMenu(pos)
        true
      }
    recentPanel.addView(recentList, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
    recentBar = LinearLayout(this)
    recentBar.orientation = LinearLayout.VERTICAL
    recentBar.addView(NikaPhone.makeButton(this, getString(R.string.nika_ph_delete_sel), Runnable { deleteSelectedRecents() }))
    recentBar.addView(NikaPhone.makeButton(this, getString(R.string.nika_ph_cancel_sel), Runnable { recentMulti = false; renderRecents() }))
    recentPanel.addView(recentBar)
    root.addView(recentPanel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

    // the contacts tab
    contactsPanel = LinearLayout(this)
    contactsPanel.orientation = LinearLayout.VERTICAL
    searchField = EditText(this)
    searchField.hint = getString(R.string.nika_ph_search_hint)
    searchField.inputType = InputType.TYPE_CLASS_TEXT
    searchField.setSingleLine(true)
    searchField.setOnFocusChangeListener { _, has -> NikaPhone.fieldFocused = has }
    searchField.addTextChangedListener(
      object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}

        override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}

        override fun afterTextChanged(s: Editable?) {
          applyFilter()
        }
      }
    )
    contactsPanel.addView(searchField)
    contactsPanel.addView(NikaPhone.makeButton(this, getString(R.string.nika_ph_new_contact), Runnable { addContactDialog("") }).also { it.tag = "c_new" })
    contactEmpty = NikaPhone.makeLabel(this, getString(R.string.nika_ph_no_contacts), 18f)
    contactsPanel.addView(contactEmpty)
    contactPerm = NikaPhone.makeButton(this, getString(R.string.nika_ph_give_perm), Runnable { openPermSettings() })
    contactPerm.visibility = View.GONE
    contactsPanel.addView(contactPerm)
    contactList = ListView(this)
    contactList.onItemClickListener =
      AdapterView.OnItemClickListener { _, _, pos, _ ->
        if (!contactMulti) {
          val c = shown.getOrNull(pos)
          if (c != null) callContact(c)
        }
      }
    contactList.onItemLongClickListener =
      AdapterView.OnItemLongClickListener { _, _, pos, _ ->
        if (!contactMulti) contactMenu(pos)
        true
      }
    contactsPanel.addView(contactList, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
    contactBar = LinearLayout(this)
    contactBar.orientation = LinearLayout.VERTICAL
    contactBar.addView(NikaPhone.makeButton(this, getString(R.string.nika_ph_delete_sel), Runnable { deleteSelectedContacts() }))
    contactBar.addView(NikaPhone.makeButton(this, getString(R.string.nika_ph_cancel_sel), Runnable { contactMulti = false; renderContacts() }))
    contactsPanel.addView(contactBar)
    root.addView(contactsPanel, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))

    setContentView(root)
  }

  /** Shows or hides the buttons that the settings of the phone switch. */
  private fun refreshButtons() {
    for (panel in arrayOf(dialPanel, contactsPanel)) {
      for (i in 0 until panel.childCount) {
        val v = panel.getChildAt(i)
        val t = v.tag
        if (t is String) v.visibility = if (NikaPhone.on(this, t)) View.VISIBLE else View.GONE
      }
    }
  }

  private fun showTab(n: Int) {
    tab = n
    dialPanel.visibility = if (n == 0) View.VISIBLE else View.GONE
    recentPanel.visibility = if (n == 1) View.VISIBLE else View.GONE
    contactsPanel.visibility = if (n == 2) View.VISIBLE else View.GONE
    for (i in 0 until tabButtons.size) tabButtons[i].isSelected = (tabOrder[i] == n)
    refreshButtons()
    if (n == 1) {
      focusFirstRecent = true
      loadRecents()
    }
    if (n == 2) loadContacts()
    // Version 8: on the dial tab the cursor stands in the number field, so the keys of the phone dial at once
    // (Nika SmartKey 117 gives the digits to this app while the cursor is in a text field).
    if (n == 0) numberField.post { numberField.requestFocus() }
  }

  private fun toast(id: Int) {
    Toast.makeText(this, id, Toast.LENGTH_SHORT).show()
  }

  // ---- permissions and the default phone

  private fun missingPermissions(): Array<String> {
    val all =
      arrayOf(
        Manifest.permission.CALL_PHONE,
        Manifest.permission.READ_PHONE_STATE,
        Manifest.permission.READ_CALL_LOG,
        Manifest.permission.WRITE_CALL_LOG,
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.WRITE_CONTACTS,
        Manifest.permission.ANSWER_PHONE_CALLS,
      )
    val out = ArrayList<String>()
    for (p in all) {
      if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) out.add(p)
    }
    return out.toTypedArray()
  }

  private fun askPermissions() {
    try {
      val need = missingPermissions()
      if (need.isNotEmpty()) requestPermissions(need, REQ_PERMS)
    } catch (e: Throwable) {
      // the screens say that there is no permission
    }
  }

  override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
    super.onRequestPermissionsResult(requestCode, permissions, grantResults)
    if (tab == 1) loadRecents()
    if (tab == 2) loadContacts()
  }

  private fun askDefaultOnce() {
    if (NikaPhone.isDefault(this)) return
    val p = NikaPhone.prefs(this)
    if (p.getBoolean("asked_default", false)) return
    p.edit().putBoolean("asked_default", true).apply()
    AlertDialog.Builder(this)
      .setMessage(R.string.nika_ph_def_ask)
      .setPositiveButton(R.string.nika_ph_def_yes) { _, _ -> NikaPhone.requestDefault(this, REQ_DEFAULT) }
      .setNegativeButton(R.string.nika_ph_def_later, null)
      .show()
  }

  // ---- the menu

  private fun showMenu() {
    val labels = ArrayList<String>()
    val acts = ArrayList<Runnable>()
    labels.add(getString(R.string.nika_ph_settings))
    acts.add(Runnable { startActivity(Intent(this, NikaPhoneSettingsActivity::class.java)) })
    labels.add(BT.t(this, "bk_title"))
    acts.add(Runnable { startActivity(Intent(this, NikaBlockActivity::class.java)) })
    if (!NikaPhone.isDefault(this)) {
      labels.add(getString(R.string.nika_ph_make_default))
      acts.add(Runnable { NikaPhone.requestDefault(this, REQ_DEFAULT) })
    }
    labels.add(getString(R.string.nika_ph_src_menu))
    acts.add(Runnable { sourcesDialog() })
    labels.add(getString(R.string.nika_ph_upd_check))
    acts.add(Runnable { Updater.check(this, true) { text -> say(text) } })
    labels.add(getString(R.string.nika_ph_m_crash))
    acts.add(Runnable { crashMenu() })
    AlertDialog.Builder(this)
      .setTitle(R.string.nika_ph_menu)
      .setItems(labels.toTypedArray()) { _, which -> acts[which].run() }
      .show()
  }

  /** Which sources of contacts are shown: the phone, each SIM card, each Google account. */
  private fun sourcesDialog() {
    say(getString(R.string.nika_ph_src_wait))
    Thread {
        val names = NikaContacts.sources(this).sorted()
        runOnUiThread {
          if (names.isEmpty()) {
            say(getString(R.string.nika_ph_src_none))
            return@runOnUiThread
          }
          val hid = HashSet<String>(NikaContacts.hidden(this))
          val checked = BooleanArray(names.size) { !hid.contains(names[it]) }
          AlertDialog.Builder(this)
            .setTitle(R.string.nika_ph_src_menu)
            .setMultiChoiceItems(names.toTypedArray(), checked) { _, i, on ->
              if (on) hid.remove(names[i]) else hid.add(names[i])
            }
            .setPositiveButton(R.string.nika_ph_src_ok) { _, _ ->
              NikaContacts.setHidden(this, hid)
              if (tab == 2) loadContacts()
            }
            .setNegativeButton(R.string.nika_ph_cancel_sel, null)
            .show()
        }
      }
      .start()
  }

  // ---- calls and the choice of the SIM card

  private fun callTyped() {
    val n = numberField.text.toString().trim()
    if (n.isEmpty()) {
      toast(R.string.nika_ph_enter_number)
      return
    }
    startCall(n)
  }

  private fun addTyped() {
    addContactDialog(numberField.text.toString().trim())
  }

  /** One press on a row: the choice of the call (the usual call, Viber, WhatsApp) and, if it is on, the SMS. */
  private fun callChoice(title: String, number: String, smsKey: String) {
    if (number.isEmpty()) return
    val labels = ArrayList<String>()
    val acts = ArrayList<Runnable>()
    labels.add(getString(R.string.nika_ph_call))
    acts.add(Runnable { startCall(number) })
    var mess: List<NikaPhone.Messenger> = ArrayList<NikaPhone.Messenger>()
    try {
      mess = NikaPhone.messengers(this, number)
    } catch (e: Throwable) {
      NikaCrash.note(this, "callChoice", e)
    }
    for (m in mess) {
      labels.add(getString(m.labelRes))
      acts.add(Runnable { openMessenger(m.intent) })
    }
    if (NikaPhone.on(this, smsKey)) {
      labels.add(getString(R.string.nika_ph_m_sms))
      acts.add(Runnable { sms(number) })
    }
    AlertDialog.Builder(this)
      .setTitle(title)
      .setItems(labels.toTypedArray()) { _, which -> acts[which].run() }
      .setNegativeButton(R.string.nika_ph_cancel, null)
      .show()
  }

  private fun openMessenger(i: Intent) {
    try {
      startActivity(i)
    } catch (e: Throwable) {
      NikaCrash.note(this, "messenger", e)
      toast(R.string.nika_ph_failed)
    }
  }

  private fun callContact(c: NikaContacts.Contact) {
    chooseNumber(c) { number -> callChoice(c.name, number, "c_sms") }
  }

  private fun chooseNumber(c: NikaContacts.Contact, then: (String) -> Unit) {
    if (c.numbers.size == 1) {
      then(c.numbers[0])
      return
    }
    AlertDialog.Builder(this)
      .setTitle(R.string.nika_ph_pick_number)
      .setItems(c.numbers.toTypedArray()) { _, which -> then(c.numbers[which]) }
      .show()
  }

  /** Places a call. With several SIM cards: uses the saved one or asks. */
  private fun startCall(number: String) {
    if (checkSelfPermission(Manifest.permission.CALL_PHONE) != PackageManager.PERMISSION_GRANTED) {
      askPermissions()
      return
    }
    val accounts = NikaPhone.accounts(this)
    if (accounts.size < 2) {
      doCall(number, null)
      return
    }
    val saved = NikaPhone.savedAccount(this)
    if (saved != null) {
      doCall(number, saved)
      return
    }
    val labels = ArrayList<String>()
    for (i in 0 until accounts.size) labels.add(NikaPhone.accountLabel(this, i, accounts[i]))
    for (i in 0 until accounts.size) labels.add(getString(R.string.nika_ph_sim_always, NikaPhone.accountLabel(this, i, accounts[i])))
    AlertDialog.Builder(this)
      .setTitle(R.string.nika_ph_sim_which)
      .setItems(labels.toTypedArray()) { _, which ->
        val h: PhoneAccountHandle = accounts[which % accounts.size]
        if (which >= accounts.size) NikaPhone.setSavedAccount(this, h)
        doCall(number, h)
      }
      .show()
  }

  private fun doCall(number: String, h: PhoneAccountHandle?) {
    if (!NikaPhone.placeCall(this, number, h)) toast(R.string.nika_ph_failed)
  }

  // ---- speed dial

  private fun speedList() {
    val digits = "1234567890"
    val labels = ArrayList<String>()
    val numbers = ArrayList<String>()
    for (d in digits) {
      val n = NikaPhone.speedNumber(this, d)
      if (n != null) {
        val name = NikaPhone.speedName(this, d)
        labels.add(d.toString() + ": " + (if (name.isEmpty()) n else name))
        numbers.add(n)
      }
    }
    if (labels.isEmpty()) {
      toast(R.string.nika_ph_speed_none)
      return
    }
    AlertDialog.Builder(this)
      .setTitle(R.string.nika_ph_speed)
      .setItems(labels.toTypedArray()) { _, which -> startCall(numbers[which]) }
      .show()
  }

  /** A digit held in the empty number field calls the number of the speed dial. */
  override fun dispatchKeyEvent(event: KeyEvent): Boolean {
    try {
      if (tab == 0 && numberField.hasFocus() && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 1) {
        val ch = NikaPhone.digitChar(event.keyCode)
        if (ch != null && ch >= '0' && ch <= '9' && numberField.text.length <= 1) {
          val n = NikaPhone.speedNumber(this, ch)
          if (n != null) {
            numberField.setText("")
            startCall(n)
            return true
          }
        }
      }
    } catch (e: Throwable) {
      // an ordinary key then
    }
    return super.dispatchKeyEvent(event)
  }

  // ---- recent calls

  private fun loadRecents() {
    val grouped = NikaPhone.on(this, "r_group")
    Thread {
        val list = NikaCallLog.load(this, null)
        val groups = if (list == null) ArrayList<NikaCallLog.Group>() else NikaCallLog.group(list, grouped)
        runOnUiThread {
          recentDenied = (list == null)
          recents = groups
          renderRecents()
        }
      }
      .start()
  }

  private fun renderRecents() {
    val texts = ArrayList<String>()
    for (g in recents) texts.add(NikaCallLog.describeGroup(this, g))
    val layout = if (recentMulti) android.R.layout.simple_list_item_multiple_choice else android.R.layout.simple_list_item_1
    recentList.choiceMode = if (recentMulti) ListView.CHOICE_MODE_MULTIPLE else ListView.CHOICE_MODE_NONE
    recentList.adapter = ArrayAdapter<String>(this, layout, texts)
    recentBar.visibility = if (recentMulti) View.VISIBLE else View.GONE
    recentEmpty.text = getString(if (recentDenied) R.string.nika_ph_no_perm else R.string.nika_ph_no_calls)
    recentEmpty.visibility = if (texts.isEmpty()) View.VISIBLE else View.GONE
    recentPerm.visibility = if (recentDenied) View.VISIBLE else View.GONE
    if (focusFirstRecent && texts.isNotEmpty()) {
      focusFirstRecent = false
      // the screen reader goes to the first call at once: the list is already open
      recentList.postDelayed(
        {
          try {
            recentList.requestFocus()
            recentList.setSelection(0)
            recentList.getChildAt(0)?.performAccessibilityAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null)
          } catch (e: Throwable) {
            // the focus is an extra
          }
        },
        350,
      )
    }
  }

  private fun recentMenu(pos: Int) {
    val group = recents.getOrNull(pos) ?: return
    val item = group.head
    val labels = ArrayList<String>()
    val acts = ArrayList<Runnable>()
    labels.add(getString(R.string.nika_ph_call))
    acts.add(Runnable { startCall(item.number) })
    if (NikaPhone.on(this, "r_journal")) {
      labels.add(getString(R.string.nika_ph_m_journal))
      acts.add(Runnable { journal(item) })
    }
    if (NikaPhone.on(this, "r_multi")) {
      labels.add(getString(R.string.nika_ph_m_multi))
      acts.add(Runnable {
        recentMulti = true
        renderRecents()
        recentList.setItemChecked(pos, true)
      })
    }
    if (NikaPhone.on(this, "r_delete")) {
      labels.add(getString(R.string.nika_ph_m_delete))
      acts.add(Runnable { confirmDelete(1) { NikaCallLog.delete(this, group.ids); loadRecents() } })
    }
    if (NikaPhone.on(this, "r_copy")) {
      labels.add(getString(R.string.nika_ph_m_copy))
      acts.add(Runnable { copyText(item.number) })
    }
    if (NikaPhone.on(this, "r_add")) {
      labels.add(getString(R.string.nika_ph_add_contact))
      acts.add(Runnable { addContactDialog(item.number) })
    }
    if (NikaPhone.on(this, "r_sms")) {
      labels.add(getString(R.string.nika_ph_m_sms))
      acts.add(Runnable { sms(item.number) })
    }
    if (NikaPhone.on(this, "r_block")) blockItems(item.number, labels, acts)
    AlertDialog.Builder(this)
      .setTitle(NikaCallLog.who(this, item))
      .setItems(labels.toTypedArray()) { _, which -> acts[which].run() }
      .show()
  }

  // ---- version 6: block, white list, label

  private fun blockItems(number: String, labels: ArrayList<String>, acts: ArrayList<Runnable>) {
    if (NikaBlock.normalize(number).isEmpty()) return
    labels.add(BT.t(this, if (NikaBlock.blacklisted(this, number)) "bk_m_unblock" else "bk_m_block"))
    acts.add(Runnable { toggleBlock(number) })
    if (!NikaBlock.whitelisted(this, number)) {
      labels.add(BT.t(this, "bk_m_white"))
      acts.add(Runnable {
        val e = NikaBlock.addWhite(this, number, false)
        if (e.isNotEmpty()) say(BT.t(this, "bk_added", e))
      })
    }
    labels.add(BT.t(this, "bk_m_tag"))
    acts.add(Runnable { tagDialog(number) })
  }

  private fun toggleBlock(number: String) {
    val n = NikaBlock.normalize(number)
    if (NikaBlock.blacklisted(this, n)) {
      for (e in NikaBlock.list(this, NikaBlock.BLACK)) {
        if (!NikaBlock.isPrefix(e) && NikaBlock.entryMatches(e, n)) NikaBlock.removeBlack(this, e)
      }
      say(BT.t(this, "bk_unblocked", n))
    } else {
      NikaBlock.addBlack(this, n, false)
      say(BT.t(this, "bk_blocked_now", n))
    }
    loadRecents()
  }

  private fun tagDialog(number: String) {
    val f = EditText(this)
    f.inputType = android.text.InputType.TYPE_CLASS_TEXT
    f.setText(NikaBlock.tagOf(this, number))
    f.hint = BT.t(this, "bk_tag")
    AlertDialog.Builder(this)
      .setTitle(BT.t(this, "bk_m_tag"))
      .setView(f)
      .setPositiveButton(BT.t(this, "bk_save")) { _, _ -> NikaBlock.setTag(this, number, f.text.toString()) }
      .setNegativeButton(BT.t(this, "bk_cancel"), null)
      .show()
  }

  private fun journal(item: NikaCallLog.Item) {
    val list = NikaCallLog.load(this, item.number) ?: ArrayList<NikaCallLog.Item>()
    val lines = ArrayList<String>()
    for (x in list) {
      val mins = x.duration / 60
      val secs = x.duration % 60
      lines.add(NikaCallLog.describe(this, x) + ", " + mins + ":" + (if (secs < 10) "0" else "") + secs)
    }
    AlertDialog.Builder(this)
      .setTitle(getString(R.string.nika_ph_journal_title, list.size))
      .setItems(lines.toTypedArray(), null)
      .setPositiveButton(R.string.nika_ph_ok, null)
      .show()
  }

  private fun deleteSelectedRecents() {
    val checked = recentList.checkedItemPositions
    val ids = ArrayList<Long>()
    var rows = 0
    for (i in 0 until checked.size()) {
      if (checked.valueAt(i)) {
        val g = recents.getOrNull(checked.keyAt(i))
        if (g != null) {
          ids.addAll(g.ids)
          rows++
        }
      }
    }
    if (ids.isEmpty()) return
    confirmDelete(rows) {
      if (NikaCallLog.delete(this, ids)) toast(R.string.nika_ph_deleted) else toast(R.string.nika_ph_failed)
      recentMulti = false
      loadRecents()
    }
  }

  // ---- contacts

  private fun loadContacts() {
    Thread {
        val list = NikaContacts.load(this)
        runOnUiThread {
          contactDenied = (list == null)
          allContacts = list ?: ArrayList<NikaContacts.Contact>()
          applyFilter()
        }
      }
      .start()
  }

  private fun applyFilter() {
    val q = searchField.text.toString().trim().lowercase()
    val digits = q.filter { it.isDigit() }
    val out = ArrayList<NikaContacts.Contact>()
    for (c in allContacts) {
      var ok = q.isEmpty() || c.name.lowercase().contains(q)
      if (!ok && digits.isNotEmpty()) {
        for (n in c.numbers) {
          if (n.filter { it.isDigit() }.contains(digits)) ok = true
        }
      }
      if (ok) out.add(c)
    }
    shown = out
    renderContacts()
  }

  private fun renderContacts() {
    val texts = ArrayList<String>()
    // Version 9: by the setting — the name only (the number, when there is no name), the name and the number, or also the source.
    val view = NikaPhone.contactView(this)
    for (c in shown) {
      val num = c.numbers.firstOrNull() ?: ""
      val name = c.name.trim()
      val base = if (name.isEmpty() || name == num) num else name
      val withNum = if (view >= 1 && num.isNotEmpty() && base != num) "$base, $num" else base
      texts.add(if (view == 2 && c.src.isNotEmpty()) withNum + ", " + c.src.joinToString(", ") else withNum)
    }
    val layout = if (contactMulti) android.R.layout.simple_list_item_multiple_choice else android.R.layout.simple_list_item_1
    contactList.choiceMode = if (contactMulti) ListView.CHOICE_MODE_MULTIPLE else ListView.CHOICE_MODE_NONE
    contactList.adapter = ArrayAdapter<String>(this, layout, texts)
    contactBar.visibility = if (contactMulti) View.VISIBLE else View.GONE
    contactEmpty.text = getString(if (contactDenied) R.string.nika_ph_no_perm else R.string.nika_ph_no_contacts)
    contactEmpty.visibility = if (texts.isEmpty()) View.VISIBLE else View.GONE
    contactPerm.visibility = if (contactDenied) View.VISIBLE else View.GONE
  }

  private fun contactMenu(pos: Int) {
    val c = shown.getOrNull(pos) ?: return
    val labels = ArrayList<String>()
    val acts = ArrayList<Runnable>()
    labels.add(getString(R.string.nika_ph_call))
    acts.add(Runnable { chooseNumber(c) { n -> startCall(n) } })
    if (NikaPhone.on(this, "c_copy")) {
      labels.add(getString(R.string.nika_ph_m_copy))
      acts.add(Runnable { chooseNumber(c) { n -> copyText(n) } })
    }
    if (NikaPhone.on(this, "c_rename")) {
      labels.add(getString(R.string.nika_ph_m_rename))
      acts.add(Runnable { renameDialog(c) })
    }
    if (NikaPhone.on(this, "c_multi")) {
      labels.add(getString(R.string.nika_ph_m_multi))
      acts.add(Runnable {
        contactMulti = true
        renderContacts()
        contactList.setItemChecked(pos, true)
      })
    }
    if (NikaPhone.on(this, "c_delete")) {
      labels.add(getString(R.string.nika_ph_m_del_contact))
      acts.add(Runnable {
        confirmDelete(1) {
          if (NikaContacts.delete(this, c.id)) toast(R.string.nika_ph_deleted) else toast(R.string.nika_ph_failed)
          loadContacts()
        }
      })
    }
    if (NikaPhone.on(this, "c_sms")) {
      labels.add(getString(R.string.nika_ph_m_sms))
      acts.add(Runnable { chooseNumber(c) { n -> sms(n) } })
    }
    if (NikaPhone.on(this, "c_block")) {
      if (c.numbers.size == 1) {
        blockItems(c.numbers[0], labels, acts)
      } else if (c.numbers.size > 1) {
        labels.add(BT.t(this, "bk_m_block"))
        acts.add(Runnable { chooseNumber(c) { n -> toggleBlock(n) } })
      }
    }
    AlertDialog.Builder(this)
      .setTitle(c.name)
      .setItems(labels.toTypedArray()) { _, which -> acts[which].run() }
      .show()
  }

  private fun deleteSelectedContacts() {
    val checked = contactList.checkedItemPositions
    val ids = ArrayList<Long>()
    for (i in 0 until checked.size()) {
      if (checked.valueAt(i)) {
        val c = shown.getOrNull(checked.keyAt(i))
        if (c != null) ids.add(c.id)
      }
    }
    if (ids.isEmpty()) return
    confirmDelete(ids.size) {
      var bad = false
      for (id in ids) {
        if (!NikaContacts.delete(this, id)) bad = true
      }
      toast(if (bad) R.string.nika_ph_failed else R.string.nika_ph_deleted)
      contactMulti = false
      loadContacts()
    }
  }

  private fun renameDialog(c: NikaContacts.Contact) {
    val field = EditText(this)
    field.setText(c.name)
    field.setSelection(field.text.length)
    field.hint = getString(R.string.nika_ph_name_hint)
    AlertDialog.Builder(this)
      .setTitle(R.string.nika_ph_m_rename)
      .setView(field)
      .setPositiveButton(R.string.nika_ph_save) { _, _ ->
        val name = field.text.toString().trim()
        if (name.isNotEmpty()) {
          if (NikaContacts.rename(this, c.id, name)) toast(R.string.nika_ph_saved) else toast(R.string.nika_ph_failed)
          loadContacts()
        }
      }
      .setNegativeButton(R.string.nika_ph_cancel, null)
      .show()
  }

  /** The new contact: the name and the number. */
  private fun addContactDialog(number: String) {
    val box = LinearLayout(this)
    box.orientation = LinearLayout.VERTICAL
    val name = EditText(this)
    name.hint = getString(R.string.nika_ph_name_hint)
    name.inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
    val num = EditText(this)
    num.hint = getString(R.string.nika_ph_number_hint)
    num.inputType = InputType.TYPE_CLASS_PHONE
    num.setText(number)
    box.addView(name)
    box.addView(num)
    AlertDialog.Builder(this)
      .setTitle(R.string.nika_ph_new_contact)
      .setView(box)
      .setPositiveButton(R.string.nika_ph_save) { _, _ ->
        val n = name.text.toString().trim()
        val p = num.text.toString().trim()
        if (n.isNotEmpty() && p.isNotEmpty()) {
          if (NikaContacts.add(this, n, p)) toast(R.string.nika_ph_saved) else toast(R.string.nika_ph_failed)
          if (tab == 2) loadContacts()
        }
      }
      .setNegativeButton(R.string.nika_ph_cancel, null)
      .show()
  }

  // ---- small things

  private fun confirmDelete(count: Int, action: () -> Unit) {
    AlertDialog.Builder(this)
      .setMessage(getString(R.string.nika_ph_confirm_delete, count))
      .setPositiveButton(R.string.nika_ph_delete) { _, _ -> action() }
      .setNegativeButton(R.string.nika_ph_cancel, null)
      .show()
  }

  private fun copyText(text: String) {
    try {
      val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
      cm.setPrimaryClip(ClipData.newPlainText("number", text))
      toast(R.string.nika_ph_copied)
    } catch (e: Throwable) {
      toast(R.string.nika_ph_failed)
    }
  }

  private fun sms(number: String) {
    try {
      startActivity(Intent(Intent.ACTION_SENDTO, Uri.fromParts("smsto", number, null)))
    } catch (e: Throwable) {
      toast(R.string.nika_ph_failed)
    }
  }
}
