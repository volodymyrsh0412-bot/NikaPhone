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

import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.CallLog
import android.provider.ContactsContract
import android.text.format.DateUtils

/** The list of calls (the journal of the system). */
object NikaCallLog {
  class Item(
    @JvmField val id: Long,
    @JvmField val number: String,
    @JvmField val type: Int,
    @JvmField val date: Long,
    @JvmField val duration: Long,
    @JvmField val name: String,
  )

  /** Returns the newest calls, or null when there is no permission. */
  @JvmStatic
  fun load(c: Context, onlyNumber: String?): List<Item>? {
    val out = ArrayList<Item>()
    try {
      val cols = arrayOf(CallLog.Calls._ID, CallLog.Calls.NUMBER, CallLog.Calls.TYPE, CallLog.Calls.DATE, CallLog.Calls.DURATION, CallLog.Calls.CACHED_NAME)
      var where: String? = null
      var args: Array<String>? = null
      if (!onlyNumber.isNullOrEmpty()) {
        where = CallLog.Calls.NUMBER + "=?"
        args = arrayOf(onlyNumber)
      }
      val cur = c.contentResolver.query(CallLog.Calls.CONTENT_URI, cols, where, args, CallLog.Calls.DATE + " DESC")
      if (cur == null) return null
      val names = HashMap<String, String>()
      try {
        while (cur.moveToNext() && out.size < 500) {
          val number = cur.getString(1) ?: ""
          var name = cur.getString(5) ?: ""
          if (name.isEmpty() && number.isNotEmpty()) {
            if (names.containsKey(number)) {
              name = names[number] ?: ""
            } else {
              name = NikaPhone.lookupName(c, number) ?: ""
              names[number] = name
            }
          }
          out.add(Item(cur.getLong(0), number, cur.getInt(2), cur.getLong(3), cur.getLong(4), name))
        }
      } finally {
        cur.close()
      }
    } catch (e: SecurityException) {
      return null
    } catch (e: Throwable) {
      return out
    }
    return out
  }

  @JvmStatic
  fun typeText(c: Context, type: Int): String =
    when (type) {
      CallLog.Calls.MISSED_TYPE -> c.getString(R.string.nika_ph_t_missed)
      CallLog.Calls.INCOMING_TYPE -> c.getString(R.string.nika_ph_t_in)
      CallLog.Calls.OUTGOING_TYPE -> c.getString(R.string.nika_ph_t_out)
      CallLog.Calls.REJECTED_TYPE -> c.getString(R.string.nika_ph_t_rej)
      CallLog.Calls.BLOCKED_TYPE -> c.getString(R.string.nika_ph_t_blocked)
      CallLog.Calls.VOICEMAIL_TYPE -> c.getString(R.string.nika_ph_t_vm)
      else -> c.getString(R.string.nika_ph_t_other)
    }

  /** The name, or the number, or the words "unknown number". */
  @JvmStatic
  fun who(c: Context, item: Item): String {
    if (item.name.isNotEmpty()) return item.name
    if (item.number.isNotEmpty()) return item.number
    return c.getString(R.string.nika_ph_unknown)
  }

  @JvmStatic
  fun whenText(c: Context, date: Long): String {
    val flags = DateUtils.FORMAT_SHOW_TIME or DateUtils.FORMAT_SHOW_DATE or DateUtils.FORMAT_ABBREV_ALL
    if (DateUtils.isToday(date)) {
      return c.getString(R.string.nika_ph_today) + " " + DateUtils.formatDateTime(c, date, DateUtils.FORMAT_SHOW_TIME)
    }
    return DateUtils.formatDateTime(c, date, flags)
  }

  /** "Missed, Ivan, today 14:05". */
  @JvmStatic
  fun describe(c: Context, item: Item): String = typeText(c, item.type) + ", " + who(c, item) + ", " + whenText(c, item.date)

  /** One row of the list: the newest call of a person and all the calls of this person. */
  class Group(@JvmField val head: Item, @JvmField val ids: ArrayList<Long>, @JvmField var count: Int)

