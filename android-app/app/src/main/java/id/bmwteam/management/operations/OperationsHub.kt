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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.google.zxing.BarcodeFormat
import com.google.zxing.qrcode.QRCodeWriter
import java.time.LocalDate
private val N=Color(0xFF17283F);private val P=Color(0xFFF6F3EC);private val I=Color(0xFF202833);private val M=Color(0xFF78818C)
@Composable fun OperationsHub(role:String,tab:String){when(tab){"Absensi"->Attendance(role);"Uang Kas"->Cash(role);"Iuran"->Dues(role);else->Members(role)}}
@Composable private fun Attendance(role:String){
 var title by remember{mutableStateOf("")};var branch by remember{mutableStateOf("Bangka")};var combined by remember{mutableStateOf(false)};var qr by remember{mutableStateOf<Bitmap?>(null)}
 LazyColumn(Modifier.fillMaxSize().background(P).padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
 item{Text("Absensi",fontSize=25.sp,fontWeight=FontWeight.Bold,color=I);Text("Kegiatan latihan dan riwayat kehadiran.",color=M)}
 item{Panel("Riwayat kehadiran","Riwayat pribadi dan rekap per periode akan tersambung ke database pusat.")}
 if(OperationsRules.canCreateAttendance(role))item{
 Text("Buat sesi absensi",fontSize=18.sp,fontWeight=FontWeight.SemiBold,color=N)
 OutlinedTextField(title,{title=it},Modifier.fillMaxWidth(),label={Text("Nama kegiatan")},singleLine=true)
 OutlinedTextField(branch,{branch=it},Modifier.fillMaxWidth(),label={Text("Cabang / lokasi")},singleLine=true)
 if(role=="CENTRAL")Row(verticalAlignment=Alignment.CenterVertically){Checkbox(combined,{combined=it});Text("Latihan gabungan antar cabang")}
 Button(onClick={qr=makeQr("BMWATT|"+System.currentTimeMillis()+"|"+branch+"|"+combined)},enabled=title.isNotBlank()&&branch.isNotBlank(),modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=N)){Text("BUAT QR ABSENSI")}
 qr?.let{Image(it.asImageBitmap(),null,Modifier.size(210.dp).align(Alignment.CenterHorizontally));Text("QR lokal untuk pratinjau. Scan kamera, validasi akun, dan pencatatan server belum aktif.",color=M,fontSize=11.sp)}
 }else item{Panel("Mode anggota","Pemindaian QR dan riwayat kehadiran pribadi akan diaktifkan saat integrasi kamera dan server.")}
 item{Text("Admin Pusat dapat membuat absensi lintas cabang; Admin Cabang dan Pelatih mengikuti kewenangannya.",color=M,fontSize=11.sp)}
 }}
@Composable private fun Cash(role:String){
 var desc by remember{mutableStateOf("")};var nominal by remember{mutableStateOf("")};var branch by remember{mutableStateOf("Bangka")};var income by remember{mutableStateOf(true)}
 val rows=remember{mutableStateListOf<CashEntry>()};val can=OperationsRules.canManageCash(role)
 LazyColumn(Modifier.fillMaxSize().background(P).padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
 item{Text("Uang Kas",fontSize=25.sp,fontWeight=FontWeight.Bold,color=I);Text("Pemasukan dan pengeluaran tiap cabang.",color=M);Panel("Saldo sesi ini",money(OperationsRules.cashBalance(rows))+" • lokal")}
 if(can)item{
 Text("Catat transaksi",fontSize=18.sp,fontWeight=FontWeight.SemiBold,color=N)
 Row{FilterChip(income,{income=true},label={Text("Pemasukan")});Spacer(Modifier.width(8.dp));FilterChip(!income,{income=false},label={Text("Pengeluaran")})}
 OutlinedTextField(desc,{desc=it},Modifier.fillMaxWidth(),label={Text("Keterangan")},singleLine=true)
 OutlinedTextField(nominal,{nominal=it.filter(Char::isDigit)},Modifier.fillMaxWidth(),label={Text("Nominal Rp")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)
 OutlinedTextField(branch,{branch=it},Modifier.fillMaxWidth(),label={Text("Cabang")},singleLine=true)
 Button(onClick={val v=nominal.toLongOrNull()?:0L;if(v>0&&desc.isNotBlank()){val d=LocalDate.now();rows.add(CashEntry("K"+rows.size,desc,v,if(income)LedgerType.INCOME else LedgerType.EXPENSE,branch,d.year,d.monthValue));desc="";nominal=""}},enabled=desc.isNotBlank()&&(nominal.toLongOrNull()?:0)>0,modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=N)){Text("SIMPAN TRANSAKSI")}
 }else item{Panel("Akses baca","Pelatih dan Anggota tidak dapat mengelola uang kas.")}
 item{Text("Riwayat transaksi",fontWeight=FontWeight.SemiBold,color=N)}
 if(rows.isEmpty())item{Text("Belum ada transaksi pada sesi ini.",color=M)}
 items(rows.reversed(),key={it.id}){r->Panel(r.description,r.branchId+" • "+r.month+"/"+r.year+" • "+(if(r.type==LedgerType.INCOME)"+" else "−")+money(r.amount))}
 }}
