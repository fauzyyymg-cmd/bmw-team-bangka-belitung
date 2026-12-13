package id.bmwteam.management.operations

import java.util.UUID
enum class LedgerType { INCOME, EXPENSE }
enum class DuesStatus { PAID, UNPAID }
data class CashEntry(val id:String,val description:String,val amount:Long,val type:LedgerType,val branchId:String,val year:Int,val month:Int)
data class DuesRecord(val memberId:String,val memberName:String,val branchId:String,val year:Int,val month:Int,val amount:Long,val status:DuesStatus,val paymentMethod:String?=null,val id:String=UUID.randomUUID().toString())
object OperationsRules {
 fun cashBalance(rows:List<CashEntry>,branch:String?=null,year:Int?=null,month:Int?=null)=rows.filter{(branch==null||it.branchId==branch)&&(year==null||it.year==year)&&(month==null||it.month==month)}.sumOf{if(it.type==LedgerType.INCOME)it.amount else -it.amount}
 fun cashIncome(rows:List<CashEntry>,year:Int,month:Int?=null)=rows.filter{it.type==LedgerType.INCOME&&it.year==year&&(month==null||it.month==month)}.sumOf{it.amount}
 fun cashExpense(rows:List<CashEntry>,year:Int,month:Int?=null)=rows.filter{it.type==LedgerType.EXPENSE&&it.year==year&&(month==null||it.month==month)}.sumOf{it.amount}
 fun duesOutstandingForYear(rows:List<DuesRecord>,year:Int,branch:String?=null)=rows.filter{it.year==year&&it.status==DuesStatus.UNPAID&&(branch==null||it.branchId==branch)}.sumOf{it.amount}
 fun canManageCash(role:String)=role=="CENTRAL"||role=="BRANCH"
 fun canCreateAttendance(role:String)=role=="CENTRAL"||role=="BRANCH"||role=="COACH"
 fun canCreateCombinedAttendance(role:String)=role=="CENTRAL"
 fun duesOutstanding(rows:List<DuesRecord>,year:Int,month:Int,branch:String?=null)=rows.filter{it.year==year&&it.month==month&&it.status==DuesStatus.UNPAID&&(branch==null||it.branchId==branch)}.sumOf{it.amount}
}
