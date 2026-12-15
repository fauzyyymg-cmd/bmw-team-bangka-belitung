package id.bmwteam.management.operations
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import id.bmwteam.management.data.AppDatabase
import id.bmwteam.management.data.StoredAttendance
import id.bmwteam.management.data.StoredMember
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.UUID
private val N=Color(0xFF17283F);private val P=Color(0xFFF6F3EC);private val I=Color(0xFF202833);private val M=Color(0xFF78818C)
@Composable fun OperationsHub(role:String,tab:String,branchScope:String?=null){when(tab){"Absensi"->Attendance(role,branchScope);"Uang Kas"->Cash(role,branchScope);"Iuran"->Dues(role,branchScope);else->Members(role,branchScope)}}
@Composable private fun Attendance(role:String,branchScope:String?){
 val ctx=LocalContext.current;val db=remember(ctx){AppDatabase(ctx.applicationContext)};val scope=rememberCoroutineScope()
 var title by remember{mutableStateOf("")};var branch by remember(branchScope){mutableStateOf(branchScope ?: "Bangka")};var combined by remember{mutableStateOf(false)};var qr by remember{mutableStateOf<Bitmap?>(null)}
 val sessions=remember{mutableStateListOf<StoredAttendance>()}
 LaunchedEffect(db){val data=withContext(Dispatchers.IO){db.getAttendanceSessions(branchScope)};sessions.clear();sessions.addAll(data)}
 LazyColumn(Modifier.fillMaxSize().background(P).padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(bottom=20.dp)){
 item{Text("Absensi",fontSize=25.sp,fontWeight=FontWeight.Bold,color=I);Text("Sesi latihan tersimpan pada perangkat ini.",color=M)}
 if(OperationsRules.canCreateAttendance(role))item{
 Text("Buat sesi absensi",fontSize=18.sp,fontWeight=FontWeight.SemiBold,color=N)
 OutlinedTextField(title,{title=it},Modifier.fillMaxWidth(),label={Text("Nama kegiatan")},singleLine=true)
 OutlinedTextField(branch,{if(branchScope==null)branch=it},Modifier.fillMaxWidth(),label={Text("Cabang / lokasi")},singleLine=true,readOnly=branchScope!=null)
 if(role=="CENTRAL")Row(verticalAlignment=Alignment.CenterVertically){Checkbox(combined,{combined=it});Text("Latihan gabungan antar cabang")}
 Button(onClick={val id=UUID.randomUUID().toString();val payload="BMWATT|"+id+"|"+branch+"|"+combined;val now=System.currentTimeMillis();val row=StoredAttendance(id,title.trim(),branch.trim(),role,combined,now,payload);scope.launch{withContext(Dispatchers.IO){db.insertAttendance(row)};sessions.add(0,row);qr=makeQr(payload)}},enabled=title.isNotBlank()&&branch.isNotBlank(),modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=N)){Text("BUAT & SIMPAN QR ABSENSI")}
 qr?.let{Image(it.asImageBitmap(),null,Modifier.size(210.dp));Text("QR tersimpan lokal. Scan kamera, validasi akun, dan sinkronisasi server belum aktif.",color=M,fontSize=11.sp)}
 }else item{Panel("Mode anggota","Riwayat pribadi akan tersedia setelah akun dan layanan absensi terhubung.")}
 item{Text("Sesi tersimpan",fontWeight=FontWeight.SemiBold,color=N)}
 if(sessions.isEmpty())item{Text("Belum ada sesi absensi tersimpan.",color=M,fontSize=12.sp)}
 items(sessions,key={it.id}){s->Panel(s.title,s.branchId+" • "+s.createdAt.toString()+(if(s.combined)" • Gabungan" else ""))}
 item{Text("Admin Pusat dapat membuat sesi gabungan; Admin Cabang dan Pelatih membuat sesi sesuai lingkupnya. Pembatasan cabang tetap wajib ditegakkan server.",color=M,fontSize=11.sp)}
 }}
