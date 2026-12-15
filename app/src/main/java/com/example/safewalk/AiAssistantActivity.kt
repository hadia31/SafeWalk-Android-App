package com.example.safewalk

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.telephony.SmsManager
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class AiAssistantActivity : AppCompatActivity() {

    private lateinit var chatContainer: LinearLayout
    private lateinit var scrollChat: ScrollView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_ai_assistant)

        chatContainer = findViewById(R.id.chatContainer)
        scrollChat = findViewById(R.id.scrollChat)
        val etMsg = findViewById<EditText>(R.id.etAiMessage)
        val btnSend = findViewById<Button>(R.id.btnAiSend)
        val btnFollowed = findViewById<Button>(R.id.btnPromptFollowed)
        val btnHelplines = findViewById<Button>(R.id.btnPromptHelplines)
        val btnSosNow = findViewById<Button>(R.id.btnAiSendSos)

        // Initial Welcome Message on Left
        addChatBubble(
            "Hello! I am your SafeWalk AI Assistant. I'm here to help you stay safe. How can I assist you with your safety today?",
            isUser = false
        )

        fun askAi(question: String) {
            // User ka message RIGHT side par show karein
            addChatBubble(question, isUser = true)

            val q = question.lowercase().trim()
            val reply = when {
                q == "hi" || q == "hello" || q == "heelo" || q == "salam" || q == "assalam o alaikum" ->
                    "Hello! I am your SafeWalk AI Assistant. I'm here to help you stay safe. How can I assist you with your safety today?"
                q.contains("followed") ->
                    "1. Move immediately toward a crowded, well-lit shop, bank, or petrol pump.\n2. Do NOT go home directly.\n3. Call a trusted contact or tap 'Send SOS Now' above."
                q.contains("helpline") ->
                    "Pakistan Emergency Helplines:\n• Police Emergency: 15\n• Rescue / Ambulance: 1122\n• Women Helpline: 1043\n• Motorway Police: 130"
                q.contains("safe") || q.contains("route") ->
                    "Stick to Main Commercial Roads with active streetlights and CCTV (Safety Score 90/100). Avoid isolated shortcuts."
                else ->
                    "Stay calm and keep moving toward a well-lit public area. Your live GPS is active—tap 'Send SOS Now' above if you need immediate help."
            }

            // AI ka jawab LEFT side par show karein
            addChatBubble(reply, isUser = false)
        }

        btnSend.setOnClickListener {
            val text = etMsg.text.toString().trim()
            if (text.isNotEmpty()) {
                askAi(text)
                etMsg.text.clear()
            }
        }

        btnFollowed.setOnClickListener {
            askAi("I feel followed - what should I do?")
        }

        btnHelplines.setOnClickListener {
            askAi("Emergency Helplines (Pakistan)")
        }

        btnSosNow.setOnClickListener {
            val prefs = getSharedPreferences("SafeWalkPrefs", Context.MODE_PRIVATE)
            val contacts = prefs.getStringSet("contacts_set", emptySet()) ?: emptySet()
            if (contacts.isEmpty()) {
                Toast.makeText(this, "Please add Trusted Contacts first!", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }
            if (ContextCompat.checkSelfPermission(this, Manifest.permission.SEND_SMS) == PackageManager.PERMISSION_GRANTED) {
                val sms = SmsManager.getDefault()
                for (entry in contacts) {
                    val phone = entry.substringAfter("-").trim()
                    if (phone.isNotEmpty()) {
                        sms.sendTextMessage(phone, null, "🚨 URGENT SOS from SafeWalk! I need immediate help.", null, null)
                    }
                }
                Toast.makeText(this, "🚨 SOS Sent to All Trusted Contacts!", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun addChatBubble(text: String, isUser: Boolean) {
        val wrapper = LinearLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                topMargin = 14
                bottomMargin = 6
            }
            gravity = if (isUser) Gravity.END else Gravity.START
        }

        val bubbleBg = GradientDrawable().apply {
            cornerRadius = 36f
            setColor(if (isUser) Color.parseColor("#10B981") else Color.parseColor("#FFFFFF"))
        }

        val tv = TextView(this).apply {
            this.text = text
            textSize = 14f
            setTextColor(if (isUser) Color.WHITE else Color.parseColor("#0F172A"))
            background = bubbleBg
            setPadding(36, 24, 36, 24)
            maxWidth = (resources.displayMetrics.widthPixels * 0.78).toInt()
            elevation = 2f
        }

        wrapper.addView(tv)
        chatContainer.addView(wrapper)
        scrollChat.post { scrollChat.fullScroll(View.FOCUS_DOWN) }
    }
}
