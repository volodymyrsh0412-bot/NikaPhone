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

import android.app.Activity
import android.app.AlertDialog
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast

/**
 * Nika phone: the settings. A switch for every button and every item of the menus, the SIM card, the speed dial
 * and the button that makes this app the default phone.
 */
class NikaPhoneSettingsActivity : Activity() {
  private lateinit var box: LinearLayout

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    setTitle(R.string.nika_ph_s_title)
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

  private fun heading(text: Int) {
    val t = NikaPhone.makeLabel(this, getString(text), 20f)
    t.setPadding(0, NikaPhone.dp(this, 16), 0, NikaPhone.dp(this, 4))
    if (Build.VERSION.SDK_INT >= 28) t.isAccessibilityHeading = true
    box.addView(t)
  }

  private fun build() {
    box.removeAllViews()

    // the default phone
    val def = NikaPhone.isDefault(this)
    box.addView(
      NikaPhone.makeButton(
        this,
        getString(if (def) R.string.nika_ph_default_yes else R.string.nika_ph_default_no),
        Runnable {
          if (!NikaPhone.isDefault(this)) NikaPhone.requestDefault(this, 43)
        },
      )
    )

    // version 6: caller ID and blocking
    box.addView(
      NikaPhone.makeButton(this, BT.t(this, "bk_title"), Runnable { startActivity(android.content.Intent(this, NikaBlockActivity::class.java)) })
    )

    // the switches, by groups
    val groups =
      intArrayOf(
        NikaPhone.G_CALL,
        NikaPhone.G_RECENT,
        NikaPhone.G_CONTACTS,
        NikaPhone.G_DIAL,
        NikaPhone.G_OTHER,
      )
    val titles =
      intArrayOf(
        R.string.nika_ph_g_call,
        R.string.nika_ph_g_recent,
        R.string.nika_ph_g_contacts,
        R.string.nika_ph_g_dial,
        R.string.nika_ph_g_other,
      )
    for (g in 0 until groups.size) {
      heading(titles[g])
      for (s in NikaPhone.SWITCHES) {
        if (s.group != groups[g]) continue
        val cb = CheckBox(this)
        cb.text = getString(s.title)
        cb.textSize = 18f
        cb.isChecked = NikaPhone.on(this, s.key)
        val key = s.key
        cb.setOnCheckedChangeListener { _, checked -> NikaPhone.setOn(this, key, checked) }
        box.addView(cb)
      }
    }

    // version 9: what the list of contacts shows
    val views = arrayOf(BT.t(this, "cv_0"), BT.t(this, "cv_1"), BT.t(this, "cv_2"))
    box.addView(
      NikaPhone.makeButton(
        this,
        BT.t(this, "cv_now", views[NikaPhone.contactView(this).coerceIn(0, 2)]),
        Runnable {
          android.app.AlertDialog.Builder(this)
            .setTitle(BT.t(this, "cv_title"))
            .setSingleChoiceItems(views, NikaPhone.contactView(this).coerceIn(0, 2)) { d, which ->
              NikaPhone.setContactView(this, which)
              d.dismiss()
              build()
            }
            .show()
        },
      )
    )

    // the SIM card
    heading(R.string.nika_ph_g_sim)
    val saved = NikaPhone.savedAccount(this)
    val simText =
      if (saved == null) getString(R.string.nika_ph_sim_ask)
      else {
        val list = NikaPhone.accounts(this)
        var at = 0
        for (i in 0 until list.size) {
          if (NikaPhone.handleKey(list[i]) == NikaPhone.handleKey(saved)) at = i
        }
        NikaPhone.accountLabel(this, at, saved)
      }
    box.addView(NikaPhone.makeButton(this, getString(R.string.nika_ph_sim_setting, simText), Runnable { simDialog() }))

    // the speed dial
    heading(R.string.nika_ph_g_speed)
    box.addView(NikaPhone.makeLabel(this, getString(R.string.nika_ph_sp_hint), 16f))
    for (d in "1234567890") {
      val n = NikaPhone.speedNumber(this, d)
      val name = NikaPhone.speedName(this, d)
      val what = if (n == null) getString(R.string.nika_ph_sp_none) else (if (name.isEmpty()) n else name + ", " + n)
      val digit = d
      box.addView(NikaPhone.makeButton(this, getString(R.string.nika_ph_sp_digit, d.toString(), what), Runnable { speedDialog(digit) }))
    }

    // the reset
    box.addView(
      NikaPhone.makeButton(
        this,
        getString(R.string.nika_ph_reset),
        Runnable {
          NikaPhone.resetSwitches(this)
          Toast.makeText(this, R.string.nika_ph_reset_done, Toast.LENGTH_SHORT).show()
          build()
        },
      )
    )
  }

  private fun simDialog() {
    val accounts = NikaPhone.accounts(this)
    val labels = ArrayList<String>()
    labels.add(getString(R.string.nika_ph_sim_ask))
    for (i in 0 until accounts.size) labels.add(NikaPhone.accountLabel(this, i, accounts[i]))
    AlertDialog.Builder(this)
      .setTitle(R.string.nika_ph_g_sim)
      .setItems(labels.toTypedArray()) { _, which ->
        NikaPhone.setSavedAccount(this, if (which == 0) null else accounts[which - 1])
        build()
      }
      .show()
  }

  private fun speedDialog(digit: Char) {
    val labels = ArrayList<String>()
    labels.add(getString(R.string.nika_ph_sp_pick))
    labels.add(getString(R.string.nika_ph_sp_type))
    labels.add(getString(R.string.nika_ph_sp_clear))
    AlertDialog.Builder(this)
      .setTitle(digit.toString())
      .setItems(labels.toTypedArray()) { _, which ->
        when (which) {
          0 -> pickContact(digit)
          1 -> typeNumber(digit)
          else -> {
            NikaPhone.setSpeed(this, digit, null, null)
            build()
          }
        }
      }
      .show()
  }

  private fun typeNumber(digit: Char) {
    val field = EditText(this)
    field.inputType = InputType.TYPE_CLASS_PHONE
    field.hint = getString(R.string.nika_ph_number_hint)
    AlertDialog.Builder(this)
      .setTitle(digit.toString())
      .setView(field)
      .setPositiveButton(R.string.nika_ph_save) { _, _ ->
        val n = field.text.toString().trim()
        if (n.isNotEmpty()) NikaPhone.setSpeed(this, digit, n, "")
        build()
      }
      .setNegativeButton(R.string.nika_ph_cancel, null)
      .show()
  }

  private fun pickContact(digit: Char) {
    val list = NikaContacts.load(this)
    if (list == null || list.isEmpty()) {
      Toast.makeText(this, R.string.nika_ph_no_perm, Toast.LENGTH_LONG).show()
      return
    }
    val names = ArrayList<String>()
    for (c in list) names.add(c.name)
    AlertDialog.Builder(this)
      .setTitle(R.string.nika_ph_sp_pick)
      .setItems(names.toTypedArray()) { _, which ->
        val c = list[which]
        if (c.numbers.size == 1) {
          NikaPhone.setSpeed(this, digit, c.numbers[0], c.name)
          build()
        } else {
          AlertDialog.Builder(this)
            .setTitle(R.string.nika_ph_pick_number)
            .setItems(c.numbers.toTypedArray()) { _, w2 ->
              NikaPhone.setSpeed(this, digit, c.numbers[w2], c.name)
              build()
            }
            .show()
        }
      }
      .show()
  }
}
