package id.bmwteam.management.operations
import org.junit.Assert.*
import org.junit.Test
class OperationsRulesTest {
 @Test fun cashBalanceAndBranchScope(){val x=listOf(CashEntry("1","Iuran",100000,LedgerType.INCOME,"Bangka",2026,12),CashEntry("2","Sewa",25000,LedgerType.EXPENSE,"Bangka",2026,12),CashEntry("3","Donasi",80000,LedgerType.INCOME,"Belitung",2026,12));assertEquals(155000L,OperationsRules.cashBalance(x));assertEquals(75000L,OperationsRules.cashBalance(x,"Bangka"))}
 @Test fun cashReportsRespectYearAndMonth(){val x=listOf(CashEntry("1","Iuran",100000,LedgerType.INCOME,"Bangka",2026,12),CashEntry("2","Sewa",25000,LedgerType.EXPENSE,"Bangka",2026,12),CashEntry("3","Donasi",80000,LedgerType.INCOME,"Belitung",2025,11));assertEquals(75000L,OperationsRules.cashBalance(x,year=2026,month=12));assertEquals(100000L,OperationsRules.cashIncome(x,2026));assertEquals(25000L,OperationsRules.cashExpense(x,2026))}
 @Test fun annualDuesOutstandingExcludesPaidAndOtherYears(){val x=listOf(DuesRecord("1","A","Bangka",2026,12,50000,DuesStatus.UNPAID),DuesRecord("2","B","Bangka",2026,11,25000,DuesStatus.PAID),DuesRecord("3","C","Belitung",2025,12,60000,DuesStatus.UNPAID));assertEquals(50000L,OperationsRules.duesOutstandingForYear(x,2026));assertEquals(50000L,OperationsRules.duesOutstandingForYear(x,2026,"Bangka"))}
 @Test fun financeAccess(){assertTrue(OperationsRules.canManageCash("CENTRAL"));assertTrue(OperationsRules.canManageCash("BRANCH"));assertFalse(OperationsRules.canManageCash("COACH"));assertFalse(OperationsRules.canManageCash("ATHLETE"))}
 @Test fun combinedAttendanceIsCentralOnly(){assertTrue(OperationsRules.canCreateCombinedAttendance("CENTRAL"));assertFalse(OperationsRules.canCreateCombinedAttendance("BRANCH"))}
 @Test fun duesOutstandingUsesPeriodAndBranch(){val x=listOf(DuesRecord("1","A","Bangka",2026,12,50000,DuesStatus.UNPAID),DuesRecord("2","B","Bangka",2026,12,50000,DuesStatus.PAID),DuesRecord("3","C","Belitung",2026,12,60000,DuesStatus.UNPAID));assertEquals(110000L,OperationsRules.duesOutstanding(x,2026,12));assertEquals(50000L,OperationsRules.duesOutstanding(x,2026,12,"Bangka"))}
}
