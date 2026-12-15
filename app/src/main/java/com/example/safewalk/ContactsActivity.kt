package com.example.safewalk

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

class ContactsActivity : AppCompatActivity() {

    private val contactList = ArrayList<String>()
    private lateinit var contactsContainer: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_contacts)

        val btnBack = findViewById<TextView>(R.id.btnBackContacts)
        val etName = findViewById<EditText>(R.id.etContactName)
        val etPhone = findViewById<EditText>(R.id.etContactPhone)
        val btnAdd = findViewById<Button>(R.id.btnAddContact)
        contactsContainer = findViewById(R.id.contactsCardContainer)

        btnBack.setOnClickListener { finish() }

        val prefs = getSharedPreferences("SafeWalkPrefs", Context.MODE_PRIVATE)
        val savedSet = prefs.getStringSet("contacts_set", emptySet()) ?: emptySet()
        contactList.addAll(savedSet)

        renderContactsList(prefs)

        btnAdd.setOnClickListener {
            val name = etName.text.toString().trim()
            val phone = etPhone.text.toString().trim()
            if (name.isEmpty() || phone.isEmpty()) {
                Toast.makeText(this, "Enter both name and phone", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            val entry = "$name - $phone"
            contactList.add(entry)
            prefs.edit().putStringSet("contacts_set", contactList.toSet()).apply()
            renderContactsList(prefs)
            etName.text.clear()
            etPhone.text.clear()
            Toast.makeText(this, "Contact Added!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun renderContactsList(prefs: android.content.SharedPreferences) {
        contactsContainer.removeAllViews()
        val inflater = LayoutInflater.from(this)

        for (i in contactList.indices) {
            val entry = contactList[i]
            val row = inflater.inflate(R.layout.item_contact_row, contactsContainer, false)
            row.findViewById<TextView>(R.id.tvContactText).text = entry

            val phone = entry.substringAfter("-").trim()
            row.findViewById<TextView>(R.id.btnCallContact).setOnClickListener {
                val dialIntent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))
                startActivity(dialIntent)
            }

            row.findViewById<TextView>(R.id.btnDeleteContact).setOnClickListener {
                contactList.removeAt(i)
                prefs.edit().putStringSet("contacts_set", contactList.toSet()).apply()
                renderContactsList(prefs)
                Toast.makeText(this, "Contact Removed", Toast.LENGTH_SHORT).show()
            }

            contactsContainer.addView(row)

            // Thin divider between rows
            if (i < contactList.size - 1) {
                val divider = View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        2
                    )
                    setBackgroundColor(android.graphics.Color.parseColor("#F1F5F9"))
                }
                contactsContainer.addView(divider)
            }
        }
    }
}
