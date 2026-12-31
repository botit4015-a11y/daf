package ir.nazm.shakhsi

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ComponentActivity.dataStore by preferencesDataStore(name = "planner_data")
private val DATA_KEY = stringPreferencesKey("planner_json")

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { PlannerApp() }
    }
}

private data class StrokeLine(val points: List<Offset>, val color: Color = Color(0xFF202124), val width: Float = 5f)

@Composable
fun PlannerApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as ComponentActivity
    val scope = rememberCoroutineScope()
    var store by remember { mutableStateOf(JSONObject()) }
    var ready by remember { mutableStateOf(false) }
    var selected by remember { mutableIntStateOf(0) }
    var revision by remember { mutableIntStateOf(0) }
    val currentRevision = revision

    LaunchedEffect(Unit) {
        val raw = activity.dataStore.data.first()[DATA_KEY]
        if (!raw.isNullOrBlank()) runCatching { store = JSONObject(raw) }
        ready = true
    }
    fun save() {
        revision++
        scope.launch { activity.dataStore.edit { it[DATA_KEY] = store.toString() } }
    }
    fun get(key: String, default: String = ""): String = store.optString(key, default)
    fun put(key: String, value: String) { store.put(key, value); save() }
    fun getArray(key: String): JSONArray = store.optJSONArray(key) ?: JSONArray().also { store.put(key, it) }

    val titles = listOf("امروز", "اهداف ۳۰ روزه", "عادت‌ها", "برنامه روزانه", "یادداشت و قلم", "ارزیابی ماهانه")
    val icons = listOf(Icons.Default.Today, Icons.Default.Flag, Icons.Default.CheckCircle, Icons.Default.CalendarMonth, Icons.Default.Edit, Icons.Default.Insights)

    MaterialTheme(colorScheme = lightColorScheme(
        primary = Color(0xFF315C50), secondary = Color(0xFFB78B58),
        background = Color(0xFFF7F5F0), surface = Color.White
    )) {
        if (!ready) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            Scaffold(
                containerColor = Color(0xFFF7F5F0),
                topBar = {
                    Column(Modifier.fillMaxWidth().background(Color(0xFF315C50)).padding(horizontal = 18.dp, vertical = 16.dp)) {
                        Text(if (currentRevision >= 0) "دفتر نظم شخصی" else "دفتر نظم شخصی", color = Color.White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
                        Text("هر روز، یک قدم به هدف نزدیک‌تر", color = Color(0xFFE0EAE5), fontSize = 12.sp)
                    }
                },
                bottomBar = {
                    NavigationBar(containerColor = Color.White) {
                        titles.forEachIndexed { index, title ->
                            NavigationBarItem(
                                selected = selected == index,
                                onClick = { selected = index },
                                icon = { Icon(icons[index], contentDescription = title) },
                                label = { Text(title, fontSize = 10.sp) }
                            )
                        }
                    }
                }
            ) { padding ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(padding),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Text(
                            LocalDate.now().format(DateTimeFormatter.ofPattern("EEEE، yyyy/MM/dd", Locale("fa"))),
                            modifier = Modifier.fillMaxWidth(),
                            textAlign = TextAlign.End, color = Color(0xFF666666), fontSize = 13.sp
                        )
                    }
                    when (selected) {
                        0 -> {
                            item { Dashboard(store, ::get, ::put) }
                        }
                        1 -> {
                            item { SectionTitle("اهداف من در ۳۰ روز آینده", "برای هر هدف یک قدم مشخص تعریف کن.") }
                            items(10) { i ->
                                val key = "goal_$i"
                                EditableCheckRow("هدف ${i + 1}", get(key), { put(key, it) }, get("${key}_done") == "1") {
                                    put("${key}_done", if (it) "1" else "0")
                                }
                            }
                            item { ProgressCard("پیشرفت اهداف", (0..9).count { get("goal_${it}_done") == "1" }, 10) }
                        }
                        2 -> {
                            item { SectionTitle("پیگیری عادت‌ها", "عادت تازه بساز و عادت نامطلوب را کم‌کم کنار بگذار.") }
                            item { TextInputCard("عادتی که می‌خواهم ایجاد کنم", get("habit_new")) { put("habit_new", it) } }
                            item { TextInputCard("عادتی که می‌خواهم ترک کنم", get("habit_quit")) { put("habit_quit", it) } }
                            item { TextInputCard("نتیجه‌ای که از این عادت می‌خواهم", get("habit_result")) { put("habit_result", it) } }
                            item { Text("ثبت روزهای موفق (۲۱ روز)", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End) }
                            item {
                                val done = getArray("habit_days")
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    (0..20).chunked(7).forEach { group ->
                                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
                                            group.forEach { day ->
                                                val checked = done.optBoolean(day, false)
                                                FilledTonalIconButton(
                                                    onClick = { done.put(day, !checked); save() },
                                                    colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = if (checked) Color(0xFF315C50) else Color(0xFFE8E5DE))
                                                ) { Text("${day + 1}", color = if (checked) Color.White else Color.DarkGray) }
                                            }
                                        }
                                    }
                                }
                            }
                            item { TextInputCard("در این عادت موفق بودم/نبودم؛ چرا؟", get("habit_review"), minLines = 4) { put("habit_review", it) } }
                        }
                        3 -> {
                            item { SectionTitle("برنامه روزانه", "تیک‌تاک، کارهای مهم، وعده‌های غذایی و مخارج") }
                            item { TextInputCard("تاریخ", get("day_date", LocalDate.now().toString())) { put("day_date", it) } }
                            item { Text("برنامه ساعت‌به‌ساعت", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End, fontWeight = FontWeight.Bold) }
                            items((5..23).toList()) { hour ->
                                TextInputCard("${hour}:۰۰", get("hour_$hour")) { put("hour_$hour", it) }
                            }
                            item { SectionTitle("کارهایی که باید انجام بدهم", "کارها را بنویس و پس از انجام علامت بزن.") }
                            items(10) { i ->
                                val key = "todo_$i"
                                EditableCheckRow("کار ${i + 1}", get(key), { put(key, it) }, get("${key}_done") == "1") { put("${key}_done", if (it) "1" else "0") }
                            }
                            item { SectionTitle("وعده‌های غذایی و آب", "ثبت ساده خوراک روزانه") }
                            listOf("صبحانه", "چاشت", "ناهار", "عصرانه", "شام").forEach { meal ->
                                item { TextInputCard(meal, get("meal_$meal")) { put("meal_$meal", it) } }
                            }
                            item { WaterTracker(get("water", "0").toIntOrNull() ?: 0) { put("water", it.toString()) } }
                            item { TextInputCard("مخارج روزانه", get("expenses"), minLines = 4) { put("expenses", it) } }
                        }
                        4 -> {
                            item { SectionTitle("یادداشت و قلم", "در کادر پایین با انگشت یا قلم بنویس؛ یا متن را تایپ کن.") }
                            item { TextInputCard("یادداشت متنی", get("free_text"), minLines = 5) { put("free_text", it) } }
                            item {
                                DrawingPad(
                                    initial = decodeStrokes(get("drawing")),
                                    onChanged = { put("drawing", encodeStrokes(it)) }
                                )
                            }
                        }
                        5 -> {
                            item { SectionTitle("عملکرد من در ماه اخیر", "چه چیزهایی خوب پیش رفت و چه چیزی نیاز به تغییر دارد؟") }
                            item { TextInputCard("موفقیت‌های این ماه", get("month_wins"), minLines = 4) { put("month_wins", it) } }
                            item { TextInputCard("چالش‌ها و موانع", get("month_challenges"), minLines = 4) { put("month_challenges", it) } }
                            item { TextInputCard("برای ماه آینده چه تغییری می‌دهم؟", get("month_next"), minLines = 4) { put("month_next", it) } }
                            item { DrawingPad(decodeStrokes(get("month_drawing"))) { put("month_drawing", encodeStrokes(it)) } }
                        }
                    }
                    item { Spacer(Modifier.height(12.dp)) }
                }
            }
        }
    }
}