@Composable private fun Dues(role:String){
 var nominal by remember{mutableStateOf("50000")};var member by remember{mutableStateOf("")};var branch by remember{mutableStateOf("Bangka")};var paid by remember{mutableStateOf(false)}
 val rows=remember{mutableStateListOf<DuesRecord>()};val d=LocalDate.now();val can=OperationsRules.canManageCash(role);val value=nominal.toLongOrNull()?:0L
 LazyColumn(Modifier.fillMaxSize().background(P).padding(18.dp),verticalArrangement=Arrangement.spacedBy(10.dp)){
 item{Text("Iuran Anggota",fontSize=25.sp,fontWeight=FontWeight.Bold,color=I);Text("Iuran bulanan dan tunggakan.",color=M);Panel("Tunggakan bulan ini",money(OperationsRules.duesOutstanding(rows,d.year,d.monthValue))+" • lokal")}
 if(can)item{
 Text("Pengaturan nominal",fontSize=18.sp,fontWeight=FontWeight.SemiBold,color=N)
 OutlinedTextField(nominal,{nominal=it.filter(Char::isDigit)},Modifier.fillMaxWidth(),label={Text("Iuran bulanan Rp")},keyboardOptions=KeyboardOptions(keyboardType=KeyboardType.Number),singleLine=true)
 OutlinedTextField(branch,{branch=it},Modifier.fillMaxWidth(),label={Text("Cabang")},singleLine=true)
 Divider()
 Text("Catat pembayaran",fontWeight=FontWeight.SemiBold,color=N)
 OutlinedTextField(member,{member=it},Modifier.fillMaxWidth(),label={Text("Nama anggota")},singleLine=true)
 Row(verticalAlignment=Alignment.CenterVertically){Checkbox(paid,{paid=it});Text("Sudah membayar")}
 Button(onClick={if(member.isNotBlank()&&value>0){rows.add(DuesRecord("M"+rows.size,member,branch,d.year,d.monthValue,value,if(paid)DuesStatus.PAID else DuesStatus.UNPAID));member="";paid=false}},enabled=member.isNotBlank()&&value>0,modifier=Modifier.fillMaxWidth(),colors=ButtonDefaults.buttonColors(containerColor=N)){Text("CATAT STATUS IURAN")}
 }else item{Panel("Status iuran pribadi","Tagihan dan riwayat pembayaran akan dimuat dari database setelah integrasi.")}
 item{Text("Daftar iuran",fontWeight=FontWeight.SemiBold,color=N)}
 if(rows.isEmpty())item{Text("Belum ada data iuran pada sesi ini.",color=M)}
 items(rows.reversed(),key={it.memberId}){r->Panel(r.memberName,r.branchId+" • "+r.month+"/"+r.year+" • "+if(r.status==DuesStatus.PAID)"LUNAS" else "BELUM BAYAR")}
 }}
@Composable private fun Members(role:String){
 LazyColumn(Modifier.fillMaxSize().background(P).padding(18.dp),verticalArrangement=Arrangement.spacedBy(12.dp)){
 item{Text("Anggota",fontSize=25.sp,fontWeight=FontWeight.Bold,color=I);Text("Direktori dan pendaftaran anggota.",color=M)}
 item{Panel("Lingkup akses",when(role){"CENTRAL"->"Admin Pusat: seluruh cabang.";"BRANCH"->"Admin Cabang: cabang sendiri.";"COACH"->"Pelatih: data sesuai penugasan.";else->"Anggota: profil sendiri."})}
 item{Panel("Pendaftaran atlet","Pendaftaran dan persetujuan dua tahap tersedia di bawah. Data pengajuan saat ini masih prototipe lokal.")}
 item{id.bmwteam.management.registration.AthleteRegistrationHub(role)}
 }}
@Composable private fun Panel(title:String,detail:String){
 Card(colors=CardDefaults.cardColors(containerColor=Color.White),shape=RoundedCornerShape(14.dp),modifier=Modifier.fillMaxWidth()){Column(Modifier.padding(15.dp)){Text(title,color=N,fontWeight=FontWeight.SemiBold);Spacer(Modifier.height(5.dp));Text(detail,color=M,fontSize=12.sp,lineHeight=18.sp)}}
}
private fun money(v:Long)="Rp"+"%,d".format(v).replace(',','.')
private fun makeQr(value:String):Bitmap?=runCatching{val m=QRCodeWriter().encode(value,BarcodeFormat.QR_CODE,600,600);Bitmap.createBitmap(600,600,Bitmap.Config.ARGB_8888).also{b->for(x in 0 until 600)for(y in 0 until 600)b.setPixel(x,y,if(m[x,y])android.graphics.Color.BLACK else android.graphics.Color.WHITE)}}.getOrNull()