@Composable private fun Cash(role:String,branchScope:String?){
 val ctx=LocalContext.current;val db=remember(ctx){AppDatabase(ctx.applicationContext)};val scope=rememberCoroutineScope()
 var desc by remember{mutableStateOf("")};var nominal by remember{mutableStateOf("")};var branch by remember(branchScope){mutableStateOf(branchScope ?: "Bangka")};var income by remember{mutableStateOf(true)}
 val rows=remember{mutableStateListOf<CashEntry>()};val can=OperationsRules.canManageCash(role)
 LaunchedEffect(db){val data=withContext(Dispatchers.IO){db.getCashEntries(branchScope)};rows.clear();rows.addAll(data)}
 LazyColumn(Modifier.fillMaxSize().background(P).padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=20.dp)){
 item{val today=LocalDate.now();Text("Uang Kas",fontSize=25.sp,fontWeight=FontWeight.Bold,color=I);Text("Pemasukan dan pengeluaran tersimpan lokal.",color=M);Panel("Saldo bulan ini",money(OperationsRules.cashBalance(rows,year=today.year,month=today.monthValue)));Panel("Pemasukan tahun ini",money(OperationsRules.cashIncome(rows,today.year)));Panel("Pengeluaran tahun ini",money(OperationsRules.cashExpense(rows,today.year)))}
 if(can)item{
 Text("Catat transaksi",fontSize=18.sp,fontWeight=FontWeight.SemiBold,color=N)
 Row{FilterChip(income,{income=true},label={Text("Pemasukan")});Spacer(Modifier.width(8.dp));FilterChip(!income,{income=false},label={Text("Pengeluaran")})}
 OutlinedTextField(desc,{desc=it},Modifier.fillMaxWidth(),label={Text("Keterangan")},singleLine=true)
 OutlinedTextField(nominal,{nominal=it.filter(Char::isDigit)},Modifier.fillMaxWidth(),label={Text("Nominal Rp")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)
 OutlinedTextField(branch,{if(branchScope==null)branch=it},Modifier.fillMaxWidth(),label={Text("Cabang")},singleLine=true,readOnly=branchScope!=null)
 Button(onClick={val v=nominal.toLongOrNull()?:0L;if(v>0&&desc.isNotBlank()&&branch.isNotBlank()){val date=LocalDate.now();val row=CashEntry(UUID.randomUUID().toString(),desc.trim(),v,if(income)LedgerType.INCOME else LedgerType.EXPENSE,branch.trim(),date.year,date.monthValue);scope.launch{withContext(Dispatchers.IO){db.insertCash(row)};rows.add(0,row);desc="";nominal=""}}},enabled=desc.isNotBlank()&&(nominal.toLongOrNull()?:0)>0&&branch.isNotBlank(),modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=N)){Text("SIMPAN TRANSAKSI")}
 }else item{Panel("Akses baca","Pelatih dan Anggota tidak dapat mengelola uang kas.")}
 item{Text("Riwayat transaksi",fontWeight=FontWeight.SemiBold,color=N)}
 if(rows.isEmpty())item{Text("Belum ada transaksi tersimpan.",color=M)}
 items(rows,key={it.id}){r->Panel(r.description,r.branchId+" • "+r.month+"/"+r.year+" • "+(if(r.type==LedgerType.INCOME)"+" else "−")+money(r.amount))}
 item{Text("SQLite menyimpan data di perangkat ini. Belum tersinkron dengan database pusat atau perangkat cabang lain.",color=M,fontSize=11.sp)}
 }}
