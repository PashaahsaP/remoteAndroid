package com.example.wmswherther.data.db.Repositories

import com.example.wmsRemote.data.db.Dao
import com.example.wmsRemote.data.enums.OperationType
import com.example.wmsRemote.data.enums.StatusType
import com.example.wmswherther.Classes.IncomeItem
import com.example.wmswherther.Classes.TaskMenuItem
import com.example.wmswherther.data.db.Entityes.Barcode
import com.example.wmswherther.data.db.Entityes.Catalog
import com.example.wmswherther.data.db.Entityes.Cell
import com.example.wmswherther.data.db.Entityes.CellType
import com.example.wmswherther.data.db.Entityes.Change
import com.example.wmswherther.data.db.Entityes.Goods
import com.example.wmswherther.data.db.Entityes.Movement
import com.example.wmswherther.data.db.Entityes.SessionIncome
import com.example.wmswherther.data.db.Entityes.SessionOutcome
import java.time.LocalDate
import java.util.UUID

class OutcomeRepository (private val dao: Dao) {
    suspend fun getAllIncomeSession() : List<SessionIncome>{
        return dao.getAllIncomeSession()
    }
    suspend fun getAllActiveOutcomeSession() : List<TaskMenuItem> {
        var suppliers = dao.getAllSuppliers()
        var sessions = dao.getAllOutcomeSession()
        var result = sessions
            .filter { item -> item.status == StatusType.Created.ordinal }
            .map { item ->
                var supplier = suppliers.firstOrNull { inner -> inner.id == item.supplierId }
                TaskMenuItem(
                    supplier = supplier!!.name,
                    progress = "0/1",
                    number = item.id,
                    date = LocalDate.now().toString(),
                    supplierId = supplier!!.id,
                    sessionId = supplier.name

                )}
        return result
    }
    suspend fun getOutcomeSessionById(sessionId : String) : SessionOutcome?{
        return dao.getOutcomeSessionById(sessionId)
    }
    suspend fun getAllGoods(): List<Goods>{
        return dao.getGoods()
    }
    suspend fun getAllMovement(): List<Movement>{
        return dao.getAllMovement()
    }
    suspend fun getGoodsAndTheirCells(sessionId : String) : List<Pair<Goods?, Cell>>{
        val currentDao = dao ?: return emptyList()

        return currentDao.getAllIncomeItem()
            .filter { item -> item.sessionId == sessionId }
            .mapNotNull { item ->
                val goods = currentDao.getGoodsById(item.goodsId) ?: return@mapNotNull null
                val cell = currentDao.getCellById(goods.cellId) ?: return@mapNotNull null
                Pair(goods, cell)
            }
    }
    suspend fun getGoodsById(goodsId : String) : Goods? {
        return dao.getGoodsById(goodsId)
    }
    suspend fun deleteGoodsAsync(goods : Goods, change: Change)  {
        dao.deleteGoodsAsync(goods, change)
    }
    suspend fun updateGoodsAsync(goods: Goods, change: Change){
        dao.updateGoodsAsync(goods, change)
    }
    suspend fun getBarcodeByName(barcode : String) : Barcode {
        return dao.getBarcodeByName(barcode)
    }
    suspend fun getTETypes() : List<CellType>{
       return dao.getCellTypes().filter { cellType -> cellType.type == "te" }
    }
    suspend fun getCellById(id: String): Cell{
        return dao.getCellById(id)
    }
    suspend fun getCellByName(name: String): Cell{
        return dao.getCellByName(name)
    }
    suspend fun getCatalogById(catalogId : String) : Catalog?{
       return dao.getCatalogById(catalogId)
    }
    suspend fun getCellTypes() : List<CellType>{
        return dao.getCellTypes()
    }
    suspend fun getGoodsByCellId(cellId: String) : List<Goods>{
        return dao.getGoodsByCellId(cellId)
    }
    suspend fun insertMovementAsync(movement: Movement, change: Change){
        dao.insertMovementSync(movement, change)
    }
    suspend fun insertGoodsAsync(goods: Goods, change: Change){
        dao.insertGoodsAsync(goods, change)
    }
    suspend fun insertCellAsync(cell: Cell, change: Change){
        dao.insertCellSync(cell, change)
    }
    suspend fun updateOutcomeSessionAsync(session: SessionOutcome, change: Change){
        dao.updateOutcomeSessionSync(session, change)
    }
    suspend fun updateCellAsync(cell: Cell, change: Change){
        dao.updateCellAsync(cell, change)
    }

    suspend fun deleteIncomeSessionAsync(session: SessionIncome, change: Change){
        dao.deleteIncomeSessionAsync(session, change)
    }
    suspend fun insertIncomeSessionAsync(session: SessionIncome, change: Change) {
        dao.insertIncomeSessionAsync(session, change) // проверьте точное имя метода в Dao
    }

    suspend fun insertIncomeItemAsync(
        incomeItem: com.example.wmswherther.data.db.Entityes.IncomeItem,
        change: Change
    ) {
        dao.insertIncomeItemSync(incomeItem, change) // проверьте точное имя метода в Dao
    }
}