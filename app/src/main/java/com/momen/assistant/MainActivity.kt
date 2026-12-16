package com.momen.assistant

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.app.AlertDialog
import android.app.SearchManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.provider.Settings
import android.speech.RecognizerIntent
import android.speech.tts.TextToSpeech
import android.view.Gravity
import android.view.View
import android.widget.*
import android.app.ActivityManager
import android.os.BatteryManager
import android.os.StatFs
import android.webkit.*
import org.json.JSONObject
import java.util.zip.*
import java.text.SimpleDateFormat
import java.util.*

class MainActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var tts: TextToSpeech

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        web = WebView(this)
        web.settings.javaScriptEnabled = true
        web.webViewClient = WebViewClient()
        web.webChromeClient = WebChromeClient()
        web.addJavascriptInterface(Bridge(), "Momen")
        web.fitsSystemWindows = true
        setContentView(web)
        tts = TextToSpeech(this) { if (it == TextToSpeech.SUCCESS) tts.language = Locale("ar") }
        requestPermissions(arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.READ_CONTACTS), 1)
        val voice = intent.getBooleanExtra("listen", false)
        web.loadUrl("file:///android_asset/" + if (voice) "MomenChat.html" else "MomenHome.html")
        if (voice) listen()
    }

    inner class Bridge {
        @JavascriptInterface fun command(t: String) = runOnUiThread { handle(t) }
        @JavascriptInterface fun listen() = runOnUiThread { this@MainActivity.listen() }
        @JavascriptInterface fun settings(access: Boolean) = runOnUiThread {
            startActivity(if (access) Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
                else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        }
        @JavascriptInterface fun stats(): String {
            val m = ActivityManager.MemoryInfo()
            getSystemService(ActivityManager::class.java).getMemoryInfo(m)
            val d = StatFs(filesDir.path)
            fun gb(x: Long) = String.format(Locale.US, "%.1f", x / 1073741824.0)
            val bat = getSystemService(BatteryManager::class.java).getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            return JSONObject().put("ram", gb(m.totalMem - m.availMem) + " / " + gb(m.totalMem))
                .put("disk", gb(d.totalBytes - d.availableBytes) + " / " + gb(d.totalBytes))
                .put("battery", "$bat%").toString()
        }
    }

    private fun bubble(s: String, mine: Boolean) =
        web.evaluateJavascript("window.momenSay && momenSay(${JSONObject.quote(s)}, $mine)", null)

    private fun handle(text: String) {
        try { run(text) } catch (e: Exception) { say("معرفتش أنفذ الأمر") }
    }

    private var doc = ""

    private fun word(text: String) {
        doc = text
        startActivityForResult(Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
            .setType("application/vnd.openxmlformats-officedocument.wordprocessingml.document")
            .putExtra(Intent.EXTRA_TITLE, "momen.docx"), 3)
    }

    private fun writeDocx(uri: Uri) {
        val safe = doc.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
        val parts = mapOf(
            "[Content_Types].xml" to """<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types"><Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/><Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>""",
            "_rels/.rels" to """<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships"><Relationship Id="r1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/></Relationships>""",
            "word/document.xml" to """<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body><w:p><w:pPr><w:bidi/></w:pPr><w:r><w:rPr><w:rtl/></w:rPr><w:t>$safe</w:t></w:r></w:p></w:body></w:document>""")
        ZipOutputStream(contentResolver.openOutputStream(uri)!!).use { z ->
            for ((name, xml) in parts) { z.putNextEntry(ZipEntry(name)); z.write(xml.toByteArray()); z.closeEntry() }
        }
        say("حفظت ملف الوورد")
    }

    override fun onNewIntent(i: Intent) {
        super.onNewIntent(i)
        if (i.getBooleanExtra("listen", false)) listen()
    }

    private fun listen() {
        val i = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ar-EG")
        try { startActivityForResult(i, 2) } catch (e: Exception) { say("ثبّت خدمة التعرف على الصوت من جوجل") }
    }

    override fun onActivityResult(code: Int, result: Int, data: Intent?) {
        if (result != RESULT_OK) return
        if (code == 3) { data?.data?.let { writeDocx(it) }; return }
        if (code != 2) return
        val text = data?.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS)?.firstOrNull() ?: return
        handle(text)
    }

    private fun say(s: String) {
        bubble(s, false)
        tts.speak(s, TextToSpeech.QUEUE_FLUSH, null, "m")
    }

    private fun norm(s: String) = s.lowercase()
        .replace(Regex("[\u064B-\u0652]"), "")
        .replace(Regex("[أإآ]"), "ا").replace('ة', 'ه').replace('ى', 'ي')
        .map { if (it in '٠'..'٩') '0' + (it - '٠') else it }.joinToString("").trim()

    private fun after(s: String, vararg keys: String): String? {
        for (k in keys) if (s.startsWith("$k ")) return s.removePrefix("$k ").trim()
        return null
    }

    private fun run(spoken: String) {
        val t = norm(spoken).removePrefix("يا مومن").removePrefix("يا مؤمن").trim()
        bubble(spoken, true)
        if (spoken.contains("وورد")) return word(spoken.substringAfter("وورد").trim())
        after(t, "افتح", "شغل")?.let { return openApp(it) }
        after(t, "اتصل ب", "اتصل علي", "اتصل", "كلم")?.let { return call(it) }
        after(t, "ابعت رساله ل", "ابعت رساله")?.let { return sms(it) }
        after(t, "ابحث عن", "دور علي")?.let {
            startActivity(Intent(Intent.ACTION_WEB_SEARCH).putExtra(SearchManager.QUERY, it))
            return
        }
        if (t.contains("منبه") || t.startsWith("صحيني")) return alarm(t)
        if (t.contains("الساعه كام")) return say(SimpleDateFormat("h:mm a", Locale("ar")).format(Date()))
        when (t) {
            "ارجع" -> control { it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK) }
            "الرئيسيه" -> control { it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME) }
            "الاشعارات" -> control { it.performGlobalAction(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS) }
            "انزل" -> control { it.scroll(true) }
            "اطلع" -> control { it.scroll(false) }
            else -> {
                val target = after(spoken, "دوس على", "دوس علي", "اضغط على", "اضغط علي")
                    ?: return say("لسه متعلمتش الأمر ده")
                confirm("أضغط على $target؟") { control { it.click(target) } }
            }
        }
    }

    private fun control(action: (ControlService) -> Boolean) {
        val s = ControlService.instance ?: return say("فعّل التحكم في الهاتف الأول")
        moveTaskToBack(true)
        Handler(Looper.getMainLooper()).postDelayed({
            if (!action(s)) tts.speak("معرفتش أنفذ", TextToSpeech.QUEUE_FLUSH, null, "m")
        }, 800)
    }

    private fun confirm(q: String, yes: () -> Unit) {
        say(q)
        AlertDialog.Builder(this).setMessage(q)
            .setPositiveButton("أيوه") { _, _ -> yes() }.setNegativeButton("لا", null).show()
    }

    private fun openApp(name: String) {
        val known = mapOf("واتساب" to "whatsapp", "الواتساب" to "whatsapp", "الواتس" to "whatsapp",
            "يوتيوب" to "youtube", "اليوتيوب" to "youtube", "فيسبوك" to "facebook",
            "الكاميرا" to "camera", "الاعدادات" to "settings", "كروم" to "chrome")
        val wanted = known[name] ?: name
        val main = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(main, 0)
        val app = apps.firstOrNull { norm(it.loadLabel(packageManager).toString()) == wanted }
            ?: apps.firstOrNull {
                norm(it.loadLabel(packageManager).toString()).contains(wanted) ||
                    it.activityInfo.packageName.contains(wanted)
            } ?: return say("مش لاقي تطبيق $name")
        packageManager.getLaunchIntentForPackage(app.activityInfo.packageName)?.let { startActivity(it) }
    }

    private fun number(name: String): String? {
        if (checkSelfPermission(Manifest.permission.READ_CONTACTS) != 0) return null
        contentResolver.query(Phone.CONTENT_URI, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null, null)?.use {
            var partial: String? = null
            while (it.moveToNext()) {
                val n = norm(it.getString(0) ?: continue)
                if (n == name) return it.getString(1)
                if (partial == null && n.contains(name)) partial = it.getString(1)
            }
            return partial
        }
        return null
    }

    private fun call(name: String) {
        val n = number(name) ?: return say("مش لاقي $name في جهات الاتصال")
        startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + Uri.encode(n))))
    }

    private fun sms(rest: String) {
        val parts = rest.split(" قول ", limit = 2)
        val n = number(parts[0].trim()) ?: return say("قول: ابعت رسالة ل، وبعدين الاسم، وبعدين قول، والرسالة")
        startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(n)))
            .putExtra("sms_body", parts.getOrElse(1) { "" }))
    }

    private fun alarm(t: String) {
        val m = Regex("(\\d{1,2})(?::(\\d{2}))?").find(t) ?: return say("قول الساعة بالأرقام، مثلاً صحيني الساعة 7")
        var h = m.groupValues[1].toInt()
        if ((t.contains("مساء") || t.contains("بالليل")) && h < 12) h += 12
        val min = m.groupValues[2].toIntOrNull() ?: 0
        if (h > 23 || min > 59) return say("الوقت مش مظبوط")
        startActivity(Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, h).putExtra(AlarmClock.EXTRA_MINUTES, min))
    }

    override fun onDestroy() {
        tts.shutdown()
        super.onDestroy()
    }
}