@Composable private fun Dues(role:String,branchScope:String?){
 val ctx=LocalContext.current;val db=remember(ctx){AppDatabase(ctx.applicationContext)};val scope=rememberCoroutineScope()
 var nominal by remember{mutableStateOf("50000")};var member by remember{mutableStateOf("")};var branch by remember(branchScope){mutableStateOf(branchScope ?: "Bangka")};var paid by remember{mutableStateOf(false)};var method by remember{mutableStateOf("TUNAI")}
 val rows=remember{mutableStateListOf<DuesRecord>()};val date=LocalDate.now();val can=OperationsRules.canManageCash(role);val value=nominal.toLongOrNull()?:0L
 LaunchedEffect(db){val data=withContext(Dispatchers.IO){db.getDuesRecords(branchScope)};rows.clear();rows.addAll(data)}
 LazyColumn(Modifier.fillMaxSize().background(P).padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp),contentPadding=PaddingValues(bottom=20.dp)){
 item{Text("Iuran Anggota",fontSize=25.sp,fontWeight=FontWeight.Bold,color=I);Text("Iuran bulanan dan status pembayaran.",color=M);Panel("Tunggakan bulan ini",money(OperationsRules.duesOutstanding(rows,date.year,date.monthValue)));Panel("Total tunggakan tahun ini",money(OperationsRules.duesOutstandingForYear(rows,date.year)))}
 if(can)item{
 Text("Pengaturan nominal",fontSize=18.sp,fontWeight=FontWeight.SemiBold,color=N)
 OutlinedTextField(nominal,{nominal=it.filter(Char::isDigit)},Modifier.fillMaxWidth(),label={Text("Iuran bulanan Rp")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)
 OutlinedTextField(branch,{if(branchScope==null)branch=it},Modifier.fillMaxWidth(),label={Text("Cabang")},singleLine=true,readOnly=branchScope!=null)
 Divider()
 Text("Catat pembayaran",fontWeight=FontWeight.SemiBold,color=N)
 OutlinedTextField(member,{member=it},Modifier.fillMaxWidth(),label={Text("Nama anggota")},singleLine=true)
 Row(verticalAlignment=Alignment.CenterVertically){Checkbox(paid,{paid=it});Text("Sudah membayar")}
 Text("Metode pembayaran",color=M,fontSize=12.sp)
 Row{FilterChip(method=="TUNAI",{method="TUNAI"},label={Text("Tunai")});Spacer(Modifier.width(8.dp));FilterChip(method=="TRANSFER",{method="TRANSFER"},label={Text("Transfer")})}
 Button(onClick={if(member.isNotBlank()&&value>0&&branch.isNotBlank()){val row=DuesRecord(UUID.randomUUID().toString(),member.trim(),branch.trim(),date.year,date.monthValue,value,if(paid)DuesStatus.PAID else DuesStatus.UNPAID,if(paid)method else null);scope.launch{withContext(Dispatchers.IO){db.insertDues(row,row.paymentMethod)};rows.add(0,row);member="";paid=false}}},enabled=member.isNotBlank()&&value>0&&branch.isNotBlank(),modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=N)){Text("SIMPAN STATUS IURAN")}
 }else item{Panel("Status iuran pribadi","Tagihan dan riwayat pribadi akan dimuat setelah akun terhubung ke data anggota.")}
 item{Text("Riwayat iuran",fontWeight=FontWeight.SemiBold,color=N)}
 if(rows.isEmpty())item{Text("Belum ada data iuran tersimpan.",color=M)}
 items(rows,key={it.id}){r->Panel(r.memberName,r.branchId+" • "+r.month+"/"+r.year+" • "+(if(r.status==DuesStatus.PAID)"LUNAS" else "BELUM BAYAR")+(r.paymentMethod?.let{" • "+it}?:""))}
 item{Text("Data disimpan di perangkat. Penetapan iuran pusat, verifikasi pembayaran, dan rekap antar cabang perlu backend.",color=M,fontSize=11.sp)}
 }}
