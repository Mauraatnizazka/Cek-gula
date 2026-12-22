package com.example.cekgula

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.exp
import kotlin.math.roundToInt

// ---------------- WARNA TEMA ----------------
val Teal = Color(0xFF0F766E)
val TealMuda = Color(0xFF14B8A6)
val Mint = Color(0xFFE3F5F1)
val Ink = Color(0xFF12312E)
val AbuHijau = Color(0xFF6B8F89)
val LEVEL = listOf("NORMAL", "SEDANG", "TINGGI")

/** Warna kartu mengikuti tingkat risiko: hijau / oranye / merah. */
fun warnaLevel(level: String?): List<Color> = when (level) {
    "TINGGI" -> listOf(Color(0xFFDC2626), Color(0xFFF87171))
    "SEDANG" -> listOf(Color(0xFFEA580C), Color(0xFFFBBF24))
    "NORMAL" -> listOf(Color(0xFF059669), Color(0xFF34D399))
    else -> listOf(Teal, TealMuda)
}

// Font modern (sans-serif)
private val base = Typography()
val Tipografi = Typography(
    bodyLarge = base.bodyLarge.copy(fontFamily = FontFamily.SansSerif),
    bodyMedium = base.bodyMedium.copy(fontFamily = FontFamily.SansSerif),
    bodySmall = base.bodySmall.copy(fontFamily = FontFamily.SansSerif),
    labelLarge = base.labelLarge.copy(fontFamily = FontFamily.SansSerif),
    labelMedium = base.labelMedium.copy(fontFamily = FontFamily.SansSerif),
    titleMedium = base.titleMedium.copy(fontFamily = FontFamily.SansSerif),
    titleLarge = base.titleLarge.copy(fontFamily = FontFamily.SansSerif),
)

// ---------------- DATA & MODEL ----------------
data class Hasil(
    val nama: String, val level: String, val skor: Int, val bmi: Double,
    val keyakinan: Int, val waktu: String, val sudahCek: Boolean
)

/** Membaca model.json (hasil latihan Colab) dan menghitung probabilitas 3 kelas (softmax). */
class RiskModel(ctx: Context) {
    private val root = JSONObject(ctx.assets.open("model.json").bufferedReader().use { it.readText() })

    private fun vec(a: JSONArray) = DoubleArray(a.length()) { a.getDouble(it) }

    /** kunci = "sudah" atau "belum". Hasil: [P(NORMAL), P(SEDANG), P(TINGGI)] */
    fun predict(kunci: String, x: DoubleArray): DoubleArray {
        val m = root.getJSONObject(kunci)
        val mean = vec(m.getJSONArray("mean"))
        val scale = vec(m.getJSONArray("scale"))
        val coef = m.getJSONArray("coef")
        val b = vec(m.getJSONArray("intercept"))
        val z = DoubleArray(3) { k ->
            val row = vec(coef.getJSONArray(k))
            var s = b[k]
            for (i in x.indices) s += row[i] * (x[i] - mean[i]) / scale[i]
            s
        }
        val mx = z.maxOrNull()!!
        val e = DoubleArray(3) { exp(z[it] - mx) }
        val sum = e.sum()
        return DoubleArray(3) { e[it] / sum }
    }
}

/** Penyimpanan riwayat sederhana (SharedPreferences). */
class Store(ctx: Context) {
    private val sp = ctx.getSharedPreferences("riwayat", Context.MODE_PRIVATE)
    fun all(): List<Hasil> {
        val a = JSONArray(sp.getString("data", "[]"))
        return (0 until a.length()).map {
            val o = a.getJSONObject(it)
            Hasil(
                o.getString("nama"), o.getString("level"), o.getInt("skor"), o.getDouble("bmi"),
                o.getInt("keyakinan"), o.getString("waktu"), o.optBoolean("sudahCek", false)
            )
        }
    }

