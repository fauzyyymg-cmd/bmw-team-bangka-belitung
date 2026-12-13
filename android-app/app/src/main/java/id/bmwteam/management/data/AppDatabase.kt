package id.bmwteam.management.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import id.bmwteam.management.operations.CashEntry
import id.bmwteam.management.operations.DuesRecord
import id.bmwteam.management.operations.DuesStatus
import id.bmwteam.management.operations.LedgerType
import java.util.UUID

data class StoredMember(val id:String,val fullName:String,val birthDate:String,val phone:String,val branchId:String,val category:String,val active:Boolean,val createdAt:Long)

data class StoredAttendance(
    val id: String,
    val title: String,
    val branchId: String,
    val createdByRole: String,
    val combined: Boolean,
    val createdAt: Long,
    val qrPayload: String
)

class AppDatabase(context: Context) : SQLiteOpenHelper(context, DATABASE_NAME, null, DATABASE_VERSION) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE cash_entries (
                id TEXT PRIMARY KEY NOT NULL,
                description TEXT NOT NULL,
                amount INTEGER NOT NULL CHECK(amount > 0),
                type TEXT NOT NULL CHECK(type IN ('INCOME','EXPENSE')),
                branch_id TEXT NOT NULL,
                year INTEGER NOT NULL,
                month INTEGER NOT NULL CHECK(month BETWEEN 1 AND 12),
                created_at INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX idx_cash_branch_period ON cash_entries(branch_id, year, month)")
        db.execSQL("""
            CREATE TABLE dues_records (
                id TEXT PRIMARY KEY NOT NULL,
                member_id TEXT NOT NULL,
                member_name TEXT NOT NULL,
                branch_id TEXT NOT NULL,
                year INTEGER NOT NULL,
                month INTEGER NOT NULL CHECK(month BETWEEN 1 AND 12),
                amount INTEGER NOT NULL CHECK(amount > 0),
                status TEXT NOT NULL CHECK(status IN ('PAID','UNPAID')),
                payment_method TEXT,
                created_at INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX idx_dues_branch_period ON dues_records(branch_id, year, month, status)")
        db.execSQL("""
            CREATE TABLE attendance_sessions (
                id TEXT PRIMARY KEY NOT NULL,
                title TEXT NOT NULL,
                branch_id TEXT NOT NULL,
                created_by_role TEXT NOT NULL,
                is_combined INTEGER NOT NULL,
                created_at INTEGER NOT NULL,
                qr_payload TEXT NOT NULL
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX idx_attendance_branch_date ON attendance_sessions(branch_id, created_at)")
        createMembersTable(db)
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) createMembersTable(db)
    }

    fun insertCash(entry: CashEntry): Boolean {
        require(entry.description.isNotBlank() && entry.branchId.isNotBlank() && entry.amount > 0)
        require(entry.month in 1..12)
        val values = ContentValues().apply {
            put("id", entry.id.ifBlank { UUID.randomUUID().toString() })
            put("description", entry.description.trim())
            put("amount", entry.amount)
            put("type", entry.type.name)
            put("branch_id", entry.branchId)
            put("year", entry.year)
            put("month", entry.month)
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insertOrThrow("cash_entries", null, values) != -1L
    }

    fun getCashEntries(branchId: String? = null): List<CashEntry> {
        val rows = mutableListOf<CashEntry>()
        val cursor = readableDatabase.query(
            "cash_entries", null,
            if (branchId == null) null else "branch_id = ?",
            if (branchId == null) null else arrayOf(branchId),
            null, null, "created_at DESC"
        )
        cursor.use {
            while (it.moveToNext()) rows += CashEntry(
                id = it.getString(it.getColumnIndexOrThrow("id")),
                description = it.getString(it.getColumnIndexOrThrow("description")),
                amount = it.getLong(it.getColumnIndexOrThrow("amount")),
                type = LedgerType.valueOf(it.getString(it.getColumnIndexOrThrow("type"))),
                branchId = it.getString(it.getColumnIndexOrThrow("branch_id")),
                year = it.getInt(it.getColumnIndexOrThrow("year")),
                month = it.getInt(it.getColumnIndexOrThrow("month"))
            )
        }
        return rows
    }

    fun insertDues(record: DuesRecord, paymentMethod: String? = null): Boolean {
        require(record.memberName.isNotBlank() && record.branchId.isNotBlank() && record.amount > 0)
        require(record.month in 1..12)
        val values = ContentValues().apply {
            put("id", record.id)
            put("member_id", record.memberId)
            put("member_name", record.memberName.trim())
            put("branch_id", record.branchId)
            put("year", record.year)
            put("month", record.month)
            put("amount", record.amount)
            put("status", record.status.name)
            put("payment_method", paymentMethod)
            put("created_at", System.currentTimeMillis())
        }
        return writableDatabase.insertOrThrow("dues_records", null, values) != -1L
    }

    fun getDuesRecords(branchId: String? = null, year: Int? = null, month: Int? = null): List<DuesRecord> {
        val clauses = mutableListOf<String>()
        val args = mutableListOf<String>()
        if (branchId != null) { clauses += "branch_id = ?"; args += branchId }
        if (year != null) { clauses += "year = ?"; args += year.toString() }
        if (month != null) { clauses += "month = ?"; args += month.toString() }
        val cursor = readableDatabase.query(
            "dues_records", null,
            clauses.takeIf { it.isNotEmpty() }?.joinToString(" AND "),
            args.takeIf { it.isNotEmpty() }?.toTypedArray(),
            null, null, "created_at DESC"
        )
        val rows = mutableListOf<DuesRecord>()
        cursor.use {
            while (it.moveToNext()) rows += DuesRecord(
                id = it.getString(it.getColumnIndexOrThrow("id")),
                memberId = it.getString(it.getColumnIndexOrThrow("member_id")),
                memberName = it.getString(it.getColumnIndexOrThrow("member_name")),
                branchId = it.getString(it.getColumnIndexOrThrow("branch_id")),
                year = it.getInt(it.getColumnIndexOrThrow("year")),
                month = it.getInt(it.getColumnIndexOrThrow("month")),
                amount = it.getLong(it.getColumnIndexOrThrow("amount")),
                status = DuesStatus.valueOf(it.getString(it.getColumnIndexOrThrow("status"))),
                paymentMethod = it.getString(it.getColumnIndexOrThrow("payment_method"))
            )
        }
        return rows
    }

    fun insertAttendance(session: StoredAttendance): Boolean {
        require(session.title.isNotBlank() && session.branchId.isNotBlank())
        val values = ContentValues().apply {
            put("id", session.id)
            put("title", session.title.trim())
            put("branch_id", session.branchId)
            put("created_by_role", session.createdByRole)
            put("is_combined", if (session.combined) 1 else 0)
            put("created_at", session.createdAt)
            put("qr_payload", session.qrPayload)
        }
        return writableDatabase.insertOrThrow("attendance_sessions", null, values) != -1L
    }

    fun getAttendanceSessions(branchId: String? = null): List<StoredAttendance> {
        val cursor = readableDatabase.query(
            "attendance_sessions", null,
            if (branchId == null) null else "branch_id = ?",
            if (branchId == null) null else arrayOf(branchId),
            null, null, "created_at DESC"
        )
        val rows = mutableListOf<StoredAttendance>()
        cursor.use {
            while (it.moveToNext()) rows += StoredAttendance(
                id = it.getString(it.getColumnIndexOrThrow("id")),
                title = it.getString(it.getColumnIndexOrThrow("title")),
                branchId = it.getString(it.getColumnIndexOrThrow("branch_id")),
                createdByRole = it.getString(it.getColumnIndexOrThrow("created_by_role")),
                combined = it.getInt(it.getColumnIndexOrThrow("is_combined")) == 1,
                createdAt = it.getLong(it.getColumnIndexOrThrow("created_at")),
                qrPayload = it.getString(it.getColumnIndexOrThrow("qr_payload"))
            )
        }
        return rows
    }


    fun insertMember(member: StoredMember): Boolean {
        require(member.fullName.isNotBlank() && member.branchId.isNotBlank())
        val values = ContentValues().apply {
            put("id", member.id)
            put("full_name", member.fullName.trim())
            put("birth_date", member.birthDate)
            put("phone", member.phone)
            put("branch_id", member.branchId)
            put("category", member.category)
            put("active", if (member.active) 1 else 0)
            put("created_at", member.createdAt)
        }
        return writableDatabase.insertOrThrow("members", null, values) != -1L
    }

    fun getMembers(branchId: String? = null): List<StoredMember> {
        val cursor = readableDatabase.query(
            "members", null,
            if (branchId == null) null else "branch_id = ?",
            if (branchId == null) null else arrayOf(branchId),
            null, null, "full_name COLLATE NOCASE ASC"
        )
        val rows = mutableListOf<StoredMember>()
        cursor.use {
            while (it.moveToNext()) rows += StoredMember(
                id = it.getString(it.getColumnIndexOrThrow("id")),
                fullName = it.getString(it.getColumnIndexOrThrow("full_name")),
                birthDate = it.getString(it.getColumnIndexOrThrow("birth_date")),
                phone = it.getString(it.getColumnIndexOrThrow("phone")),
                branchId = it.getString(it.getColumnIndexOrThrow("branch_id")),
                category = it.getString(it.getColumnIndexOrThrow("category")),
                active = it.getInt(it.getColumnIndexOrThrow("active")) == 1,
                createdAt = it.getLong(it.getColumnIndexOrThrow("created_at"))
            )
        }
        return rows
    }

    fun updateMemberStatus(memberId: String, active: Boolean): Boolean {
        val values = ContentValues().apply { put("active", if (active) 1 else 0) }
        return writableDatabase.update("members", values, "id = ?", arrayOf(memberId)) == 1
    }

    private fun createMembersTable(db: SQLiteDatabase) {
        db.execSQL("""
            CREATE TABLE IF NOT EXISTS members (
                id TEXT PRIMARY KEY NOT NULL,
                full_name TEXT NOT NULL,
                birth_date TEXT NOT NULL,
                phone TEXT NOT NULL,
                branch_id TEXT NOT NULL,
                category TEXT NOT NULL CHECK(category IN ('ATLET','PELATIH','PENGURUS')),
                active INTEGER NOT NULL DEFAULT 1,
                created_at INTEGER NOT NULL
            )
        """.trimIndent())
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_members_branch_name ON members(branch_id, full_name)")
    }

    companion object {
        private const val DATABASE_NAME = "bmw_team_local.db"
        private const val DATABASE_VERSION = 2
    }
}
