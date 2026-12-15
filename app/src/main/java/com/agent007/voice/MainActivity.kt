package com.agent007.voice

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import org.json.JSONArray
import org.json.JSONObject
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

class MainActivity : AppCompatActivity(), TextToSpeech.OnInitListener {

    private lateinit var tts: TextToSpeech
    private var speechRecognizer: SpeechRecognizer? = null
    private lateinit var statusText: TextView
    private lateinit var chatLog: TextView
    private lateinit var nameInput: EditText
    private lateinit var apiKeyInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val prefs = getSharedPreferences("AgentPrefs", Context.MODE_PRIVATE)
        val savedName = prefs.getString("agent_name", "Agent 007") ?: "Agent 007"
        val savedKey = prefs.getString("api_key", "") ?: ""

        val scroll = ScrollView(this)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 64, 48, 48)
        }

        val title = TextView(this).apply {
            text = "Shaxsiy AI Agent"
            textSize = 22f
            gravity = Gravity.CENTER
        }

        nameInput = EditText(this).apply {
            hint = "Agent ismi (masalan: Jarvis)"
            setText(savedName)
        }

        apiKeyInput = EditText(this).apply {
            hint = "Gemini API kalitini shu yerga qo'ying"
            setText(savedKey)
        }

        val saveBtn = Button(this).apply {
            text = "Ism va Kalitni Saqlash"
            setOnClickListener {
                val newName = nameInput.text.toString().trim().ifEmpty { "Agent 007" }
                val newKey = apiKeyInput.text.toString().trim()
                prefs.edit().putString("agent_name", newName).putString("api_key", newKey).apply()
                Toast.makeText(this@MainActivity, "Saqlandi! Ismim: $newName", Toast.LENGTH_SHORT).show()
            }
        }

        statusText = TextView(this).apply {
            text = "Holat: Tayyor"
            textSize = 16f
            setPadding(0, 32, 0, 16)
        }

        val talkBtn = Button(this).apply {
            text = "🎙 GAPIRISH"
            textSize = 18f
            setPadding(32, 32, 32, 32)
            setOnClickListener { checkPermissionAndListen() }
        }

        chatLog = TextView(this).apply {
            text = "Suhbat tarixi shu yerda ko'rinadi..."
            textSize = 15f
            setPadding(0, 32, 0, 0)
        }

        layout.addView(title)
        layout.addView(nameInput)
        layout.addView(apiKeyInput)
        layout.addView(saveBtn)
        layout.addView(statusText)
        layout.addView(talkBtn)
        layout.addView(chatLog)
        scroll.addView(layout)
        setContentView(scroll)

        tts = TextToSpeech(this, this)
    }

    override fun onInit(status: Int) {
        if (status == TextToSpeech.SUCCESS) {
            tts.language = Locale.getDefault()
        }
    }

    private fun checkPermissionAndListen() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.RECORD_AUDIO), 101)
            return
        }
        startListening()
    }

    private fun startListening() {
        speechRecognizer?.destroy()
        speechRecognizer = SpeechRecognizer.createSpeechRecognizer(this)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, "uz-UZ")
        }

        speechRecognizer?.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { statusText.text = "Holat: Eshityapman..." }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { statusText.text = "Holat: O'ylayapman..." }
            override fun onError(error: Int) { statusText.text = "Holat: Ovoz eshitilmadi (kod: $error)" }
            override fun onPartialResults(partialResults: Bundle?) {}
            override fun onEvent(eventType: Int, params: Bundle?) {}

            override fun onResults(results: Bundle?) {
                val matches = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                val userText = matches?.firstOrNull() ?: return
                chatLog.text = "Siz: $userText\n\nJavob kutilmoqda..."
                processCommand(userText)
            }
        })
        speechRecognizer?.startListening(intent)
    }

    private fun processCommand(userText: String) {
        val prefs = getSharedPreferences("AgentPrefs", Context.MODE_PRIVATE)
        var agentName = prefs.getString("agent_name", "Agent 007") ?: "Agent 007"
        val apiKey = prefs.getString("api_key", "") ?: ""

        val lower = userText.lowercase()
        if (lower.contains("sening isming ") || (lower.contains("ismingni ") && lower.contains("qil"))) {
            val newName = userText.substringAfterLast("isming ", "").replace("bo'lsin", "").replace("qil", "").trim()
            if (newName.isNotEmpty()) {
                agentName = newName.replaceFirstChar { it.uppercase() }
                prefs.edit().putString("agent_name", agentName).apply()
                nameInput.setText(agentName)
            }
        }

        if (apiKey.isEmpty()) {
            val msg = "Iltimos, avval Gemini API kalitini kiriting va saqlang."
            statusText.text = "Holat: API kalit yo'q"
            chatLog.text = "Siz: $userText\n\n$agentName: $msg"
            speak(msg)
            return
        }

        Thread {
            try {
                val url = URL("https://generativelanguage.googleapis.com/v1beta/models/gemini-2.5-flash:generateContent?key=$apiKey")
                val conn = (url.openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    setRequestProperty("Content-Type", "application/json")
                    doOutput = true
                }

                val prompt = "Sening isming $agentName. Sen foydalanuvchining shaxsiy telefon yordamchisisan. Qisqa, aniq va o'zbek tilida javob ber. Foydalanuvchi gapi: $userText"
                val jsonBody = JSONObject().apply {
                    put("contents", JSONArray().put(JSONObject().apply {
                        put("parts", JSONArray().put(JSONObject().put("text", prompt)))
                    }))
                }

                OutputStreamWriter(conn.outputStream).use { it.write(jsonBody.toString()) }
                val responseText = conn.inputStream.bufferedReader().readText()
                val reply = JSONObject(responseText)
                    .getJSONArray("candidates").getJSONObject(0)
                    .getJSONObject("content").getJSONArray("parts")
                    .getJSONObject(0).getString("text")

                runOnUiThread {
                    statusText.text = "Holat: Tayyor"
                    chatLog.text = "Siz: $userText\n\n$agentName: $reply"
                    speak(reply)
                }
            } catch (e: Exception) {
                runOnUiThread {
                    statusText.text = "Holat: Xatolik yuz berdi"
                    chatLog.text = "Siz: $userText\n\nXatolik: ${e.message}"
                }
            }
        }.start()
    }

    private fun speak(text: String) {
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, "agent_reply")
    }

    override fun onDestroy() {
        speechRecognizer?.destroy()
        tts.stop()
        tts.shutdown()
        super.onDestroy()
    }
}