@Composable private fun Members(role:String,branchScope:String?){
 val ctx=LocalContext.current;val db=remember(ctx){AppDatabase(ctx.applicationContext)};val scope=rememberCoroutineScope()
 val manage=role=="CENTRAL"||role=="BRANCH";val rows=remember{mutableStateListOf<StoredMember>()}
 var name by remember{mutableStateOf("")};var birth by remember{mutableStateOf("")};var phone by remember{mutableStateOf("")};var branch by remember(branchScope){mutableStateOf(branchScope ?: "Bangka")};var category by remember{mutableStateOf("ATLET")}
 LaunchedEffect(db,role,branchScope){val data=withContext(Dispatchers.IO){db.getMembers(branchScope)};rows.clear();rows.addAll(data)}
 LazyColumn(Modifier.fillMaxSize().background(P).padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp),contentPadding=PaddingValues(bottom=20.dp)){
 item{Text("Anggota",fontSize=25.sp,fontWeight=FontWeight.Bold,color=I);Text("Direktori anggota tersimpan lokal.",color=M)}
 if(manage)item{
 Text("Tambah data anggota",fontSize=18.sp,fontWeight=FontWeight.SemiBold,color=N)
 OutlinedTextField(name,{name=it},Modifier.fillMaxWidth(),label={Text("Nama lengkap")},singleLine=true)
 OutlinedTextField(birth,{birth=it},Modifier.fillMaxWidth(),label={Text("Tanggal lahir")},singleLine=true)
 OutlinedTextField(phone,{phone=it},Modifier.fillMaxWidth(),label={Text("Nomor WhatsApp")},singleLine=true)
 OutlinedTextField(branch,{if(branchScope==null)branch=it},Modifier.fillMaxWidth(),label={Text("Cabang")},singleLine=true,readOnly=branchScope!=null)
 Text("Kategori anggota",color=M,fontSize=12.sp)
 Row(horizontalArrangement=Arrangement.spacedBy(5.dp)){FilterChip(category=="ATLET",{category="ATLET"},label={Text("Atlet")});FilterChip(category=="PELATIH",{category="PELATIH"},label={Text("Pelatih")});FilterChip(category=="PENGURUS",{category="PENGURUS"},label={Text("Pengurus")})}
 Button(onClick={val item=StoredMember(UUID.randomUUID().toString(),name.trim(),birth.trim(),phone.trim(),branch.trim(),category,true,System.currentTimeMillis());scope.launch{withContext(Dispatchers.IO){db.insertMember(item)};rows.add(item);rows.sortBy{it.fullName.lowercase()};name="";birth="";phone=""}},enabled=name.isNotBlank()&&birth.isNotBlank()&&branch.isNotBlank(),modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=N)){Text("SIMPAN ANGGOTA")}
 Text("Penyimpanan lokal. Penetapan cabang dan hak akses masih harus divalidasi oleh server.",color=M,fontSize=11.sp)
 }
 if(!manage)item{Panel(if(role=="COACH")"Akses Pelatih" else "Profil Anggota",if(role=="COACH")"Daftar anggota sesuai cabang penugasan akan tampil setelah akun terhubung." else "Akun anggota hanya dapat melihat profil dan data pribadinya setelah autentikasi tersedia.")}
 item{Text("Daftar anggota lokal",fontSize=17.sp,fontWeight=FontWeight.SemiBold,color=N)}
 if(manage&&rows.isEmpty())item{Text("Belum ada anggota tersimpan.",color=M,fontSize=12.sp)}
 if(manage)items(rows,key={it.id}){m->
 Card(colors=CardDefaults.cardColors(containerColor=Color.White),shape=RoundedCornerShape(12.dp),modifier=Modifier.fillMaxWidth()){
 Column(Modifier.padding(14.dp)){
 Text(m.fullName,color=N,fontWeight=FontWeight.SemiBold)
 Text(m.category+" • "+m.branchId,color=M,fontSize=11.sp)
 Text("Lahir: "+m.birthDate+" • WA: "+m.phone,color=M,fontSize=11.sp)
 Row(Modifier.fillMaxWidth(),horizontalArrangement=Arrangement.SpaceBetween,verticalAlignment=Alignment.CenterVertically){
 Text(if(m.active)"AKTIF" else "NONAKTIF",color=if(m.active)Color(0xFF26734D) else Color(0xFF9B3C36),fontWeight=FontWeight.Bold,fontSize=11.sp)
 TextButton(onClick={scope.launch{withContext(Dispatchers.IO){db.updateMemberStatus(m.id,!m.active)};val idx=rows.indexOfFirst{it.id==m.id};if(idx>=0)rows[idx]=m.copy(active=!m.active)}}){Text(if(m.active)"Nonaktifkan" else "Aktifkan")}
 }
 }}
 }
 item{id.bmwteam.management.registration.AthleteRegistrationHub(role)}
 }
}
@Composable private fun Panel(title:String,detail:String){Card(colors=CardDefaults.cardColors(containerColor=Color.White),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(15.dp)){Text(title,color=N,fontWeight=FontWeight.SemiBold);Spacer(Modifier.height(5.dp));Text(detail,color=M,fontSize=12.sp,lineHeight=18.sp)}}}
private fun money(v:Long)="Rp"+"%,d".format(v).replace(',','.')
private fun makeQr(value:String):Bitmap?=runCatching{val m=QRCodeWriter().encode(value,BarcodeFormat.QR_CODE,600,600);Bitmap.createBitmap(600,600,Bitmap.Config.ARGB_8888).also{b->for(x in 0 until 600)for(y in 0 until 600)b.setPixel(x,y,if(m[x,y])android.graphics.Color.BLACK else android.graphics.Color.WHITE)}}.getOrNull()