  /**
   * Joins the calls of one number in one row (the newest call stays on top; the order of the rows is by the newest call).
   * With group = false every call is a row.
   */
  @JvmStatic
  fun group(list: List<Item>, group: Boolean): List<Group> {
    val out = ArrayList<Group>()
    val byKey = HashMap<String, Group>()
    for (item in list) {
      val key = if (group && item.number.isNotEmpty()) item.number else ""
      val g = if (key.isEmpty()) null else byKey[key]
      if (g == null) {
        val ng = Group(item, arrayListOf(item.id), 1)
        out.add(ng)
        if (key.isNotEmpty()) byKey[key] = ng
      } else {
        g.ids.add(item.id)
        g.count++
      }
    }
    return out
  }

  /** "Incoming, Ivan, today 14:05" and, when there are several calls of the person, ", calls: 10". */
  @JvmStatic
  fun describeGroup(c: Context, g: Group): String {
    val base = describe(c, g.head)
    return if (g.count > 1) base + ", " + c.getString(R.string.nika_ph_calls_n, g.count) else base
  }

  @JvmStatic
  fun delete(c: Context, ids: List<Long>): Boolean {
    if (ids.isEmpty()) return true
    try {
      val sb = StringBuilder()
      for (id in ids) {
        if (sb.isNotEmpty()) sb.append(',')
        sb.append(id)
      }
      c.contentResolver.delete(CallLog.Calls.CONTENT_URI, CallLog.Calls._ID + " IN (" + sb.toString() + ")", null)
      return true
    } catch (e: Throwable) {
      return false
    }
  }
}

/** The contacts of the phone. */
object NikaContacts {
  class Contact(
    @JvmField val id: Long,
    @JvmField val name: String,
    @JvmField val numbers: ArrayList<String>,
    @JvmField val src: ArrayList<String> = ArrayList<String>(),
  )

  private const val HIDDEN = "hidden_src"

  private fun prefs(c: Context) = c.getSharedPreferences("nika_phone", Context.MODE_PRIVATE)

  private fun tail(n: String): String {
    val d = n.filter { it.isDigit() }
    return if (d.length > 9) d.substring(d.length - 9) else d
  }

  /** Where the raw contact lives: Phone, Google, SIM, WhatsApp, Viber or the name of the account. */
  private fun sourceName(type: String?, name: String?): String {
    val t = (type ?: "").lowercase()
    if (t.isEmpty() || t.contains("local") || t.contains("sec.contact.phone") || t.contains("phone")) return "Телефон"
    if (t.contains("sim")) return "SIM"
    if (t == "com.google") return "Google" + (if (name.isNullOrEmpty()) "" else " " + name)
    if (t.contains("whatsapp")) return "WhatsApp"
    if (t.contains("viber")) return "Viber"
    return if (name.isNullOrEmpty()) t.substringAfterLast('.') else t.substringAfterLast('.') + " " + name
  }

  /** The contact ids of the phone book with the sources where each of them is kept. */
  private fun sourcesById(c: Context): HashMap<Long, ArrayList<String>> {
    val out = HashMap<Long, ArrayList<String>>()
    try {
      val cur =
        c.contentResolver.query(
          ContactsContract.RawContacts.CONTENT_URI,
          arrayOf(
            ContactsContract.RawContacts.CONTACT_ID,
            ContactsContract.RawContacts.ACCOUNT_TYPE,
            ContactsContract.RawContacts.ACCOUNT_NAME,
          ),
          ContactsContract.RawContacts.DELETED + "=0",
          null,
          null,
        )
      if (cur != null) {
        try {
          while (cur.moveToNext()) {
            val label = sourceName(cur.getString(1), cur.getString(2))
            val l = out.getOrPut(cur.getLong(0)) { ArrayList<String>() }
            if (!l.contains(label)) l.add(label)
          }
        } finally {
          cur.close()
        }
      }
    } catch (e: Throwable) {
      // the sources are an extra
    }
    return out
  }

