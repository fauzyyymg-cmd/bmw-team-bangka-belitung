package id.bmwteam.management

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Navy = Color(0xFF17283F)
private val Gold = Color(0xFFC7A96B)
private val Paper = Color(0xFFF6F3EC)
private val Ink = Color(0xFF202833)
private val Muted = Color(0xFF78818C)

private enum class UserRole(val title: String) {
    CENTRAL("Admin Pusat"), BRANCH("Admin Cabang"), COACH("Pelatih"), ATHLETE("Anggota / Atlet")
}

private enum class MainTab(val title: String) {
    ATTENDANCE("Absensi"), CASH("Uang Kas"), DUES("Iuran"), MEMBERS("Anggota")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { BMWApp() }
    }
}

@Composable
private fun BMWApp() {
    var loggedIn by remember { mutableStateOf(false) }
    var selectedRole by remember { mutableStateOf(UserRole.ATHLETE) }
    var selectedTab by remember { mutableStateOf(MainTab.ATTENDANCE) }

    MaterialTheme(
        colorScheme = lightColorScheme(
            primary = Navy,
            secondary = Gold,
            background = Paper,
            surface = Color.White
        )
    ) {
        Surface(modifier = Modifier.fillMaxSize(), color = Paper) {
            if (!loggedIn) {
                LoginScreen(
                    role = selectedRole,
                    onRoleChange = { selectedRole = it },
                    onLogin = { loggedIn = true }
                )
            } else {
                MainShell(
                    role = selectedRole,
                    tab = selectedTab,
                    onTabChange = { selectedTab = it },
                    onLogout = { loggedIn = false }
                )
            }
        }
    }
}

@Composable
private fun LoginScreen(
    role: UserRole,
    onRoleChange: (UserRole) -> Unit,
    onLogin: () -> Unit
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 26.dp),
        verticalArrangement = Arrangement.Center
    ) {
        Text("BMW TEAM", color = Navy, fontSize = 15.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
        Spacer(Modifier.height(8.dp))
        Text("BANGKA BELITUNG", color = Ink, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text("Manajemen anggota dan kegiatan", color = Muted, fontSize = 14.sp)
        Spacer(Modifier.height(34.dp))

        Text("Masuk ke akun", color = Ink, fontSize = 21.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(18.dp))
        OutlinedTextField(
            value = username, onValueChange = { username = it },
            modifier = Modifier.fillMaxWidth(), label = { Text("Username") },
            singleLine = true, shape = RoundedCornerShape(12.dp)
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = password, onValueChange = { password = it },
            modifier = Modifier.fillMaxWidth(), label = { Text("Password") },
            singleLine = true, visualTransformation = PasswordVisualTransformation(),
            shape = RoundedCornerShape(12.dp)
        )
        Spacer(Modifier.height(18.dp))
        Text("Jenis akun", color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(8.dp))
        UserRole.values().forEach { item ->
            Row(
                Modifier.fillMaxWidth().clickable { onRoleChange(item) }.padding(vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                RadioButton(selected = role == item, onClick = { onRoleChange(item) }, colors = RadioButtonDefaults.colors(selectedColor = Navy))
                Text(item.title, color = Ink, fontSize = 14.sp)
            }
        }
        Spacer(Modifier.height(16.dp))
        Button(
            onClick = onLogin,
            enabled = username.isNotBlank() && password.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Navy)
        ) { Text("MASUK", fontWeight = FontWeight.Bold, letterSpacing = 1.sp) }
        Spacer(Modifier.height(12.dp))
        Text("Pendaftaran Atlet dan Pelatih akan tersedia pada tahap autentikasi.", color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun MainShell(
    role: UserRole,
    tab: MainTab,
    onTabChange: (MainTab) -> Unit,
    onLogout: () -> Unit
) {
    Scaffold(
        containerColor = Paper,
        topBar = {
            Column(Modifier.fillMaxWidth().background(Navy).padding(horizontal = 20.dp, vertical = 17.dp)) {
                Text("BMW TEAM BANGKA BELITUNG", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                Spacer(Modifier.height(4.dp))
                Text(role.title, color = Gold, fontSize = 12.sp)
            }
        },
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                MainTab.values().forEach { item ->
                    NavigationBarItem(
                        selected = tab == item,
                        onClick = { onTabChange(item) },
                        icon = {
                            Icon(
                                imageVector = when (item) {
                                    MainTab.ATTENDANCE -> Icons.Default.CheckCircle
                                    MainTab.CASH -> Icons.Default.AccountBalanceWallet
                                    MainTab.DUES -> Icons.Default.ReceiptLong
                                    MainTab.MEMBERS -> Icons.Default.Groups
                                },
                                contentDescription = item.title
                            )
                        },
                        label = { Text(item.title, fontSize = 10.sp) },
                        colors = NavigationBarItemDefaults.colors(selectedIconColor = Navy, selectedTextColor = Navy, indicatorColor = Gold.copy(alpha = .22f))
                    )
                }
            }
        }
    ) { padding ->
        when (tab) {
            MainTab.ATTENDANCE -> SimpleSection("Absensi", "Kegiatan, QR Code, tautan absensi, dan riwayat kehadiran.")
            MainTab.CASH -> SimpleSection("Uang Kas", "Pemasukan, pengeluaran, saldo, dan laporan kas per cabang.")
            MainTab.DUES -> SimpleSection("Iuran", "Konfigurasi nominal, pembayaran anggota, dan tunggakan.")
            MainTab.MEMBERS -> SimpleSection("Anggota", "Data anggota, pelatih, dan pengelolaan cabang.")
        }.let { }
        Box(Modifier.padding(padding)) {
            when (tab) {
                MainTab.ATTENDANCE -> SimpleSection("Absensi", "Kegiatan, QR Code, tautan absensi, dan riwayat kehadiran.")
                MainTab.CASH -> SimpleSection("Uang Kas", "Pemasukan, pengeluaran, saldo, dan laporan kas per cabang.")
                MainTab.DUES -> SimpleSection("Iuran", "Konfigurasi nominal, pembayaran anggota, dan tunggakan.")
                MainTab.MEMBERS -> SimpleSection("Anggota", "Data anggota, pelatih, dan pengelolaan cabang.")
            }
        }
    }
}

@Composable
private fun SimpleSection(title: String, description: String) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(horizontal = 20.dp),
        contentPadding = PaddingValues(top = 24.dp, bottom = 24.dp)
    ) {
        item {
            Text(title, color = Ink, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(7.dp))
            Text(description, color = Muted, fontSize = 14.sp, lineHeight = 21.sp)
            Spacer(Modifier.height(24.dp))
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White)
            ) {
                Column(Modifier.padding(20.dp)) {
                    Text("Tahap fondasi aplikasi", color = Navy, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
                    Spacer(Modifier.height(8.dp))
                    Text("Kerangka navigasi dan tampilan awal sudah disiapkan. Fitur operasional akan dihubungkan ke database terpusat pada tahap berikutnya.", color = Muted, fontSize = 13.sp, lineHeight = 20.sp)
                }
            }
        }
    }
}
