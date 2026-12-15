package id.bmwteam.management.registration

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter

private val RegNavy = Color(0xFF17283F)
private val RegGold = Color(0xFFC7A96B)
private val RegPaper = Color(0xFFF6F3EC)
private val RegInk = Color(0xFF202833)
private val RegMuted = Color(0xFF78818C)

private enum class RegistrationPage { OVERVIEW, CREATE_LINK, APPLICATION_FORM, BRANCH_REVIEW, CENTRAL_REVIEW }

private data class RegistrationRow(
    val id: String,
    val name: String,
    val branch: String,
    val status: ApprovalStatus,
    val branchApproved: Boolean = false,
    val centralApproved: Boolean = false,
    val rejection: String? = null
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AthleteRegistrationHub(role: String) {
    var page by remember { mutableStateOf(RegistrationPage.OVERVIEW) }
    var registrationUrl by remember { mutableStateOf("") }
    var registrationOpen by remember { mutableStateOf(true) }
    var branchBangka by remember { mutableStateOf(true) }
    var branchBelitung by remember { mutableStateOf(true) }
    var branchBabar by remember { mutableStateOf(true) }
    var qrBitmap by remember { mutableStateOf<Bitmap?>(null) }
    var applicantName by remember { mutableStateOf("") }
    var applicantBirth by remember { mutableStateOf("") }
    var applicantPhone by remember { mutableStateOf("") }
    var applicantBranch by remember { mutableStateOf("Bangka") }
    var submittedMessage by remember { mutableStateOf<String?>(null) }
    val applications = remember {
        mutableStateListOf(
            RegistrationRow("REG-001", "Contoh Calon Atlet", "Bangka Tengah", ApprovalStatus.WAITING_BRANCH),
            RegistrationRow("REG-002", "Contoh Pengajuan Lain", "Belitung", ApprovalStatus.WAITING_CENTRAL, true)
        )
    }

    val isCentral = role == "CENTRAL" || role.equals("Admin Pusat", true) || role.equals("Admin Provinsi", true)
    val isBranch = role == "BRANCH" || role.equals("Admin Cabang", true)
    val isApplicant = role == "ATHLETE" || role.equals("Anggota / Atlet", true)
    val availableBranches = buildList {
        if (branchBangka) add("Bangka")
        if (branchBelitung) add("Belitung")
        if (branchBabar) add("Bangka Barat")
    }

    Column(Modifier.fillMaxSize().background(RegPaper)) {
        when (page) {
            RegistrationPage.OVERVIEW -> {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp),
                    contentPadding = PaddingValues(vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    item {
                        Text("Pendaftaran Atlet", color = RegInk, fontSize = 24.sp, fontWeight = FontWeight.Bold)
                        Text("Pendaftaran anggota baru melalui tautan dan QR resmi BMW Team.", color = RegMuted, fontSize = 13.sp)
                    }
                    if (isCentral) {
                        item {
                            RegistrationAction("Buat link & QR pendaftaran", "Atur akses cabang dan status pendaftaran.") { page = RegistrationPage.CREATE_LINK }
                        }
                        item {
                            RegistrationAction("Persetujuan Admin Pusat", "Periksa pengajuan yang sudah disetujui Admin Cabang.") { page = RegistrationPage.CENTRAL_REVIEW }
                        }
                        item {
                            Text("Cabang yang dibuka", color = RegInk, fontWeight = FontWeight.SemiBold)
                            Text("Pilihan cabang pada formulir pendaftaran mengikuti pengaturan Admin Pusat.", color = RegMuted, fontSize = 12.sp)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(branchBangka, { branchBangka = it })
                                Text("Bangka", color = RegInk)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(branchBelitung, { branchBelitung = it })
                                Text("Belitung", color = RegInk)
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(branchBabar, { branchBabar = it })
                                Text("Bangka Barat", color = RegInk)
                            }
                        }
                    }
                    if (isBranch) {
                        item {
                            RegistrationAction("Pemeriksaan Admin Cabang", "Persetujuan tahap pertama untuk calon atlet di cabang ini.") { page = RegistrationPage.BRANCH_REVIEW }
                        }
                    }
                    if (isApplicant) {
                        item {
                            RegistrationAction("Daftar sebagai Atlet", "Isi data diri untuk diajukan kepada Admin Cabang dan Admin Pusat.") { page = RegistrationPage.APPLICATION_FORM }
                        }
                    }
                    if (!isCentral && !isBranch && !isApplicant) {
                        item { Text("Fitur pendaftaran atlet tersedia untuk Admin Pusat, Admin Cabang, dan calon atlet.", color = RegMuted) }
                    }
                }
            }
            RegistrationPage.CREATE_LINK -> {
                LazyColumn(Modifier.fillMaxSize().padding(18.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
                    item {
                        BackToHub { page = RegistrationPage.OVERVIEW }
                        Text("Link & QR Pendaftaran", color = RegInk, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Text("Pengaturan ini khusus Admin Pusat/Provinsi. QR akan berisi alamat pendaftaran yang dimasukkan di bawah.", color = RegMuted, fontSize = 13.sp)
                        Spacer(Modifier.height(16.dp))
                        OutlinedTextField(
                            value = registrationUrl, onValueChange = { registrationUrl = it; qrBitmap = null },
                            modifier = Modifier.fillMaxWidth(), label = { Text("URL halaman pendaftaran") },
                            placeholder = { Text("Masukkan URL publik setelah server tersedia") },
                            singleLine = true
                        )
                        Spacer(Modifier.height(12.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(registrationOpen, { registrationOpen = it })
                            Spacer(Modifier.width(8.dp))
                            Column {
                                Text(if (registrationOpen) "Pendaftaran dibuka" else "Pendaftaran ditutup", color = RegInk, fontWeight = FontWeight.SemiBold)
                                Text("Saat ditutup, calon atlet tidak dapat mengirim pengajuan baru.", color = RegMuted, fontSize = 11.sp)
                            }
                        }
                        Spacer(Modifier.height(14.dp))
                        Button(
                            onClick = {
                                qrBitmap = if (registrationUrl.startsWith("https://") || registrationUrl.startsWith("http://")) {
                                    createRegistrationQr(registrationUrl)
                                } else null
                            },
                            enabled = registrationOpen && registrationUrl.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = RegNavy)
                        ) { Text("BUAT PRATINJAU QR") }
                        Spacer(Modifier.height(16.dp))
                        qrBitmap?.let { bitmap ->
                            Card(colors = CardDefaults.cardColors(containerColor = Color.White), modifier = Modifier.fillMaxWidth()) {
                                Column(Modifier.fillMaxWidth().padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text("QR Pendaftaran", color = RegNavy, fontWeight = FontWeight.Bold)
                                    Spacer(Modifier.height(8.dp))
                                    Image(bitmap.asImageBitmap(), contentDescription = "QR pendaftaran atlet", modifier = Modifier.size(220.dp))
                                    Text(registrationUrl, color = RegMuted, fontSize = 10.sp)
                                    Text("Pratinjau QR lokal. Penyimpanan, unduh, dan berbagi akan dihubungkan setelah URL backend resmi tersedia.", color = RegMuted, fontSize = 11.sp)
                                }
                            }
                        }
                        if (!registrationOpen) {
                            Text("Pendaftaran sedang dinonaktifkan.", color = Color(0xFF9B3C36), fontSize = 12.sp)
                        }
                    }
                }
            }
            RegistrationPage.APPLICATION_FORM -> {
                LazyColumn(Modifier.fillMaxSize().padding(18.dp), contentPadding = PaddingValues(bottom = 28.dp)) {
                    item {
                        BackToHub { page = RegistrationPage.OVERVIEW }
                        Text("Formulir Calon Atlet", color = RegInk, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text("Akun belum aktif sampai disetujui Admin Cabang dan Admin Pusat.", color = RegMuted, fontSize = 12.sp)
                        Spacer(Modifier.height(16.dp))
                        OutlinedTextField(applicantName, { applicantName = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Nama lengkap") }, singleLine = true)
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(applicantBirth, { applicantBirth = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Tanggal lahir (YYYY-MM-DD)") }, singleLine = true)
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(applicantPhone, { applicantPhone = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Nomor WhatsApp") }, singleLine = true)
                        Spacer(Modifier.height(10.dp))
                        var branchExpanded by remember { mutableStateOf(false) }
                        ExposedDropdownMenuBox(expanded = branchExpanded, onExpandedChange = { branchExpanded = it }) {
                            OutlinedTextField(
                                value = applicantBranch, onValueChange = {}, readOnly = true,
                                modifier = Modifier.fillMaxWidth().menuAnchor(),
                                label = { Text("Cabang pilihan") },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = branchExpanded) }
                            )
                            ExposedDropdownMenu(expanded = branchExpanded, onDismissRequest = { branchExpanded = false }) {
                                availableBranches.forEach { branch ->
                                    DropdownMenuItem(text = { Text(branch) }, onClick = { applicantBranch = branch; branchExpanded = false })
                                }
                            }
                        }
                        Spacer(Modifier.height(16.dp))
                        Button(
                            onClick = { submittedMessage = "Formulir tersimpan sebagai draf tampilan. Pengiriman ke server dan pembuatan akun menunggu integrasi backend." },
                            enabled = applicantName.isNotBlank() && applicantBirth.isNotBlank() && applicantPhone.isNotBlank(),
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.buttonColors(containerColor = RegNavy)
                        ) { Text("KIRIM PENGAJUAN") }
                        submittedMessage?.let { Text(it, color = RegMuted, fontSize = 12.sp) }
                    }
                }
            }
            RegistrationPage.BRANCH_REVIEW -> ReviewQueue(
                title = "Antrean Admin Cabang",
                subtitle = "Admin Cabang hanya memproses pengajuan untuk cabangnya sendiri.",
                rows = applications,
                expectedStatus = ApprovalStatus.WAITING_BRANCH,
                onApprove = { row ->
                    val index = applications.indexOf(row)
                    if (index >= 0) applications[index] = row.copy(status = ApprovalStatus.WAITING_CENTRAL, branchApproved = true)
                },
                onReject = { row ->
                    val index = applications.indexOf(row)
                    if (index >= 0) applications[index] = row.copy(status = ApprovalStatus.REJECTED, rejection = "Ditolak Admin Cabang")
                },
                onBack = { page = RegistrationPage.OVERVIEW }
            )
            RegistrationPage.CENTRAL_REVIEW -> ReviewQueue(
                title = "Antrean Admin Pusat",
                subtitle = "Hanya pengajuan yang sudah lolos persetujuan Admin Cabang yang tampil di tahap ini.",
                rows = applications,
                expectedStatus = ApprovalStatus.WAITING_CENTRAL,
                onApprove = { row ->
                    val index = applications.indexOf(row)
                    if (index >= 0) applications[index] = row.copy(status = ApprovalStatus.APPROVED, centralApproved = true)
                },
                onReject = { row ->
                    val index = applications.indexOf(row)
                    if (index >= 0) applications[index] = row.copy(status = ApprovalStatus.REJECTED, rejection = "Ditolak Admin Pusat")
                },
                onBack = { page = RegistrationPage.OVERVIEW }
            )
        }
    }
}

@Composable
private fun ReviewQueue(
    title: String,
    subtitle: String,
    rows: List<RegistrationRow>,
    expectedStatus: ApprovalStatus,
    onApprove: (RegistrationRow) -> Unit,
    onReject: (RegistrationRow) -> Unit,
    onBack: () -> Unit
) {
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 18.dp), contentPadding = PaddingValues(vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            BackToHub(onBack)
            Text(title, color = RegInk, fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = RegMuted, fontSize = 12.sp)
        }
        val pending = rows.filter { it.status == expectedStatus }
        if (pending.isEmpty()) {
            item {
                Text("Belum ada pengajuan yang menunggu persetujuan pada tahap ini.", color = RegMuted, fontSize = 13.sp)
            }
        }
        items(pending, key = { it.id }) { row ->
            Card(colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(14.dp)) {
                Column(Modifier.fillMaxWidth().padding(16.dp)) {
                    Text(row.name, color = RegInk, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text("ID: ${row.id}  •  Cabang: ${row.branch}", color = RegMuted, fontSize = 12.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(if (expectedStatus == ApprovalStatus.WAITING_BRANCH) "Menunggu pemeriksaan cabang" else "Lolos cabang • Menunggu persetujuan pusat", color = RegNavy, fontSize = 12.sp)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = { onReject(row) }, modifier = Modifier.weight(1f)) { Text("Tolak") }
                        Button(onClick = { onApprove(row) }, modifier = Modifier.weight(1f), colors = ButtonDefaults.buttonColors(containerColor = RegNavy)) { Text("Setujui") }
                    }
                }
            }
        }
        item {
            Text("Data contoh hanya untuk pratinjau alur. Aksi belum disimpan ke server atau database.", color = RegMuted, fontSize = 11.sp)
        }
    }
}

@Composable
private fun RegistrationAction(title: String, detail: String, onClick: () -> Unit) {
    Card(onClick = onClick, colors = CardDefaults.cardColors(containerColor = Color.White), shape = RoundedCornerShape(14.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(title, color = RegNavy, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
            Spacer(Modifier.height(4.dp))
            Text(detail, color = RegMuted, fontSize = 12.sp)
        }
    }
}

@Composable
private fun BackToHub(onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = PaddingValues(0.dp)) { Text("‹ Kembali", color = RegNavy) }
}

private fun createRegistrationQr(value: String): Bitmap? = runCatching {
    val matrix = QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, 640, 640)
    Bitmap.createBitmap(640, 640, Bitmap.Config.ARGB_8888).also { bitmap ->
        for (x in 0 until 640) {
            for (y in 0 until 640) {
                bitmap.setPixel(x, y, if (matrix[x, y]) android.graphics.Color.BLACK else android.graphics.Color.WHITE)
            }
        }
    }
}.getOrNull()