  /** The contacts kept on the SIM cards (they are not always in the phone book of the phone). */
  private fun simContacts(c: Context): List<Triple<String, String, String>> {
    val out = ArrayList<Triple<String, String, String>>()
    val uris = ArrayList<Pair<android.net.Uri, String>>()
    try {
      val sm = c.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? android.telephony.SubscriptionManager
      val subs = sm?.activeSubscriptionInfoList
      if (subs != null) {
        for (si in subs) {
          uris.add(Pair(android.net.Uri.parse("content://icc/adn/subId/" + si.subscriptionId), "SIM " + (si.simSlotIndex + 1)))
        }
      }
    } catch (e: Throwable) {
      // no permission: the plain address is tried below
    }
    if (uris.isEmpty()) uris.add(Pair(android.net.Uri.parse("content://icc/adn"), "SIM"))
    for (u in uris) {
      try {
        val cur = c.contentResolver.query(u.first, null, null, null, null) ?: continue
        try {
          val ni = cur.getColumnIndex("name")
          val nu = cur.getColumnIndex("number")
          if (ni < 0 || nu < 0) continue
          while (cur.moveToNext()) {
            val number = cur.getString(nu) ?: ""
            if (number.isEmpty()) continue
            out.add(Triple(cur.getString(ni) ?: "", number, u.second))
          }
        } finally {
          cur.close()
        }
      } catch (e: Throwable) {
        // this SIM card has no readable list
      }
    }
    return out
  }

  /** The names of all sources that have contacts now (for the "where from" choice). */
  @JvmStatic
  fun sources(c: Context): List<String> {
    val all = LinkedHashSet<String>()
    val list = loadAll(c) ?: return ArrayList<String>()
    for (x in list) all.addAll(x.src)
    return ArrayList<String>(all)
  }

  @JvmStatic
  fun hidden(c: Context): Set<String> = prefs(c).getStringSet(HIDDEN, emptySet()) ?: emptySet()

  @JvmStatic
  fun setHidden(c: Context, h: Set<String>) {
    prefs(c).edit().putStringSet(HIDDEN, HashSet<String>(h)).apply()
  }

  /** Returns the contacts with numbers in the order of the alphabet, or null when there is no permission. */
  @JvmStatic
  fun load(c: Context): List<Contact>? {
    val all = loadAll(c) ?: return null
    val hid = hidden(c)
    if (hid.isEmpty()) return all
    val out = ArrayList<Contact>()
    for (x in all) {
      if (x.src.isEmpty() || x.src.any { !hid.contains(it) }) out.add(x)
    }
    return out
  }

  private fun loadAll(c: Context): List<Contact>? {
    val map = LinkedHashMap<Long, Contact>()
    val src = sourcesById(c)
    try {
      val cols =
        arrayOf(
          ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
          ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
          ContactsContract.CommonDataKinds.Phone.NUMBER,
        )
      val cur =
        c.contentResolver.query(
          ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
          cols,
          null,
          null,
          ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME + " COLLATE LOCALIZED ASC",
        )
      if (cur == null) return null
      try {
        while (cur.moveToNext()) {
          val id = cur.getLong(0)
          val name = cur.getString(1) ?: ""
          val number = cur.getString(2) ?: ""
          if (number.isEmpty()) continue
          var contact = map[id]
          if (contact == null) {
            contact = Contact(id, if (name.isEmpty()) number else name, ArrayList<String>(), src[id] ?: ArrayList<String>())
            map[id] = contact
          }
          if (!contact.numbers.contains(number)) contact.numbers.add(number)
        }
      } finally {
        cur.close()
      }
    } catch (e: SecurityException) {
      return null
    } catch (e: Throwable) {
      return ArrayList<Contact>(map.values)
    }
    val out = ArrayList<Contact>(map.values)
    // the SIM cards: a person who is already in the phone book gets the label "SIM", the others are added
    try {
      val byTail = HashMap<String, Contact>()
      for (x in out) for (n in x.numbers) byTail[tail(n)] = x
      var fake = -1000L
      val extra = LinkedHashMap<String, Contact>()
      for (t in simContacts(c)) {
        val found = byTail[tail(t.second)]
        if (found != null) {
          if (!found.src.contains(t.third)) found.src.add(t.third)
        } else {
          val key = t.first + "|" + t.third
          var x = extra[key]
          if (x == null) {
            x = Contact(fake--, if (t.first.isEmpty()) t.second else t.first, ArrayList<String>(), arrayListOf(t.third))
            extra[key] = x
          }
          if (!x.numbers.contains(t.second)) x.numbers.add(t.second)
        }
      }
      if (extra.isNotEmpty()) {
        out.addAll(extra.values)
        val coll = java.text.Collator.getInstance()
        out.sortWith(Comparator { a, b -> coll.compare(a.name, b.name) })
      }
    } catch (e: Throwable) {
      // the SIM cards are an extra
    }
    return out
  }