    fun add(h: Hasil) {
        val a = JSONArray(sp.getString("data", "[]"))
        a.put(
            JSONObject().put("nama", h.nama).put("level", h.level).put("skor", h.skor)
                .put("bmi", h.bmi).put("keyakinan", h.keyakinan).put("waktu", h.waktu)
                .put("sudahCek", h.sudahCek)
        )
        sp.edit().putString("data", a.toString()).apply()
    }
}

// ---------------- ACTIVITY ----------------
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val model = RiskModel(this)
        val store = Store(this)
        setContent {
            MaterialTheme(
                colorScheme = lightColorScheme(primary = Teal, background = Color.White, surface = Color.White),
                typography = Tipografi
            ) { App(model, store) }
        }
    }
}

@Composable
fun App(model: RiskModel, store: Store) {
    var tab by remember { mutableStateOf(0) }
    var riwayat by remember { mutableStateOf(store.all().reversed()) }
    var hasil by remember { mutableStateOf<Hasil?>(null) }
    val menu = listOf(
        Icons.Filled.Home to "Beranda", Icons.Filled.FactCheck to "Skrining",
        Icons.Filled.History to "Riwayat"
    )

    // Latar belakang gradasi hijau-mint yang lembut
    Box(
        Modifier.fillMaxSize().background(
            Brush.verticalGradient(listOf(Color(0xFFCDEFE7), Color(0xFFF1FAF8), Color.White))
        )
    ) {
        Scaffold(containerColor = Color.Transparent, bottomBar = {
            NavigationBar(
                containerColor = Color.White,
                modifier = Modifier
                    .shadow(16.dp, RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
                    .clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp))
            ) {
                menu.forEachIndexed { i, (ikon, label) ->
                    NavigationBarItem(
                        selected = tab == i,
                        onClick = { tab = i; if (i == 1) hasil = null },
                        icon = { Icon(ikon, label, Modifier.size(28.dp)) },
                        alwaysShowLabel = false,
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Teal, unselectedIconColor = AbuHijau,
                            indicatorColor = Mint
                        )
                    )
                }
            }
        }) { pad ->
            Box(Modifier.padding(pad).fillMaxSize()) {
                val h = hasil
                when (tab) {
                    0 -> Beranda(riwayat.firstOrNull()) { tab = 1; hasil = null }
                    1 -> if (h == null) FormSkrining(model) { baru ->
                        store.add(baru); riwayat = store.all().reversed(); hasil = baru
                    } else HalamanHasil(h) { tab = 2 }
                    else -> Riwayat(riwayat)
                }
            }
        }
    }
}