@Composable
private fun Dashboard(store: JSONObject, get: (String, String) -> String, put: (String, String) -> Unit) {
    val goals = (0..9).count { store.optString("goal_${it}_done") == "1" }
    val todos = (0..9).count { store.optString("todo_${it}_done") == "1" }
    val habitDays = store.optJSONArray("habit_days")?.let { a -> (0 until a.length()).count { a.optBoolean(it) } } ?: 0
    itemSpacer()
    Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF315C50)), shape = RoundedCornerShape(22.dp)) {
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.End) {
            Text("به دفتر نظم شخصی خوش آمدی", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 19.sp)
            Spacer(Modifier.height(6.dp))
            Text("لازم نیست همیشه انگیزه داشته باشی؛ فقط قدم بعدی را بردار.", color = Color(0xFFE4EEE9), textAlign = TextAlign.End)
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        MiniStat("اهداف انجام‌شده", "$goals/10", Modifier.weight(1f))
        MiniStat("کارهای انجام‌شده", "$todos/10", Modifier.weight(1f))
        MiniStat("روزهای عادت", "$habitDays/21", Modifier.weight(1f))
    }
    SectionTitle("یادداشت امروز", "هر چیزی که نباید فراموش کنی")
    TextInputCard("یادداشت کوتاه", get("today_note", "")) { put("today_note", it) }
    SectionTitle("شروع سریع", "از یک کار کوچک شروع کن.")
    Text("از بخش‌های پایین صفحه می‌توانی اهداف، عادت‌ها، برنامه روزانه و ارزیابی ماهانه را مدیریت کنی.", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End, color = Color.DarkGray)
}

@Composable
private fun itemSpacer() { Spacer(Modifier.height(2.dp)) }

@Composable
private fun SectionTitle(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.End) {
        Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Color(0xFF263B34), textAlign = TextAlign.End)
        Text(subtitle, fontSize = 12.sp, color = Color.Gray, textAlign = TextAlign.End)
    }
}

