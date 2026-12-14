package com.example.aiquiz

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class MainActivity : AppCompatActivity() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val prefs by lazy { getSharedPreferences("ai_quiz_settings", Context.MODE_PRIVATE) }
    private lateinit var question: EditText
    private lateinit var answer: TextView
    private lateinit var endpoint: EditText
    private lateinit var model: EditText
    private lateinit var apiKey: EditText
    private lateinit var status: TextView
    private lateinit var practiceInput: EditText
    private lateinit var studyMode: Spinner
    private var paused = false
    private val history = mutableListOf<Pair<String, String>>()
    private var historyIndex = -1
    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(75, TimeUnit.SECONDS).build()

    private val imagePicker = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) recognizeImage(uri)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadHistory()
        buildUi()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(12))
            setBackgroundColor(0xFFF4F6FA.toInt())
        }
        val header = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        header.addView(TextView(this).apply {
            text = "学习通 AI 学习助手"; textSize = 25f; setTextColor(0xFF17243B.toInt())
            setTypeface(null, android.graphics.Typeface.BOLD)
        })
        header.addView(TextView(this).apply {
            text = "课程理解 · 章节巩固 · 考后复盘 · 中文 OCR"; textSize = 13f
            setTextColor(0xFF68758A.toInt()); setPadding(0, dp(3), 0, dp(12))
        })
        root.addView(header)
        val scroll = ScrollView(this)
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        body.addView(section("AI 服务"))
        val provider = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("DeepSeek", "OpenAI 兼容接口", "自定义接口"))
            onItemSelectedListener = object : android.widget.AdapterView.OnItemSelectedListener {
                override fun onNothingSelected(parent: android.widget.AdapterView<*>?) {}
                override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) {
                    if (position == 0) { endpoint.setText("https://api.deepseek.com/chat/completions"); model.setText("deepseek-chat") }
                    if (position == 1) { endpoint.setText("https://api.openai.com/v1/chat/completions"); model.setText("gpt-4o-mini") }
                }
            }
        }
        body.addView(provider)
        endpoint = edit("完整接口地址，例如 https://api.deepseek.com/chat/completions")
        model = edit("模型名称")
        apiKey = edit("API Key（仅保留在本次运行内）", true)
        endpoint.setText(prefs.getString("endpoint", "https://api.deepseek.com/chat/completions"))
        model.setText(prefs.getString("model", "deepseek-chat"))
        body.addView(endpoint); body.addView(model); body.addView(apiKey)
        body.addView(button("保存接口地址和模型") {
            prefs.edit().putString("endpoint", endpoint.text.toString().trim())
                .putString("model", model.text.toString().trim()).apply()
            toast("设置已保存；API Key 不会写入本地")
        })

        body.addView(section("学习场景"))
        studyMode = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("课程内容理解", "章节练习与知识点巩固", "考后复盘与错题解析"))
        }
        body.addView(studyMode)
        body.addView(section("题目内容"))
        question = EditText(this).apply {
            hint = "在这里输入或粘贴题目，也可以选择截图识别…"
            minLines = 4; gravity = Gravity.TOP; textSize = 16f
            setPadding(dp(14), dp(12), dp(14), dp(12)); setBackgroundColor(0xFFFFFFFF.toInt())
        }
        body.addView(question, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
        val imageRow = LinearLayout(this)
        imageRow.addView(button("选择截图 OCR") { imagePicker.launch("image/*") }, LinearLayout.LayoutParams(0, -2, 1f))
        imageRow.addView(button("清空题目") { question.setText(""); setAnswer("等待输入题目") }, LinearLayout.LayoutParams(0, -2, 1f))
        body.addView(imageRow)
        body.addView(button("提交 AI 分析") { askAI() })

        body.addView(section("分析结果"))
        answer = TextView(this).apply {
            text = "等待输入或识别题目"; textSize = 16f; setTextColor(0xFF202B3D.toInt())
            setPadding(dp(15), dp(15), dp(15), dp(15)); setBackgroundColor(0xFFFFFFFF.toInt())
            minHeight = dp(140)
        }
        body.addView(answer, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
        body.addView(section("练习填空输入"))
        practiceInput = EditText(this).apply {
            hint = "AI 生成的填空答案可填入这里；点击后可使用输入法编辑"
            minLines = 2; gravity = Gravity.TOP; textSize = 16f
            setPadding(dp(14), dp(12), dp(14), dp(12)); setBackgroundColor(0xFFFFFFFF.toInt())
        }
        body.addView(practiceInput, LinearLayout.LayoutParams(-1, ViewGroup.LayoutParams.WRAP_CONTENT))
        body.addView(button("将 AI 答案填入练习输入框并打开输入法") {
            val generated = extractAnswer(answer.text.toString())
            if (generated.isBlank() || generated.startsWith("等待") || generated.startsWith("正在")) {
                setStatus("请先完成 AI 分析")
            } else {
                practiceInput.setText(generated)
                practiceInput.setSelection(practiceInput.text.length)
                practiceInput.requestFocus()
                val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
                imm.showSoftInput(practiceInput, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT)
                setStatus("答案已填入本应用的练习输入框")
            }
        })
        status = TextView(this).apply { textSize = 12f; setTextColor(0xFF667085.toInt()); setPadding(0, dp(8), 0, dp(4)); text = "就绪" }
        body.addView(status)
        val actionRow = LinearLayout(this)
        actionRow.addView(button("复制结果") { copyAnswer() }, LinearLayout.LayoutParams(0, -2, 1f))
        actionRow.addView(button("上一条") { showHistory(-1) }, LinearLayout.LayoutParams(0, -2, 1f))
        actionRow.addView(button("下一条") { showHistory(1) }, LinearLayout.LayoutParams(0, -2, 1f))
        body.addView(actionRow)
        body.addView(TextView(this).apply {
            text = "学习通适配方式：在学习通中自行截取课程/练习/已完成题目的截图，再回到本应用选择图片识别。音量键仅在本应用前台时生效：音量 + 开始/继续分析，音量 - 暂停。不会读取学习通后台画面，不会自动点击选项、切题或提交。"
            textSize = 12f; setTextColor(0xFF68758A.toInt()); setPadding(2, dp(14), 2, dp(12))
        })
        setContentView(root)
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun section(s: String) = TextView(this).apply {
        text = s; textSize = 17f; setTextColor(0xFF26344D.toInt())
        setPadding(0, dp(18), 0, dp(8)); setTypeface(null, android.graphics.Typeface.BOLD)
    }
    private fun edit(hintText: String, password: Boolean = false) = EditText(this).apply {
        hint = hintText; textSize = 13f; setSingleLine(true); setPadding(dp(12), dp(8), dp(12), dp(8))
        setBackgroundColor(0xFFFFFFFF.toInt())
        if (password) inputType = 129
    }
    private fun button(title: String, action: () -> Unit) = Button(this).apply {
        text = title; setOnClickListener { action() }
    }

    private fun recognizeImage(uri: Uri) {
        setStatus("正在识别图片…")
        try {
            val image = InputImage.fromFilePath(this, uri)
            val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
            recognizer.process(image)
                .addOnSuccessListener { result ->
                    question.setText(result.text)
                    setStatus(if (result.text.isBlank()) "未识别到文字，请换一张清晰截图" else "OCR 完成，请检查识别内容后提交")
                    recognizer.close()
                }
                .addOnFailureListener {
                    setStatus("识别失败：${it.localizedMessage ?: "未知错误"}")
                    recognizer.close()
                }
        } catch (e: Exception) { setStatus("无法读取图片：${e.localizedMessage}") }
    }

    private fun askAI() {
        if (paused) { setStatus("当前已暂停，请按音量 + 或点击提交 AI 分析继续"); return }
        val q = question.text.toString().trim()
        val url = endpoint.text.toString().trim()
        val key = apiKey.text.toString().trim()
        val modelName = model.text.toString().trim()
        val selectedStudyMode = studyMode.selectedItem?.toString() ?: "课程内容理解"
        if (q.isBlank() || url.isBlank() || key.isBlank() || modelName.isBlank()) {
            setAnswer("请填写题目、接口地址、模型名称和 API Key。"); return
        }
        if (!url.startsWith("https://")) { setAnswer("为保护 API Key，请使用 HTTPS 接口地址。"); return }
        setAnswer("正在请求 AI，请稍候…")
        setStatus("连接 AI 服务中")
        scope.launch {
            try {
                val result = withContext(Dispatchers.IO) {
                    val messages = JSONArray()
                        .put(JSONObject().put("role", "system").put("content", "你是一名严谨的学习辅导老师，帮助用户理解课程内容、巩固章节知识和复盘已完成的练习。请先识别题型与考查知识点，再讲解解题思路、关键概念和相似例子；对于用户明确标注为已完成/考后复盘的题目，可以给出参考答案及推导过程。若题干或选项不完整，请指出缺失信息，不要猜测。不要协助在正在进行的计分考试或受监考评估中代答。当前学习场景：${selectedStudyMode}。"))
                        .put(JSONObject().put("role", "user").put("content", q))
                    val payload = JSONObject().put("model", modelName).put("messages", messages).put("temperature", 0.2)
                    val request = Request.Builder().url(url)
                        .header("Authorization", "Bearer $key")
                        .header("Content-Type", "application/json")
                        .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType())).build()
                    client.newCall(request).execute().use { response ->
                        val raw = response.body?.string().orEmpty()
                        if (!response.isSuccessful) throw Exception("HTTP ${response.code}: ${raw.take(700)}")
                        val content = JSONObject(raw).optJSONArray("choices")?.optJSONObject(0)
                            ?.optJSONObject("message")?.optString("content")
                        content?.takeIf { it.isNotBlank() } ?: throw Exception("接口返回中没有找到 choices[0].message.content")
                    }
                }
                addHistory(q, result)
                setAnswer(result)
                setStatus("分析完成 · 已保存到本机历史记录")
            } catch (e: Exception) {
                setAnswer("请求失败：${e.message ?: "未知错误"}\n\n请检查网络、API Key、模型名称和接口地址。")
                setStatus("请求未完成")
            }
        }
    }

    private fun addHistory(q: String, a: String) {
        history.add(q to a)
        if (history.size > 100) history.removeAt(0)
        historyIndex = history.lastIndex
        val arr = JSONArray()
        history.forEach { (questionText, answerText) ->
            arr.put(JSONObject().put("q", questionText).put("a", answerText))
        }
        prefs.edit().putString("history", arr.toString()).apply()
    }

    private fun loadHistory() {
        try {
            val arr = JSONArray(prefs.getString("history", "[]"))
            for (i in 0 until arr.length()) {
                val item = arr.getJSONObject(i)
                history.add(item.optString("q") to item.optString("a"))
            }
            historyIndex = history.lastIndex
        } catch (_: Exception) { history.clear(); historyIndex = -1 }
    }

    private fun showHistory(delta: Int) {
        if (history.isEmpty()) { setStatus("还没有分析记录"); return }
        historyIndex = (historyIndex + delta).coerceIn(0, history.lastIndex)
        val item = history[historyIndex]
        question.setText(item.first)
        setAnswer(item.second)
        setStatus("历史记录 ${historyIndex + 1}/${history.size}")
    }

    private fun extractAnswer(raw: String): String {
        val lines = raw.lines()
        val answerLine = lines.firstOrNull {
            val t = it.trim()
            t.startsWith("答案") || t.startsWith("填空答案") || t.startsWith("填写")
        }
        if (answerLine != null) return answerLine.substringAfter("：", answerLine.substringAfter(":", answerLine)).trim()
        return raw.trim().takeIf { it.isNotBlank() } ?: ""
    }

    private fun copyAnswer() {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("AI 分析结果", answer.text))
        toast("已复制")
    }
    private fun setAnswer(value: String) { answer.text = value }
    private fun setStatus(value: String) { status.text = value }
    private fun toast(value: String) = Toast.makeText(this, value, Toast.LENGTH_SHORT).show()

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {
            paused = false
            setStatus("开始分析当前题目")
            askAI()
            return true
        }
        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            paused = true
            scope.coroutineContext.cancelChildren()
            setStatus("已暂停；不会自动切换题目或提交")
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() { scope.cancel(); super.onDestroy() }
}
