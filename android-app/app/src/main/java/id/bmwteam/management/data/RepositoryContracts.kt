package id.bmwteam.management.data

import id.bmwteam.management.operations.CashEntry
import id.bmwteam.management.operations.DuesRecord
import id.bmwteam.management.registration.AthleteApplication
import id.bmwteam.management.registration.RegistrationAvailability
import id.bmwteam.management.registration.RegistrationLinkSettings

enum class AccountRole { CENTRAL, BRANCH, COACH, ATHLETE }

data class AuthenticatedSession(
    val userId: String,
    val displayName: String,
    val role: AccountRole,
    val branchId: String?,
    val accessToken: String,
    val expiresAtEpochSeconds: Long
) {
    init {
        require(userId.isNotBlank())
        require(displayName.isNotBlank())
        require(accessToken.isNotBlank())
        require(role == AccountRole.CENTRAL || !branchId.isNullOrBlank()) {
            "Akun cabang, pelatih, dan anggota harus memiliki cabang."
        }
    }
}

sealed interface RepositoryResult<out T> {
    data class Success<T>(val value: T) : RepositoryResult<T>
    data class Failure(val code: String, val message: String) : RepositoryResult<Nothing>
}

/**
 * Remote implementations must validate the token and branch scope on the server.
 * Never trust branchId, role, or reviewerId supplied by an untrusted client.
 */
interface AuthRepository {
    suspend fun signIn(username: String, password: CharArray): RepositoryResult<AuthenticatedSession>
    suspend fun signOut()
}

interface CashRepository {
    suspend fun listEntries(session: AuthenticatedSession, year: Int?, month: Int?): RepositoryResult<List<CashEntry>>
    suspend fun addEntry(session: AuthenticatedSession, entry: CashEntry): RepositoryResult<CashEntry>
}

interface DuesRepository {
    suspend fun listRecords(session: AuthenticatedSession, year: Int, month: Int): RepositoryResult<List<DuesRecord>>
    suspend fun recordPayment(session: AuthenticatedSession, record: DuesRecord, method: String): RepositoryResult<DuesRecord>
}

interface MemberRepository {
    suspend fun listMembers(session: AuthenticatedSession, branchId: String?): RepositoryResult<List<StoredMember>>
    suspend fun addMember(session: AuthenticatedSession, member: StoredMember): RepositoryResult<StoredMember>
    suspend fun setMemberActive(session: AuthenticatedSession, memberId: String, active: Boolean): RepositoryResult<Unit>
}

interface AttendanceRepository {
    suspend fun listSessions(session: AuthenticatedSession, branchId: String?): RepositoryResult<List<StoredAttendance>>
    suspend fun createSession(session: AuthenticatedSession, attendance: StoredAttendance): RepositoryResult<StoredAttendance>
    suspend fun recordCheckIn(session: AuthenticatedSession, qrPayload: String): RepositoryResult<Unit>
}

interface RegistrationSettingsRepository {
    suspend fun getSettings(session: AuthenticatedSession): RepositoryResult<RegistrationLinkSettings>
    suspend fun updateSettings(session: AuthenticatedSession, settings: RegistrationLinkSettings): RepositoryResult<RegistrationLinkSettings>
}

interface RegistrationRepository {
    suspend fun listPending(session: AuthenticatedSession, branchId: String?): RepositoryResult<List<AthleteApplication>>
    suspend fun submit(application: AthleteApplication): RepositoryResult<AthleteApplication>
    suspend fun updateRegistrationAvailability(session: AuthenticatedSession, availability: RegistrationAvailability): RepositoryResult<RegistrationAvailability>
    suspend fun approveByBranch(session: AuthenticatedSession, applicationId: String): RepositoryResult<AthleteApplication>
    suspend fun approveByCentral(session: AuthenticatedSession, applicationId: String): RepositoryResult<AthleteApplication>
    suspend fun reject(session: AuthenticatedSession, applicationId: String, reason: String): RepositoryResult<AthleteApplication>
}