  @JvmStatic
  fun delete(c: Context, id: Long): Boolean {
    try {
      val uri = ContentUris.withAppendedId(ContactsContract.Contacts.CONTENT_URI, id)
      return c.contentResolver.delete(uri, null, null) > 0
    } catch (e: Throwable) {
      return false
    }
  }

  @JvmStatic
  fun rename(c: Context, id: Long, name: String): Boolean {
    try {
      val where = ContactsContract.Data.CONTACT_ID + "=? AND " + ContactsContract.Data.MIMETYPE + "=?"
      val args = arrayOf(id.toString(), ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
      val values = ContentValues()
      values.put(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, name)
      values.putNull(ContactsContract.CommonDataKinds.StructuredName.FAMILY_NAME)
      values.putNull(ContactsContract.CommonDataKinds.StructuredName.MIDDLE_NAME)
      values.putNull(ContactsContract.CommonDataKinds.StructuredName.PREFIX)
      values.putNull(ContactsContract.CommonDataKinds.StructuredName.SUFFIX)
      values.put(ContactsContract.CommonDataKinds.StructuredName.DISPLAY_NAME, name)
      val changed = c.contentResolver.update(ContactsContract.Data.CONTENT_URI, values, where, args)
      if (changed > 0) return true
      // the contact had no name row: add one to its first raw contact
      var rawId = -1L
      val cur =
        c.contentResolver.query(
          ContactsContract.RawContacts.CONTENT_URI,
          arrayOf(ContactsContract.RawContacts._ID),
          ContactsContract.RawContacts.CONTACT_ID + "=?",
          arrayOf(id.toString()),
          null,
        )
      if (cur != null) {
        try {
          if (cur.moveToFirst()) rawId = cur.getLong(0)
        } finally {
          cur.close()
        }
      }
      if (rawId < 0) return false
      val add = ContentValues()
      add.put(ContactsContract.Data.RAW_CONTACT_ID, rawId)
      add.put(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
      add.put(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, name)
      return c.contentResolver.insert(ContactsContract.Data.CONTENT_URI, add) != null
    } catch (e: Throwable) {
      return false
    }
  }

  @JvmStatic
  fun add(c: Context, name: String, number: String): Boolean {
    try {
      val ops = ArrayList<ContentProviderOperation>()
      ops.add(
        ContentProviderOperation.newInsert(ContactsContract.RawContacts.CONTENT_URI)
          .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
          .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
          .build()
      )
      ops.add(
        ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
          .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
          .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.StructuredName.CONTENT_ITEM_TYPE)
          .withValue(ContactsContract.CommonDataKinds.StructuredName.GIVEN_NAME, name)
          .build()
      )
      ops.add(
        ContentProviderOperation.newInsert(ContactsContract.Data.CONTENT_URI)
          .withValueBackReference(ContactsContract.Data.RAW_CONTACT_ID, 0)
          .withValue(ContactsContract.Data.MIMETYPE, ContactsContract.CommonDataKinds.Phone.CONTENT_ITEM_TYPE)
          .withValue(ContactsContract.CommonDataKinds.Phone.NUMBER, number)
          .withValue(ContactsContract.CommonDataKinds.Phone.TYPE, ContactsContract.CommonDataKinds.Phone.TYPE_MOBILE)
          .build()
      )
      c.contentResolver.applyBatch(ContactsContract.AUTHORITY, ops)
      return true
    } catch (e: Throwable) {
      return false
    }
  }
}