@Composable
private fun TextInputCard(label: String, value: String, minLines: Int = 1, onValue: (String) -> Unit) {
    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.fillMaxWidth().padding(13.dp), horizontalAlignment = Alignment.End) {
            Text(label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = Color(0xFF315C50))
            Spacer(Modifier.height(8.dp))
            BasicTextField(
                value = value, onValueChange = onValue,
                modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = (minLines * 25).dp),
                textStyle = androidx.compose.ui.text.TextStyle(color = Color(0xFF222222), fontSize = 15.sp, textAlign = TextAlign.End),
                decorationBox = { inner ->
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopEnd) {
                        if (value.isEmpty()) Text("اینجا بنویسید...", color = Color.LightGray, textAlign = TextAlign.End, modifier = Modifier.fillMaxWidth())
                        inner()
                    }
                }
            )
        }
    }
}

@Composable
private fun EditableCheckRow(label: String, value: String, onValue: (String) -> Unit, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Card(shape = RoundedCornerShape(12.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = checked, onCheckedChange = onChecked)
            BasicTextField(value = value, onValueChange = onValue, modifier = Modifier.weight(1f).padding(8.dp), textStyle = androidx.compose.ui.text.TextStyle(textAlign = TextAlign.End, fontSize = 14.sp, color = Color.DarkGray), decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterEnd) { if (value.isEmpty()) Text(label, color = Color.Gray); inner() }
            })
        }
    }
}

@Composable
private fun ProgressCard(title: String, done: Int, total: Int) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.End) {
            Text("$title  $done از $total", fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(progress = { done.toFloat() / total }, modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun MiniStat(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontWeight = FontWeight.Bold, color = Color(0xFF315C50), fontSize = 18.sp)
            Text(label, fontSize = 10.sp, color = Color.Gray, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun WaterTracker(count: Int, onChange: (Int) -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(14.dp)) {
        Column(Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.End) {
            Text("آب روزانه: $count لیوان", fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                IconButton(onClick = { onChange((count - 1).coerceAtLeast(0)) }) { Icon(Icons.Default.Remove, contentDescription = "کم کردن") }
                IconButton(onClick = { onChange((count + 1).coerceAtMost(30)) }) { Icon(Icons.Default.Add, contentDescription = "افزودن") }
            }
        }
    }
}

@Composable
private fun DrawingPad(initial: List<StrokeLine>, onChanged: (List<StrokeLine>) -> Unit) {
    var lines by remember { mutableStateOf(initial) }
    var current by remember { mutableStateOf<List<Offset>>(emptyList()) }
    Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(16.dp)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.End) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { lines = emptyList(); current = emptyList(); onChanged(lines) }) { Icon(Icons.Default.Delete, null); Text("پاک کردن") }
                Spacer(Modifier.weight(1f))
                Text("فضای نوشتن با قلم", fontWeight = FontWeight.Bold, color = Color(0xFF315C50))
            }
            Canvas(
                Modifier.fillMaxWidth().height(260.dp).background(Color(0xFFFFFEFC), RoundedCornerShape(10.dp))
                    .pointerInput(lines) {
                        detectDragGestures(
                            onDragStart = { current = listOf(it) },
                            onDrag = { change, _ -> current = current + change.position },
                            onDragEnd = {
                                if (current.isNotEmpty()) {
                                    lines = lines + StrokeLine(current.map { Offset(it.x / size.width, it.y / size.height) })
                                    onChanged(lines)
                                }
                                current = emptyList()
                            }
                        )
                    }
            ) {
                fun drawStroke(points: List<Offset>, normalized: Boolean) {
                    if (points.size < 2) return
                    val path = Path()
                    val first = points.first()
                    path.moveTo(if (normalized) first.x * size.width else first.x, if (normalized) first.y * size.height else first.y)
                    points.drop(1).forEach { p -> path.lineTo(if (normalized) p.x * size.width else p.x, if (normalized) p.y * size.height else p.y) }
                    drawPath(path, Color(0xFF202124), style = Stroke(width = 4f, cap = StrokeCap.Round))
                }
                lines.forEach { drawStroke(it.points, true) }
                drawStroke(current, false)
            }
            Text("نوشته‌ها پس از رها کردن انگشت ذخیره می‌شوند.", color = Color.Gray, fontSize = 11.sp)
        }
    }
}

private fun encodeStrokes(lines: List<StrokeLine>): String {
    val arr = JSONArray()
    lines.forEach { line ->
        val pts = JSONArray()
        line.points.forEach { p -> pts.put(JSONObject().put("x", p.x).put("y", p.y)) }
        arr.put(pts)
    }
    return arr.toString()
}
private fun decodeStrokes(raw: String): List<StrokeLine> = runCatching {
    val arr = JSONArray(raw)
    (0 until arr.length()).map { i ->
        val pts = arr.getJSONArray(i)
        StrokeLine((0 until pts.length()).map { j -> val p = pts.getJSONObject(j); Offset(p.getDouble("x").toFloat(), p.getDouble("y").toFloat()) })
    }
}.getOrDefault(emptyList())