// ---------------- 1. BERANDA ----------------
@Composable
fun Beranda(terakhir: Hasil?, mulai: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState())) {
        Spacer(Modifier.height(8.dp))
        KartuGradien(listOf(Teal, TealMuda)) {
            Text("Hallo, Selamat Datang!", color = Color.White, fontSize = 27.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("Cek kadar gula darah anda dengan mudah", color = Color.White.copy(alpha = 0.92f), fontSize = 14.sp)
        }
        Spacer(Modifier.height(16.dp))
        KartuGradien(warnaLevel(terakhir?.level)) {
            Text("Hasil Pemeriksaan Terakhir", color = Color.White.copy(alpha = 0.9f), fontSize = 14.sp)
            Text(terakhir?.level ?: "BELUM ADA", color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(14.dp))
            if (terakhir != null) Text(
                "${terakhir.nama} - ${terakhir.waktu}",
                color = Color.White.copy(alpha = 0.95f), fontSize = 13.sp
            )
        }
        Spacer(Modifier.height(18.dp))
        TombolGradien("Mulai Cek Gula Darah", mulai)
        Spacer(Modifier.height(22.dp))
        KartuPutih {
            Text("Tips sehat hari ini", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Teal)
            Spacer(Modifier.height(8.dp))
            listOf(
                "Minum air putih yang cukup", "Pilih nasi merah", "Kurangi minuman manis",
                "Jalan kaki ringan 30 menit"
            ).forEach {
                Text("•  $it", fontSize = 15.sp, color = Ink, modifier = Modifier.padding(vertical = 2.dp))
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

// ---------------- 2 & 3. FORM SKRINING ----------------
@Composable
fun FormSkrining(model: RiskModel, onSelesai: (Hasil) -> Unit) {
    var nama by remember { mutableStateOf("") }
    var gender by remember { mutableStateOf(-1) }
    var umur by remember { mutableStateOf("") }
    var pernah by remember { mutableStateOf(-1) }   // 0 = sudah pernah cek, 1 = belum
    var kapan by remember { mutableStateOf(-1) }
    var tinggi by remember { mutableStateOf("") }
    var berat by remember { mutableStateOf("") }
    var keluarga by remember { mutableStateOf(-1) } // 0 = ya, 1 = tidak
    var gejala by remember { mutableStateOf(-1) }
    var karbo by remember { mutableStateOf(-1) }
    var minum by remember { mutableStateOf(-1) }
    var air by remember { mutableStateOf(-1) }
    var aktif by remember { mutableStateOf(-1) }
    var error by remember { mutableStateOf("") }

    Column(Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState())) {
        Text("Skrining Gula Darah", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Teal)
        Spacer(Modifier.height(12.dp))
        KartuPutih {
            Label("Nama")
            IsianAbu(nama, { nama = it }, "Nama lengkap")
            Pilihan("Jenis Kelamin", listOf("Laki-Laki", "Perempuan"), gender, horizontal = true) { gender = it }
            Spacer(Modifier.height(10.dp))
            Label("Umur (Tahun)")
            IsianAbu(umur, { umur = it.filter(Char::isDigit) }, "contoh : 45", angka = true)
            Pilihan(
                "Apakah anda sudah pernah cek gula darah?",
                listOf("Sudah pernah cek", "Belum pernah cek"), pernah
            ) { pernah = it }

            if (pernah == 0) {
                Pilihan(
                    "Kapan terakhir cek?",
                    listOf("Hari ini", "Kemarin", "Minggu ini", "Lebih dari 1 minggu lalu"), kapan
                ) { kapan = it }
            }
            if (pernah == 1) {
                Spacer(Modifier.height(10.dp))
                Label("Tinggi badan (cm)")
                IsianAbu(tinggi, { tinggi = it.filter(Char::isDigit) }, "contoh : 165", angka = true)
                Spacer(Modifier.height(10.dp))
                Label("Berat Badan (kg)")
                IsianAbu(berat, { berat = it.filter(Char::isDigit) }, "contoh : 60", angka = true)
                Pilihan("Ada keluarga yang diabetes?", listOf("Ya", "Tidak"), keluarga, horizontal = true) { keluarga = it }
                Pilihan(
                    "Gejala yang sering dirasakan",
                    listOf("Tidak ada", "Sering haus", "Sering buang air kecil", "Mudah lelah", "Penglihatan kabur"),
                    gejala
                ) { gejala = it }
            }
            if (pernah != -1) {
                Pilihan("Karbohidrat hari ini", listOf("Nasi merah", "Nasi putih", "Olahan tepung"), karbo) { karbo = it }
                Pilihan("Minuman hari-hari", listOf("Air putih", "Minuman berasa / manis"), minum) { minum = it }
                Pilihan("Frekuensi air putih", listOf("Jarang", "Sedang", "Sering"), air, horizontal = true) { air = it }
                Pilihan("Aktivitas seminggu", listOf("Jarang", "Sedang", "Sering"), aktif, horizontal = true) { aktif = it }
            }
        }

        if (error.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(error, color = Color(0xFFDC2626), fontSize = 13.sp)
        }
        Spacer(Modifier.height(18.dp))
        TombolGradien("PREDIKSI SEKARANG") {
            val u = umur.toIntOrNull()
            val t = tinggi.toDoubleOrNull()
            val b = berat.toDoubleOrNull()
            val umumKurang = nama.isBlank() || u == null || gender < 0 || pernah < 0 ||
                    karbo < 0 || minum < 0 || air < 0 || aktif < 0
            val sudahKurang = pernah == 0 && kapan < 0
            val belumKurang = pernah == 1 && (t == null || b == null || t < 50 || b < 10 || keluarga < 0 || gejala < 0)
            if (umumKurang || sudahKurang || belumKurang) {
                error = "Mohon lengkapi semua isian dengan benar."
            } else {
                error = ""
                val sudah = pernah == 0
                var bmi = 0.0
                val probs: DoubleArray
                if (sudah) {
                    // urutan fitur = FITUR_SUDAH di Colab
                    probs = model.predict(
                        "sudah", doubleArrayOf(
                            u!!.toDouble(), gender.toDouble(), kapan.toDouble(),
                            karbo.toDouble(), minum.toDouble(), air.toDouble(), aktif.toDouble()
                        )
                    )
                } else {
                    bmi = b!! / ((t!! / 100) * (t / 100))
                    // urutan fitur = FITUR_BELUM di Colab
                    probs = model.predict(
                        "belum", doubleArrayOf(
                            u!!.toDouble(), gender.toDouble(), bmi,
                            if (keluarga == 0) 1.0 else 0.0,
                            if (gejala > 0) 1.0 else 0.0,
                            karbo.toDouble(), minum.toDouble(), air.toDouble(), aktif.toDouble()
                        )
                    )
                }
                val idx = probs.indices.maxByOrNull { probs[it] } ?: 0
                val skor = ((probs[1] * 0.5 + probs[2] * 1.0) * 20).roundToInt()
                val yakin = (probs[idx] * 100).roundToInt()
                val waktu = SimpleDateFormat("dd MMM yyyy HH.mm", Locale("id", "ID")).format(Date())
                onSelesai(
                    Hasil(
                        nama.trim(),
                        LEVEL[idx],
                        skor,
                        Math.round(bmi * 10) / 10.0,
                        yakin,
                        waktu,
                        sudah
                    )
                )
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

// ---------------- 4. HASIL PREDIKSI ----------------
@Composable
fun HalamanHasil(h: Hasil, lihatRiwayat: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(20.dp).verticalScroll(rememberScrollState())) {
        Text("Hasil Prediksi", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Teal)
        Spacer(Modifier.height(10.dp))
        Text("Perkiraan tingkat risiko", fontSize = 13.sp, color = Ink)
        Text(
            if (h.sudahCek) "(berdasarkan data skrining Anda)" else "(belum ada hasil cek gula darah)",
            fontSize = 13.sp, color = Ink
        )
        Text("Status Anda", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Ink)
        Spacer(Modifier.height(10.dp))
        KartuGradien(warnaLevel(h.level)) {
            Text(h.level, color = Color.White, fontSize = 38.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text(
                "Skor risiko : ${h.skor} - BMI : ${if (h.bmi > 0) h.bmi.toString() else "-"}",
                color = Color.White, fontSize = 13.sp
            )
            Text("Tingkat Keyakinan model : ${h.keyakinan} %", color = Color.White, fontSize = 13.sp)
        }
        Spacer(Modifier.height(14.dp))
        KartuPutih {
            Text(
                when (h.level) {
                    "TINGGI" -> "Perkiraan risiko tinggi. Sebaiknya segera cek gula darah di puskesmas atau laboratorium, dan atur pola makan serta aktivitas."
                    "SEDANG" -> "Perkiraan risiko sedang. Jaga pola makan, kurangi minuman manis, dan rutin berolahraga. Disarankan cek gula darah berkala."
                    else -> "Perkiraan risiko rendah. Pertahankan pola makan sehat dan aktivitas fisik Anda."
                }, fontSize = 14.sp, color = Ink
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(
            "Catatan : hasil ini hanya skrining awal dan bukan diagnosis. Konsultasikan dengan tenaga kesehatan.",
            fontSize = 12.sp, color = AbuHijau
        )
        Spacer(Modifier.height(10.dp))
        TombolGradien("Lihat Riwayat", lihatRiwayat)
    }
}

// ---------------- 5. RIWAYAT ----------------
@Composable
fun Riwayat(list: List<Hasil>) {
    Column(Modifier.fillMaxSize().padding(20.dp)) {
        Text("Riwayat", fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Teal)
        Spacer(Modifier.height(12.dp))
        if (list.isEmpty()) Text("Belum ada riwayat pemeriksaan.", color = Ink)
        LazyColumn(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(list) { h ->
                KartuGradien(warnaLevel(h.level)) {
                    Text(h.level, color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                    Text("${h.nama} - ${h.waktu}", color = Color.White, fontSize = 12.sp)
                    Text(
                        "Skor ${h.skor} | BMI ${if (h.bmi > 0) h.bmi.toString() else "-"} | Keyakinan ${h.keyakinan}%",
                        color = Color.White, fontSize = 12.sp
                    )
                }
            }
        }
    }
}

// ---------------- KOMPONEN KECIL ----------------
@Composable
fun Label(teks: String) = Text(teks, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = Ink)

/** Kartu berwarna gradasi dengan ikon tetes air transparan sebagai hiasan. */
@Composable
fun KartuGradien(warna: List<Color>, content: @Composable ColumnScope.() -> Unit) {
    Box(
        Modifier.fillMaxWidth()
            .shadow(10.dp, RoundedCornerShape(24.dp))
            .clip(RoundedCornerShape(24.dp))
            .background(Brush.linearGradient(warna))
    ) {
        Icon(
            Icons.Filled.WaterDrop, null, tint = Color.White.copy(alpha = 0.16f),
            modifier = Modifier.size(110.dp).align(Alignment.BottomEnd).offset(x = 16.dp, y = 16.dp)
        )
        Column(Modifier.padding(20.dp), content = content)
    }
}

/** Kartu putih dengan bayangan lembut untuk membungkus isi. */
@Composable
fun KartuPutih(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth()
            .shadow(6.dp, RoundedCornerShape(22.dp))
            .clip(RoundedCornerShape(22.dp))
            .background(Color.White)
            .padding(18.dp),
        content = content
    )
}

@Composable
fun TombolGradien(teks: String, onClick: () -> Unit) {
    Box(
        Modifier.fillMaxWidth().height(56.dp)
            .shadow(8.dp, RoundedCornerShape(50))
            .clip(RoundedCornerShape(50))
            .background(Brush.horizontalGradient(listOf(Teal, TealMuda)))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Text(teks, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
    }
}

@Composable
fun IsianAbu(nilai: String, onChange: (String) -> Unit, hint: String, angka: Boolean = false) {
    TextField(
        value = nilai, onValueChange = onChange, singleLine = true,
        placeholder = { Text(hint, color = AbuHijau) },
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(keyboardType = if (angka) KeyboardType.Number else KeyboardType.Text),
        colors = TextFieldDefaults.colors(
            focusedContainerColor = Mint, unfocusedContainerColor = Mint,
            focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
            focusedTextColor = Ink, unfocusedTextColor = Ink, cursorColor = Teal
        ),
        modifier = Modifier.fillMaxWidth()
    )
}

@Composable
fun Pilihan(judul: String, opsi: List<String>, terpilih: Int, horizontal: Boolean = false, onPilih: (Int) -> Unit) {
    Spacer(Modifier.height(10.dp))
    Label(judul)
    if (horizontal) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            opsi.forEachIndexed { i, t -> Opsi(t, terpilih == i) { onPilih(i) } }
        }
    } else {
        Column { opsi.forEachIndexed { i, t -> Opsi(t, terpilih == i) { onPilih(i) } } }
    }
}

@Composable
fun Opsi(teks: String, dipilih: Boolean, onClick: () -> Unit) {
    Row(Modifier.clickable(onClick = onClick), verticalAlignment = Alignment.CenterVertically) {
        RadioButton(
            selected = dipilih, onClick = onClick,
            colors = RadioButtonDefaults.colors(selectedColor = Teal, unselectedColor = AbuHijau)
        )
        Text(teks, fontSize = 14.sp, color = Ink)
    }
}