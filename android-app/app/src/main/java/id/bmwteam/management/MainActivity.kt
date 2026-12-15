package id.bmwteam.management

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.bmwteam.management.data.AccountRole
import id.bmwteam.management.data.AuthenticatedSession
import id.bmwteam.management.data.BmwApiClient
import id.bmwteam.management.data.RemoteAuthRepository
import id.bmwteam.management.data.RepositoryResult
import id.bmwteam.management.operations.OperationsHub
import kotlinx.coroutines.launch

private val Navy = Color(0xFF17283F)
private val Gold = Color(0xFFC7A96B)
private val Paper = Color(0xFFF6F3EC)
private val Ink = Color(0xFF202833)
private val Muted = Color(0xFF78818C)

private enum class UserRole(val title: String) {
    CENTRAL("Admin Pusat"),
    BRANCH("Admin Cabang"),
    COACH("Pelatih"),
    ATHLETE("Atlet")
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
    val api = remember { BmwApiClient(BuildConfig.BMW_API_BASE_URL) }
    val authRepository = remember(api) { RemoteAuthRepository(api) }
    var session by remember { mutableStateOf<AuthenticatedSession?>(null) }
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
            val activeSession = session
            if (activeSession == null) {
                LoginScreen(
                    serverConfigured = api.isConfigured,
                    onLogin = { username, password ->
                        authRepository.signIn(username, password.toCharArray())
                    },
                    onAuthenticated = { session = it }
                )
            } else {
                MainShell(
                    session = activeSession,
                    role = activeSession.role.toUiRole(),
                    tab = selectedTab,
                    onTabChange = { selectedTab = it },
                    onLogout = {
                        session = null
                        selectedTab = MainTab.ATTENDANCE
                    }
                )
            }
        }
    }
}

private fun AccountRole.toUiRole(): UserRole = when (this) {
    AccountRole.CENTRAL -> UserRole.CENTRAL
    AccountRole.BRANCH -> UserRole.BRANCH
    AccountRole.COACH -> UserRole.COACH
    AccountRole.ATHLETE -> UserRole.ATHLETE
}

@Composable
private fun LoginScreen(
    serverConfigured: Boolean,
    onLogin: suspend (String, String) -> RepositoryResult<AuthenticatedSession>,
    onAuthenticated: (AuthenticatedSession) -> Unit
) {
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()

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
        Spacer(Modifier.height(8.dp))
        Text(
            if (serverConfigured) "Gunakan username dan password akun BMW Team."
            else "Server pusat belum dikonfigurasi. Login belum dapat digunakan.",
            color = Muted,
            fontSize = 12.sp,
            lineHeight = 18.sp
        )
        Spacer(Modifier.height(18.dp))
        OutlinedTextField(
            value = username,
            onValueChange = { username = it; message = null },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Username") },
            singleLine = true,
            enabled = !loading,
            shape = RoundedCornerShape(12.dp)
        )
        Spacer(Modifier.height(12.dp))
        OutlinedTextField(
            value = password,
            onValueChange = { password = it; message = null },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("Password") },
            singleLine = true,
            enabled = !loading,
            visualTransformation = PasswordVisualTransformation(),
            shape = RoundedCornerShape(12.dp)
        )
        if (message != null) {
            Spacer(Modifier.height(10.dp))
            Text(message.orEmpty(), color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
        }
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = {
                scope.launch {
                    loading = true
                    message = null
                    when (val result = onLogin(username.trim(), password)) {
                        is RepositoryResult.Success -> {
                            password = ""
                            onAuthenticated(result.value)
                        }
                        is RepositoryResult.Failure -> message = result.message
                    }
                    loading = false
                }
            },
            enabled = serverConfigured && !loading && username.isNotBlank() && password.isNotBlank(),
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(12.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Navy)
        ) {
            if (loading) {
                CircularProgressIndicator(
                    modifier = Modifier.size(20.dp),
                    color = Color.White,
                    strokeWidth = 2.dp
                )
            } else {
                Text("MASUK", fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Jenis akun dan hak akses ditentukan oleh server pusat.",
            color = Muted,
            fontSize = 11.sp,
            lineHeight = 17.sp
        )
    }
}

@Composable
private fun MainShell(
    session: AuthenticatedSession,
    role: UserRole,
    tab: MainTab,
    onTabChange: (MainTab) -> Unit,
    onLogout: () -> Unit
) {
    Scaffold(
        containerColor = Paper,
        topBar = {
            Column(Modifier.fillMaxWidth().background(Navy).padding(horizontal = 20.dp, vertical = 12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("BMW TEAM BANGKA BELITUNG", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                        Spacer(Modifier.height(4.dp))
                        Text(role.title, color = Gold, fontSize = 12.sp)
                    }
                    TextButton(onClick = onLogout, colors = ButtonDefaults.textButtonColors(contentColor = Color.White)) {
                        Text("KELUAR", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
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
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Navy,
                            selectedTextColor = Navy,
                            indicatorColor = Gold.copy(alpha = .22f)
                        )
                    )
                }
            }
        }
    ) { padding ->
        Box(Modifier.padding(padding)) {
            OperationsHub(role.name, tab.title, session.branchId)
        }
    }
}
