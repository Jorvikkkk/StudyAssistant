package com.example.aiquiz

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.view.KeyEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.InputMethodManager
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

    private val prefs by lazy {
        getSharedPreferences("ai_quiz_settings", Context.MODE_PRIVATE)
    }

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

    private val bg = Color.rgb(18, 16, 25)
    private val card = Color.rgb(37, 32, 48)
    private val green = Color.rgb(190, 255, 50)
    private val purple = Color.rgb(180, 90, 255)
    private val pink = Color.rgb(255, 75, 165)
    private val white = Color.WHITE
    private val gray = Color.rgb(165, 160, 180)

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(30, TimeUnit.SECONDS)
        .callTimeout(75, TimeUnit.SECONDS)
        .build()

    private val imagePicker =
        registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) recognizeImage(uri)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadHistory()
        buildUi()
    }

    // =========================
    // 主界面
    // =========================

    private fun buildUi() {

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(15))
            setBackgroundColor(bg)
        }

        // 顶部标题
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(18))
        }

        header.addView(TextView(this).apply {
            text = "✦ GRAFFITI AI ✦"
            textSize = 29f
            setTextColor(green)
            typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        })

        header.addView(TextView(this).apply {
            text = "STREET LEARNING SYSTEM"
            textSize = 11f
            setTextColor(pink)
            letterSpacing = 0.15f
        })

        header.addView(TextView(this).apply {
            text = "学习通 AI 学习助手"
            textSize = 19f
            setTextColor(white)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(12), 0, dp(3))
        })

        header.addView(TextView(this).apply {
            text = "课程理解 · 章节巩固 · 考后复盘 · 中文 OCR"
            textSize = 12f
            setTextColor(gray)
        })

        root.addView(header)

        // 滚动区域
        val scroll = ScrollView(this).apply {
            isFillViewport = false
        }

        val body = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
        }

        scroll.addView(body)

        root.addView(
            scroll,
            LinearLayout.LayoutParams(-1, 0, 1f)
        )

        // =========================
        // AI 服务
        // =========================

        body.addView(section("01 / AI SERVICE"))

        val provider = Spinner(this).apply {

            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf(
                    "DeepSeek",
                    "OpenAI 兼容接口",
                    "自定义接口"
                )
            )

            onItemSelectedListener =
                object : AdapterView.OnItemSelectedListener {

                    override fun onNothingSelected(
                        parent: AdapterView<*>?
                    ) {}

                    override fun onItemSelected(
                        parent: AdapterView<*>?,
                        view: View?,
                        position: Int,
                        id: Long
                    ) {

                        when (position) {

                            0 -> {
                                endpoint.setText(
                                    "https://api.deepseek.com/chat/completions"
                                )
                                model.setText("deepseek-chat")
                            }

                            1 -> {
                                endpoint.setText(
                                    "https://api.openai.com/v1/chat/completions"
                                )
                                model.setText("gpt-4o-mini")
                            }
                        }
                    }
                }
        }

        body.addView(provider)

        endpoint = edit(
            "完整接口地址"
        )

        model = edit(
            "模型名称"
        )

        apiKey = edit(
            "请输入 API Key",
            true
        )

        endpoint.setText(
            prefs.getString(
                "endpoint",
                "https://api.deepseek.com/chat/completions"
            )
        )

        model.setText(
            prefs.getString("model", "deepseek-chat")
        )

        body.addView(endpoint)
        body.addView(model)
        body.addView(apiKey)

        body.addView(button("保存 AI 接口设置", green) {

            prefs.edit()
                .putString("endpoint", endpoint.text.toString().trim())
                .putString("model", model.text.toString().trim())
                .apply()

            toast("接口设置已保存")
        })

        // =========================
        // 学习场景
        // =========================

        body.addView(section("02 / STUDY MODE"))

        studyMode = Spinner(this).apply {

            adapter = ArrayAdapter(
                this@MainActivity,
                android.R.layout.simple_spinner_dropdown_item,
                listOf(
                    "课程内容理解",
                    "章节练习与知识点巩固",
                    "考后复盘与错题解析"
                )
            )
        }

        body.addView(studyMode)

        // =========================
        // 题目输入
        // =========================

        body.addView(section("03 / QUESTION INPUT"))

        question = EditText(this).apply {

            hint = "在这里输入题目，或粘贴截图识别内容..."

            minLines = 5
            gravity = Gravity.TOP
            textSize = 16f

            setPadding(
                dp(14), dp(14),
                dp(14), dp(14)
            )

            setTextColor(white)
            setHintTextColor(gray)
            background = panel(green)
        }

        body.addView(
            question,
            LinearLayout.LayoutParams(-1, -2)
        )

        // OCR 按钮
        val imageRow = LinearLayout(this)

        imageRow.addView(
            button("选择截图 OCR", purple) {
                imagePicker.launch("image/*")
            },
            LinearLayout.LayoutParams(0, -2, 1f)
        )

        imageRow.addView(
            button("清空题目", pink) {
                question.setText("")
                setAnswer("等待输入题目...")
            },
            LinearLayout.LayoutParams(0, -2, 1f)
        )

        body.addView(imageRow)

        body.addView(button("✦ 提交 AI 分析 ✦", green) {
            askAI()
        })

        // =========================
        // AI 分析结果
        // =========================

        body.addView(section("04 / AI ANALYSIS"))

        answer = TextView(this).apply {

            text = "等待输入或识别题目..."
            textSize = 16f
            setTextColor(white)

            setPadding(
                dp(16), dp(16),
                dp(16), dp(16)
            )

            background = panel(purple)
            minHeight = dp(180)
            gravity = Gravity.TOP
        }

        body.addView(
            answer,
            LinearLayout.LayoutParams(-1, -2)
        )

        // =========================
        // 练习输入
        // =========================

        body.addView(section("05 / PRACTICE INPUT"))

        practiceInput = EditText(this).apply {

            hint = "在这里输入练习内容..."
            minLines = 3
            gravity = Gravity.TOP
            textSize = 16f

            setPadding(
                dp(14), dp(14),
                dp(14), dp(14)
            )

            setTextColor(white)
            setHintTextColor(gray)

            background = panel(pink)
        }

        body.addView(
            practiceInput,
            LinearLayout.LayoutParams(-1, -2)
        )

        body.addView(button("将 AI 答案填入练习框", pink) {

            val generated = extractAnswer(answer.text.toString())

            if (
                generated.isBlank() ||
                generated.startsWith("等待") ||
                generated.startsWith("正在")
            ) {
                setStatus("请先完成 AI 分析")
            } else {

                practiceInput.setText(generated)
                practiceInput.setSelection(practiceInput.text.length)
                practiceInput.requestFocus()

                val imm = getSystemService(
                    Context.INPUT_METHOD_SERVICE
                ) as InputMethodManager

                imm.showSoftInput(
                    practiceInput,
                    InputMethodManager.SHOW_IMPLICIT
                )

                setStatus("内容已填入练习输入框")
            }
        })

        // =========================
        // 状态栏
        // =========================

        status = TextView(this).apply {

            text = "● SYSTEM READY"
            textSize = 12f
            setTextColor(green)

            setPadding(
                dp(5), dp(15),
                dp(5), dp(8)
            )
        }

        body.addView(status)

        // =========================
        // 底部操作
        // =========================

        val actionRow = LinearLayout(this)

        actionRow.addView(
            button("复制结果", green) {
                copyAnswer()
            },
            LinearLayout.LayoutParams(0, -2, 1f)
        )

        actionRow.addView(
            button("上一条", purple) {
                showHistory(-1)
            },
            LinearLayout.LayoutParams(0, -2, 1f)
        )

        actionRow.addView(
            button("下一条", pink) {
                showHistory(1)
            },
            LinearLayout.LayoutParams(0, -2, 1f)
        )

        body.addView(actionRow)

        body.addView(TextView(this).apply {

            text =
                "GRAFFITI AI  /  STREET LEARNING\n\n" +
                "学习通适配方式：自行截取课程、练习或已完成题目的截图，" +
                "回到本应用选择图片进行 OCR 识别。\n\n" +
                "音量 +：开始分析\n" +
                "音量 -：暂停分析\n\n" +
                "本应用不会读取其他应用后台画面，" +
                "也不会自动点击选项或提交答案。"

            textSize = 11f
            setTextColor(gray)

            setPadding(
                dp(8), dp(20),
                dp(8), dp(20)
            )
        })

        setContentView(root)
    }

    // =========================
    // UI 样式
    // =========================

    private fun dp(v: Int): Int =
        (v * resources.displayMetrics.density).toInt()

    private fun panel(
        strokeColor: Int
    ): GradientDrawable {

        return GradientDrawable().apply {
            setColor(card)
            cornerRadius = dp(14).toFloat()
            setStroke(dp(2), strokeColor)
        }
    }

    private fun section(s: String) =
        TextView(this).apply {

            text = "✦  $s"
            textSize = 16f
            setTextColor(green)

            setPadding(
                0, dp(23),
                0, dp(10)
            )

            typeface = Typeface.DEFAULT_BOLD
        }

    private fun edit(
        hintText: String,
        password: Boolean = false
    ) = EditText(this).apply {

        hint = hintText
        textSize = 14f
        setSingleLine(true)

        setPadding(
            dp(14), dp(12),
            dp(14), dp(12)
        )

        setTextColor(white)
        setHintTextColor(gray)

        background = panel(purple)

        if (password) inputType = 129
    }

    private fun button(
        title: String,
        color: Int,
        action: () -> Unit
    ) = Button(this).apply {

        text = title
        textSize = 14f

        isAllCaps = false

        setTextColor(Color.BLACK)

        typeface = Typeface.DEFAULT_BOLD

        background = GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(13).toFloat()
        }

        elevation = dp(4).toFloat()

        setPadding(
            dp(8), dp(10),
            dp(8), dp(10)
        )

        setOnClickListener {
            action()
        }
    }

    // =========================
    // OCR 图片识别
    // =========================

    private fun recognizeImage(uri: Uri) {

        setStatus("正在识别图片...")

        try {

            val image = InputImage.fromFilePath(this, uri)

            val recognizer = TextRecognition.getClient(
                ChineseTextRecognizerOptions.Builder().build()
            )

            recognizer.process(image)

                .addOnSuccessListener { result ->

                    question.setText(result.text)

                    setStatus(
                        if (result.text.isBlank())
                            "未识别到文字，请更换截图"
                        else
                            "OCR 完成，请检查内容"
                    )

                    recognizer.close()
                }

                .addOnFailureListener {

                    setStatus(
                        "识别失败：${it.localizedMessage}"
                    )

                    recognizer.close()
                }

        } catch (e: Exception) {

            setStatus(
                "图片读取失败：${e.localizedMessage}"
            )
        }
    }

    // =========================
    // AI 请求
    // =========================

    private fun askAI() {

        if (paused) {
            setStatus("当前已暂停，请按音量 + 继续")
            return
        }

        val q = question.text.toString().trim()
        val url = endpoint.text.toString().trim()
        val key = apiKey.text.toString().trim()
        val modelName = model.text.toString().trim()

        val selectedStudyMode =
            studyMode.selectedItem?.toString()
                ?: "课程内容理解"

        if (
            q.isBlank() ||
            url.isBlank() ||
            key.isBlank() ||
            modelName.isBlank()
        ) {

            setAnswer(
                "请填写题目、接口地址、模型名称和 API Key。"
            )

            return
        }

        if (!url.startsWith("https://")) {

            setAnswer("请使用 HTTPS 接口地址。")
            return
        }

        setAnswer("正在连接 AI，请稍候...")
        setStatus("● CONNECTING AI")

        scope.launch {

            try {

                val result = withContext(Dispatchers.IO) {

                    val messages = JSONArray()

                    messages.put(
                        JSONObject()
                            .put("role", "system")
                            .put(
                                "content",
                                """
                                你是一名严谨的学习辅导老师。

                                帮助用户理解课程内容、
                                巩固章节知识和复盘已完成的练习。

                                请按照以下顺序回答：
                                1. 识别题型
                                2. 分析考查知识点
                                3. 讲解解题思路
                                4. 给出相关知识点
                                5. 提供相似例子

                                如果题干不完整，请指出缺失信息，
                                不要猜测答案。

                                不要协助在正在进行的计分考试
                                或受监考评估中代答。

                                当前学习场景：$selectedStudyMode
                                """.trimIndent()
                            )
                    )

                    messages.put(
                        JSONObject()
                            .put("role", "user")
                            .put("content", q)
                    )

                    val payload = JSONObject()
                        .put("model", modelName)
                        .put("messages", messages)
                        .put("temperature", 0.2)

                    val request = Request.Builder()
                        .url(url)
                        .header("Authorization", "Bearer $key")
                        .header("Content-Type", "application/json")
                        .post(
                            payload.toString().toRequestBody(
                                "application/json; charset=utf-8"
                                    .toMediaType()
                            )
                        )
                        .build()

                    client.newCall(request).execute().use { response ->

                        val raw = response.body?.string().orEmpty()

                        if (!response.isSuccessful) {
                            throw Exception(
                                "HTTP ${response.code}: ${raw.take(700)}"
                            )
                        }

                        val content = JSONObject(raw)
                            .optJSONArray("choices")
                            ?.optJSONObject(0)
                            ?.optJSONObject("message")
                            ?.optString("content")

                        content?.takeIf {
                            it.isNotBlank()
                        } ?: throw Exception(
                            "接口没有返回有效内容"
                        )
                    }
                }

                addHistory(q, result)

                setAnswer(result)

                setStatus("● ANALYSIS COMPLETE")

            } catch (e: Exception) {

                setAnswer(
                    "请求失败：${e.message}\n\n" +
                    "请检查网络、API Key、模型名称和接口地址。"
                )

                setStatus("● REQUEST FAILED")
            }
        }
    }

    // =========================
    // 历史记录
    // =========================

    private fun addHistory(q: String, a: String) {

        history.add(q to a)

        if (history.size > 100) {
            history.removeAt(0)
        }

        historyIndex = history.lastIndex

        val arr = JSONArray()

        history.forEach { (questionText, answerText) ->

            arr.put(
                JSONObject()
                    .put("q", questionText)
                    .put("a", answerText)
            )
        }

        prefs.edit()
            .putString("history", arr.toString())
            .apply()
    }

    private fun loadHistory() {

        try {

            val arr = JSONArray(
                prefs.getString("history", "[]")
            )

            for (i in 0 until arr.length()) {

                val item = arr.getJSONObject(i)

                history.add(
                    item.optString("q") to
                    item.optString("a")
                )
            }

            historyIndex = history.lastIndex

        } catch (_: Exception) {

            history.clear()
            historyIndex = -1
        }
    }

    private fun showHistory(delta: Int) {

        if (history.isEmpty()) {

            setStatus("还没有分析记录")
            return
        }

        historyIndex = (
            historyIndex + delta
        ).coerceIn(0, history.lastIndex)

        val item = history[historyIndex]

        question.setText(item.first)

        setAnswer(item.second)

        setStatus(
            "历史记录 ${historyIndex + 1}/${history.size}"
        )
    }

    // =========================
    // 答案提取
    // =========================

    private fun extractAnswer(raw: String): String {

        val lines = raw.lines()

        val answerLine = lines.firstOrNull {

            val t = it.trim()

            t.startsWith("答案") ||
            t.startsWith("填空答案") ||
            t.startsWith("填写")
        }

        if (answerLine != null) {

            return answerLine.substringAfter(
                "：",
                answerLine.substringAfter(":", answerLine)
            ).trim()
        }

        return raw.trim()
    }

    // =========================
    // 复制结果
    // =========================

    private fun copyAnswer() {

        val clipboard = getSystemService(
            Context.CLIPBOARD_SERVICE
        ) as ClipboardManager

        clipboard.setPrimaryClip(
            ClipData.newPlainText(
                "AI 分析结果",
                answer.text
            )
        )

        toast("已复制")
    }

    private fun setAnswer(value: String) {
        answer.text = value
    }

    private fun setStatus(value: String) {
        status.text = value
    }

    private fun toast(value: String) {
        Toast.makeText(
            this,
            value,
            Toast.LENGTH_SHORT
        ).show()
    }

    // =========================
    // 音量键控制
    // =========================

    override fun onKeyDown(
        keyCode: Int,
        event: KeyEvent?
    ): Boolean {

        if (keyCode == KeyEvent.KEYCODE_VOLUME_UP) {

            paused = false

            setStatus("● START ANALYSIS")

            askAI()

            return true
        }

        if (keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {

            paused = true

            scope.coroutineContext.cancelChildren()

            setStatus("● PAUSED")

            return true
        }

        return super.onKeyDown(keyCode, event)
    }

    override fun onDestroy() {

        scope.cancel()

        super.onDestroy()
    }
}
